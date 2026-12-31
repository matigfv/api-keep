package api.m2.file.dto.files;

import lombok.Builder;
@Builder
public record OcrReprocessResponse(int queued) {
}
