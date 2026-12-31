package api.m2.file.application.files.ocr;

import api.m2.file.application.files.port.DocumentReader;
import api.m2.file.shared.config.properties.OcrProperties;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.domain.files.OcrStatus;
import api.m2.file.event.files.PdfUploadedEvent;
import api.m2.file.shared.exception.BusinessException;
import api.m2.file.dto.files.OcrReprocessResponse;
import api.m2.file.domain.files.FileRepository;
import api.m2.file.domain.files.StorageAdapter;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PdfOcrService {

    private final FileRepository fileRepository;
    private final StorageAdapter storageAdapter;
    private final DocumentReader reader;
    private final OcrProperties properties;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPdfUploaded(PdfUploadedEvent event) {
        submit(event.fileId());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void resumePending() {
        if (properties.enabled()) {
            fileRepository.findIdsByOcrStatus(OcrStatus.PENDING).forEach(this::submit);
        }
    }

    @PreAuthorize("hasRole('ADMIN')")
    public OcrReprocessResponse reprocess() {
        if (!properties.enabled()) {
            throw new BusinessException("El OCR está deshabilitado");
        }
        fileRepository.markUnprocessedPdfsAsPending();
        List<Long> ids = fileRepository.findIdsByOcrStatus(OcrStatus.PENDING);
        ids.forEach(this::submit);
        return OcrReprocessResponse.builder()
                .queued(ids.size())
                .build();
    }

    public void submit(Long fileId) {
        if (properties.enabled() && !executor.isShutdown()) {
            executor.execute(() -> process(fileId));
        }
    }

    public void process(Long fileId) {
        FileEntity file = fileRepository.findById(fileId).orElse(null);
        if (file == null || file.getOcrStatus() != OcrStatus.PENDING) {
            return;
        }

        Path copy = null;
        try {
            copy = Files.createTempFile("keep-ocr", extensionFor(file.getContentType()));
            try (var output = Files.newOutputStream(copy)) {
                storageAdapter.copyFileTo(file.getLocation(), output);
            }
            String text = SearchableContent.fit(reader.read(copy));
            fileRepository.saveOcrResult(fileId, text, OcrStatus.DONE);
        } catch (NoSuchFileException e) {
            retryIfMoved(file);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Falló el OCR del archivo {}", fileId, e);
            fileRepository.saveOcrResult(fileId, null, OcrStatus.FAILED);
        } finally {
            delete(copy);
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    private static String extensionFor(String contentType) {
        return switch (String.valueOf(contentType)) {
            case "image/png" -> ".png";
            case "image/jpeg" -> ".jpg";
            default -> ".pdf";
        };
    }

    private void retryIfMoved(FileEntity file) {
        boolean moved = fileRepository.findById(file.getId())
                .filter(current -> !current.getLocation().equals(file.getLocation()))
                .isPresent();
        if (moved) {
            submit(file.getId());
        } else {
            log.warn("El archivo {} no está en disco, queda pendiente de OCR", file.getId());
        }
    }

    private void delete(Path file) {
        try {
            if (file != null) {
                Files.deleteIfExists(file);
            }
        } catch (IOException e) {
            log.warn("No se pudo borrar el temporal '{}'", file, e);
        }
    }
}
