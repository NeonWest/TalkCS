package com.talkcs.backend.repository;
import com.talkcs.backend.model.Vote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Collection;
import java.util.Optional;

public interface VoteRepository extends JpaRepository<Vote, Long> {
    Optional<Vote> findByVoterIdAndPostId(Long voterId, Long postId);
    Optional<Vote> findByVoterIdAndCommentId(Long voterId, Long commentId);
    Optional<Vote> findByVoterIdAndResourceId(Long voterId, Long resourceId);
    int countByPostIdAndValue(Long postId, int value);
    int countByCommentIdAndValue(Long commentId, int value);
    int countByResourceIdAndValue(Long resourceId, int value);

    // Explicit cleanup for databases whose FKs predate @OnDelete(CASCADE).
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM Vote v WHERE v.post.id = :postId")
    int deleteByPostId(@Param("postId") Long postId);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM Vote v WHERE v.comment.id IN :commentIds")
    int deleteByCommentIdIn(@Param("commentIds") Collection<Long> commentIds);
}
