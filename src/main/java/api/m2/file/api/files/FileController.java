package api.m2.file.api.files;

import api.m2.file.dto.files.SetExpirationRequest;
import api.m2.file.dto.files.UploadedFile;
import api.m2.file.dto.files.ExpirySuggestion;
import api.m2.file.dto.files.OcrReprocessResponse;
import api.m2.file.application.files.ocr.PdfOcrService;
import api.m2.file.dto.files.CreateFolderRequest;
import api.m2.file.dto.files.DownloadableFile;
import api.m2.file.dto.files.FileActivityResponse;
import api.m2.file.dto.files.FileDTO;
import api.m2.file.dto.files.FileSearchResult;
import api.m2.file.dto.files.MoveNodeRequest;
import api.m2.file.dto.files.RenameNodeRequest;
import api.m2.file.dto.files.SetFavoriteRequest;
import api.m2.file.dto.files.SetFolderCustomizationRequest;
import api.m2.file.dto.files.WorkspaceUsageResponse;
import api.m2.file.application.files.FileBrowseService;
import api.m2.file.application.files.FileDownloadService;
import api.m2.file.application.files.FileOrganizationService;
import api.m2.file.application.files.FileUploadService;
import api.m2.file.application.files.TrashService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.time.Duration;
import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/v1/folders")
@Tag(name = "Files", description = "Árbol de archivos y carpetas de un workspace: subida, descarga, organización y papelera")
public class FileController {

    private static final Duration THUMBNAIL_CACHE = Duration.ofDays(30);

    private final FileBrowseService fileBrowseService;
    private final FileDownloadService fileDownloadService;
    private final FileOrganizationService fileOrganizationService;
    private final FileUploadService fileUploadService;
    private final TrashService trashService;
    private final PdfOcrService pdfOcrService;

    @Operation(
            summary = "Reprocesar el OCR de PDFs ya subidos",
            description = "Encola los PDFs de todos los workspaces que no tienen OCR o donde falló. "
                    + "Se procesan de a uno en segundo plano.",
            responses = {
                    @ApiResponse(responseCode = "202", description = "PDFs encolados"),
                    @ApiResponse(responseCode = "400", description = "El OCR está deshabilitado", content = @Content),
                    @ApiResponse(responseCode = "403", description = "Requiere rol ADMIN", content = @Content),
            }
    )
    @PostMapping("/ocr/reprocess")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OcrReprocessResponse reprocessOcr() {
        return pdfOcrService.reprocess();
    }

    @Operation(
            summary = "Obtener el árbol de archivos del workspace",
            description = "Retorna la carpeta raíz (`Home`) del workspace con todo su árbol de subcarpetas y archivos anidados.",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Árbol obtenido correctamente",
                            content = @Content(schema = @Schema(implementation = FileDTO.class))
                    ),
                    @ApiResponse(responseCode = "403", description = "El usuario no pertenece a ese workspace", content = @Content),
            }
    )
    @GetMapping("/tree")
    public FileDTO listFiles(
            @Parameter(description = "ID del workspace") @RequestParam Long workspaceId) {
        return fileBrowseService.getPersonalFolder(workspaceId);
    }

    @Operation(
            summary = "Descargar un archivo o carpeta",
            description = "Descarga un archivo tal cual, o una carpeta completa como zip generado on-the-fly.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Contenido devuelto como stream de descarga"),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre el archivo/carpeta", content = @Content),
                    @ApiResponse(responseCode = "404", description = "El archivo o carpeta no existe", content = @Content),
            }
    )
    @GetMapping("/{id}/download")
    public ResponseEntity<StreamingResponseBody> downloadFile(
            @Parameter(description = "ID del archivo o carpeta a descargar") @PathVariable Long id) {
        DownloadableFile file = fileDownloadService.downloadFile(id);

        ContentDisposition contentDisposition = ContentDisposition.attachment()
                .filename(file.filename())
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition.toString())
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.body()::writeTo);
    }

    @Operation(
            summary = "Miniatura de la primera página de un PDF",
            responses = {
                    @ApiResponse(responseCode = "200", description = "PNG"),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre el archivo", content = @Content),
                    @ApiResponse(responseCode = "404", description = "El archivo no existe o no es un PDF", content = @Content),
            }
    )
    @GetMapping(value = "/{id}/thumbnail", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<Resource> getThumbnail(@PathVariable Long id) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(THUMBNAIL_CACHE).cachePrivate())
                .body(new FileSystemResource(fileDownloadService.getThumbnail(id)));
    }

    @Operation(summary = "Fecha de vencimiento leída del contenido del archivo, o `null` si no se encontró")
    @GetMapping("/{id}/expiration/suggestion")
    public ExpirySuggestion suggestExpiration(@PathVariable Long id) {
        return fileOrganizationService.suggestExpiration(id);
    }

    @Operation(summary = "Definir o quitar (`null`) la fecha de vencimiento de un archivo")
    @PatchMapping("/{id}/expiration")
    public FileDTO setExpiration(@PathVariable Long id, @RequestBody SetExpirationRequest request) {
        return fileOrganizationService.setExpiration(id, request.expiresOn());
    }

    @Operation(summary = "Archivos vencidos o por vencer en los próximos 60 días")
    @GetMapping("/expiring")
    public List<FileDTO> listExpiring(@RequestParam Long workspaceId) {
        return fileBrowseService.listExpiring(workspaceId);
    }

    @Operation(
            summary = "Subir un archivo",
            description = "Sube un archivo al workspace, opcionalmente dentro de una carpeta (`parentId`; sin especificar, va a la raíz). "
                    + "Rechaza imágenes/videos, archivos que superen el límite configurado, y duplicados exactos "
                    + "(mismo checksum SHA-256 en cualquier parte del workspace).",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Archivo subido correctamente"),
                    @ApiResponse(responseCode = "400", description = "Tipo de archivo no permitido, tamaño excedido, "
                            + "o ya existe un archivo con ese nombre en el destino", content = @Content),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre la carpeta destino", content = @Content),
                    @ApiResponse(responseCode = "404", description = "La carpeta destino (`parentId`) no existe", content = @Content),
                    @ApiResponse(responseCode = "409", description = "Ya existe un archivo idéntico (mismo checksum) en el workspace",
                            content = @Content),
            }
    )
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public FileDTO uploadFile(
            @Parameter(description = "Archivo a subir") @RequestParam("file") MultipartFile file,
            @Parameter(description = "ID del workspace") @RequestParam Long workspaceId,
            @Parameter(description = "ID de la carpeta destino; si se omite, va a la raíz del workspace")
            @RequestParam(value = "parentId", required = false) Long parentId) {
        return fileUploadService.uploadFile(workspaceId, parentId, UploadedFile.of(file));
    }

    @Operation(
            summary = "Crear una carpeta",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Carpeta creada correctamente"),
                    @ApiResponse(responseCode = "400", description = "Ya existe una carpeta con ese nombre en el destino", content = @Content),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre la carpeta destino", content = @Content),
                    @ApiResponse(responseCode = "404", description = "La carpeta destino (`parentId`) no existe", content = @Content),
            }
    )
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FileDTO createFolder(@Valid @RequestBody CreateFolderRequest request) {
        return fileUploadService.createFolder(request.workspaceId(), request.parentId(), request.name());
    }

    @Operation(
            summary = "Renombrar un archivo o carpeta",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Renombrado correctamente"),
                    @ApiResponse(responseCode = "400", description = "Es la carpeta raíz (no se puede renombrar), "
                            + "o ya existe un archivo/carpeta con ese nombre en el mismo destino", content = @Content),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre el archivo/carpeta", content = @Content),
                    @ApiResponse(responseCode = "404", description = "El archivo o carpeta no existe", content = @Content),
            }
    )
    @PatchMapping("/{id}")
    public FileDTO renameNode(
            @Parameter(description = "ID del archivo o carpeta a renombrar") @PathVariable Long id,
            @Valid @RequestBody RenameNodeRequest request) {
        return fileOrganizationService.renameNode(id, request.name());
    }

    @Operation(
            summary = "Mover un archivo o carpeta",
            description = "Mueve el nodo a un nuevo padre (`parentId`; `null` para moverlo a la raíz del workspace).",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Movido correctamente"),
                    @ApiResponse(responseCode = "400", description = "Es la carpeta raíz, se intenta mover dentro de sí misma "
                            + "o de una sub carpeta suya, o ya existe un archivo/carpeta con ese nombre en el destino", content = @Content),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre el archivo/carpeta o el destino", content = @Content),
                    @ApiResponse(responseCode = "404", description = "El archivo/carpeta o el destino no existen", content = @Content),
            }
    )
    @PatchMapping("/{id}/move")
    public FileDTO moveNode(
            @Parameter(description = "ID del archivo o carpeta a mover") @PathVariable Long id,
            @RequestBody MoveNodeRequest request) {
        return fileOrganizationService.moveNode(id, request.parentId());
    }

    @Operation(
            summary = "Enviar un archivo o carpeta a la papelera",
            description = "Soft-delete: el nodo queda en la papelera y se purga automáticamente al día siguiente si no se restaura antes.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "Enviado a la papelera correctamente",
                            content = @Content(schema = @Schema(hidden = true))),
                    @ApiResponse(responseCode = "400", description = "Es la carpeta raíz, o ya está en la papelera", content = @Content),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre el archivo/carpeta", content = @Content),
                    @ApiResponse(responseCode = "404", description = "El archivo o carpeta no existe", content = @Content),
            }
    )
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteNode(@Parameter(description = "ID del archivo o carpeta a eliminar") @PathVariable Long id) {
        trashService.deleteNode(id);
    }

    @Operation(
            summary = "Vaciar un elemento de la papelera al instante",
            description = "Borra permanentemente un nodo que ya está en la papelera (y todo su subárbol, si es una "
                    + "carpeta) ahora mismo, en vez de esperar el barrido automático del día siguiente — la única "
                    + "forma de recuperar espacio en disco de inmediato.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "Purgado correctamente",
                            content = @Content(schema = @Schema(hidden = true))),
                    @ApiResponse(responseCode = "400", description = "El archivo o carpeta no está en la papelera", content = @Content),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre el archivo/carpeta", content = @Content),
                    @ApiResponse(responseCode = "404", description = "El archivo o carpeta no existe", content = @Content),
            }
    )
    @DeleteMapping("/{id}/purge")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void purgeNode(@Parameter(description = "ID del archivo o carpeta a purgar") @PathVariable Long id) {
        trashService.purgeNode(id);
    }

    @Operation(
            summary = "Listar los elementos en la papelera",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Elementos en la papelera"),
                    @ApiResponse(responseCode = "403", description = "El usuario no pertenece a ese workspace", content = @Content),
            }
    )
    @GetMapping("/trash")
    public List<FileDTO> listTrash(@Parameter(description = "ID del workspace") @RequestParam Long workspaceId) {
        return trashService.listTrash(workspaceId);
    }

    @Operation(
            summary = "Restaurar un archivo o carpeta de la papelera",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Restaurado correctamente"),
                    @ApiResponse(responseCode = "400", description = "El archivo o carpeta no está en la papelera", content = @Content),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre el archivo/carpeta", content = @Content),
                    @ApiResponse(responseCode = "404", description = "El archivo o carpeta no existe", content = @Content),
            }
    )
    @PostMapping("/{id}/restore")
    public FileDTO restoreNode(@Parameter(description = "ID del archivo o carpeta a restaurar") @PathVariable Long id) {
        return trashService.restoreNode(id);
    }

    @Operation(
            summary = "Consultar el uso de almacenamiento del workspace",
            description = "Retorna los bytes actualmente ocupados por archivos no borrados del workspace y la cuota "
                    + "configurada (`app.storage.workspace-quota`), para mostrar un indicador de uso en el cliente.",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Uso obtenido correctamente",
                            content = @Content(schema = @Schema(implementation = WorkspaceUsageResponse.class))
                    ),
                    @ApiResponse(responseCode = "403", description = "El usuario no pertenece a ese workspace", content = @Content),
            }
    )
    @GetMapping("/usage")
    public WorkspaceUsageResponse getWorkspaceUsage(
            @Parameter(description = "ID del workspace") @RequestParam Long workspaceId) {
        return fileBrowseService.getWorkspaceUsage(workspaceId);
    }

    @Operation(
            summary = "Buscar archivos y carpetas por nombre y contenido",
            description = "Búsqueda case-insensitive (`LIKE '%query%'`) scopeada al workspace, contra el nombre de "
                    + "cada archivo/carpeta y, para archivos de texto plano o Markdown (`.txt`/`.md`), contra su "
                    + "contenido extraído en la subida. No se hace extracción de contenido para PDFs, imágenes u "
                    + "otros binarios: eso requeriría una librería pesada (ej. Apache Tika) y está fuera de "
                    + "alcance para este volumen de datos. Cada resultado incluye el breadcrumb de carpetas "
                    + "ancestras para que el cliente pueda navegar directo sin resolver `parentId` a mano.",
            responses = {
                    @ApiResponse(
                            responseCode = "200",
                            description = "Resultados de la búsqueda (lista vacía si no hay matches o la query está vacía)",
                            content = @Content(schema = @Schema(implementation = FileSearchResult.class))
                    ),
                    @ApiResponse(responseCode = "403", description = "El usuario no pertenece a ese workspace", content = @Content),
            }
    )
    @GetMapping("/search")
    public List<FileSearchResult> searchFiles(
            @Parameter(description = "ID del workspace") @RequestParam Long workspaceId,
            @Parameter(description = "Texto a buscar en el nombre y, si aplica, el contenido") @RequestParam String query) {
        return fileBrowseService.searchFiles(workspaceId, query);
    }

    @Operation(
            summary = "Marcar/desmarcar un archivo o carpeta como favorito",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Favorito actualizado correctamente"),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre el archivo/carpeta", content = @Content),
                    @ApiResponse(responseCode = "404", description = "El archivo o carpeta no existe", content = @Content),
            }
    )
    @PatchMapping("/{id}/favorite")
    public FileDTO setFavorite(
            @Parameter(description = "ID del archivo o carpeta") @PathVariable Long id,
            @RequestBody SetFavoriteRequest request) {
        return fileOrganizationService.setFavorite(id, request.favorite());
    }

    @Operation(
            summary = "Listar los favoritos del workspace",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Favoritos obtenidos correctamente"),
                    @ApiResponse(responseCode = "403", description = "El usuario no pertenece a ese workspace", content = @Content),
            }
    )
    @GetMapping("/favorites")
    public List<FileDTO> listFavorites(@Parameter(description = "ID del workspace") @RequestParam Long workspaceId) {
        return fileBrowseService.listFavorites(workspaceId);
    }

    @Operation(
            summary = "Personalizar color/ícono de una carpeta",
            description = "Solo aplica a carpetas. `color`/`icon` en null limpian ese valor puntual al default; "
                    + "el backend no valida contra una paleta/set fijo, eso lo resuelve el cliente.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Personalización actualizada correctamente"),
                    @ApiResponse(responseCode = "400", description = "El id no corresponde a una carpeta", content = @Content),
                    @ApiResponse(responseCode = "403", description = "Sin permisos sobre la carpeta", content = @Content),
                    @ApiResponse(responseCode = "404", description = "La carpeta no existe", content = @Content),
            }
    )
    @PatchMapping("/{id}/customization")
    public FileDTO setFolderCustomization(
            @Parameter(description = "ID de la carpeta") @PathVariable Long id,
            @RequestBody SetFolderCustomizationRequest request) {
        return fileOrganizationService.setFolderCustomization(id, request.color(), request.icon());
    }

    @Operation(
            summary = "Listar los archivos accedidos recientemente",
            description = "Retorna archivos y carpetas del workspace ordenados por último acceso descendente. Un "
                    + "nodo solo cuenta como \"accedido\" cuando efectivamente se descarga/abre (ver `GET /{id}/download`), "
                    + "nunca por aparecer en el listado del árbol — los que nunca se abrieron quedan excluidos.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Recientes obtenidos correctamente"),
                    @ApiResponse(responseCode = "403", description = "El usuario no pertenece a ese workspace", content = @Content),
            }
    )
    @GetMapping("/recent")
    public List<FileDTO> listRecent(
            @Parameter(description = "ID del workspace") @RequestParam Long workspaceId,
            @Parameter(description = "Cantidad máxima de resultados (default 20)")
            @RequestParam(required = false) Integer limit) {
        return fileBrowseService.listRecent(workspaceId, limit);
    }

    @Operation(
            summary = "Subárbol de una carpeta",
            description = "Devuelve la carpeta indicada y todo su contenido anidado. A diferencia del árbol "
                    + "completo del workspace, no exige que el caller sea miembro del workspace: alcanza con "
                    + "que tenga acceso de lectura al nodo (por membresía o por un share con esa persona, "
                    + "propio o de algún ancestro) — es lo que le permite a alguien con quien se compartió una "
                    + "carpeta navegarla en la app sin pertenecer a ese workspace.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Subárbol obtenido correctamente"),
                    @ApiResponse(responseCode = "403", description = "Sin acceso de lectura a ese nodo", content = @Content),
                    @ApiResponse(responseCode = "404", description = "El nodo no existe", content = @Content),
            }
    )
    @GetMapping("/{id}/subtree")
    public FileDTO getSubtree(@Parameter(description = "ID de la carpeta") @PathVariable Long id) {
        return fileBrowseService.getSubtree(id);
    }

    @Operation(
            summary = "Actividad de un archivo o carpeta",
            description = "Quién lo subió, renombró, movió, eliminó, restauró o (des)compartió, y cuándo — más "
                    + "reciente primero. Requiere el mismo acceso de lectura que ver el archivo en sí.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "Actividad obtenida correctamente"),
                    @ApiResponse(responseCode = "403", description = "Sin acceso de lectura a ese nodo", content = @Content),
                    @ApiResponse(responseCode = "404", description = "El nodo no existe", content = @Content),
            }
    )
    @GetMapping("/{id}/activity")
    public List<FileActivityResponse> getActivity(@Parameter(description = "ID del archivo o carpeta") @PathVariable Long id) {
        return fileBrowseService.getActivity(id);
    }
}
