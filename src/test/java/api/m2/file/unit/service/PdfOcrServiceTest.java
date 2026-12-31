package api.m2.file.unit.service;

import api.m2.file.shared.config.properties.OcrProperties;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.OcrStatus;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.application.files.port.DocumentReader;
import api.m2.file.infrastructure.files.ocr.LiteParseReader;
import api.m2.file.application.files.ocr.PdfOcrService;
import api.m2.file.infrastructure.files.storage.LocalFsStorageAdapter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PdfOcrServiceTest {

    @Mock
    FileRepository fileRepository;
    @Mock
    DocumentReader reader;

    @TempDir
    Path tempDir;

    PdfOcrService service;

    @BeforeEach
    void setUp() {
        service = service(true);
    }

    @AfterEach
    void tearDown() {
        service.shutdown();
    }

    @Test
    void process_storesTheExtractedTextAndRemovesTheTempCopy() throws Exception {
        pending(Files.writeString(tempDir.resolve("a.pdf"), "pdf"));
        var copy = new Path[1];
        when(reader.read(any(Path.class))).thenAnswer(invocation -> {
            copy[0] = invocation.getArgument(0);
            assertThat(Files.readString(copy[0])).isEqualTo("pdf");
            return "texto";
        });

        service.process(1L);

        verify(fileRepository).saveOcrResult(1L, "texto", OcrStatus.DONE);
        assertThat(copy[0]).doesNotExist();
    }

    @Test
    void process_marksTheFileFailedWhenTheReaderFails() throws Exception {
        pending(Files.writeString(tempDir.resolve("a.pdf"), "pdf"));
        when(reader.read(any(Path.class))).thenThrow(new IOException("boom"));

        service.process(1L);

        verify(fileRepository).saveOcrResult(1L, null, OcrStatus.FAILED);
    }

    @Test
    void process_leavesTheFilePendingWhenInterrupted() throws Exception {
        pending(Files.writeString(tempDir.resolve("a.pdf"), "pdf"));
        when(reader.read(any(Path.class))).thenThrow(new InterruptedException());

        service.process(1L);

        assertThat(Thread.interrupted()).isTrue();
        verify(fileRepository, never()).saveOcrResult(any(), any(), any());
    }

    @Test
    void process_leavesTheFilePendingWhenItIsNotOnDisk() {
        pending(tempDir.resolve("missing.pdf"));

        service.process(1L);

        verifyNoInteractions(reader);
        verify(fileRepository, never()).saveOcrResult(any(), any(), any());
    }

    @Test
    void process_retriesWhenTheFileWasMovedMeanwhile() throws Exception {
        Path moved = Files.writeString(tempDir.resolve("moved.pdf"), "pdf");
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file(tempDir.resolve("old.pdf"))))
                .thenReturn(Optional.of(file(moved)));
        when(reader.read(any(Path.class))).thenReturn("texto");

        service.process(1L);

        verify(fileRepository, timeout(2000)).saveOcrResult(1L, "texto", OcrStatus.DONE);
    }

    @Test
    void process_skipsPurgedFiles() {
        when(fileRepository.findById(1L)).thenReturn(Optional.empty());

        service.process(1L);

        verifyNoInteractions(reader);
    }

    @Test
    void resumePending_processesPendingFiles() throws Exception {
        when(fileRepository.findIdsByOcrStatus(OcrStatus.PENDING)).thenReturn(List.of(1L));
        pending(Files.writeString(tempDir.resolve("a.pdf"), "pdf"));
        when(reader.read(any(Path.class))).thenReturn("texto");

        service.resumePending();

        verify(fileRepository, timeout(2000)).saveOcrResult(1L, "texto", OcrStatus.DONE);
    }

    @Test
    void reprocess_marksUnprocessedPdfsAndQueuesThem() throws Exception {
        when(fileRepository.findIdsByOcrStatus(OcrStatus.PENDING)).thenReturn(List.of(1L));
        pending(Files.writeString(tempDir.resolve("a.pdf"), "pdf"));
        when(reader.read(any(Path.class))).thenReturn("texto");

        assertThat(service.reprocess().queued()).isEqualTo(1);

        verify(fileRepository).markUnprocessedPdfsAsPending();
        verify(fileRepository, timeout(2000)).saveOcrResult(1L, "texto", OcrStatus.DONE);
    }

    @Test
    void disabled_doesNothing() {
        service.shutdown();
        service = service(false);

        service.resumePending();
        service.submit(1L);

        verify(fileRepository, after(200).never()).findById(1L);
        verifyNoInteractions(fileRepository);
    }

    @Test
    void parse_collapsesTheLayoutPadding() throws Exception {
        assertThat(LiteParseReader.parse("{\"pages\":[{\"text\":\"  Nro:     42   \\n\\n\\n\\n\\tTotal \\t 10  \"}]}"))
                .isEqualTo("Nro: 42\n\nTotal 10");
    }

    @Test
    void parse_joinsPageTextsAndRejectsOutputWithoutPages() throws Exception {
        assertThat(LiteParseReader.parse("{\"pages\":[{\"text\":\" uno \"},{\"text\":\"dos\"}]}"))
                .isEqualTo("uno\ndos");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> LiteParseReader.parse("{}"))
                .isInstanceOf(IOException.class);
    }

    private PdfOcrService service(boolean enabled) {
        return new PdfOcrService(fileRepository, new LocalFsStorageAdapter(), reader,
                OcrProperties.builder()
                        .enabled(enabled)
                        .command("lit")
                        .timeout(Duration.ofMinutes(5))
                        .build());
    }

    private void pending(Path location) {
        when(fileRepository.findById(1L)).thenReturn(Optional.of(file(location)));
    }

    private static FileEntity file(Path location) {
        return FileEntity.builder().id(1L).name("a.pdf").location(location.toString())
                .ocrStatus(OcrStatus.PENDING).build();
    }
}
