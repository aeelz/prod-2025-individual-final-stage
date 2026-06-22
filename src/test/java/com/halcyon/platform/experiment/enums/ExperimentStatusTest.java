package com.halcyon.platform.experiment.enums;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("ExperimentStatus — машина состояний")
class ExperimentStatusTest {

    @Nested
    @DisplayName("canTransitionTo — допустимые переходы")
    class ValidTransitions {

        @Test
        void draft_to_inReview() {
            assertThat(ExperimentStatus.DRAFT.canTransitionTo(ExperimentStatus.IN_REVIEW)).isTrue();
        }

        @Test
        void inReview_to_approved() {
            assertThat(ExperimentStatus.IN_REVIEW.canTransitionTo(ExperimentStatus.APPROVED)).isTrue();
        }

        @Test
        void inReview_to_draft_changesRequested() {
            assertThat(ExperimentStatus.IN_REVIEW.canTransitionTo(ExperimentStatus.DRAFT)).isTrue();
        }

        @Test
        void inReview_to_rejected() {
            assertThat(ExperimentStatus.IN_REVIEW.canTransitionTo(ExperimentStatus.REJECTED)).isTrue();
        }

        @Test
        void approved_to_running() {
            assertThat(ExperimentStatus.APPROVED.canTransitionTo(ExperimentStatus.RUNNING)).isTrue();
        }

        @Test
        void running_to_paused() {
            assertThat(ExperimentStatus.RUNNING.canTransitionTo(ExperimentStatus.PAUSED)).isTrue();
        }

        @Test
        void running_to_rollback() {
            assertThat(ExperimentStatus.RUNNING.canTransitionTo(ExperimentStatus.ROLLBACK)).isTrue();
        }

        @Test
        void running_to_completed() {
            assertThat(ExperimentStatus.RUNNING.canTransitionTo(ExperimentStatus.COMPLETED)).isTrue();
        }

        @Test
        void paused_to_running_resume() {
            assertThat(ExperimentStatus.PAUSED.canTransitionTo(ExperimentStatus.RUNNING)).isTrue();
        }

        @Test
        void paused_to_completed() {
            assertThat(ExperimentStatus.PAUSED.canTransitionTo(ExperimentStatus.COMPLETED)).isTrue();
        }

        @Test
        void rollback_to_completed() {
            assertThat(ExperimentStatus.ROLLBACK.canTransitionTo(ExperimentStatus.COMPLETED)).isTrue();
        }

        @Test
        void completed_to_archived() {
            assertThat(ExperimentStatus.COMPLETED.canTransitionTo(ExperimentStatus.ARCHIVED)).isTrue();
        }

        @Test
        void rejected_to_draft_rework() {
            assertThat(ExperimentStatus.REJECTED.canTransitionTo(ExperimentStatus.DRAFT)).isTrue();
        }
    }

    @Nested
    @DisplayName("canTransitionTo — недопустимые переходы")
    class InvalidTransitions {

        @Test
        void draft_cannot_go_to_running_directly() {
            assertThat(ExperimentStatus.DRAFT.canTransitionTo(ExperimentStatus.RUNNING)).isFalse();
        }

        @Test
        void draft_cannot_go_to_approved() {
            assertThat(ExperimentStatus.DRAFT.canTransitionTo(ExperimentStatus.APPROVED)).isFalse();
        }

        @Test
        void approved_cannot_go_to_draft() {
            assertThat(ExperimentStatus.APPROVED.canTransitionTo(ExperimentStatus.DRAFT)).isFalse();
        }

        @Test
        void running_cannot_go_to_draft() {
            assertThat(ExperimentStatus.RUNNING.canTransitionTo(ExperimentStatus.DRAFT)).isFalse();
        }

        @Test
        void running_cannot_go_to_archived_directly() {
            assertThat(ExperimentStatus.RUNNING.canTransitionTo(ExperimentStatus.ARCHIVED)).isFalse();
        }

        @Test
        void rollback_cannot_go_to_running() {
            assertThat(ExperimentStatus.ROLLBACK.canTransitionTo(ExperimentStatus.RUNNING)).isFalse();
        }

        @Test
        void rollback_cannot_go_to_paused() {
            assertThat(ExperimentStatus.ROLLBACK.canTransitionTo(ExperimentStatus.PAUSED)).isFalse();
        }

        @Test
        void completed_cannot_go_to_running() {
            assertThat(ExperimentStatus.COMPLETED.canTransitionTo(ExperimentStatus.RUNNING)).isFalse();
        }

        @Test
        void archived_has_no_transitions() {
            for (ExperimentStatus target : ExperimentStatus.values()) {
                assertThat(ExperimentStatus.ARCHIVED.canTransitionTo(target))
                        .as("ARCHIVED → %s должен быть запрещён", target)
                        .isFalse();
            }
        }

        @Test
        void rejected_cannot_go_to_running() {
            assertThat(ExperimentStatus.REJECTED.canTransitionTo(ExperimentStatus.RUNNING)).isFalse();
        }
    }

    @Nested
    @DisplayName("isFrozen — запрет редактирования")
    class FrozenCheck {

        @ParameterizedTest
        @EnumSource(value = ExperimentStatus.class,
                names = { "RUNNING", "PAUSED", "ROLLBACK", "COMPLETED", "ARCHIVED" })
        void frozenStatuses(ExperimentStatus status) {
            assertThat(status.isFrozen()).isTrue();
        }

        @ParameterizedTest
        @EnumSource(value = ExperimentStatus.class,
                names = { "DRAFT", "IN_REVIEW", "APPROVED", "REJECTED" })
        void notFrozenStatuses(ExperimentStatus status) {
            assertThat(status.isFrozen()).isFalse();
        }
    }

    @Nested
    @DisplayName("isActive — участие в Decision API")
    class ActiveCheck {

        @ParameterizedTest
        @EnumSource(value = ExperimentStatus.class, names = { "RUNNING", "PAUSED", "ROLLBACK" })
        void activeStatuses(ExperimentStatus status) {
            assertThat(status.isActive()).isTrue();
        }

        @ParameterizedTest
        @EnumSource(value = ExperimentStatus.class,
                names = { "DRAFT", "IN_REVIEW", "APPROVED", "COMPLETED", "ARCHIVED", "REJECTED" })
        void notActiveStatuses(ExperimentStatus status) {
            assertThat(status.isActive()).isFalse();
        }
    }

    @Nested
    @DisplayName("isEditable — разрешение на изменение полей")
    class EditableCheck {

        @ParameterizedTest
        @EnumSource(value = ExperimentStatus.class, names = { "DRAFT", "REJECTED" })
        void editableStatuses(ExperimentStatus status) {
            assertThat(status.isEditable()).isTrue();
        }

        @ParameterizedTest
        @EnumSource(value = ExperimentStatus.class,
                names = { "IN_REVIEW", "APPROVED", "RUNNING", "PAUSED", "ROLLBACK", "COMPLETED", "ARCHIVED" })
        void notEditableStatuses(ExperimentStatus status) {
            assertThat(status.isEditable()).isFalse();
        }
    }
}
