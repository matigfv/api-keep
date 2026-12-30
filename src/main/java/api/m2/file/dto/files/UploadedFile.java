package api.m2.file.dto.files;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

public record UploadedFile(String originalFilename, String contentType, long size, Content content) {

    public static UploadedFile of(MultipartFile file) {
        return new UploadedFile(file.getOriginalFilename(), file.getContentType(), file.getSize(), file::getInputStream);
    }

    public InputStream open() throws IOException {
        return content.open();
    }

    @FunctionalInterface
    public interface Content {

        InputStream open() throws IOException;
    }
}
