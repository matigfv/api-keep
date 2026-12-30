package api.m2.file.application.files.thumbnail;

import api.m2.file.shared.config.properties.StorageProperties;
import api.m2.file.domain.files.FileEntity;
import api.m2.file.shared.exception.EntityNotFoundException;
import api.m2.file.infrastructure.files.ocr.LiteParseReader;
import api.m2.file.domain.files.StorageAdapter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

@Slf4j
@Service
@RequiredArgsConstructor
public class ThumbnailService {

    private static final Map<String, String> EXTENSIONS =
            Map.of("application/pdf", ".pdf", "image/jpeg", ".jpg", "image/png", ".png");
    private static final Duration MAX_WAIT = Duration.ofSeconds(20);

    private final StorageProperties storageProperties;
    private final StorageAdapter storageAdapter;
    private final LiteParseReader reader;
    // One render at a time: the server is a Raspberry Pi.
    private final ReentrantLock rendering = new ReentrantLock();
    // Forgotten on restart, so a transient failure heals with the next deploy.
    private final Set<Long> failed = ConcurrentHashMap.newKeySet();

    /** First page of a PDF, or a reduced photo, as PNG, rendered on first request and cached on disk. */
    public Path thumbnail(FileEntity file) {
        if (!EXTENSIONS.containsKey(String.valueOf(file.getContentType()))) {
            throw new EntityNotFoundException("El archivo no tiene miniatura: " + file.getId());
        }
        Path cached = cachePath(file.getId());
        if (Files.isRegularFile(cached)) {
            return cached;
        }
        waitForTurn(file.getId());
        try {
            if (failed.contains(file.getId())) {
                throw unavailable(file.getId());
            }
            if (!Files.isRegularFile(cached)) {
                render(file, cached);
            }
            return cached;
        } catch (UncheckedIOException e) {
            failed.add(file.getId());
            log.warn("No se pudo generar la miniatura del archivo {}", file.getId(), e);
            throw unavailable(file.getId());
        } finally {
            rendering.unlock();
        }
    }

    private void waitForTurn(Long fileId) {
        try {
            if (!rendering.tryLock(MAX_WAIT.toMillis(), TimeUnit.MILLISECONDS)) {
                throw unavailable(fileId);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw unavailable(fileId);
        }
    }

    private static EntityNotFoundException unavailable(Long fileId) {
        return new EntityNotFoundException("La miniatura no está disponible: " + fileId);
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

    private void render(FileEntity file, Path target) {
        try {
            Path work = Files.createTempDirectory("keep-thumb");
            Path source = work.resolve("source" + EXTENSIONS.get(file.getContentType()));
            Path page = work.resolve("page_1.png");
            try {
                try (var output = Files.newOutputStream(source)) {
                    storageAdapter.copyFileTo(file.getLocation(), output);
                }
                reader.renderFirstPage(source, work);
                Files.createDirectories(target.getParent());
                Files.move(page, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(page);
                Files.deleteIfExists(source);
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
