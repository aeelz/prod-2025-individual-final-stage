package com.halcyon.platform.decide.domain.model;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

@Entity
@Table(name = "subject_participations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@IdClass(SubjectParticipation.SubjectParticipationId.class)
public class SubjectParticipation {

    @Id
    @Column(name = "subject_id", nullable = false)
    private String subjectId;

    @Id
    @Column(name = "experiment_id", nullable = false)
    private UUID experimentId;

    @Column(name = "variant_id", nullable = false)
    private UUID variantId;

    @Column(name = "assigned_at", nullable = false)
    @Builder.Default
    private Instant assignedAt = Instant.now();

    @Column(name = "released_at")
    private Instant releasedAt;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class SubjectParticipationId implements Serializable {

        private String subjectId;
        private UUID experimentId;
    }
}
