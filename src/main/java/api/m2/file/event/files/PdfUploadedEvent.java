package api.m2.file.event.files;

import lombok.Builder;
@Builder
public record PdfUploadedEvent(Long fileId) {
}
