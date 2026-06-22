package com.halcyon.platform.experiment.domain.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "guardrail_triggers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GuardrailTrigger {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "experiment_id", nullable = false)
    private UUID experimentId;

    @Column(name = "guardrail_id")
    private UUID guardrailId;

    @Column(name = "metric_key", nullable = false)
    private String metricKey;

    @Column(name = "threshold", nullable = false)
    private BigDecimal threshold;

    @Column(name = "window_seconds", nullable = false)
    private Integer windowSeconds;

    @Column(name = "actual_value", nullable = false)
    private BigDecimal actualValue;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false)
    private Guardrail.Action action;

    @CreationTimestamp
    @Column(name = "triggered_at", nullable = false, updatable = false)
    private Instant triggeredAt;
}
