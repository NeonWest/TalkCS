package com.talkcs.backend.controller;

import com.talkcs.backend.dto.ResourceDownload;
import com.talkcs.backend.dto.ResourceResponse;
import com.talkcs.backend.service.ResourceService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/resources")
@RequiredArgsConstructor
public class ResourceController {
    private final ResourceService resourceService;

    @GetMapping
    public ResponseEntity<List<ResourceResponse>> getResourcesByCategory(@RequestParam Long categoryId) {
        return ResponseEntity.ok(resourceService.getResourcesByCategory(categoryId));
    }

    @GetMapping("/trending")
    public ResponseEntity<List<ResourceResponse>> getTrendingResources(@RequestParam(defaultValue = "5") int limit) {
        return ResponseEntity.ok(resourceService.getTrendingResources(limit));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResourceResponse> uploadResource(
        @RequestParam MultipartFile file,
        @RequestParam String title,
        @RequestParam String description,
        @RequestParam Long categoryId
    ) throws IOException {
        return ResponseEntity.ok(resourceService.uploadResource(file, title, description, categoryId));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<org.springframework.core.io.Resource> downloadResource(@PathVariable Long id) throws IOException {
        ResourceDownload resource = resourceService.getDownload(id);
        if (resource.data() == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }

        ByteArrayResource fileResource = new ByteArrayResource(resource.data());
        MediaType contentType = resource.fileType() == null
            ? MediaType.APPLICATION_OCTET_STREAM
            : MediaType.parseMediaType(resource.fileType());

        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename(resource.fileName())
                .build().toString())
            .contentType(contentType)
            // Uploaded files are user content: never sniffed or run as part of the site
            .header("X-Content-Type-Options", "nosniff")
            .header("Content-Security-Policy", "default-src 'none'; sandbox")
            .body(fileResource);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteResource(@PathVariable Long id) {
        resourceService.deleteResource(id);
        return ResponseEntity.noContent().build();
    }
}
