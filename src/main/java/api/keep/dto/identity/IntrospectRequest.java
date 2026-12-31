package api.keep.dto.identity;

import lombok.Builder;
@Builder
public record IntrospectRequest(String key) {
}
