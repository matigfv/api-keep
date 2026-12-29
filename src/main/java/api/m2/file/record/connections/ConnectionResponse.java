package api.m2.file.record.connections;

import java.util.List;

public record ConnectionResponse(Long id, String name, String prefix, List<ConnectionFolder> folders) {
}
