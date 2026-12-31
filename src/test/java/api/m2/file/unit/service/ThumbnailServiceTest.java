package api.m2.file.unit.service;

import api.m2.file.shared.config.properties.StorageProperties;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.application.files.port.DocumentReader;
import api.m2.file.domain.files.StorageAdapter;
import api.m2.file.application.files.thumbnail.ThumbnailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ThumbnailServiceTest {

    @TempDir
    Path base;
    @Mock
    StorageAdapter storageAdapter;
    @Mock
    DocumentReader reader;

    ThumbnailService service;

    @BeforeEach
    void setUp() {
        service = new ThumbnailService(StorageProperties.builder()
                .basePath(base.toString())
                .maxFileSize(null)
                .workspaceQuota(null)
                .build(), storageAdapter, reader);
    }

    @Test
    void rendersOnceAndDeletesOnPurge() throws Exception {
        doAnswer(call -> Files.writeString(call.<Path>getArgument(1).resolve("page_1.png"), "png"))
                .when(reader).renderFirstPage(any(), any());
        var file = FileEntity.builder().id(7L).contentType("application/pdf").location("x.pdf").build();

        Path first = service.thumbnail(file);
        service.thumbnail(file);

        assertThat(first).hasContent("png");
        verify(reader, times(1)).renderFirstPage(any(), any());

        service.delete(7L);
        assertThat(first).doesNotExist();
    }

    @Test
    void aPdfThatCannotBeRenderedIsNotRetried() throws Exception {
        doThrow(new IOException("broken")).when(reader).renderFirstPage(any(), any());
        var file = FileEntity.builder().id(9L).contentType("application/pdf").location("x.pdf").build();

        assertThatThrownBy(() -> service.thumbnail(file)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> service.thumbnail(file)).isInstanceOf(EntityNotFoundException.class);

        verify(reader, times(1)).renderFirstPage(any(), any());
    }

    @Test
    void rendersAPhotoKeepingItsExtension() throws Exception {
        doAnswer(call -> {
            assertThat(call.<Path>getArgument(0)).hasFileName("source.jpg");
            return Files.writeString(call.<Path>getArgument(1).resolve("page_1.png"), "png");
        }).when(reader).renderFirstPage(any(), any());
        var file = FileEntity.builder().id(6L).contentType("image/jpeg").location("dni.jpg").build();

        assertThat(service.thumbnail(file)).hasContent("png");
    }

    @Test
    void otherTypesHaveNoThumbnail() {
        var file = FileEntity.builder().id(8L).contentType("text/plain").build();

        assertThatThrownBy(() -> service.thumbnail(file)).isInstanceOf(EntityNotFoundException.class);
    }
}
