package com.halcyon.platform.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.model.GuardrailTrigger;
import com.halcyon.platform.experiment.domain.repository.ExperimentRepository;
import com.halcyon.platform.experiment.domain.repository.GuardrailTriggerRepository;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.domain.model.FeatureFlag.ValueType;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.domain.model.User.Role;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.UserService;
import com.halcyon.platform.learning.domain.model.ExperimentLearning;
import com.halcyon.platform.learning.domain.model.LearningChangeLog;
import com.halcyon.platform.learning.domain.repository.ExperimentLearningRepository;
import com.halcyon.platform.learning.domain.repository.LearningChangeLogRepository;
import com.halcyon.platform.learning.dto.request.CreateLearningRequest;
import com.halcyon.platform.learning.dto.request.UpdateLearningRequest;
import com.halcyon.platform.learning.dto.response.LearningResponse;
import com.halcyon.platform.learning.dto.response.SimilarLearningResponse;
import com.halcyon.platform.learning.enums.LearningResult;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("LearningService")
class LearningServiceTest {

    private ExperimentLearningRepository learningRepository;
    private LearningChangeLogRepository changeLogRepository;
    private ExperimentRepository experimentRepository;
    private GuardrailTriggerRepository guardrailTriggerRepository;
    private UserService userService;
    private LearningService learningService;

    private UUID experimentId;
    private UUID userId;
    private UserPrincipal principal;
    private User user;
    private Experiment experiment;
    private FeatureFlag flag;

    @BeforeEach
    void setUp() {
        learningRepository = mock(ExperimentLearningRepository.class);
        changeLogRepository = mock(LearningChangeLogRepository.class);
        experimentRepository = mock(ExperimentRepository.class);
        guardrailTriggerRepository = mock(GuardrailTriggerRepository.class);
        userService = mock(UserService.class);

        learningService = new LearningService(
                learningRepository,
                changeLogRepository,
                experimentRepository,
                guardrailTriggerRepository,
                userService,
                new ObjectMapper());

        experimentId = UUID.randomUUID();
        userId = UUID.randomUUID();
        principal = new UserPrincipal(userId, "test@test.com", Role.EXPERIMENTER);

        flag = FeatureFlag.builder()
                .key("btn_color")
                .valueType(ValueType.STRING)
                .defaultValue("green")
                .build();

        experiment = Experiment.builder()
                .id(experimentId)
                .featureFlag(flag)
                .name("Button color test")
                .salt("abc123")
                .build();

        user = User.builder()
                .id(userId)
                .email("test@test.com")
                .build();

        when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(experiment));
        when(userService.findById(userId)).thenReturn(user);
        when(guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(any())).thenReturn(List.of());
        when(changeLogRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(learningRepository.findSimilarByTags(any())).thenReturn(List.of());
        when(learningRepository.findSimilarByGuardrailMetric(any())).thenReturn(List.of());
        when(learningRepository.findSimilarByVariantCount(any(), anyLong())).thenReturn(List.of());
    }

    private ExperimentLearning buildLearning() {
        return ExperimentLearning.builder()
                .id(UUID.randomUUID())
                .experimentId(experimentId)
                .hypothesis("Users prefer blue")
                .mainMetricKey("click_rate")
                .result(LearningResult.ROLLOUT)
                .isComplete(false)
                .createdBy(user)
                .updatedBy(user)
                .createdAt(Instant.now())
                .build();
    }

    @Nested
    @DisplayName("create()")
    class Create {

        @Test
        @DisplayName("creates learning when none exists")
        void createsSuccessfully() {
            when(learningRepository.existsByExperimentId(experimentId)).thenReturn(false);
            when(learningRepository.save(any())).thenAnswer(inv -> {
                ExperimentLearning l = inv.getArgument(0);
                l = ExperimentLearning.builder()
                        .id(UUID.randomUUID())
                        .experimentId(l.getExperimentId())
                        .hypothesis(l.getHypothesis())
                        .mainMetricKey(l.getMainMetricKey())
                        .result(l.getResult())
                        .isComplete(l.getIsComplete())
                        .createdBy(user)
                        .updatedBy(user)
                        .createdAt(Instant.now())
                        .build();
                return l;
            });

            CreateLearningRequest request = new CreateLearningRequest();
            request.setHypothesis("Users prefer blue");
            request.setMainMetricKey("click_rate");
            request.setResult("ROLLOUT");

            LearningResponse response = learningService.create(experimentId, request, principal);

            assertThat(response).isNotNull();
            assertThat(response.experimentId()).isEqualTo(experimentId);
            assertThat(response.flagKey()).isEqualTo("btn_color");
            assertThat(response.experimentName()).isEqualTo("Button color test");
            assertThat(response.hypothesis()).isEqualTo("Users prefer blue");
            assertThat(response.result()).isEqualTo("ROLLOUT");
            verify(changeLogRepository).save(any(LearningChangeLog.class));
        }

        @Test
        @DisplayName("throws ConflictException when learning already exists")
        void throwsWhenAlreadyExists() {
            when(learningRepository.existsByExperimentId(experimentId)).thenReturn(true);

            assertThatThrownBy(() -> learningService.create(experimentId, new CreateLearningRequest(), principal))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("throws NotFoundException when experiment not found")
        void throwsWhenExperimentNotFound() {
            when(learningRepository.existsByExperimentId(experimentId)).thenReturn(false);
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> learningService.create(experimentId, new CreateLearningRequest(), principal))
                    .isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    @DisplayName("update()")
    class Update {

        @Test
        @DisplayName("updates existing learning fields")
        void updatesSuccessfully() {
            ExperimentLearning existing = buildLearning();
            when(learningRepository.findByExperimentId(experimentId)).thenReturn(Optional.of(existing));
            when(learningRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            UpdateLearningRequest request = new UpdateLearningRequest();
            request.setNotes("Users clicked more in blue variant");
            request.setIsComplete(true);

            LearningResponse response = learningService.update(experimentId, request, principal);

            assertThat(response.notes()).isEqualTo("Users clicked more in blue variant");
            assertThat(response.isComplete()).isTrue();
            verify(changeLogRepository).save(any(LearningChangeLog.class));
        }

        @Test
        @DisplayName("throws NotFoundException when learning not found")
        void throwsWhenNotFound() {
            when(learningRepository.findByExperimentId(experimentId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> learningService.update(experimentId, new UpdateLearningRequest(), principal))
                    .isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    @DisplayName("getByExperimentId()")
    class Get {

        @Test
        @DisplayName("returns learning response")
        void returnsResponse() {
            ExperimentLearning existing = buildLearning();
            when(learningRepository.findByExperimentId(experimentId)).thenReturn(Optional.of(existing));

            LearningResponse response = learningService.getByExperimentId(experimentId);

            assertThat(response.experimentId()).isEqualTo(experimentId);
            assertThat(response.hypothesis()).isEqualTo("Users prefer blue");
        }

        @Test
        @DisplayName("throws NotFoundException when not found")
        void throwsWhenNotFound() {
            when(learningRepository.findByExperimentId(experimentId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> learningService.getByExperimentId(experimentId))
                    .isInstanceOf(NotFoundException.class);
        }
    }

    @Nested
    @DisplayName("search()")
    class Search {

        @Test
        @DisplayName("returns matching learnings with flagKey and experimentName")
        void returnsResults() {
            ExperimentLearning learning = buildLearning();
            when(learningRepository.search(any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(List.of(learning));

            List<LearningResponse> results = learningService.search("blue", null, null, null, null, null, null);

            assertThat(results).hasSize(1);
            assertThat(results.getFirst().hypothesis()).isEqualTo("Users prefer blue");
            assertThat(results.getFirst().flagKey()).isEqualTo("btn_color");
            assertThat(results.getFirst().experimentName()).isEqualTo("Button color test");
        }

        @Test
        @DisplayName("returns empty list when no match")
        void returnsEmptyWhenNoMatch() {
            when(learningRepository.search(any(), any(), any(), any(), any(), any(), any()))
                    .thenReturn(List.of());

            List<LearningResponse> results = learningService.search("xyz", null, null, null, null, null, null);

            assertThat(results).isEmpty();
        }
    }

    @Nested
    @DisplayName("findSimilar()")
    class FindSimilar {

        @Test
        @DisplayName("returns similar learnings by flag key")
        void returnsSimilarByFlagKey() {
            UUID otherId = UUID.randomUUID();
            Experiment otherExp = Experiment.builder()
                    .id(otherId)
                    .featureFlag(flag)
                    .name("Old button test")
                    .salt("xyz")
                    .build();

            ExperimentLearning similar = ExperimentLearning.builder()
                    .id(UUID.randomUUID())
                    .experimentId(otherId)
                    .result(LearningResult.ROLLBACK)
                    .isComplete(true)
                    .createdBy(user)
                    .updatedBy(user)
                    .build();

            when(learningRepository.findSimilarByFlagKey(experimentId, "btn_color"))
                    .thenReturn(List.of(similar));
            when(learningRepository.findByExperimentId(experimentId)).thenReturn(Optional.empty());
            when(experimentRepository.findById(otherId)).thenReturn(Optional.of(otherExp));

            List<SimilarLearningResponse> results = learningService.findSimilar(experimentId);

            assertThat(results).hasSize(1);
            assertThat(results.getFirst().result()).isEqualTo("ROLLBACK");
            assertThat(results.getFirst().similarityReason()).contains("same flag key");
        }

        @Test
        @DisplayName("returns empty list when no similar experiments")
        void returnsEmptyWhenNone() {
            when(learningRepository.findSimilarByFlagKey(any(), any())).thenReturn(List.of());
            when(learningRepository.findByExperimentId(experimentId)).thenReturn(Optional.empty());

            List<SimilarLearningResponse> results = learningService.findSimilar(experimentId);

            assertThat(results).isEmpty();
        }

        @Test
        @DisplayName("returns similar learnings by overlapping tags")
        void returnsSimilarByTags() {
            UUID otherId = UUID.randomUUID();
            Experiment otherExp = Experiment.builder()
                    .id(otherId)
                    .featureFlag(flag)
                    .name("Old UI test")
                    .salt("xyz")
                    .build();

            ExperimentLearning currentLearning = buildLearning();
            currentLearning.setTags("[\"ui\",\"button\"]");

            ExperimentLearning similar = ExperimentLearning.builder()
                    .id(UUID.randomUUID())
                    .experimentId(otherId)
                    .result(LearningResult.NO_EFFECT)
                    .isComplete(true)
                    .createdBy(user)
                    .updatedBy(user)
                    .tags("[\"ui\",\"cta\"]")
                    .build();

            when(learningRepository.findByExperimentId(experimentId)).thenReturn(Optional.of(currentLearning));
            when(learningRepository.findSimilarByFlagKey(any(), any())).thenReturn(List.of());
            when(learningRepository.findSimilarByTags(experimentId)).thenReturn(List.of(similar));
            when(experimentRepository.findById(otherId)).thenReturn(Optional.of(otherExp));

            List<SimilarLearningResponse> results = learningService.findSimilar(experimentId);

            assertThat(results).hasSize(1);
            assertThat(results.getFirst().result()).isEqualTo("NO_EFFECT");
            assertThat(results.getFirst().similarityReason()).contains("same functional zone");
        }

        @Test
        @DisplayName("returns similar learnings by guardrail metric")
        void returnsSimilarByGuardrailMetric() {
            UUID otherId = UUID.randomUUID();
            Experiment otherExp = Experiment.builder()
                    .id(otherId)
                    .featureFlag(flag)
                    .name("Risk test")
                    .salt("risk")
                    .build();

            ExperimentLearning similar = ExperimentLearning.builder()
                    .id(UUID.randomUUID())
                    .experimentId(otherId)
                    .result(LearningResult.ROLLBACK)
                    .isComplete(true)
                    .createdBy(user)
                    .updatedBy(user)
                    .build();

            when(learningRepository.findByExperimentId(experimentId)).thenReturn(Optional.empty());
            when(learningRepository.findSimilarByFlagKey(any(), any())).thenReturn(List.of());
            when(learningRepository.findSimilarByGuardrailMetric(experimentId)).thenReturn(List.of(similar));
            when(experimentRepository.findById(otherId)).thenReturn(Optional.of(otherExp));

            List<SimilarLearningResponse> results = learningService.findSimilar(experimentId);

            assertThat(results).hasSize(1);
            assertThat(results.getFirst().similarityReason()).contains("same guardrail metric");
        }

        @Test
        @DisplayName("similar response includes tags and links from learning")
        void includesTagsAndLinksInResponse() {
            UUID otherId = UUID.randomUUID();
            Experiment otherExp = Experiment.builder()
                    .id(otherId)
                    .featureFlag(flag)
                    .name("Tagged test")
                    .salt("t")
                    .build();

            ExperimentLearning similar = ExperimentLearning.builder()
                    .id(UUID.randomUUID())
                    .experimentId(otherId)
                    .result(LearningResult.ROLLOUT)
                    .isComplete(true)
                    .createdBy(user)
                    .updatedBy(user)
                    .tags("[\"ui\",\"button\"]")
                    .links("[{\"label\":\"Report\",\"url\":\"https://example.com\"}]")
                    .build();

            when(learningRepository.findSimilarByFlagKey(experimentId, "btn_color"))
                    .thenReturn(List.of(similar));
            when(learningRepository.findByExperimentId(experimentId)).thenReturn(Optional.empty());
            when(experimentRepository.findById(otherId)).thenReturn(Optional.of(otherExp));

            List<SimilarLearningResponse> results = learningService.findSimilar(experimentId);

            assertThat(results.getFirst().tags()).isNotNull();
            assertThat(results.getFirst().links()).isNotNull();
        }

        @Test
        @DisplayName("includes guardrail trigger flag in response")
        void includesGuardrailTriggerFlag() {
            UUID otherId = UUID.randomUUID();
            Experiment otherExp = Experiment.builder()
                    .id(otherId)
                    .featureFlag(flag)
                    .name("Risky test")
                    .salt("risk123")
                    .build();

            ExperimentLearning similar = ExperimentLearning.builder()
                    .id(UUID.randomUUID())
                    .experimentId(otherId)
                    .result(LearningResult.ROLLBACK)
                    .isComplete(true)
                    .createdBy(user)
                    .updatedBy(user)
                    .build();

            GuardrailTrigger trigger = GuardrailTrigger.builder()
                    .id(UUID.randomUUID())
                    .experimentId(otherId)
                    .build();

            when(learningRepository.findSimilarByFlagKey(experimentId, "btn_color"))
                    .thenReturn(List.of(similar));
            when(learningRepository.findByExperimentId(experimentId)).thenReturn(Optional.empty());
            when(experimentRepository.findById(otherId)).thenReturn(Optional.of(otherExp));
            when(guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(otherId))
                    .thenReturn(List.of(trigger));

            List<SimilarLearningResponse> results = learningService.findSimilar(experimentId);

            assertThat(results.getFirst().hadGuardrailTriggers()).isTrue();
        }
    }
}
