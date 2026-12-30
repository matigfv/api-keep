package api.m2.file.dto.connections;

import java.util.List;

public record ConnectionResponse(Long id, String name, String prefix, List<ConnectionFolder> folders) {
}
