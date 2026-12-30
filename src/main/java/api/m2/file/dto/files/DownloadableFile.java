package api.m2.file.dto.files;

import lombok.Builder;

import java.io.IOException;
import java.io.OutputStream;

@Builder
public record DownloadableFile(
        Body body,
        String filename,
        String contentType
) {

    @FunctionalInterface
    public interface Body {

        void writeTo(OutputStream output) throws IOException;
    }
}
