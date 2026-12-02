package dev.kostya.ticketplatform.infrastructure.repositories;

import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.infrastructure.entity.City;
import dev.kostya.ticketplatform.infrastructure.integration.dto.CitySyncDto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface CityRepository
        extends JpaRepository<City,Long>,
        JpaSpecificationExecutor<City> {

    @Query("""
        SELECT new dev.kostya.ticketplatform.infrastructure.integration.dto.CitySyncDto(
                c.id,
                c.name
        )
        FROM City c
        WHERE c.deletedAt IS NULL
        ORDER BY c.id
        """)
    Page<CitySyncDto> findAllForSync(Pageable pageable);

    Optional<City> findByIdAndDeletedAtIsNull(Long id);

    Page<EntityReference<City>> findByNameContainingIgnoreCaseAndDeletedAtIsNull(
            String name,
            Pageable pageable
    );
}
