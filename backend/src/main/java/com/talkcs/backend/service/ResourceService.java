package com.talkcs.backend.service;

import com.talkcs.backend.dto.ResourceResponse;
import com.talkcs.backend.dto.ResourceDownload;
import com.talkcs.backend.model.Category;
import com.talkcs.backend.model.Resource;
import com.talkcs.backend.model.StoredFile;
import com.talkcs.backend.repository.StoredFileRepository;
import com.talkcs.backend.model.User;
import com.talkcs.backend.model.Vote;
import com.talkcs.backend.repository.CategoryRepository;
import com.talkcs.backend.repository.ResourceRepository;
import com.talkcs.backend.repository.UserRepository;
import com.talkcs.backend.repository.VoteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ResourceService {

    /** Length of the resource's text columns. */
    static final int MAX_TEXT_LENGTH = 255;
    private final ResourceRepository resourceRepository;
    private final UserRepository userRepository;
    private final CategoryRepository categoryRepository;
    private final VoteRepository voteRepository;
    private final StoredFileRepository storedFileRepository;


    private int getVoteScore(Long resourceId) {
        return voteRepository.countByResourceIdAndValue(resourceId, 1) -
            voteRepository.countByResourceIdAndValue(resourceId, -1);
    }

    private int getUserVote(Long resourceId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName().equals("anonymousUser")) {
            return 0;
        }

        User currentUser = userRepository.findByEmail(auth.getName()).orElse(null);
        if (currentUser == null) {
            return 0;
        }

        return voteRepository.findByVoterIdAndResourceId(currentUser.getId(), resourceId)
            .map(Vote::getValue)
            .orElse(0);
    }

    private ResourceResponse toResponse(Resource resource) {
        return ResourceResponse.builder()
            .id(resource.getId())
            .categoryId(resource.getCategory().getId())
            .title(resource.getTitle())
            .description(resource.getDescription())
            .fileName(resource.getFileName())
            .fileType(resource.getFileType())
            .fileSize(resource.getFileSize())
            .createdAt(resource.getCreatedAt())
            .uploaderUsername(resource.getUploader().getUsername())
            .voteScore(getVoteScore(resource.getId()))
            .userVote(getUserVote(resource.getId()))
            .build();
    }

    public List<ResourceResponse> getResourcesByCategory(Long categoryId) {
        return resourceRepository.findByCategoryId(categoryId)
            .stream()
            .map(this::toResponse)
            .toList();
    }

    public List<ResourceResponse> getTrendingResources(int limit) {
        LocalDateTime since = LocalDateTime.now().minusDays(365); // Last year for resources
        return resourceRepository.findTopResources(since, org.springframework.data.domain.PageRequest.of(0, limit))
            .stream()
            .map(this::toResponse)
            .toList();
    }

    // Transactional: if saving the resource fails, the stored file is rolled back with it
    @Transactional
    public ResourceResponse uploadResource(MultipartFile file, String title, String description, Long categoryId) throws IOException {
        requireMaxLength(title, "The title");
        requireMaxLength(description, "The description");
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User uploader = userRepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
        Category category = categoryRepository.findById(categoryId).orElseThrow(() -> new RuntimeException("Category not found"));
        if (category.isArchived()) {
            throw new RuntimeException("Category is archived");
        }
        requireMaxLength(file.getOriginalFilename(), "The file name");

        // The contents go into the database, so uploads survive restarts on temporary disks
        StoredFile stored = storedFileRepository.save(StoredFile.of(file.getBytes(), file.getContentType()));

        Resource saved = resourceRepository.save(Resource.builder()
            .title(title)
            .description(description)
            .fileName(file.getOriginalFilename())
            .fileType(file.getContentType())
            .fileSize(file.getSize())
            .fileId(stored.getId())
            .createdAt(LocalDateTime.now())
            .uploader(uploader)
            .category(category)
            .build());

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ResourceDownload getDownload(Long id) {
        Resource resource = resourceRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Resource not found"));
        byte[] data = resource.getFileId() != null
            ? storedFileRepository.findById(resource.getFileId()).map(StoredFile::getData).orElse(null)
            : readLegacyFile(resource.getFilePath());
        return new ResourceDownload(data, resource.getFileName(), resource.getFileType());
    }

    /** Files uploaded before contents were stored in the database are still read from disk. */
    private static byte[] readLegacyFile(String filePath) {
        if (filePath == null) return null;
        try {
            Path path = Paths.get(filePath);
            return Files.exists(path) ? Files.readAllBytes(path) : null;
        } catch (IOException e) {
            return null;
        }
    }

    public void deleteResource(Long id) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = auth.getName();
        Resource resource = resourceRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Resource not found"));

        boolean isPrivileged = auth.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || a.getAuthority().equals("ROLE_PROFESSOR"));

        if (!resource.getUploader().getEmail().equals(email) && !isPrivileged) {
            throw new RuntimeException("Unauthorized");
        }

        // Remove the contents with the resource (legacy files from disk)
        if (resource.getFileId() != null) {
            storedFileRepository.deleteById(resource.getFileId());
        }
        if (resource.getFilePath() != null) {
            try {
                Files.deleteIfExists(Paths.get(resource.getFilePath()));
            } catch (IOException ignored) {
            }
        }

        resourceRepository.delete(resource);
    }

    private static void requireMaxLength(String value, String what) {
        if (value != null && value.length() > MAX_TEXT_LENGTH) {
            throw new RuntimeException(what + " can be at most " + MAX_TEXT_LENGTH + " characters");
        }
    }
}
