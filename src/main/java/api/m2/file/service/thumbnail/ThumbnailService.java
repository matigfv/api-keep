package api.m2.file.service.thumbnail;

import api.m2.file.configuration.properties.StorageProperties;
import api.m2.file.entity.FileEntity;
import api.m2.file.exceptions.EntityNotFoundException;
import api.m2.file.service.ocr.LiteParseReader;
import api.m2.file.service.storage.StorageAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.locks.ReentrantLock;

@Slf4j
@Service
@RequiredArgsConstructor
public class ThumbnailService {

    private static final String PDF = "application/pdf";

    private final StorageProperties storageProperties;
    private final StorageAdapter storageAdapter;
    private final LiteParseReader reader;
    // One render at a time: the server is a Raspberry Pi.
    private final ReentrantLock rendering = new ReentrantLock();

    /** First page of a PDF as PNG, rendered on first request and cached on disk. */
    public Path thumbnail(FileEntity file) {
        if (!PDF.equals(file.getContentType())) {
            throw new EntityNotFoundException("El archivo no tiene miniatura: " + file.getId());
        }
        Path cached = cachePath(file.getId());
        rendering.lock();
        try {
            if (!Files.isRegularFile(cached)) {
                render(file, cached);
            }
            return cached;
        } finally {
            rendering.unlock();
        }
    }

    public void delete(Long fileId) {
        try {
            Files.deleteIfExists(cachePath(fileId));
        } catch (IOException e) {
            log.warn("No se pudo borrar la miniatura del archivo {}", fileId, e);
        }
    }

    private Path cachePath(Long fileId) {
        return Path.of(storageProperties.basePath(), ".thumbnails", fileId + ".png");
    }

    // shortcut: a PDF that cannot be rendered is retried on every request; persist the failure if it shows up in logs
    private void render(FileEntity file, Path target) {
        try {
            Path work = Files.createTempDirectory("keep-thumb");
            Path pdf = work.resolve("source.pdf");
            Path page = work.resolve("page_1.png");
            try {
                try (var output = Files.newOutputStream(pdf)) {
                    storageAdapter.copyFileTo(file.getLocation(), output);
                }
                reader.renderFirstPage(pdf, work);
                Files.createDirectories(target.getParent());
                Files.move(page, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(page);
                Files.deleteIfExists(pdf);
                Files.deleteIfExists(work);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar la miniatura del archivo " + file.getId(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpió la generación de la miniatura", e);
        }
    }
}
