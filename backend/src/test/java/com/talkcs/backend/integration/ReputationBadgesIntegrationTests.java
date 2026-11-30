package com.talkcs.backend.integration;

import com.talkcs.backend.model.*;
import com.talkcs.backend.repository.*;
import com.talkcs.backend.service.PostService;
import com.talkcs.backend.service.VoteService;
import com.talkcs.backend.testsupport.SecurityTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reputation is changed with an UPDATE query, so loaded User entities keep the old value.
 * These tests run against the real schema to check that reputation milestone badges
 * still see the new value.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ReputationBadgesIntegrationTests {

    @Autowired private VoteService voteService;
    @Autowired private PostService postService;
    @Autowired private UserRepository userRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private PostRepository postRepository;
    @Autowired private CommentRepository commentRepository;
    @Autowired private ResourceRepository resourceRepository;
    @Autowired private UserBadgeRepository userBadgeRepository;

    @AfterEach
    void tearDown() { SecurityTestSupport.clear(); }

    private User user(String name, int reputation) {
        return userRepository.save(User.builder().username(name).email(name + "@t.com")
            .password("x").role("STUDENT").reputation(reputation).createdAt(LocalDateTime.now()).build());
    }

    private Category category() {
        return categoryRepository.save(Category.builder().name("Cat" + System.nanoTime()).createdAt(LocalDateTime.now()).build());
    }

    private Post post(User author, Category category) {
        return postRepository.save(Post.builder().title("Q").body("b").author(author).category(category)
            .createdAt(LocalDateTime.now()).build());
    }

    private boolean hasBadge(User u, String name) {
        return userBadgeRepository.findAll().stream()
            .anyMatch(ub -> ub.getUser().getId().equals(u.getId()) && ub.getBadge().getName().equals(name));
    }

    @Test
    void postUpvote_crossing50_awardsRisingStar() {
        User author = user("author", 49);
        User voter = user("voter", 0);
        Post p = post(author, category());

        SecurityTestSupport.setAuth(voter.getEmail());
        voteService.voteOnPost(p.getId(), 1);

        assertThat(hasBadge(author, "Rising Star")).isTrue();
    }

    @Test
    void commentUpvote_crossing50_awardsRisingStar() {
        User asker = user("asker", 0);
        User author = user("answerer", 49);
        User voter = user("voter", 0);
        Post p = post(asker, category());
        Comment c = commentRepository.save(Comment.builder().body("a").author(author).post(p)
            .createdAt(LocalDateTime.now()).build());

        SecurityTestSupport.setAuth(voter.getEmail());
        voteService.voteOnComment(c.getId(), 1);

        assertThat(hasBadge(author, "Rising Star")).isTrue();
    }

    @Test
    void resourceUpvote_crossing50_awardsRisingStar() {
        User uploader = user("uploader", 49);
        User voter = user("voter", 0);
        Resource r = resourceRepository.save(Resource.builder().title("t").fileName("f.pdf")
            .uploader(uploader).category(category()).createdAt(LocalDateTime.now()).build());

        SecurityTestSupport.setAuth(voter.getEmail());
        voteService.voteOnResource(r.getId(), 1);

        assertThat(hasBadge(uploader, "Rising Star")).isTrue();
    }

    @Test
    void upvoteBelow50_awardsNothing() {
        User author = user("author", 48);
        User voter = user("voter", 0);
        Post p = post(author, category());

        SecurityTestSupport.setAuth(voter.getEmail());
        voteService.voteOnPost(p.getId(), 1);

        assertThat(hasBadge(author, "Rising Star")).isFalse();
    }

    @Test
    void acceptedAnswer_crossing50_awardsRisingStar() {
        User asker = user("asker", 0);
        User answerer = user("answerer", 40);
        Post p = post(asker, category());
        Comment answer = commentRepository.save(Comment.builder().body("a").author(answerer).post(p)
            .createdAt(LocalDateTime.now()).build());

        SecurityTestSupport.setAuth(asker.getEmail());
        postService.acceptAnswer(p.getId(), answer.getId());

        assertThat(hasBadge(answerer, "Rising Star")).isTrue();
    }
}
