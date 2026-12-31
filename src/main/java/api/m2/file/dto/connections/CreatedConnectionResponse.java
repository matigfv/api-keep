package api.m2.file.dto.connections;

import lombok.Builder;
@Builder
public record CreatedConnectionResponse(Long id, String name, String key) {
}
