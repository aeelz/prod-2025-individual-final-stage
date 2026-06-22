package com.halcyon.platform.experiment.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.experiment.domain.model.*;
import com.halcyon.platform.experiment.dto.request.GuardrailRequest;
import com.halcyon.platform.experiment.dto.request.MetricRequest;
import com.halcyon.platform.experiment.dto.request.VariantRequest;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.service.ValueTypeValidator;
import com.halcyon.platform.iam.domain.model.User;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("ExperimentMapperImpl")
class ExperimentMapperTest {

    private ExperimentMapper mapper;
    private ValueTypeValidator validator;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        mapper = new ExperimentMapperImpl();
        validator = new ValueTypeValidator();
        objectMapper = new ObjectMapper();
    }

    @Nested
    @DisplayName("toVariant")
    class ToVariant {

        @Test
        @DisplayName("maps VariantRequest → Variant")
        void maps() {
            var request = new VariantRequest("control", "red", new BigDecimal("0.5"), true);
            Variant variant = mapper.toVariant(request);

            assertThat(variant.getKey()).isEqualTo("control");
            assertThat(variant.getWeight()).isEqualByComparingTo("0.5");
            assertThat(variant.isControl()).isTrue();
        }

        @Test
        @DisplayName("null → null")
        void nullInput() {
            assertThat(mapper.toVariant(null)).isNull();
        }

        @Test
        @DisplayName("null isControl → field not set")
        void nullIsControl() {
            var request = new VariantRequest("v1", "blue", new BigDecimal("0.5"), null);
            Variant variant = mapper.toVariant(request);

            assertThat(variant.isControl()).isFalse();
        }
    }

    @Nested
    @DisplayName("toMetric")
    class ToMetric {

        @Test
        @DisplayName("maps MetricRequest → ExperimentMetric")
        void maps() {
            var request = new MetricRequest("ctr", true);
            ExperimentMetric metric = mapper.toMetric(request);

            assertThat(metric.getKey()).isEqualTo("ctr");
            assertThat(metric.getIsPrimary()).isTrue();
        }

        @Test
        @DisplayName("null → null")
        void nullInput() {
            assertThat(mapper.toMetric(null)).isNull();
        }
    }

    @Nested
    @DisplayName("toGuardrail")
    class ToGuardrail {

        @Test
        @DisplayName("maps GuardrailRequest → Guardrail")
        void maps() {
            var request = new GuardrailRequest("error_rate", new BigDecimal("0.05"), 3600, "PAUSE");
            Guardrail guardrail = mapper.toGuardrail(request);

            assertThat(guardrail.getMetricKey()).isEqualTo("error_rate");
            assertThat(guardrail.getThreshold()).isEqualByComparingTo("0.05");
            assertThat(guardrail.getWindowSeconds()).isEqualTo(3600);
            assertThat(guardrail.getAction()).isEqualTo(Guardrail.Action.PAUSE);
        }

        @Test
        @DisplayName("null → null")
        void nullInput() {
            assertThat(mapper.toGuardrail(null)).isNull();
        }

        @Test
        @DisplayName("null action → no action mapped")
        void nullAction() {
            var request = new GuardrailRequest("error_rate", new BigDecimal("0.05"), 3600, null);
            Guardrail guardrail = mapper.toGuardrail(request);

            assertThat(guardrail.getAction()).isNull();
        }
    }

    @Nested
    @DisplayName("toExperimentResponse")
    class ToExperimentResponse {

        @Test
        @DisplayName("full experiment → response with all fields")
        void fullExperiment() {
            UUID expId = UUID.randomUUID();
            UUID ownerId = UUID.randomUUID();
            UUID variantId = UUID.randomUUID();
            Instant now = Instant.now();

            User owner = new User();
            owner.setId(ownerId);

            FeatureFlag flag = FeatureFlag.builder().key("btn_color").valueType(FeatureFlag.ValueType.STRING).build();

            Variant variant = Variant.builder()
                    .id(variantId).key("control").value("red")
                    .weight(new BigDecimal("0.5")).isControl(true).build();

            ExperimentMetric metric = ExperimentMetric.builder()
                    .key("ctr").isPrimary(true).build();

            Guardrail guardrail = Guardrail.builder()
                    .id(UUID.randomUUID()).metricKey("error_rate")
                    .threshold(new BigDecimal("0.05")).windowSeconds(3600)
                    .action(Guardrail.Action.PAUSE).build();

            User reviewer = new User();
            reviewer.setId(UUID.randomUUID());
            ExperimentReview review = ExperimentReview.builder()
                    .id(UUID.randomUUID()).reviewer(reviewer)
                    .decision(ExperimentReview.Decision.APPROVED)
                    .comment("LGTM").createdAt(now).build();

            Experiment experiment = Experiment.builder()
                    .id(expId).featureFlag(flag).name("Test Exp")
                    .description("desc").status(ExperimentStatus.RUNNING)
                    .conflictDomains(List.of("checkout"))
                    .priority(50)
                    .bid(BigDecimal.valueOf(100))
                    .version(2).trafficPercentage(new BigDecimal("0.8"))
                    .targetingRules("{\"country\":\"US\"}")
                    .outcome(Experiment.Outcome.ROLLOUT_WINNER)
                    .outcomeComment("winner").winnerVariantId(variantId)
                    .owner(owner).startedAt(now).completedAt(now)
                    .createdAt(now).updatedAt(now).salt("abc")
                    .variants(List.of(variant))
                    .metrics(List.of(metric))
                    .guardrails(List.of(guardrail))
                    .reviews(List.of(review))
                    .build();

            ExperimentResponse response = mapper.toExperimentResponse(
                    experiment, FeatureFlag.ValueType.STRING, validator, objectMapper);

            assertThat(response.id()).isEqualTo(expId);
            assertThat(response.flagKey()).isEqualTo("btn_color");
            assertThat(response.name()).isEqualTo("Test Exp");
            assertThat(response.status()).isEqualTo("RUNNING");
            assertThat(response.conflictDomains()).containsExactly("checkout");
            assertThat(response.priority()).isEqualTo(50);
            assertThat(response.bid()).isEqualByComparingTo("100");
            assertThat(response.outcome()).isEqualTo("ROLLOUT_WINNER");
            assertThat(response.ownerId()).isEqualTo(ownerId);
            assertThat(response.targetingRules()).isNotNull();
            assertThat(response.variants()).hasSize(1);
            assertThat(response.metrics()).hasSize(1);
            assertThat(response.guardrails()).hasSize(1);
            assertThat(response.reviews()).hasSize(1);
        }

        @Test
        @DisplayName("null experiment → null")
        void nullExperiment() {
            assertThat(mapper.toExperimentResponse(null, null, null, null)).isNull();
        }

        @Test
        @DisplayName("null outcome → null outcome string")
        void nullOutcome() {
            Experiment experiment = Experiment.builder()
                    .id(UUID.randomUUID())
                    .featureFlag(FeatureFlag.builder().key("k").build())
                    .name("Test").status(ExperimentStatus.DRAFT)
                    .owner(new User()).salt("s")
                    .build();

            ExperimentResponse response = mapper.toExperimentResponse(
                    experiment, FeatureFlag.ValueType.STRING, validator, objectMapper);

            assertThat(response.outcome()).isNull();
        }

        @Test
        @DisplayName("null featureFlag → null flagKey")
        void nullFeatureFlag() {
            Experiment experiment = Experiment.builder()
                    .id(UUID.randomUUID())
                    .name("Test").status(ExperimentStatus.DRAFT)
                    .owner(new User()).salt("s")
                    .build();

            ExperimentResponse response = mapper.toExperimentResponse(
                    experiment, FeatureFlag.ValueType.STRING, validator, objectMapper);

            assertThat(response.flagKey()).isNull();
        }

        @Test
        @DisplayName("null owner → null ownerId")
        void nullOwner() {
            Experiment experiment = Experiment.builder()
                    .id(UUID.randomUUID())
                    .featureFlag(FeatureFlag.builder().key("k").build())
                    .name("Test").status(ExperimentStatus.DRAFT)
                    .salt("s")
                    .build();

            ExperimentResponse response = mapper.toExperimentResponse(
                    experiment, FeatureFlag.ValueType.STRING, validator, objectMapper);

            assertThat(response.ownerId()).isNull();
        }

        @Test
        @DisplayName("blank targeting rules → null parsed")
        void blankTargetingRules() {
            Experiment experiment = Experiment.builder()
                    .id(UUID.randomUUID())
                    .featureFlag(FeatureFlag.builder().key("k").build())
                    .name("Test").status(ExperimentStatus.DRAFT)
                    .targetingRules("  ")
                    .owner(new User()).salt("s")
                    .build();

            ExperimentResponse response = mapper.toExperimentResponse(
                    experiment, FeatureFlag.ValueType.STRING, validator, objectMapper);

            assertThat(response.targetingRules()).isNull();
        }

        @Test
        @DisplayName("invalid JSON targeting rules → raw string")
        void invalidJsonTargetingRules() {
            Experiment experiment = Experiment.builder()
                    .id(UUID.randomUUID())
                    .featureFlag(FeatureFlag.builder().key("k").build())
                    .name("Test").status(ExperimentStatus.DRAFT)
                    .targetingRules("not-json{{{")
                    .owner(new User()).salt("s")
                    .build();

            ExperimentResponse response = mapper.toExperimentResponse(
                    experiment, FeatureFlag.ValueType.STRING, validator, objectMapper);

            assertThat(response.targetingRules()).isEqualTo("not-json{{{");
        }

        @Test
        @DisplayName("null variant list → null")
        void nullVariantList() {
            assertThat(mapper.toVariantResponseList(null, null, null)).isNull();
        }

        @Test
        @DisplayName("null metric list → null")
        void nullMetricList() {
            Experiment experiment = Experiment.builder()
                    .id(UUID.randomUUID())
                    .featureFlag(FeatureFlag.builder().key("k").build())
                    .name("Test").status(ExperimentStatus.DRAFT)
                    .owner(new User()).salt("s")
                    .build();
            experiment.setMetrics(null);
            experiment.setGuardrails(null);
            experiment.setReviews(null);
            experiment.setVariants(null);

            ExperimentResponse response = mapper.toExperimentResponse(
                    experiment, FeatureFlag.ValueType.STRING, validator, objectMapper);

            assertThat(response.metrics()).isNull();
            assertThat(response.guardrails()).isNull();
            assertThat(response.reviews()).isNull();
            assertThat(response.variants()).isNull();
        }
    }

    @Nested
    @DisplayName("toVariantResponse")
    class ToVariantResponse {

        @Test
        @DisplayName("maps variant with STRING type")
        void mapsString() {
            Variant variant = Variant.builder()
                    .id(UUID.randomUUID()).key("control").value("hello")
                    .weight(new BigDecimal("0.5")).isControl(true).build();

            var response = mapper.toVariantResponse(variant, FeatureFlag.ValueType.STRING, validator);

            assertThat(response.id()).isEqualTo(variant.getId());
            assertThat(response.value()).isEqualTo("hello");
            assertThat(response.weight()).isEqualByComparingTo("0.5");
        }

        @Test
        @DisplayName("null → null")
        void nullInput() {
            assertThat(mapper.toVariantResponse(null, null, null)).isNull();
        }
    }

    @Nested
    @DisplayName("toMetricResponse")
    class ToMetricResponse {

        @Test
        @DisplayName("maps ExperimentMetric → MetricResponse")
        void maps() {
            ExperimentMetric metric = ExperimentMetric.builder()
                    .key("revenue").isPrimary(false).build();

            var response = mapper.toMetricResponse(metric);

            assertThat(response.metricKey()).isEqualTo("revenue");
            assertThat(response.isPrimary()).isFalse();
        }

        @Test
        @DisplayName("null → null")
        void nullInput() {
            assertThat(mapper.toMetricResponse(null)).isNull();
        }
    }

    @Nested
    @DisplayName("toGuardrailResponse")
    class ToGuardrailResponse {

        @Test
        @DisplayName("maps Guardrail → GuardrailResponse")
        void maps() {
            UUID id = UUID.randomUUID();
            Guardrail guardrail = Guardrail.builder()
                    .id(id).metricKey("error_rate").threshold(new BigDecimal("0.05"))
                    .windowSeconds(3600).action(Guardrail.Action.ROLLBACK).build();

            var response = mapper.toGuardrailResponse(guardrail);

            assertThat(response.id()).isEqualTo(id);
            assertThat(response.metricKey()).isEqualTo("error_rate");
            assertThat(response.action()).isEqualTo("ROLLBACK");
        }

        @Test
        @DisplayName("null → null")
        void nullInput() {
            assertThat(mapper.toGuardrailResponse(null)).isNull();
        }
    }

    @Nested
    @DisplayName("toReviewResponse")
    class ToReviewResponse {

        @Test
        @DisplayName("maps ExperimentReview → ReviewResponse")
        void maps() {
            UUID reviewerId = UUID.randomUUID();
            User reviewer = new User();
            reviewer.setId(reviewerId);
            Instant now = Instant.now();

            ExperimentReview review = ExperimentReview.builder()
                    .id(UUID.randomUUID()).reviewer(reviewer)
                    .decision(ExperimentReview.Decision.CHANGES_REQUESTED)
                    .comment("needs fix").createdAt(now).build();

            var response = mapper.toReviewResponse(review);

            assertThat(response.reviewerId()).isEqualTo(reviewerId);
            assertThat(response.decision()).isEqualTo("CHANGES_REQUESTED");
            assertThat(response.comment()).isEqualTo("needs fix");
        }

        @Test
        @DisplayName("null → null")
        void nullInput() {
            assertThat(mapper.toReviewResponse(null)).isNull();
        }

        @Test
        @DisplayName("null reviewer → null reviewerId")
        void nullReviewer() {
            ExperimentReview review = ExperimentReview.builder()
                    .id(UUID.randomUUID())
                    .decision(ExperimentReview.Decision.APPROVED)
                    .comment("ok").createdAt(Instant.now()).build();

            var response = mapper.toReviewResponse(review);

            assertThat(response.reviewerId()).isNull();
        }
    }

    @Nested
    @DisplayName("parseJson")
    class ParseJson {

        @Test
        @DisplayName("valid JSON → parsed tree")
        void validJson() {
            Object result = mapper.parseJson("{\"key\":\"val\"}", objectMapper);
            assertThat(result).isNotNull();
            assertThat(result.toString()).contains("val");
        }

        @Test
        @DisplayName("null → null")
        void nullJson() {
            assertThat(mapper.parseJson(null, objectMapper)).isNull();
        }

        @Test
        @DisplayName("blank → null")
        void blankJson() {
            assertThat(mapper.parseJson("  ", objectMapper)).isNull();
        }

        @Test
        @DisplayName("invalid JSON → returns raw string")
        void invalidJson() {
            Object result = mapper.parseJson("{bad", objectMapper);
            assertThat(result).isEqualTo("{bad");
        }
    }
}
