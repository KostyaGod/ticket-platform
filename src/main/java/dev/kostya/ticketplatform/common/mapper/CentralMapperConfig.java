package dev.kostya.ticketplatform.common.mapper;

import dev.kostya.ticketplatform.common.dto.base.EntityAuditMetadata;
import dev.kostya.ticketplatform.common.entity.BaseAuditEntity;
import dev.kostya.ticketplatform.common.entity.SoftDeletableEntity;
import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.entity.IdentifiableAndNamed;
import org.mapstruct.CollectionMappingStrategy;
import org.mapstruct.MapperConfig;
import org.mapstruct.ReportingPolicy;

@MapperConfig(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.IGNORE,
        collectionMappingStrategy = CollectionMappingStrategy.ADDER_PREFERRED
)
public interface CentralMapperConfig {

    default <T extends BaseAuditEntity> EntityAuditMetadata<T> mapAuditMetadata(T entity) {
        return entity != null ? new EntityAuditMetadata<>(entity) : null;
    }

    default <T extends SoftDeletableEntity> EntityMetadata<T> mapMetadata(T entity) {
        return entity != null ? new EntityMetadata<>(entity) : null;
    }

    default <T extends IdentifiableAndNamed> EntityReference<T> mapReference(T entity) {
        return entity != null ? new EntityReference<>(entity) : null;
    }
}
