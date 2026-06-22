package com.halcyon.platform.decide.domain.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "decisions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Decision {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "subject_id", nullable = false)
    private String subjectId;

    @Column(name = "flag_key", nullable = false)
    private String flagKey;

    @Column(name = "experiment_id")
    private UUID experimentId;

    @Column(name = "variant_id")
    private UUID variantId;

    @Column(name = "variant_key")
    private String variantKey;

    @Column(name = "value", nullable = false)
    private String value;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false)
    private Reason reason;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "metadata", columnDefinition = "jsonb")
    private String metadata;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    public enum Reason {

        DEFAULT,
        EXPERIMENT,
        TRAFFIC_EXCLUDED,
        COOLDOWN,
        MAX_EXPERIMENTS,
        ROLLBACK,
        DOMAIN_CONFLICT
    }
}
