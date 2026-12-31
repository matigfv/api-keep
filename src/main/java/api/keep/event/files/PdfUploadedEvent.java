package api.keep.event.files;

import lombok.Builder;
@Builder
public record PdfUploadedEvent(Long fileId) {
}
