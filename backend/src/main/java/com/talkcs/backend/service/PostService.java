package com.talkcs.backend.service;

import com.talkcs.backend.dto.*;
import com.talkcs.backend.repository.*;
import com.talkcs.backend.model.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.security.core.context.*;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;


@Service
@RequiredArgsConstructor
public class PostService{
    private final PostRepository postrepository;
    private final CommentRepository commentrepository;
    private final UserRepository userrepository;
    private final CategoryRepository categoryrepository;
    private final VoteRepository voteRepository;
    private final TagService tagService;
    private final BadgeService badgeService;
    private final CategoryReputationRepository categoryReputationRepository;
    private final BookmarkRepository bookmarkRepository;
    private final MentionService mentionService;
    private final NotificationService notificationService;
    private final EntityManager entityManager;

    private static final int ACCEPTED_ANSWER_REP = 15;
    private static final int ACCEPTER_REP = 2;

    public Map<String, Object> getAllPostsByCategoryId(Long categoryId, int page, int size, String sortBy) {
        Page<Post> postPage;
        if ("votes".equals(sortBy)) {
            Pageable pageable = PageRequest.of(page, size);
            postPage = categoryId != null
                ? postrepository.findByCategoryIdOrderByVoteScore(categoryId, pageable)
                : postrepository.findAllOrderByVoteScore(pageable);
        } else if ("comments".equals(sortBy)) {
            Pageable pageable = PageRequest.of(page, size);
            postPage = categoryId != null
                ? postrepository.findByCategoryIdOrderByCommentCount(categoryId, pageable)
                : postrepository.findAllOrderByCommentCount(pageable);
        } else {
            Pageable pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
            postPage = categoryId != null
                ? postrepository.findByCategoryId(categoryId, pageable)
                : postrepository.findByCategoryArchivedFalse(pageable);
        }

        List<PostResponse> posts = postPage.getContent().stream()
            .map(this::toResponse)
            .toList();

        Map<String, Object> response = new HashMap<>();
        response.put("posts", posts);
        response.put("currentPage", postPage.getNumber());
        response.put("totalPages", postPage.getTotalPages());
        response.put("totalItems", postPage.getTotalElements());
        response.put("hasNext", postPage.hasNext());
        response.put("hasPrevious", postPage.hasPrevious());
        return response;
    }

    @Transactional
    public PostResponse createPost(PostRequest request){
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userrepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User Not Found"));
        Category category = categoryrepository.findById(request.getCategoryId()).orElseThrow(() -> new RuntimeException("Category Not Found"));
        if (category.isArchived())
            throw new RuntimeException("Category is archived");

        Set<Tag> tags = resolveTags(request.getTags());
        Post saved = postrepository.save(
            Post.builder()
            .title(request.getTitle())
            .body(request.getBody())
            .author(user)
            .category(category)
            .createdAt(LocalDateTime.now())
            .tags(tags)
            .build()
        );
        mentionService.extractMentions(request.getBody()).forEach(mentioned -> {
            if (!mentioned.getId().equals(user.getId())) {
                notificationService.notify(mentioned,
                    Notification.NotificationType.MENTION,
                    user.getUsername() + " mentioned you in a post: " + request.getTitle(),
                    "/post/" + saved.getId());
            }
        });
        badgeService.checkAndAwardBadges(user);
        return toResponse(saved);

    }
    public PostResponse getPostById(Long id) {
        Post post = postrepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Post not found"));
        return toResponse(post);
    }

    public PostResponse editPost(Long id, PostRequest request) {
    String email = SecurityContextHolder.getContext().getAuthentication().getName();
    Post post = postrepository.findById(id)
        .orElseThrow(() -> new RuntimeException("Post not found"));
    if (!post.getAuthor().getEmail().equals(email))
        throw new RuntimeException("Unauthorized");
    post.setTitle(request.getTitle());
    post.setBody(request.getBody());
    post.setTags(resolveTags(request.getTags()));
    Post saved = postrepository.save(post);
    return toResponse(saved);
    }

    @Transactional
    public void deletePost(Long id) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = auth.getName();
        Post post = postrepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Post not found"));
        boolean isAdmin = auth.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        if (!post.getAuthor().getEmail().equals(email) && !isAdmin)
            throw new RuntimeException("Unauthorized");
        // posts.accepted_answer_id points at one of the comments about to be removed.
        clearAcceptedAnswer(post);
        List<Long> commentIds = commentrepository.findByPostId(id).stream().map(Comment::getId).toList();
        if (!commentIds.isEmpty()) voteRepository.deleteByCommentIdIn(commentIds);
        voteRepository.deleteByPostId(id);
        bookmarkRepository.deleteByPostId(id);
        postrepository.delete(post);
    }

    private int getVoteScore(Long postId) {
    return voteRepository.countByPostIdAndValue(postId, 1) -
           voteRepository.countByPostIdAndValue(postId, -1);
    }

    private int getUserVote(Long postId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName().equals("anonymousUser"))
            return 0;
        User currentUser = userrepository.findByEmail(auth.getName()).orElse(null);
        if (currentUser == null) return 0;
        return voteRepository.findByVoterIdAndPostId(currentUser.getId(), postId)
            .map(Vote::getValue).orElse(0);
    }

    @Transactional
    public PostResponse setStatus(Long id, String status) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = auth.getName();
        Post post = postrepository.findById(id).orElseThrow(() -> new RuntimeException("Post not found"));
        boolean isAdmin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        if (!post.getAuthor().getEmail().equals(email) && !isAdmin)
            throw new RuntimeException("Unauthorized");
        PostStatus newStatus = PostStatus.valueOf(status.toUpperCase());
        // Reopening means the accepted answer no longer stands, so its rewards go too.
        if (newStatus == PostStatus.OPEN && post.getAcceptedAnswer() != null) {
            applyAcceptRewards(post, post.getAcceptedAnswer(), -1);
            post.setAcceptedAnswer(null);
        }
        post.setStatus(newStatus);
        return toResponse(postrepository.save(post));
    }

    @Transactional
    public PostResponse acceptAnswer(Long postId, Long commentId) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Post post = postrepository.findById(postId).orElseThrow(() -> new RuntimeException("Post not found"));
        if (!post.getAuthor().getEmail().equals(email))
            throw new RuntimeException("Only post author can accept answers");
        Comment comment = commentrepository.findById(commentId).orElseThrow(() -> new RuntimeException("Comment not found"));
        if (!comment.getPost().getId().equals(post.getId()))
            throw new RuntimeException("Comment does not belong to this post");

        Comment previous = post.getAcceptedAnswer();
        if (previous != null && previous.getId().equals(comment.getId()))
            return toResponse(post);
        if (previous != null)
            applyAcceptRewards(post, previous, -1);

        post.setAcceptedAnswer(comment);
        post.setStatus(PostStatus.SOLVED);
        postrepository.save(post);

        User commenter = comment.getAuthor();
        User poster = post.getAuthor();
        // Accepting your own answer earns nothing.
        if (isSelfAnswer(post, comment))
            return toResponse(post);

        applyAcceptRewards(post, comment, 1);

        notificationService.notify(commenter,
            Notification.NotificationType.ACCEPTED_ANSWER,
            poster.getUsername() + " accepted your answer on: " + post.getTitle(),
            "/post/" + post.getId());

        badgeService.awardAnswerAcceptedBadge(commenter);
        badgeService.checkAndAwardBadges(commenter);
        badgeService.checkAndAwardBadges(poster);
        badgeService.checkExpertiseBadges(commenter, post.getCategory());

        return toResponse(post);
    }

    @Transactional
    public PostResponse unacceptAnswer(Long postId) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        Post post = postrepository.findById(postId).orElseThrow(() -> new RuntimeException("Post not found"));
        if (!post.getAuthor().getEmail().equals(email))
            throw new RuntimeException("Only post author can unaccept answers");
        if (post.getAcceptedAnswer() == null)
            return toResponse(post);

        applyAcceptRewards(post, post.getAcceptedAnswer(), -1);

        post.setAcceptedAnswer(null);
        post.setStatus(PostStatus.OPEN);
        postrepository.save(post);

        return toResponse(post);
    }

    /**
     * Removes the post's accepted answer and takes back its rewards, exactly as
     * unacceptAnswer does. Used before the accepted comment is deleted, so that
     * accept, delete and repost cannot farm reputation.
     */
    @Transactional
    public void clearAcceptedAnswer(Post post) {
        Comment accepted = post.getAcceptedAnswer();
        if (accepted == null) return;
        applyAcceptRewards(post, accepted, -1);
        post.setAcceptedAnswer(null);
        if (post.getStatus() == PostStatus.SOLVED)
            post.setStatus(PostStatus.OPEN);
        postrepository.saveAndFlush(post);
    }

    private static boolean isSelfAnswer(Post post, Comment comment) {
        return comment.getAuthor().getId().equals(post.getAuthor().getId());
    }

    /**
     * Grants (sign = 1) or reverts (sign = -1) the accepted-answer rewards:
     * +15 global and category reputation to the commenter, +2 to the post author.
     * Self-accepted answers carry no rewards, so there is nothing to revert either.
     */
    private void applyAcceptRewards(Post post, Comment comment, int sign) {
        if (isSelfAnswer(post, comment)) return;
        User commenter = comment.getAuthor();
        User poster = post.getAuthor();
        int answerDelta = sign * ACCEPTED_ANSWER_REP;
        userrepository.adjustReputation(commenter.getId(), answerDelta);
        userrepository.adjustReputation(poster.getId(), sign * ACCEPTER_REP);
        if (categoryReputationRepository.adjustReputation(commenter.getId(), post.getCategory().getId(), answerDelta) == 0) {
            categoryReputationRepository.save(CategoryReputation.builder()
                .user(commenter).category(post.getCategory()).reputation(answerDelta).build());
        }
        // Keep the managed entities in step with the rows the UPDATEs changed.
        entityManager.refresh(commenter);
        entityManager.refresh(poster);
    }

    private PostResponse toResponse(Post post) {
        return PostResponse.builder()
            .id(post.getId())
            .categoryId(post.getCategory().getId())
            .categoryName(post.getCategory().getName())
            .title(post.getTitle())
            .body(post.getBody())
            .authorUsername(post.getAuthor().getUsername())
            .createdAt(post.getCreatedAt())
            .commentCount(commentrepository.countByPostId(post.getId()))
            .voteScore(getVoteScore(post.getId()))
            .userVote(getUserVote(post.getId()))
            .tags(post.getTags().stream().map(Tag::getName).collect(Collectors.toList()))
            .status(post.getStatus() != null ? post.getStatus() : PostStatus.OPEN)
            .acceptedAnswerId(post.getAcceptedAnswer() != null ? post.getAcceptedAnswer().getId() : null)
            .authorLevel(UserService.getLevelTitle(post.getAuthor().getReputation()))
            .bookmarkedByCurrentUser(isBookmarked(post.getId()))
            .build();
    }

    public List<PostResponse> getTrendingPosts(int limit) {
        java.time.LocalDateTime since = java.time.LocalDateTime.now().minusDays(7);
        return postrepository.findTrendingPosts(since, PageRequest.of(0, limit))
            .stream().map(this::toResponse).toList();
    }

    private boolean isBookmarked(Long postId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName().equals("anonymousUser")) return false;
        User currentUser = userrepository.findByEmail(auth.getName()).orElse(null);
        if (currentUser == null) return false;
        return bookmarkRepository.existsByUserIdAndPostId(currentUser.getId(), postId);
    }

    public void bookmarkPost(Long postId) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userrepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
        Post post = postrepository.findById(postId).orElseThrow(() -> new RuntimeException("Post not found"));
        if (!bookmarkRepository.existsByUserIdAndPostId(user.getId(), postId)) {
            bookmarkRepository.save(Bookmark.builder().user(user).post(post).createdAt(java.time.LocalDateTime.now()).build());
        }
    }

    public void unbookmarkPost(Long postId) {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userrepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
        bookmarkRepository.findByUserIdAndPostId(user.getId(), postId).ifPresent(bookmarkRepository::delete);
    }

    public List<PostResponse> getUserBookmarks(String username) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        User current = auth == null ? null : userrepository.findByEmail(auth.getName()).orElse(null);
        if (current == null || !current.getUsername().equals(username))
            throw new AccessDeniedException("You can only view your own bookmarks");
        User user = userrepository.findByUsername(username).orElseThrow(() -> new RuntimeException("User not found"));
        return bookmarkRepository.findByUserId(user.getId()).stream()
            .map(b -> toResponse(b.getPost()))
            .toList();
    }

    private Set<Tag> resolveTags(List<String> tagNames) {
        if (tagNames == null || tagNames.isEmpty()) return new HashSet<>();
        return tagNames.stream()
            .filter(n -> n != null && !n.isBlank())
            .map(tagService::getOrCreateTag)
            .collect(Collectors.toSet());
    }
}