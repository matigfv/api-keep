package api.m2.file.dto.files;

import lombok.Builder;
import java.time.LocalDate;

@Builder
public record ExpirySuggestion(LocalDate expiresOn) {
}
