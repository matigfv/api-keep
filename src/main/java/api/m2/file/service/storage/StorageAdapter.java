package api.m2.file.service.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Set;

public interface StorageAdapter {

    boolean exists(String location);

    boolean isRegularFile(String location);

    boolean isDirectory(String location);

    void createDirectories(String location) throws IOException;

    void storeNew(String location, InputStream input) throws IOException;

    void copyFileTo(String location, OutputStream output) throws IOException;

    void zipDirectory(String location, Set<String> includedRelativePaths, OutputStream output) throws IOException;

    String probeContentType(String location) throws IOException;

    boolean deleteIfExists(String location) throws IOException;

    void move(String source, String destination) throws IOException;
}
