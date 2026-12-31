package api.keep.dto.connections;

import lombok.Builder;
import java.util.List;

@Builder
public record ConnectionResponse(Long id, String name, String prefix, List<ConnectionFolder> folders) {
}
