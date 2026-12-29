package api.m2.file.record;

import java.time.LocalDate;

public record SetExpirationRequest(LocalDate expiresOn) {
}
