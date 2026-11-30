package com.talkcs.backend.repository;

import com.talkcs.backend.model.CategoryReputation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import java.util.Optional;

public interface CategoryReputationRepository extends JpaRepository<CategoryReputation, Long> {
    Optional<CategoryReputation> findByUserIdAndCategoryId(Long userId, Long categoryId);
    List<CategoryReputation> findByUserId(Long userId);

    // Returns the number of rows changed; 0 means the row does not exist yet.
    @Modifying(flushAutomatically = true)
    @Query("UPDATE CategoryReputation cr SET cr.reputation = cr.reputation + :delta WHERE cr.user.id = :userId AND cr.category.id = :categoryId")
    int adjustReputation(@Param("userId") Long userId, @Param("categoryId") Long categoryId, @Param("delta") int delta);
}
