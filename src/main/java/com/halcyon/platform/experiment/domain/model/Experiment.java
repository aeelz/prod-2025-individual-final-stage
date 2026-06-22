package com.halcyon.platform.experiment.domain.model;

import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.iam.domain.model.User;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "experiments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Experiment {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "flag_key", referencedColumnName = "flag_key", nullable = false)
    private FeatureFlag featureFlag;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private ExperimentStatus status = ExperimentStatus.DRAFT;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "conflict_domains", columnDefinition = "jsonb")
    @Builder.Default
    private List<String> conflictDomains = new ArrayList<>();

    @Column(name = "priority", nullable = false)
    @Builder.Default
    private Integer priority = 0;

    @Column(name = "bid", nullable = false, precision = 15, scale = 4)
    @Builder.Default
    private BigDecimal bid = BigDecimal.ZERO;

    @Column(name = "version", nullable = false)
    @Builder.Default
    private Integer version = 1;

    @Column(name = "traffic_percentage", nullable = false, precision = 5, scale = 4)
    private BigDecimal trafficPercentage;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "targeting_rules", columnDefinition = "jsonb")
    private String targetingRules;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome")
    private Outcome outcome;

    @Column(name = "outcome_comment")
    private String outcomeComment;

    @Column(name = "winner_variant_id")
    private UUID winnerVariantId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "salt", nullable = false)
    private String salt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "experiment", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Variant> variants = new ArrayList<>();

    @OneToMany(mappedBy = "experiment", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<ExperimentMetric> metrics = new ArrayList<>();

    @OneToMany(mappedBy = "experiment", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    private List<Guardrail> guardrails = new ArrayList<>();

    @OneToMany(mappedBy = "experiment", fetch = FetchType.LAZY)
    @Builder.Default
    private List<ExperimentReview> reviews = new ArrayList<>();

    public void addVariant(Variant variant) {
        variant.setExperiment(this);
        this.variants.add(variant);
    }

    public void addMetric(ExperimentMetric metric) {
        metric.setExperiment(this);
        this.metrics.add(metric);
    }

    public void addGuardrail(Guardrail guardrail) {
        guardrail.setExperiment(this);
        this.guardrails.add(guardrail);
    }

    public enum Outcome {
        ROLLOUT_WINNER,
        ROLLBACK,
        NO_EFFECT
    }
}
