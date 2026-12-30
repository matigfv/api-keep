package api.m2.file.api.connections;

import api.m2.file.dto.files.FileDTO;
import api.m2.file.dto.connections.ConnectionFolder;
import api.m2.file.application.connections.ConnectedService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import api.m2.file.dto.files.UploadedFile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** Machine API for other systems. No user session: the X-API-Key header is the credential. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/v1/connected")
public class ConnectedController {

    private static final String KEY_HEADER = "X-API-Key";

    private final ConnectedService connectedService;

    @Operation(summary = "Folders shared with this key")
    @GetMapping("/folders")
    public List<ConnectionFolder> folders(@RequestHeader(name = KEY_HEADER, required = false) String key) {
        return connectedService.folders(key);
    }

    @Operation(summary = "Content tree of a shared folder")
    @GetMapping("/folders/{id}")
    public FileDTO subtree(@RequestHeader(name = KEY_HEADER, required = false) String key, @PathVariable Long id) {
        return connectedService.subtree(key, id);
    }

    @Operation(summary = "Downloads a shared file")
    @GetMapping("/files/{id}/content")
    public ResponseEntity<StreamingResponseBody> download(
            @RequestHeader(name = KEY_HEADER, required = false) String key, @PathVariable Long id) {
        var file = connectedService.download(key, id);
        var disposition = ContentDisposition.attachment().filename(file.filename(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(mediaTypeOf(file.contentType()))
                .body(file.body()::writeTo);
    }

    /** The stored type is whatever the uploader declared, so it may not parse. */
    private static MediaType mediaTypeOf(String contentType) {
        try {
            return MediaType.parseMediaType(contentType);
        } catch (InvalidMediaTypeException e) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    @Operation(summary = "Uploads a file into a folder shared with write permission")
    @PostMapping(value = "/folders/{id}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FileDTO upload(@RequestHeader(name = KEY_HEADER, required = false) String key, @PathVariable Long id,
                          @RequestPart("file") MultipartFile file) {
        return connectedService.upload(key, id, UploadedFile.of(file));
    }
}
