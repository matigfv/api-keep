package api.m2.file.unit.architecture;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class PackageDependencyRulesTest {

    private static final Path ROOT = Path.of("src/main/java/api/m2/file");

    @ParameterizedTest
    @CsvSource({
        "domain, api\\.m2\\.file\\.(dto|api|application|infrastructure)\\.|org\\.springframework\\.",
        "dto, api\\.m2\\.file\\.(api|application|infrastructure)\\.",
        "application, api\\.m2\\.file\\.(api|infrastructure)\\.|org\\.springframework\\.(web|http)\\.",
        "infrastructure, api\\.m2\\.file\\.api\\."
    })
    void layerDoesNotImportForbiddenLayers(String layer, String forbidden) throws IOException {
        var pattern = Pattern.compile(forbidden);

        try (var files = Files.walk(ROOT.resolve(layer))) {
            var sources = files.filter(Files::isRegularFile).toList();

            assertThat(sources).isNotEmpty();
            assertThat(sources).filteredOn(file -> pattern.matcher(read(file)).find()).isEmpty();
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
