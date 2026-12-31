package api.keep.dto.connections;

import lombok.Builder;
@Builder
public record CreatedConnectionResponse(Long id, String name, String key) {
}
