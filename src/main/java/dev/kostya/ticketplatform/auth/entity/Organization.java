package dev.kostya.ticketplatform.auth.entity;

import dev.kostya.ticketplatform.common.entity.IdentifiableAndNamed;
import dev.kostya.ticketplatform.common.entity.SoftDeletableEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "organizations")
@Getter
@Setter
@NoArgsConstructor
public class Organization extends SoftDeletableEntity implements IdentifiableAndNamed {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "organization_seq")
    @SequenceGenerator(
            name = "organization_seq",
            sequenceName = "organization_seq",
            allocationSize = 1
    )
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(columnDefinition = "TEXT")
    private String description;
}
