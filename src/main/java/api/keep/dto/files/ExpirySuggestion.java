package api.keep.dto.files;

import lombok.Builder;
import java.time.LocalDate;

@Builder
public record ExpirySuggestion(LocalDate expiresOn) {
}
