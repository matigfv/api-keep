package api.m2.file.infrastructure.files.ocr;

import org.apache.commons.lang3.Strings;
import org.apache.commons.lang3.StringUtils;
import api.m2.file.application.files.port.DocumentReader;
import api.m2.file.shared.config.properties.OcrProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
public class LiteParseReader implements DocumentReader {

    private static final String MAX_PAGES = "50";
    private static final String PDF_DPI = "50";
    private static final String PHOTO_DPI = "25";
    // One page, with someone waiting: far shorter than the OCR timeout.
    private static final Duration RENDER_TIMEOUT = Duration.ofSeconds(30);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final OcrProperties properties;

    @Override
    public String read(Path pdf) throws IOException, InterruptedException {
        Path output = Files.createTempFile("keep-ocr", ".json");
        Path errors = Files.createTempFile("keep-ocr", ".log");
        try {
            run(properties.timeout(), output, errors, "parse", pdf.toString(), "--format", "json", "--quiet",
                    "--num-workers", "1", "--max-pages", MAX_PAGES, "--continue-on-page-error");
            return parse(Files.readString(output, StandardCharsets.UTF_8));
        } finally {
            Files.deleteIfExists(output);
            Files.deleteIfExists(errors);
        }
    }

    /** Writes page_1.png into the given directory. */
    @Override
    public void renderFirstPage(Path source, Path directory) throws IOException, InterruptedException {
        Path output = Files.createTempFile("keep-thumb", ".out");
        Path errors = Files.createTempFile("keep-thumb", ".log");
        try {
            var dpi = Strings.CS.endsWith(source.toString(), ".pdf") ? PDF_DPI : PHOTO_DPI;
            run(RENDER_TIMEOUT, output, errors, "screenshot", source.toString(), "-o", directory.toString(),
                    "--target-pages", "1", "--dpi", dpi, "--quiet");
        } finally {
            Files.deleteIfExists(output);
            Files.deleteIfExists(errors);
        }
    }

    private void run(Duration timeout, Path output, Path errors, String... arguments) throws IOException, InterruptedException {
        var command = new ArrayList<String>();
        command.add(executable());
        command.addAll(List.of(arguments));
        var process = new ProcessBuilder(command)
                .redirectOutput(output.toFile())
                .redirectError(errors.toFile())
                .start();
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new IOException("El OCR superó el tiempo máximo de " + timeout);
            }
        } finally {
            if (process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
        }
        if (process.exitValue() != 0) {
            throw new IOException("El OCR terminó con código %d: %s".formatted(
                    process.exitValue(), StringUtils.strip(Files.readString(errors))));
        }
    }

    private static String collapseSpaces(String text) {
        return StringUtils.strip(text.replaceAll("[ \\t]+", " ").replaceAll(" ?\\n ?", "\n").replaceAll("\\n{3,}", "\n\n"));
    }

    private String executable() {
        var windows = Strings.CI.startsWith(System.getProperty("os.name"), "windows");
        return windows && "lit".equals(properties.command()) ? "lit.cmd" : properties.command();
    }

    public static String parse(String json) throws IOException {
        var pages = new ArrayList<String>();
        for (JsonNode page : JSON.readTree(json).path("pages")) {
            pages.add(collapseSpaces(page.path("text").asString("")));
        }
        if (pages.isEmpty()) {
            throw new IOException("El OCR no devolvió ninguna página");
        }
        return StringUtils.join(pages, "\n");
    }
}
