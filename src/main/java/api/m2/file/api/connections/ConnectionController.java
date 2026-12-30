package api.m2.file.api.connections;

import api.m2.file.dto.connections.ConnectionResponse;
import api.m2.file.dto.connections.CreateConnectionRequest;
import api.m2.file.dto.connections.CreatedConnectionResponse;
import api.m2.file.dto.connections.ShareWithConnectionRequest;
import api.m2.file.application.connections.ConnectionService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/v1/connections")
public class ConnectionController {

    private final ConnectionService connectionService;

    @Operation(summary = "Connections of the workspace and the folders each one can see")
    @GetMapping
    public List<ConnectionResponse> list(@RequestParam Long workspaceId) {
        return connectionService.list(workspaceId);
    }

    @Operation(summary = "Creates a connection; the API key is only returned here")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedConnectionResponse create(@Valid @RequestBody CreateConnectionRequest request) {
        return connectionService.create(request);
    }

    @Operation(summary = "Revokes the key and removes its folders")
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable Long id, @RequestParam Long workspaceId) {
        connectionService.revoke(id, workspaceId);
    }

    @Operation(summary = "Shares a folder with a connection, or changes its permission")
    @PostMapping("/{id}/folders")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void share(@PathVariable Long id, @Valid @RequestBody ShareWithConnectionRequest request) {
        connectionService.share(id, request);
    }

    @Operation(summary = "Stops sharing a folder with a connection")
    @DeleteMapping("/{id}/folders/{folderId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unshare(@PathVariable Long id, @PathVariable Long folderId, @RequestParam Long workspaceId) {
        connectionService.unshare(id, workspaceId, folderId);
    }
}
