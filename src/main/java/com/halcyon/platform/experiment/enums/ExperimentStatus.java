package com.halcyon.platform.experiment.enums;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum ExperimentStatus {

    DRAFT,
    IN_REVIEW,
    APPROVED,
    RUNNING,
    PAUSED,
    ROLLBACK,
    COMPLETED,
    ARCHIVED,
    REJECTED;

    private static final Map<ExperimentStatus, Set<ExperimentStatus>> TRANSITIONS = Map.of(
            DRAFT, EnumSet.of(IN_REVIEW),
            IN_REVIEW, EnumSet.of(APPROVED, DRAFT, REJECTED),
            APPROVED, EnumSet.of(RUNNING),
            RUNNING, EnumSet.of(PAUSED, ROLLBACK, COMPLETED),
            PAUSED, EnumSet.of(RUNNING, COMPLETED),
            ROLLBACK, EnumSet.of(COMPLETED),
            COMPLETED, EnumSet.of(ARCHIVED),
            ARCHIVED, EnumSet.noneOf(ExperimentStatus.class),
            REJECTED, EnumSet.of(DRAFT));

    public boolean canTransitionTo(ExperimentStatus target) {
        return TRANSITIONS.getOrDefault(this, EnumSet.noneOf(ExperimentStatus.class))
                .contains(target);
    }

    public boolean isFrozen() {
        return this == RUNNING || this == PAUSED || this == ROLLBACK || this == COMPLETED || this == ARCHIVED;
    }

    public boolean isActive() {
        return this == RUNNING || this == PAUSED || this == ROLLBACK;
    }

    public boolean isEditable() {
        return this == DRAFT || this == REJECTED;
    }
}
