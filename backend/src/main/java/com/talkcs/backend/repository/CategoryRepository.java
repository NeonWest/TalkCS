package com.talkcs.backend.repository;

import com.talkcs.backend.model.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CategoryRepository extends JpaRepository<Category,Long> {
    boolean existsByName(String name);
    /** Search: categories that aren't archived whose name or description match {@code pattern} (escaped with '!'). */
    @org.springframework.data.jpa.repository.Query(
        "SELECT c FROM Category c WHERE c.archived = false AND ("
        + "LOWER(c.name) LIKE :pattern ESCAPE '!' OR LOWER(c.description) LIKE :pattern ESCAPE '!') "
        + "ORDER BY c.name")
    List<Category> searchVisible(@org.springframework.data.repository.query.Param("pattern") String pattern,
                                 org.springframework.data.domain.Pageable pageable);
    List<Category> findByArchivedFalse();
}
