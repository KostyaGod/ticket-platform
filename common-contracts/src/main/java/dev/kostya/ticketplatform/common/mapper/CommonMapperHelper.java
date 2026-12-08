package dev.kostya.ticketplatform.common.mapper;

import dev.kostya.ticketplatform.common.dto.base.EntityAuditMetadata;
import dev.kostya.ticketplatform.common.dto.base.EntityMetadata;
import dev.kostya.ticketplatform.common.dto.base.EntityReference;
import dev.kostya.ticketplatform.common.entity.BaseAuditEntity;
import dev.kostya.ticketplatform.common.entity.IdentifiableAndNamed;
import dev.kostya.ticketplatform.common.entity.SoftDeletableEntity;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnClass(name = "jakarta.persistence.Entity")
public class CommonMapperHelper {

    public <T extends BaseAuditEntity> EntityAuditMetadata<T> mapAuditMetadata(T entity) {
        return entity != null ? new EntityAuditMetadata<>(entity) : null;
    }

    public <T extends SoftDeletableEntity> EntityMetadata<T> mapMetadata(T entity) {
        return entity != null ? new EntityMetadata<>(entity) : null;
    }

    public <T extends IdentifiableAndNamed> EntityReference<T> mapReference(T entity) {
        return entity != null ? new EntityReference<>(entity) : null;
    }
}
