package api.keep.dto.files;

import java.time.LocalDate;

public record SetExpirationRequest(LocalDate expiresOn) {
}
