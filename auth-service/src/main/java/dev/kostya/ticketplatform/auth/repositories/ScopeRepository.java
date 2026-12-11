package dev.kostya.ticketplatform.auth.repositories;

import dev.kostya.ticketplatform.auth.entity.Scope;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import dev.kostya.ticketplatform.common.security.AccessScope;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ScopeRepository extends JpaRepository<Scope, Long> {

    /**
     * Загружает только активные пропуска активных организаций — сразу в лёгкий DTO для Redis/Security
     */
    @Query("""
        SELECT new dev.kostya.ticketplatform.common.security.AccessScope(
            s.organization.id,
            s.venueId,
            s.scopedRole
        )
        FROM Scope s
        JOIN s.organization o
        WHERE s.user.id = :userId
          AND s.deletedAt IS NULL
          AND s.status = dev.kostya.ticketplatform.common.enums.EntityStatus.ACTIVE
          AND o.deletedAt IS NULL
          AND o.status = dev.kostya.ticketplatform.common.enums.EntityStatus.ACTIVE
        """)
    List<AccessScope> findActiveAccessScopesByUserId(@Param("userId") Long userId);

    /**
     * Загружает все активные пропуска пользователя вместе с организацией (для отображения в API)
      */
    @Query("""
        SELECT s FROM Scope s
        JOIN FETCH s.organization
        WHERE s.user.id = :userId AND s.deletedAt IS NULL
        ORDER BY s.organization.id, s.venueId NULLS FIRST
        """)
    List<Scope> findAllActiveByUserId(@Param("userId") Long userId);

    Optional<Scope> findByIdAndDeletedAtIsNull(Long id);

    @Query("""
        SELECT COUNT(s) > 0 FROM Scope s
        WHERE s.user.id = :userId
          AND s.organization.id = :organizationId
          AND s.venueId IS NULL
          AND s.scopedRole = :scopedRole
          AND s.deletedAt IS NULL
        """)
    boolean existsByUserIdAndOrganizationIdAndVenueIdIsNullAndScopedRoleAndDeletedAtIsNull(
            @Param("userId") Long userId,
            @Param("organizationId") Long organizationId,
            @Param("scopedRole") ScopedRole scopedRole
    );

    @Query("""
        SELECT COUNT(s) > 0 FROM Scope s
        WHERE s.user.id = :userId
          AND s.organization.id = :organizationId
          AND s.venueId = :venueId
          AND s.scopedRole = :scopedRole
          AND s.deletedAt IS NULL
        """)
    boolean existsByUserIdAndOrganizationIdAndVenueIdAndScopedRoleAndDeletedAtIsNull(
            @Param("userId") Long userId,
            @Param("organizationId") Long organizationId,
            @Param("venueId") Long venueId,
            @Param("scopedRole") ScopedRole scopedRole
    );

    @Query("""
        SELECT COUNT(s) > 0 FROM Scope s
        WHERE s.organization.id = :organizationId
          AND s.deletedAt IS NULL
        """)
    boolean existsByOrganizationIdAndDeletedAtIsNull(@Param("organizationId") Long organizationId);

    /**
     * Находит ID всех сотрудников организации, чтобы сбросить им кэш в Redis при блокировке/удалении орг.
     */
    @Query("""
        SELECT DISTINCT s.user.id FROM Scope s
        WHERE s.organization.id = :orgId AND s.deletedAt IS NULL
        """)
    List<Long> findDistinctActiveUserIdsByOrganizationId(@Param("orgId") Long orgId);

    /**
     * Находит ID всех сотрудников площадки, чтобы сбросить им кэш при удалении площадки
     */
    @Query("""
        SELECT DISTINCT s.user.id FROM Scope s
        WHERE s.venueId = :venueId AND s.deletedAt IS NULL
        """)
    List<Long> findDistinctActiveUserIdsByVenueId(@Param("venueId") Long venueId);

    /**
     * Находит ID пользователей, чьи пропуска были удалены конкретной операцией (нужно для сброса кэша при restore)
     */
    @Query("""
        SELECT DISTINCT s.user.id FROM Scope s
        WHERE s.deletionOperationId = :opId
        """)
    List<Long> findDistinctUserIdsByDeletionOperationId(@Param("opId") UUID opId);

    /**
     * Каскадно мягко удаляет активные пропуска при удалении организации
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Scope s
        SET s.deletedAt = :now, s.deletionOperationId = :opId, s.updatedAt = :now
        WHERE s.organization.id = :orgId AND s.deletedAt IS NULL
        """)
    int softDeleteActiveByOrganizationId(
            @Param("orgId") Long orgId, @Param("opId") UUID opId, @Param("now") Instant now
    );

    /**
     * Каскадно мягко удаляет активные пропуска при удалении площадки (по событию из infrastructure)
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Scope s
        SET s.deletedAt = :now, s.deletionOperationId = :opId, s.updatedAt = :now
        WHERE s.venueId = :venueId AND s.deletedAt IS NULL
        """)
    int softDeleteActiveByVenueId(
            @Param("venueId") Long venueId, @Param("opId") UUID opId, @Param("now") Instant now
    );

    /**
     * Каскадно мягко удаляет активные пропуска при удалении самого пользователя
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Scope s
        SET s.deletedAt = :now, s.deletionOperationId = :opId, s.updatedAt = :now
        WHERE s.user.id = :userId AND s.deletedAt IS NULL
        """)
    int softDeleteActiveByUserId(
            @Param("userId") Long userId, @Param("opId") UUID opId, @Param("now") Instant now
    );

    /**
     * Точечно восстанавливает только те пропуска, которые были удалены указанной операцией
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Scope s
        SET s.deletedAt = NULL, s.deletionOperationId = NULL, s.updatedAt = :now
        WHERE s.deletionOperationId = :opId
        """)
    int restoreByOperationId(@Param("opId") UUID opId, @Param("now") Instant now);

    @Query("""
    SELECT DISTINCT s.user.id FROM Scope s
    WHERE s.venueId = :venueId AND s.deletionOperationId = :opId
    """)
    List<Long> findDistinctUserIdsByVenueIdAndDeletionOperationId(
            @Param("venueId") Long venueId,
            @Param("opId") UUID opId
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
    UPDATE Scope s
    SET s.deletedAt = NULL, s.deletionOperationId = NULL, s.updatedAt = :now
    WHERE s.venueId = :venueId AND s.deletionOperationId = :opId
    """)
    int restoreByVenueIdAndOperationId(
            @Param("venueId") Long venueId,
            @Param("opId") UUID opId,
            @Param("now") Instant now
    );
}
