package com.talkcs.backend.model;

import jakarta.persistence.*;
import lombok.*;

/**
 * Contents of an uploaded file (resource or avatar), kept in the database so that uploads
 * survive restarts on hosts whose local disk is temporary. Resources and users keep only the
 * id of their file, so loading them never loads file contents; the contents are read only
 * when the file is downloaded.
 */
@Data @Builder @NoArgsConstructor @AllArgsConstructor
@Entity @Table(name = "stored_files")
public class StoredFile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, columnDefinition = "bytea")
    @ToString.Exclude
    private byte[] data;

    private String contentType;

    public static StoredFile of(byte[] data, String contentType) {
        return StoredFile.builder().data(data).contentType(contentType).build();
    }
}
