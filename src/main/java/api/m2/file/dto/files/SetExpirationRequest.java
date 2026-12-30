package api.m2.file.dto.files;

import java.time.LocalDate;

public record SetExpirationRequest(LocalDate expiresOn) {
}
