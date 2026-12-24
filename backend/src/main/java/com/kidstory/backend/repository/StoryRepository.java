package com.kidstory.backend.repository;

import com.kidstory.backend.entity.Story;
import com.kidstory.backend.entity.StoryEnums;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StoryRepository extends JpaRepository<Story, Long> {

    @EntityGraph(attributePaths = "child")
    Optional<Story> findByIdAndParentId(Long id, Long parentId);

    /** Kaydedilmiş masallar (V16): geçici masallar listelerde görünmez. */
    @EntityGraph(attributePaths = "child")
    List<Story> findByParentIdAndSavedAtIsNotNullOrderByCreatedAtDescIdDesc(Long parentId, Pageable page);

    @EntityGraph(attributePaths = "child")
    List<Story> findByParentIdAndChildIdAndSavedAtIsNotNullOrderByCreatedAtDescIdDesc(Long parentId, Long childId, Pageable page);

    @EntityGraph(attributePaths = "child")
    @Query("SELECT s FROM Story s WHERE s.parent.id = :parentId AND s.savedAt IS NOT NULL AND EXISTS "
            + "(SELECT 1 FROM StoryFavorite f WHERE f.story = s AND f.parent.id = :parentId) ORDER BY s.createdAt DESC, s.id DESC")
    List<Story> favorites(@Param("parentId") Long parentId, Pageable page);

    @EntityGraph(attributePaths = "child")
    Optional<Story> findByParentIdAndRequestKey(Long parentId, String requestKey);

    /** Onay ile resim üretimi aynı anda yürürse biri diğerini beklesin. İşlemde masal ilk kez bununla okunmalıdır. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Story s WHERE s.id = :id")
    Optional<Story> lock(@Param("id") Long id);

    /** "Son üretilen": süresi dolmamış en yeni geçici masal. */
    @EntityGraph(attributePaths = "child")
    Optional<Story> findFirstByParentIdAndSavedAtIsNullAndCreatedAtAfterOrderByCreatedAtDesc(Long parentId, java.time.Instant after);

    @EntityGraph(attributePaths = "child")
    Optional<Story> findFirstByParentIdAndChildIdAndSavedAtIsNullAndCreatedAtAfterOrderByCreatedAtDesc(Long parentId, Long childId, java.time.Instant after);

    /** Başlık benzersizliği için ebeveynin diğer masallarının başlıkları. */
    @Query("SELECT s.title FROM Story s WHERE s.parent.id = :parentId AND s.id <> :storyId")
    List<String> otherTitles(@Param("parentId") Long parentId,
                             @Param("storyId") Long storyId);

    boolean existsByChildIdAndStatusIn(Long childId, java.util.Collection<StoryEnums.Status> statuses);

    long countByModerationStatus(StoryEnums.ModerationStatus status);
}
