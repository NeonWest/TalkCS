package com.talkcs.backend.service;

import com.talkcs.backend.model.*;
import com.talkcs.backend.repository.*;
import com.talkcs.backend.testsupport.SecurityTestSupport;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import jakarta.persistence.EntityManager;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VoteServiceTests {

    @Mock private VoteRepository voteRepository;
    @Mock private UserRepository userRepository;
    @Mock private PostRepository postRepository;
    @Mock private CommentRepository commentRepository;
    @Mock private ResourceRepository resourceRepository;
    @Mock private CategoryReputationRepository categoryReputationRepository;
    @Mock private BadgeService badgeService;
    @Mock private EntityManager entityManager;
    @InjectMocks private VoteService voteService;

    @AfterEach
    void tearDown() { SecurityTestSupport.clear(); }

    private User user(long id, String email, int rep) {
        return User.builder().id(id).email(email).username("u" + id).reputation(rep).build();
    }
    private Category cat() { return Category.builder().id(1L).name("X").build(); }

    @Test
    void voteOnPost_blocksSelfVote() {
        SecurityTestSupport.setAuth("a@t.com");
        User u = user(1L, "a@t.com", 0);
        when(userRepository.findByEmail("a@t.com")).thenReturn(Optional.of(u));
        Post p = Post.builder().id(1L).author(u).category(cat()).build();
        when(postRepository.findById(1L)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> voteService.voteOnPost(1L, 1)).hasMessage("Cannot vote on your own post");
    }

    @Test
    void voteOnPost_newVoteAddsToAuthorRep() {
        SecurityTestSupport.setAuth("voter@t.com");
        User voter = user(2L, "voter@t.com", 0);
        User author = user(1L, "a@t.com", 10);
        Post p = Post.builder().id(1L).author(author).category(cat()).build();
        when(userRepository.findByEmail("voter@t.com")).thenReturn(Optional.of(voter));
        when(postRepository.findById(1L)).thenReturn(Optional.of(p));
        when(voteRepository.findByVoterIdAndPostId(2L, 1L)).thenReturn(Optional.empty());

        voteService.voteOnPost(1L, 1);
        verify(userRepository).adjustReputation(1L, 1);
        verify(categoryReputationRepository).adjustReputation(1L, 1L, 1);
        verify(categoryReputationRepository).save(any(CategoryReputation.class));
        verify(voteRepository).save(any(Vote.class));
        verify(entityManager).refresh(author);
    }

    @Test
    void voteOnPost_togglingSameVoteRemovesIt() {
        SecurityTestSupport.setAuth("voter@t.com");
        User voter = user(2L, "voter@t.com", 0);
        User author = user(1L, "a@t.com", 11);
        Post p = Post.builder().id(1L).author(author).category(cat()).build();
        Vote existing = Vote.builder().id(50L).voter(voter).post(p).value(1).build();
        when(userRepository.findByEmail("voter@t.com")).thenReturn(Optional.of(voter));
        when(postRepository.findById(1L)).thenReturn(Optional.of(p));
        when(voteRepository.findByVoterIdAndPostId(2L, 1L)).thenReturn(Optional.of(existing));

        voteService.voteOnPost(1L, 1);
        verify(userRepository).adjustReputation(1L, -1);
        verify(voteRepository).delete(existing);
    }

    @Test
    void voteOnPost_changingVoteAdjustsByDelta() {
        SecurityTestSupport.setAuth("voter@t.com");
        User voter = user(2L, "voter@t.com", 0);
        User author = user(1L, "a@t.com", 9);
        Post p = Post.builder().id(1L).author(author).category(cat()).build();
        Vote existing = Vote.builder().id(50L).voter(voter).post(p).value(-1).build();
        when(userRepository.findByEmail("voter@t.com")).thenReturn(Optional.of(voter));
        when(postRepository.findById(1L)).thenReturn(Optional.of(p));
        when(voteRepository.findByVoterIdAndPostId(2L, 1L)).thenReturn(Optional.of(existing));

        voteService.voteOnPost(1L, 1);
        verify(userRepository).adjustReputation(1L, 2);
        verify(categoryReputationRepository).adjustReputation(1L, 1L, 2);
        assertThat(existing.getValue()).isEqualTo(1);
        verify(voteRepository).save(existing);
    }

    @Test
    void voteOnComment_throwsOnSelf() {
        SecurityTestSupport.setAuth("a@t.com");
        User u = user(1L, "a@t.com", 0);
        Comment c = Comment.builder().id(1L).author(u).post(Post.builder().category(cat()).build()).build();
        when(userRepository.findByEmail(any())).thenReturn(Optional.of(u));
        when(commentRepository.findById(1L)).thenReturn(Optional.of(c));

        assertThatThrownBy(() -> voteService.voteOnComment(1L, 1)).hasMessage("Cannot vote on your own comment");
    }

    @Test
    void voteOnResource_blocksSelf() {
        SecurityTestSupport.setAuth("a@t.com");
        User u = user(1L, "a@t.com", 0);
        Resource r = Resource.builder().id(1L).uploader(u).build();
        when(userRepository.findByEmail(any())).thenReturn(Optional.of(u));
        when(resourceRepository.findById(1L)).thenReturn(Optional.of(r));

        assertThatThrownBy(() -> voteService.voteOnResource(1L, 1)).hasMessage("Cannot vote on your own resource");
    }

    @Test
    void invalidValuesAreRejectedBeforeAnyChange() {
        for (int bad : new int[] {0, 2, -2, 100}) {
            assertThatThrownBy(() -> voteService.voteOnPost(1L, bad)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> voteService.voteOnComment(1L, bad)).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> voteService.voteOnResource(1L, bad)).isInstanceOf(IllegalArgumentException.class);
        }
        verifyNoInteractions(voteRepository, userRepository, categoryReputationRepository);
    }

    @Test
    void voteOnPost_existingCategoryRowIsUpdatedInPlace() {
        SecurityTestSupport.setAuth("voter@t.com");
        User voter = user(2L, "voter@t.com", 0);
        User author = user(1L, "a@t.com", 10);
        Post p = Post.builder().id(1L).author(author).category(cat()).build();
        when(userRepository.findByEmail("voter@t.com")).thenReturn(Optional.of(voter));
        when(postRepository.findById(1L)).thenReturn(Optional.of(p));
        when(voteRepository.findByVoterIdAndPostId(2L, 1L)).thenReturn(Optional.empty());
        when(categoryReputationRepository.adjustReputation(1L, 1L, -1)).thenReturn(1);

        voteService.voteOnPost(1L, -1);
        verify(userRepository).adjustReputation(1L, -1);
        verify(categoryReputationRepository, never()).save(any());
        // The entity itself is never written with an absolute value.
        verify(userRepository, never()).save(any());
    }

    @Test
    void voteOnComment_newVoteAdjustsAuthorAndCategory() {
        SecurityTestSupport.setAuth("voter@t.com");
        User voter = user(2L, "voter@t.com", 0);
        User author = user(1L, "a@t.com", 10);
        Comment c = Comment.builder().id(7L).author(author).post(Post.builder().id(1L).category(cat()).build()).build();
        when(userRepository.findByEmail("voter@t.com")).thenReturn(Optional.of(voter));
        when(commentRepository.findById(7L)).thenReturn(Optional.of(c));
        when(voteRepository.findByVoterIdAndCommentId(2L, 7L)).thenReturn(Optional.empty());
        when(categoryReputationRepository.adjustReputation(1L, 1L, 1)).thenReturn(1);

        voteService.voteOnComment(7L, 1);
        verify(userRepository).adjustReputation(1L, 1);
        verify(voteRepository).save(any(Vote.class));
        verify(badgeService).checkExpertiseBadges(author, c.getPost().getCategory());
    }

    @Test
    void voteOnResource_flipAdjustsUploaderByDelta() {
        SecurityTestSupport.setAuth("voter@t.com");
        User voter = user(2L, "voter@t.com", 0);
        User uploader = user(1L, "a@t.com", 10);
        Resource r = Resource.builder().id(3L).uploader(uploader).build();
        Vote existing = Vote.builder().id(9L).voter(voter).resource(r).value(1).build();
        when(userRepository.findByEmail("voter@t.com")).thenReturn(Optional.of(voter));
        when(resourceRepository.findById(3L)).thenReturn(Optional.of(r));
        when(voteRepository.findByVoterIdAndResourceId(2L, 3L)).thenReturn(Optional.of(existing));

        voteService.voteOnResource(3L, -1);
        verify(userRepository).adjustReputation(1L, -2);
        assertThat(existing.getValue()).isEqualTo(-1);
    }
}
