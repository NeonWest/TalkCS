package com.talkcs.backend.service;

import com.talkcs.backend.dto.SearchResponse;
import com.talkcs.backend.model.Category;
import com.talkcs.backend.model.Post;
import com.talkcs.backend.model.User;
import com.talkcs.backend.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SearchServiceTests {

    @Mock private PostRepository postRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private UserRepository userRepository;
    @Mock private CommentRepository commentRepository;
    @Mock private VoteRepository voteRepository;
    @InjectMocks private SearchService searchService;

    @Test
    void search_combinesPostsCategoriesUsers() {
        User u = User.builder().id(1L).username("alice").build();
        Category c = Category.builder().id(1L).name("Java").build();
        Post p = Post.builder().id(1L).title("Java tips").body("good").author(u).category(c).build();

        when(postRepository.searchVisible(eq("%java%"), any(Pageable.class)))
            .thenReturn(List.of(p));
        when(categoryRepository.searchVisible(eq("%java%"), any(Pageable.class)))
            .thenReturn(List.of(c));
        when(userRepository.findByUsernameContainingIgnoreCase(eq("java"), any(Pageable.class)))
            .thenReturn(new PageImpl<>(List.of(u)));
        when(commentRepository.countByPostId(anyLong())).thenReturn(0);
        when(voteRepository.countByPostIdAndValue(anyLong(), anyInt())).thenReturn(0);
        when(postRepository.countByAuthorId(anyLong())).thenReturn(0L);
        when(commentRepository.countByAuthorId(anyLong())).thenReturn(0L);

        SearchResponse r = searchService.search("java");
        assertThat(r.getPosts()).hasSize(1);
        assertThat(r.getCategories()).hasSize(1);
        assertThat(r.getUsers()).hasSize(1);
    }

    @Test
    void search_returnsEmptyResults() {
        when(postRepository.searchVisible(any(), any(Pageable.class))).thenReturn(List.of());
        when(categoryRepository.searchVisible(any(), any(Pageable.class))).thenReturn(List.of());
        when(userRepository.findByUsernameContainingIgnoreCase(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        SearchResponse r = searchService.search("nothing");
        assertThat(r.getPosts()).isEmpty();
        assertThat(r.getCategories()).isEmpty();
        assertThat(r.getUsers()).isEmpty();
    }

    @Test
    void search_tooShortOrBlankQueryReturnsEmptyWithoutQuerying() {
        for (String q : new String[]{null, "", "   ", "a", " b "}) {
            SearchResponse r = searchService.search(q);
            assertThat(r.getPosts()).isEmpty();
            assertThat(r.getCategories()).isEmpty();
            assertThat(r.getUsers()).isEmpty();
        }
        verifyNoInteractions(postRepository, categoryRepository, userRepository, commentRepository, voteRepository);
    }

    @Test
    void search_trimsQuery() {
        when(postRepository.searchVisible(eq("%go%"), any(Pageable.class))).thenReturn(List.of());
        when(categoryRepository.searchVisible(eq("%go%"), any(Pageable.class))).thenReturn(List.of());
        when(userRepository.findByUsernameContainingIgnoreCase(eq("go"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        searchService.search("  go  ");

        verify(postRepository).searchVisible(eq("%go%"), any(Pageable.class));
    }

    @Test
    void search_asksTheDatabaseForAtMostMaxResultsOfEachKind() {
        when(postRepository.searchVisible(any(), any(Pageable.class))).thenReturn(List.of());
        when(categoryRepository.searchVisible(any(), any(Pageable.class))).thenReturn(List.of());
        when(userRepository.findByUsernameContainingIgnoreCase(any(), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        searchService.search("java");

        org.mockito.ArgumentMatcher<Pageable> firstPage =
            p -> p.getPageSize() == SearchService.MAX_RESULTS && p.getPageNumber() == 0;
        verify(postRepository).searchVisible(eq("%java%"), argThat(firstPage));
        verify(categoryRepository).searchVisible(eq("%java%"), argThat(firstPage));
        verify(userRepository).findByUsernameContainingIgnoreCase(eq("java"), argThat(firstPage));
    }

    @Test
    void likePattern_lowercasesAndEscapesWildcards() {
        assertThat(SearchService.likePattern("Java")).isEqualTo("%java%");
        assertThat(SearchService.likePattern("50%_off!")).isEqualTo("%50!%!_off!!%");
    }
}
