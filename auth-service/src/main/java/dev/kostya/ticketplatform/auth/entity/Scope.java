package dev.kostya.ticketplatform.auth.entity;

import dev.kostya.ticketplatform.common.entity.SoftDeletableEntity;
import dev.kostya.ticketplatform.common.enums.ScopedRole;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "user_scopes")
@Getter
@Setter
@NoArgsConstructor
public class Scope extends SoftDeletableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "user_scope_seq")
    @SequenceGenerator(
            name = "user_scope_seq",
            sequenceName = "user_scope_seq",
            allocationSize = 1
    )
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false)
    private Organization organization;

    /**
     * {@code null} — доступ ко всей организации (например, MANAGER).
     * Конкретный ID — доступ ограничен указанной площадкой внутри организации (например, CASHIER).
     */
    @Column(name = "venue_id")
    private Long venueId;

    @Enumerated(EnumType.STRING)
    @Column(name = "scoped_role",  nullable = false, length = 50)
    private ScopedRole scopedRole;

    public Long getOrganizationId() {
        return organization.getId();
    }

    public Long getUserId() {
        return user.getId();
    }
}
