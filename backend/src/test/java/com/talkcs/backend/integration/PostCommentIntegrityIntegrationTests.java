package com.talkcs.backend.integration;

import com.talkcs.backend.model.*;
import com.talkcs.backend.repository.*;
import com.talkcs.backend.service.CommentService;
import com.talkcs.backend.service.PostService;
import com.talkcs.backend.service.VoteService;
import com.talkcs.backend.testsupport.SecurityTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Runs against the H2 schema so foreign keys and the reputation UPDATEs are
 * exercised for real. Each test flushes before asserting, otherwise the
 * rollback at the end would hide constraint violations.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PostCommentIntegrityIntegrationTests {

    @Autowired private PostService postService;
    @Autowired private CommentService commentService;
    @Autowired private VoteService voteService;
    @Autowired private UserRepository userRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private PostRepository postRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private VoteRepository voteRepository;
    @Autowired private BookmarkRepository bookmarkRepository;
    @Autowired private CategoryReputationRepository categoryReputationRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private EntityManager em;

    @AfterEach
    void tearDown() { SecurityTestSupport.clear(); }

    private User user(String name) {
        return userRepository.save(User.builder().username(name).email(name + "@t.com")
            .password("x").role("STUDENT").createdAt(LocalDateTime.now()).build());
    }

    private Category category() {
        return categoryRepository.save(Category.builder().name("Cat" + System.nanoTime()).createdAt(LocalDateTime.now()).build());
    }

    private Post post(User author, Category category) {
        return postRepository.save(Post.builder().title("Q").body("b").author(author).category(category)
            .createdAt(LocalDateTime.now()).build());
    }

    private Comment comment(User author, Post post, Comment parent) {
        return commentRepository.save(Comment.builder().body("a").author(author).post(post).parent(parent)
            .createdAt(LocalDateTime.now()).build());
    }

    private int reputation(User u) {
        return userRepository.findById(u.getId()).orElseThrow().getReputation();
    }

    private int categoryReputation(User u, Category c) {
        return categoryReputationRepository.findByUserIdAndCategoryId(u.getId(), c.getId())
            .map(CategoryReputation::getReputation).orElse(0);
    }

    private void flushAndClear() {
        em.flush();
        em.clear();
    }

    @Test
    void deletePost_withVotesBookmarksRepliesAndAcceptedAnswer() {
        User asker = user("asker");
        User answerer = user("answerer");
        User voter = user("voter");
        Category cat = category();
        Post p = post(asker, cat);
        Comment answer = comment(answerer, p, null);
        Comment reply = comment(voter, p, answer);
        flushAndClear();
        long votesBefore = voteRepository.count();
        long bookmarksBefore = bookmarkRepository.count();

        SecurityTestSupport.setAuth("voter@t.com");
        voteService.voteOnPost(p.getId(), 1);
        voteService.voteOnComment(answer.getId(), 1);
        postService.bookmarkPost(p.getId());
        SecurityTestSupport.setAuth("answerer@t.com");
        voteService.voteOnComment(reply.getId(), -1);
        SecurityTestSupport.setAuth("asker@t.com");
        postService.acceptAnswer(p.getId(), reply.getId());
        flushAndClear();

        postService.deletePost(p.getId());
        flushAndClear();

        assertThat(postRepository.findById(p.getId())).isEmpty();
        assertThat(commentRepository.countByPostId(p.getId())).isZero();
        assertThat(voteRepository.count()).isEqualTo(votesBefore);
        assertThat(bookmarkRepository.count()).isEqualTo(bookmarksBefore);
        // Accept rewards are reverted; vote reputation stays.
        assertThat(reputation(voter)).isEqualTo(-1);
        assertThat(categoryReputation(voter, cat)).isEqualTo(-1);
        assertThat(reputation(asker)).isEqualTo(1);
        assertThat(reputation(answerer)).isEqualTo(1);
    }

    @Test
    void deleteComment_whoseReplyIsTheAcceptedAnswer() {
        User asker = user("asker");
        User answerer = user("answerer");
        User voter = user("voter");
        Category cat = category();
        Post p = post(asker, cat);
        Comment parent = comment(answerer, p, null);
        Comment reply = comment(voter, p, parent);
        flushAndClear();
        long votesBefore = voteRepository.count();

        SecurityTestSupport.setAuth("asker@t.com");
        voteService.voteOnComment(reply.getId(), 1);
        voteService.voteOnComment(parent.getId(), 1);
        postService.acceptAnswer(p.getId(), reply.getId());
        flushAndClear();

        SecurityTestSupport.setAuth("answerer@t.com");
        Long postId = commentService.deleteComment(parent.getId());
        flushAndClear();

        assertThat(postId).isEqualTo(p.getId());
        assertThat(commentRepository.findById(parent.getId())).isEmpty();
        assertThat(commentRepository.findById(reply.getId())).isEmpty();
        Post reloaded = postRepository.findById(p.getId()).orElseThrow();
        assertThat(reloaded.getAcceptedAnswer()).isNull();
        assertThat(reloaded.getStatus()).isEqualTo(PostStatus.OPEN);
        assertThat(voteRepository.count()).isEqualTo(votesBefore);
        // Only the +1 vote remains; the +15 accept reward is gone.
        assertThat(reputation(voter)).isEqualTo(1);
        assertThat(categoryReputation(voter, cat)).isEqualTo(1);
        assertThat(reputation(asker)).isZero();
        assertThat(reputation(answerer)).isEqualTo(1);
    }

    @Test
    void acceptSwitchAndUnaccept_leaveReputationBalanced() {
        User asker = user("asker");
        User first = user("first");
        User second = user("second");
        Category cat = category();
        Post p = post(asker, cat);
        Comment a1 = comment(first, p, null);
        Comment a2 = comment(second, p, null);
        flushAndClear();

        SecurityTestSupport.setAuth("asker@t.com");
        postService.acceptAnswer(p.getId(), a1.getId());
        postService.acceptAnswer(p.getId(), a1.getId()); // no-op
        flushAndClear();
        assertThat(reputation(first)).isEqualTo(15);
        assertThat(categoryReputation(first, cat)).isEqualTo(15);
        assertThat(reputation(asker)).isEqualTo(2);

        postService.acceptAnswer(p.getId(), a2.getId());
        flushAndClear();
        assertThat(reputation(first)).isZero();
        assertThat(categoryReputation(first, cat)).isZero();
        assertThat(reputation(second)).isEqualTo(15);
        assertThat(categoryReputation(second, cat)).isEqualTo(15);
        assertThat(reputation(asker)).isEqualTo(2);

        postService.unacceptAnswer(p.getId());
        flushAndClear();
        assertThat(reputation(second)).isZero();
        assertThat(categoryReputation(second, cat)).isZero();
        assertThat(reputation(asker)).isZero();
    }

    @Test
    void reopeningViaStatus_revertsAcceptedAnswer() {
        User asker = user("asker");
        User answerer = user("answerer");
        Category cat = category();
        Post p = post(asker, cat);
        Comment a = comment(answerer, p, null);
        flushAndClear();

        SecurityTestSupport.setAuth("asker@t.com");
        postService.acceptAnswer(p.getId(), a.getId());
        postService.setStatus(p.getId(), "OPEN");
        flushAndClear();

        Post reloaded = postRepository.findById(p.getId()).orElseThrow();
        assertThat(reloaded.getAcceptedAnswer()).isNull();
        assertThat(reloaded.getStatus()).isEqualTo(PostStatus.OPEN);
        assertThat(reputation(answerer)).isZero();
        assertThat(reputation(asker)).isZero();
    }

    @Test
    void votes_updateReputationInTheDatabase() {
        User author = user("author");
        User v1 = user("v1");
        User v2 = user("v2");
        Category cat = category();
        Post p = post(author, cat);
        flushAndClear();

        SecurityTestSupport.setAuth("v1@t.com");
        voteService.voteOnPost(p.getId(), 1);
        SecurityTestSupport.setAuth("v2@t.com");
        voteService.voteOnPost(p.getId(), 1);
        voteService.voteOnPost(p.getId(), -1); // flip: -2
        flushAndClear();

        assertThat(reputation(author)).isZero();
        assertThat(categoryReputation(author, cat)).isZero();
    }

    @Test
    void notificationMessage_acceptsLongText() {
        User u = user("reader");
        Notification saved = notificationRepository.save(Notification.builder().recipient(u)
            .type(Notification.NotificationType.REPLY).message("x".repeat(2000))
            .link("/post/1").createdAt(LocalDateTime.now()).build());
        flushAndClear();
        assertThat(notificationRepository.findById(saved.getId()).orElseThrow().getMessage()).hasSize(2000);
    }
}
