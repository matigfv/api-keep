package api.m2.file.application.files.port;

import java.io.IOException;
import java.nio.file.Path;

public interface DocumentReader {

    String read(Path pdf) throws IOException, InterruptedException;

    void renderFirstPage(Path source, Path directory) throws IOException, InterruptedException;
}
