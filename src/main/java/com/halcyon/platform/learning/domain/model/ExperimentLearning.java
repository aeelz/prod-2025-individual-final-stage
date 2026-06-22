package com.halcyon.platform.learning.domain.model;

import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.learning.enums.LearningResult;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "experiment_learnings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ExperimentLearning {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "experiment_id", nullable = false, unique = true)
    private UUID experimentId;

    @Column(name = "hypothesis")
    private String hypothesis;

    @Column(name = "main_metric_key")
    private String mainMetricKey;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "guardrails_summary", columnDefinition = "jsonb")
    private String guardrailsSummary;

    @Enumerated(EnumType.STRING)
    @Column(name = "result")
    private LearningResult result;

    @Column(name = "outcome_summary")
    private String outcomeSummary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "tags", columnDefinition = "jsonb")
    private String tags;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "links", columnDefinition = "jsonb")
    private String links;

    @Column(name = "notes")
    private String notes;

    @Column(name = "is_complete", nullable = false)
    @Builder.Default
    private Boolean isComplete = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", nullable = false)
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by", nullable = false)
    private User updatedBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }
}
