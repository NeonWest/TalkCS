package com.talkcs.backend.service;
import com.talkcs.backend.model.*;
import com.talkcs.backend.repository.*;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class VoteService {
    private final VoteRepository voteRepository;
    private final UserRepository userRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final ResourceRepository resourceRepository;
    private final CategoryReputationRepository categoryReputationRepository;
    private final BadgeService badgeService;
    private final EntityManager entityManager;

    public static void validateValue(int value) {
        if (value != 1 && value != -1)
            throw new IllegalArgumentException("Vote value must be 1 or -1");
    }

    @Transactional
    public void voteOnPost(Long postId, int value) {
        validateValue(value);
        User voter = currentUser();
        Post post = postRepository.findById(postId).orElseThrow(() -> new RuntimeException("Post not found"));

        if (post.getAuthor().getId().equals(voter.getId()))
            throw new RuntimeException("Cannot vote on your own post");

        User author = post.getAuthor();
        int delta = applyVote(voteRepository.findByVoterIdAndPostId(voter.getId(), postId), value,
            v -> v.voter(voter).post(post));
        adjustReputation(author, post.getCategory(), delta);
        badgeService.checkAndAwardBadges(author);
        badgeService.checkExpertiseBadges(author, post.getCategory());
    }

    @Transactional
    public void voteOnComment(Long commentId, int value) {
        validateValue(value);
        User voter = currentUser();
        Comment comment = commentRepository.findById(commentId).orElseThrow(() -> new RuntimeException("Comment not found"));

        if (comment.getAuthor().getId().equals(voter.getId()))
            throw new RuntimeException("Cannot vote on your own comment");

        User author = comment.getAuthor();
        Category category = comment.getPost().getCategory();
        int delta = applyVote(voteRepository.findByVoterIdAndCommentId(voter.getId(), commentId), value,
            v -> v.voter(voter).comment(comment));
        adjustReputation(author, category, delta);
        badgeService.checkAndAwardBadges(author);
        badgeService.checkExpertiseBadges(author, category);
    }

    @Transactional
    public void voteOnResource(Long resourceId, int value) {
        validateValue(value);
        User voter = currentUser();
        Resource resource = resourceRepository.findById(resourceId).orElseThrow(() -> new RuntimeException("Resource not found"));

        if (resource.getUploader().getId().equals(voter.getId())) {
            throw new RuntimeException("Cannot vote on your own resource");
        }

        int delta = applyVote(voteRepository.findByVoterIdAndResourceId(voter.getId(), resourceId), value,
            v -> v.voter(voter).resource(resource));
        if (delta != 0) userRepository.adjustReputation(resource.getUploader().getId(), delta);
        badgeService.checkAndAwardBadges(resource.getUploader());
    }

    private User currentUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User not found"));
    }

    /**
     * Creates, toggles off or flips the vote and returns the change in the
     * target author's reputation.
     */
    private int applyVote(Optional<Vote> existingVote, int value, Consumer<Vote.VoteBuilder> target) {
        if (existingVote.isPresent()) {
            Vote existing = existingVote.get();
            if (existing.getValue() == value) {
                voteRepository.delete(existing);
                return -value;
            }
            int delta = value - existing.getValue();
            existing.setValue(value);
            voteRepository.save(existing);
            return delta;
        }
        Vote.VoteBuilder builder = Vote.builder().value(value).createdAt(LocalDateTime.now());
        target.accept(builder);
        voteRepository.save(builder.build());
        return value;
    }

    private void adjustReputation(User author, Category category, int delta) {
        if (delta == 0) return;
        userRepository.adjustReputation(author.getId(), delta);
        if (categoryReputationRepository.adjustReputation(author.getId(), category.getId(), delta) == 0) {
            categoryReputationRepository.save(CategoryReputation.builder()
                .user(author).category(category).reputation(delta).build());
        }
        // Keep the managed entity in step with the row the UPDATE changed.
        entityManager.refresh(author);
    }
}
