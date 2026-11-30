package com.talkcs.backend.repository;

import com.talkcs.backend.model.Post;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface PostRepository extends JpaRepository<Post,Long> {
    Page<Post> findByCategoryId(Long categoryId, Pageable pageable);
    // Global feed: posts in archived categories are hidden.
    Page<Post> findByCategoryArchivedFalse(Pageable pageable);
    long countByAuthorId(Long authorId);
    List<Post> findByAuthorId(Long authorId);

    /**
     * Search: newest posts outside archived categories whose title or body contains
     * {@code pattern}, a LIKE pattern escaped with '!' (see SearchService.likePattern).
     */
    @org.springframework.data.jpa.repository.Query(
        "SELECT p FROM Post p WHERE p.category.archived = false AND ("
        + "LOWER(p.title) LIKE :pattern ESCAPE '!' OR LOWER(p.body) LIKE :pattern ESCAPE '!') "
        + "ORDER BY p.createdAt DESC")
    List<Post> searchVisible(@org.springframework.data.repository.query.Param("pattern") String pattern, Pageable pageable);
    List<Post> findByCategoryId(Long categoryId);

    long countByCreatedAtAfter(java.time.LocalDateTime date);

    // Sorting by net vote score / comment count has to happen in the query,
    // otherwise only the rows of the current page would be reordered.
    @org.springframework.data.jpa.repository.Query(
        value = "SELECT p FROM Post p WHERE p.category.archived = false ORDER BY (SELECT COALESCE(SUM(v.value), 0) FROM Vote v WHERE v.post = p) DESC, p.createdAt DESC",
        countQuery = "SELECT COUNT(p) FROM Post p WHERE p.category.archived = false")
    Page<Post> findAllOrderByVoteScore(Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
        value = "SELECT p FROM Post p WHERE p.category.id = :categoryId ORDER BY (SELECT COALESCE(SUM(v.value), 0) FROM Vote v WHERE v.post = p) DESC, p.createdAt DESC",
        countQuery = "SELECT COUNT(p) FROM Post p WHERE p.category.id = :categoryId")
    Page<Post> findByCategoryIdOrderByVoteScore(@org.springframework.data.repository.query.Param("categoryId") Long categoryId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
        value = "SELECT p FROM Post p WHERE p.category.archived = false ORDER BY (SELECT COUNT(c) FROM Comment c WHERE c.post = p) DESC, p.createdAt DESC",
        countQuery = "SELECT COUNT(p) FROM Post p WHERE p.category.archived = false")
    Page<Post> findAllOrderByCommentCount(Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
        value = "SELECT p FROM Post p WHERE p.category.id = :categoryId ORDER BY (SELECT COUNT(c) FROM Comment c WHERE c.post = p) DESC, p.createdAt DESC",
        countQuery = "SELECT COUNT(p) FROM Post p WHERE p.category.id = :categoryId")
    Page<Post> findByCategoryIdOrderByCommentCount(@org.springframework.data.repository.query.Param("categoryId") Long categoryId, Pageable pageable);

    @org.springframework.data.jpa.repository.Query(
        value = "SELECT p FROM Post p WHERE p.createdAt >= :since AND p.category.archived = false ORDER BY (SELECT COUNT(v) FROM Vote v WHERE v.post = p AND v.value = 1) * 2 + (SELECT COUNT(c) FROM Comment c WHERE c.post = p) DESC")
    List<Post> findTrendingPosts(@org.springframework.data.repository.query.Param("since") java.time.LocalDateTime since, org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Query("SELECT p.category.id, p.category.name, COUNT(p) FROM Post p GROUP BY p.category.id, p.category.name ORDER BY COUNT(p) DESC")
    List<Object[]> countGroupByCategory(org.springframework.data.domain.Pageable pageable);
}