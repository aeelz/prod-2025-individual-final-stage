package com.halcyon.platform.event.domain.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "event_audit_log")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "experiment_id")
    private UUID experimentId;

    @Column(name = "event_id")
    private UUID eventId;

    @Column(name = "event_type_key")
    private String eventTypeKey;

    @Column(name = "subject_id")
    private String subjectId;

    @Column(name = "outcome", nullable = false)
    private String outcome;

    @Column(name = "reason")
    private String reason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
