package com.halcyon.platform.experiment.domain.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "approver_groups")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ApproverGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "experimenter_id", nullable = false, unique = true)
    private UUID experimenterId;

    @Column(name = "min_approvals", nullable = false)
    private Integer minApprovals;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(
            name = "approver_group_members",
            joinColumns = @JoinColumn(name = "group_id"))
    @Column(name = "approver_id")
    @Builder.Default
    private Set<UUID> approverIds = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
