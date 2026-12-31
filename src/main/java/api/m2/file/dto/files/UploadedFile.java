package api.m2.file.dto.files;

import lombok.Builder;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

@Builder
public record UploadedFile(String originalFilename, String contentType, long size, Content content) {

    public static UploadedFile of(MultipartFile file) {
        return UploadedFile.builder()
                .originalFilename(file.getOriginalFilename())
                .contentType(file.getContentType())
                .size(file.getSize())
                .content(file::getInputStream)
                .build();
    }

    public InputStream open() throws IOException {
        return content.open();
    }

    @FunctionalInterface
    public interface Content {

        InputStream open() throws IOException;
    }
}
