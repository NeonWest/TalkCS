package com.talkcs.backend.service;

import com.talkcs.backend.dto.*;
import com.talkcs.backend.repository.*;
import com.talkcs.backend.model.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.security.core.context.*;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;


@Service 
@RequiredArgsConstructor
public class CommentService{
    private final PostRepository postrepository;
    private final CommentRepository commentrepository;
    private final UserRepository userrepository;
    private final VoteRepository voteRepository;
    private final BadgeService badgeService;
    private final MentionService mentionService;
    private final NotificationService notificationService;

    public Map<String, Object> getCommentsByPostId(Long Id, int page, int size){
        PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").ascending());
        Page<Comment> commentPage = commentrepository.findByPostIdAndParentIsNull(Id, pageable);
        List<CommentResponse> comments = commentPage.getContent().stream()
        .map(comment -> CommentResponse.builder()
        .id(comment.getId())
        .body(comment.getBody())
        .createdAt(comment.getCreatedAt())
        .authorUsername(comment.getAuthor().getUsername())
        .authorLevel(UserService.getLevelTitle(comment.getAuthor().getReputation()))
        .authorRole(comment.getAuthor().getRole())
        .children(getChildren(comment.getId()))
        .voteScore(getCommentVoteScore(comment.getId()))
        .userVote(getCommentUserVote(comment.getId()))
        .build()).toList();
        Map<String, Object> result = new HashMap<>();
        result.put("comments", comments);
        result.put("currentPage", commentPage.getNumber());
        result.put("totalPages", commentPage.getTotalPages());
        result.put("totalItems", commentPage.getTotalElements());
        result.put("hasNext", commentPage.hasNext());
        result.put("hasPrevious", commentPage.hasPrevious());
        return result;
    }

    private List<CommentResponse> getChildren(Long Id){
        return commentrepository.findByParentId(Id)
        .stream()
        .map(children -> CommentResponse.builder()
        .id(children.getId())
        .body(children.getBody())
        .createdAt(children.getCreatedAt())
        .authorUsername(children.getAuthor().getUsername())
        .authorLevel(UserService.getLevelTitle(children.getAuthor().getReputation()))
        .authorRole(children.getAuthor().getRole())
        .children(getChildren(children.getId()))
        .voteScore(getCommentVoteScore(children.getId()))
        .userVote(getCommentUserVote(children.getId()))
        .build()).toList();
    }
    
    @Transactional
    public CommentResponse createComment(CommentRequest request){
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        User user = userrepository.findByEmail(email).orElseThrow(() -> new RuntimeException("User Not Found"));
        Post post = postrepository.findById(request.getPostId()).orElseThrow(() -> new RuntimeException("Post Not Found"));
        Comment parent = null;
        if (request.getParentId() != null) {
            parent = commentrepository.findById(request.getParentId())
            .orElseThrow(() -> new RuntimeException("Parent Not Found"));
            if (!parent.getPost().getId().equals(post.getId()))
                throw new RuntimeException("Parent comment belongs to a different post");
        }

        Comment saved = commentrepository.save(
            Comment.builder()
            .body(request.getBody())
            .createdAt(LocalDateTime.now())
            .author(user)
            .post(post)
            .parent(parent)
            .build()
        );

        // Notify post author of new reply (if not self)
        if (!post.getAuthor().getId().equals(user.getId())) {
            notificationService.notify(post.getAuthor(),
                com.talkcs.backend.model.Notification.NotificationType.REPLY,
                user.getUsername() + " replied to your post: " + post.getTitle(),
                "/post/" + post.getId());
        }
        // Notify mentioned users
        mentionService.extractMentions(request.getBody()).forEach(mentioned -> {
            if (!mentioned.getId().equals(user.getId())) {
                notificationService.notify(mentioned,
                    com.talkcs.backend.model.Notification.NotificationType.MENTION,
                    user.getUsername() + " mentioned you in a comment",
                    "/post/" + post.getId());
            }
        });
        badgeService.checkAndAwardBadges(user);

        return CommentResponse.builder()
        .id(saved.getId())
        .postId(post.getId())
        .body(saved.getBody())
        .authorUsername(saved.getAuthor().getUsername())
        .authorLevel(UserService.getLevelTitle(saved.getAuthor().getReputation()))
        .authorRole(saved.getAuthor().getRole())
        .createdAt(saved.getCreatedAt())
        .children(getChildren(saved.getId()))
        .voteScore(getCommentVoteScore(saved.getId()))
        .userVote(getCommentUserVote(saved.getId()))
        .build();
    }

    public CommentResponse editComment(Long id, CommentRequest request) {
    String email = SecurityContextHolder.getContext().getAuthentication().getName();
    Comment comment = commentrepository.findById(id)
        .orElseThrow(() -> new RuntimeException("Comment not found"));
    if (!comment.getAuthor().getEmail().equals(email))
        throw new RuntimeException("Unauthorized");
    comment.setBody(request.getBody());
    Comment saved = commentrepository.save(comment);
    return CommentResponse.builder()
        .id(saved.getId())
        .postId(saved.getPost().getId())
        .body(saved.getBody())
        .authorUsername(saved.getAuthor().getUsername())
        .authorLevel(UserService.getLevelTitle(saved.getAuthor().getReputation()))
        .authorRole(saved.getAuthor().getRole())
        .createdAt(saved.getCreatedAt())
        .children(getChildren(saved.getId()))
        .voteScore(getCommentVoteScore(saved.getId()))
        .userVote(getCommentUserVote(saved.getId()))
        .build();
    }

    @Transactional
    public Long deleteComment(Long id) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String email = auth.getName();
        Comment comment = commentrepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Comment not found"));
        boolean isAdmin = auth.getAuthorities().stream()
            .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        if (!comment.getAuthor().getEmail().equals(email) && !isAdmin)
            throw new RuntimeException("Unauthorized");
        Post post = comment.getPost();
        Long postId = post.getId();
        // Replies are removed with the comment, so clean up for the whole subtree.
        List<Long> subtreeIds = new ArrayList<>();
        collectSubtreeIds(comment, subtreeIds);
        if (post.getAcceptedAnswer() != null && subtreeIds.contains(post.getAcceptedAnswer().getId())) {
            post.setAcceptedAnswer(null);
            postrepository.saveAndFlush(post);
        }
        voteRepository.deleteByCommentIdIn(subtreeIds);
        commentrepository.delete(comment);
        return postId;
    }

    private void collectSubtreeIds(Comment comment, List<Long> ids) {
        ids.add(comment.getId());
        for (Comment child : commentrepository.findByParentId(comment.getId()))
            collectSubtreeIds(child, ids);
    }

    private int getCommentVoteScore(Long commentId) {
    return voteRepository.countByCommentIdAndValue(commentId, 1) -
           voteRepository.countByCommentIdAndValue(commentId, -1);
    }

    private int getCommentUserVote(Long commentId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName().equals("anonymousUser"))
            return 0;
        User currentUser = userrepository.findByEmail(auth.getName()).orElse(null);
        if (currentUser == null) return 0;
        return voteRepository.findByVoterIdAndCommentId(currentUser.getId(), commentId)
            .map(Vote::getValue).orElse(0);
    }
}