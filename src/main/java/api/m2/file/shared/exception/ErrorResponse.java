package api.m2.file.shared.exception;

import lombok.Builder;
@Builder
public record ErrorResponse(String statusCode, String title, String detail) {
}
