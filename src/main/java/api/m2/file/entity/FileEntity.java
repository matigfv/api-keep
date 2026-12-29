package api.m2.file.entity;

import api.m2.file.enums.FileType;
import api.m2.file.enums.OcrStatus;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "files")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "parent_id")
    private Long parentId;

    @Column(name = "owner_id", nullable = false)
    private Long ownerId;

    @Column(name = "workspace_id", nullable = false)
    private Long workspaceId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FileType type;

    private Long size;

    @Column(name = "content_type")
    private String contentType;

    @Column(name = "checksum")
    private String checksum;

    @Column(name = "location")
    private String location;

    @Basic(fetch = FetchType.LAZY)
    @Column(name = "content", columnDefinition = "MEDIUMTEXT", updatable = false)
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "ocr_status", length = 16, updatable = false)
    private OcrStatus ocrStatus;

    @Builder.Default
    @Column(name = "is_favorite", nullable = false)
    private boolean favorite = false;

    @Column(name = "last_accessed_at")
    private LocalDateTime lastAccessedAt;

    @Column(name = "folder_color", length = 16)
    private String folderColor;

    @Column(name = "folder_icon", length = 32)
    private String folderIcon;

    @Column(name = "expires_on")
    private LocalDate expiresOn;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;
}
