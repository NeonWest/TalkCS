package com.talkcs.backend.service;
import org.springframework.transaction.annotation.Transactional;
import com.talkcs.backend.dto.*;
import com.talkcs.backend.repository.*;
import com.talkcs.backend.model.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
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
public class UserService {
    private final UserRepository userrepository;
    private final PostRepository postrepository;
    private final CommentRepository commentrepository;
    private final FollowRepository followRepository;
    private final NotificationService notificationService;
    private final StoredFileRepository storedFileRepository;

    public List<UserResponse> searchUsersForChat(String query) {
        String currentEmail = SecurityContextHolder.getContext().getAuthentication().getName();
        User currentUser = userrepository.findByEmail(currentEmail)
                .orElseThrow(() -> new RuntimeException("Current user not found"));
        
        return userrepository.findByUsernameContainingIgnoreCaseAndUsernameNot(query, currentUser.getUsername(), PageRequest.of(0, 5))
                .stream()
                .map(u -> UserResponse.builder()
                        .id(u.getId())
                        .username(u.getUsername())
                        .avatarUrl(u.getAvatarUrl() != null ? "/api/users/" + u.getUsername() + "/avatar" : null)
                        .role(u.getRole())
                        .build())
                .toList();
    }

    public UserResponse getUserProfile(String username) {
        User user = userrepository.findByUsername(username)
            .orElseThrow(() -> new RuntimeException("User not found"));
        int rep = user.getReputation();
        String currentEmail = SecurityContextHolder.getContext().getAuthentication().getName();
        User currentUser = userrepository.findByEmail(currentEmail).orElse(null);
        boolean followed = currentUser != null &&
            followRepository.existsByFollowerIdAndFollowingId(currentUser.getId(), user.getId());
        return UserResponse.builder()
            .id(user.getId())
            .username(user.getUsername())
            .createdAt(user.getCreatedAt())
            .role(user.getRole())
            .postCount(postrepository.countByAuthorId(user.getId()))
            .commentCount(commentrepository.countByAuthorId(user.getId()))
            .reputation(rep)
            .level(getLevelNumber(rep))
            .levelTitle(getLevelTitle(rep))
            .nextLevelTitle(getNextLevelTitle(rep))
            .nextLevelRepRequired(getNextLevelRep(rep))
            .followerCount(followRepository.countByFollowingId(user.getId()))
            .followingCount(followRepository.countByFollowerId(user.getId()))
            .followedByCurrentUser(followed)
            .bio(user.getBio())
            .avatarUrl(user.getAvatarUrl() != null ? "/api/users/" + user.getUsername() + "/avatar" : null)
            .build();
    }

    public UserResponse getCurrentUserProfile() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userrepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
        return getUserProfile(user.getUsername());
    }

    public UserResponse updateProfile(String bio) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userrepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
        user.setBio(bio);
        userrepository.save(user);
        return getUserProfile(user.getUsername());
    }

    // Transactional: if saving the user fails, the new stored file is rolled back with it
    @Transactional
    public String uploadAvatar(MultipartFile file) throws IOException {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userrepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
        // Stored in the database, so it survives restarts; replacing it removes the old one
        byte[] bytes = file.getBytes();
        // The type comes from the file's contents, not from what the client claims
        String type = ImageTypes.detect(bytes);
        if (type == null) {
            throw new RuntimeException("Avatar must be a PNG, JPEG, GIF or WebP image");
        }
        Long previous = user.getAvatarFileId();
        user.setAvatarFileId(storedFileRepository.save(StoredFile.of(bytes, type)).getId());
        String name = file.getOriginalFilename() != null ? file.getOriginalFilename() : "avatar";
        // Only records the original name (255-character column); a long name shouldn't reject the image
        user.setAvatarUrl(name.length() > 255 ? name.substring(0, 255) : name);
        userrepository.save(user);
        if (previous != null) storedFileRepository.deleteById(previous);
        return "/api/users/" + user.getUsername() + "/avatar";
    }

    /** The user's avatar image, or null if there is none. */
    @Transactional(readOnly = true)
    public FileContent getAvatar(String username) {
        User user = userrepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found"));
        if (user.getAvatarFileId() != null) {
            return storedFileRepository.findById(user.getAvatarFileId())
                    .map(f -> new FileContent(f.getData(), f.getContentType()))
                    .orElse(null);
        }
        if (user.getAvatarUrl() == null) return null;
        // Avatars uploaded before they were stored in the database are still read from disk
        Path path = Paths.get("uploads/avatars/" + user.getAvatarUrl());
        try {
            if (!Files.exists(path)) return null;
            String type = path.toString().toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg";
            return new FileContent(Files.readAllBytes(path), type);
        } catch (IOException e) {
            return null;
        }
    }

    public static int getLevelNumber(int rep) {
        if (rep >= 1000) return 5;
        if (rep >= 500)  return 4;
        if (rep >= 200)  return 3;
        if (rep >= 50)   return 2;
        return 1;
    }

    public static String getLevelTitle(int rep) {
        if (rep >= 1000) return "Expert";
        if (rep >= 500)  return "Trusted";
        if (rep >= 200)  return "Regular";
        if (rep >= 50)   return "Contributor";
        return "Newcomer";
    }

    public static String getNextLevelTitle(int rep) {
        if (rep >= 1000) return null;
        if (rep >= 500)  return "Expert";
        if (rep >= 200)  return "Trusted";
        if (rep >= 50)   return "Regular";
        return "Contributor";
    }

    public static Integer getNextLevelRep(int rep) {
        if (rep >= 1000) return null;
        if (rep >= 500)  return 1000;
        if (rep >= 200)  return 500;
        if (rep >= 50)   return 200;
        return 50;
    }

    public List<UserResponse> getLeaderboard() {
        return userrepository.findTop20ByOrderByReputationDesc().stream()
            .map(u -> UserResponse.builder()
                .id(u.getId())
                .username(u.getUsername())
                .createdAt(u.getCreatedAt())
                .reputation(u.getReputation())
                .level(getLevelNumber(u.getReputation()))
                .levelTitle(getLevelTitle(u.getReputation()))
                .nextLevelTitle(getNextLevelTitle(u.getReputation()))
                .nextLevelRepRequired(getNextLevelRep(u.getReputation()))
                .role(u.getRole())
                .build())
            .toList();
    }

    public void followUser(String username) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User follower = userrepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
        User following = userrepository.findByUsername(username).orElseThrow(() -> new RuntimeException("User not found"));
        if (follower.getId().equals(following.getId())) throw new RuntimeException("Cannot follow yourself");
        if (!followRepository.existsByFollowerIdAndFollowingId(follower.getId(), following.getId())) {
            followRepository.save(Follow.builder().follower(follower).following(following).createdAt(LocalDateTime.now()).build());
            notificationService.notify(following,
                com.talkcs.backend.model.Notification.NotificationType.FOLLOW,
                follower.getUsername() + " started following you",
                "/profile/" + follower.getUsername());
        }
    }

    public void unfollowUser(String username) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User follower = userrepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
        User following = userrepository.findByUsername(username).orElseThrow(() -> new RuntimeException("User not found"));
        followRepository.findByFollowerIdAndFollowingId(follower.getId(), following.getId())
            .ifPresent(followRepository::delete);
    }

    public List<PostResponse> getUserPosts(String username) {
        User user = userrepository.findByUsername(username)
            .orElseThrow(() -> new RuntimeException("User not found"));
        return postrepository.findByAuthorId(user.getId())
            .stream()
            .map(post -> PostResponse.builder()
                .id(post.getId())
                .title(post.getTitle())
                .body(post.getBody())
                .authorUsername(post.getAuthor().getUsername())
                .createdAt(post.getCreatedAt())
                .build())
            .toList();
    }
}