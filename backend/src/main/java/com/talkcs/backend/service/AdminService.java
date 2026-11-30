package com.talkcs.backend.service;

import com.talkcs.backend.dto.AdminStatsResponse;
import com.talkcs.backend.dto.UserAdminResponse;
import com.talkcs.backend.dto.SiteConfigRequest;
import com.talkcs.backend.dto.SiteConfigResponse;
import com.talkcs.backend.model.SiteConfig;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AdminService {
    private final UserRepository userRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final ResourceRepository resourceRepository;
    private final SiteConfigRepository siteConfigRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;

    public AdminStatsResponse getStats() {
        LocalDateTime weekAgo = LocalDateTime.now().minusDays(7);
        List<Object[]> raw = postRepository.countGroupByCategory(PageRequest.of(0, 5));
        List<AdminStatsResponse.CategoryStat> topCategories = raw.stream()
            .map(r -> AdminStatsResponse.CategoryStat.builder()
                .categoryId((Long) r[0])
                .categoryName((String) r[1])
                .postCount((long) r[2])
                .build())
            .toList();

        return AdminStatsResponse.builder()
            .totalUsers(userRepository.count())
            .totalPosts(postRepository.count())
            .totalComments(commentRepository.count())
            .totalResources(resourceRepository.count())
            .postsThisWeek(postRepository.countByCreatedAtAfter(weekAgo))
            .newUsersThisWeek(userRepository.countByCreatedAtAfter(weekAgo))
            .mostActiveCategories(topCategories)
            .build();
    }

    public Map<String, Object> getUsers(int page, String search) {
        PageRequest pr = PageRequest.of(page, 20, Sort.by("createdAt").descending());
        Page<User> users = (search != null && !search.isBlank())
            ? userRepository.findByUsernameContainingIgnoreCase(search, pr)
            : userRepository.findAll(pr);

        List<UserAdminResponse> content = users.getContent().stream()
            .map(u -> UserAdminResponse.builder()
                .id(u.getId())
                .username(u.getUsername())
                .email(u.getEmail())
                .role(u.getRole())
                .reputation(u.getReputation())
                .createdAt(u.getCreatedAt())
                .postCount(postRepository.countByAuthorId(u.getId()))
                .commentCount(commentRepository.countByAuthorId(u.getId()))
                .build())
            .toList();

        return Map.of(
            "content", content,
            "totalPages", users.getTotalPages(),
            "totalElements", users.getTotalElements(),
            "page", page
        );
    }

    @Transactional
    public UserAdminResponse setRole(Long userId, String role) {
        if (!List.of("STUDENT", "PROFESSOR", "ADMIN").contains(role))
            throw new RuntimeException("Invalid role: " + role);
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new RuntimeException("User not found"));
        if (!"ADMIN".equals(role)) {
            if (isCurrentUser(user))
                throw new AccessDeniedException("You cannot remove your own admin role");
            ensureNotLastAdmin(user);
        }
        user.setRole(role);
        userRepository.save(user);
        return UserAdminResponse.builder()
            .id(user.getId())
            .username(user.getUsername())
            .email(user.getEmail())
            .role(user.getRole())
            .reputation(user.getReputation())
            .createdAt(user.getCreatedAt())
            .postCount(postRepository.countByAuthorId(user.getId()))
            .commentCount(commentRepository.countByAuthorId(user.getId()))
            .build();
    }

    @Transactional
    public void deleteUser(Long userId) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new RuntimeException("User not found"));
        if (isCurrentUser(user))
            throw new AccessDeniedException("You cannot delete your own account");
        ensureNotLastAdmin(user);
        // Outstanding reset tokens would let someone take over the anonymized account
        passwordResetTokenRepository.deleteByUser(user);
        user.setUsername("deleted_user_" + userId);
        user.setEmail("deleted_" + userId + "@deleted.invalid");
        user.setPassword("");
        user.setBio(null);
        user.setAvatarUrl(null);
        user.setRole("STUDENT");
        userRepository.save(user);
    }

    private boolean isCurrentUser(User user) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) return false;
        return userRepository.findByEmail(auth.getName())
            .map(me -> me.getId().equals(user.getId()))
            .orElse(false);
    }

    private void ensureNotLastAdmin(User user) {
        if ("ADMIN".equals(user.getRole()) && userRepository.countByRole("ADMIN") <= 1)
            throw new RuntimeException("Cannot remove the last admin");
    }

    public SiteConfigResponse getConfig() {
        return toConfigResponse(loadConfig());
    }

    @Transactional
    public SiteConfigResponse updateConfig(SiteConfigRequest request) {
        SiteConfig cfg = loadConfig();
        if (request.getSiteName() != null) cfg.setSiteName(request.getSiteName());
        if (request.getSiteTagline() != null) cfg.setSiteTagline(request.getSiteTagline());
        if (request.getPrimaryColor() != null) cfg.setPrimaryColor(request.getPrimaryColor());
        if (request.getLogoUrl() != null) cfg.setLogoUrl(request.getLogoUrl());
        return toConfigResponse(siteConfigRepository.save(cfg));
    }

    private SiteConfig loadConfig() {
        return siteConfigRepository.findById(1L).orElseGet(() ->
            siteConfigRepository.save(SiteConfig.builder().id(1L).build()));
    }

    private SiteConfigResponse toConfigResponse(SiteConfig cfg) {
        return SiteConfigResponse.builder()
            .id(cfg.getId()).siteName(cfg.getSiteName()).siteTagline(cfg.getSiteTagline())
            .primaryColor(cfg.getPrimaryColor()).logoUrl(cfg.getLogoUrl())
            .build();
    }
}
