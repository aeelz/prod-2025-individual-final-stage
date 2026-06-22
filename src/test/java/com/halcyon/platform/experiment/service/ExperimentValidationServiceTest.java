package com.halcyon.platform.experiment.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.experiment.domain.model.Variant;
import com.halcyon.platform.experiment.dto.request.GuardrailRequest;
import com.halcyon.platform.experiment.dto.request.MetricRequest;
import com.halcyon.platform.experiment.dto.request.VariantRequest;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.service.ValueTypeValidator;
import com.halcyon.platform.metric.domain.repository.MetricDefinitionRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("ExperimentValidationService")
class ExperimentValidationServiceTest {

    private ValueTypeValidator valueTypeValidator;
    private MetricDefinitionRepository metricRepository;
    private ExperimentValidationService service;

    @BeforeEach
    void setUp() {
        valueTypeValidator = mock(ValueTypeValidator.class);
        metricRepository = mock(MetricDefinitionRepository.class);
        service = new ExperimentValidationService(valueTypeValidator, metricRepository);
    }

    private static VariantRequest variant(String key, double weight, boolean isControl) {
        return new VariantRequest(key, "val", BigDecimal.valueOf(weight), isControl);
    }

    private static MetricRequest metric(String key, boolean isPrimary) {
        return new MetricRequest(key, isPrimary);
    }

    @Nested
    @DisplayName("validateVariants")
    class ValidateVariants {

        @Test
        @DisplayName("null список → INVALID_VARIANTS")
        void nullList_throws() {
            assertThatThrownBy(
                    () -> service.validateVariants(null, BigDecimal.ONE, FeatureFlag.ValueType.BOOLEAN))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_VARIANTS);
        }

        @Test
        @DisplayName("пустой список → INVALID_VARIANTS")
        void emptyList_throws() {
            assertThatThrownBy(
                    () -> service.validateVariants(List.of(), BigDecimal.ONE, FeatureFlag.ValueType.BOOLEAN))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_VARIANTS);
        }

        @Test
        @DisplayName("дублирующиеся ключи вариантов → INVALID_VARIANTS")
        void duplicateKeys_throws() {
            List<VariantRequest> variants = List.of(
                    variant("control", 0.5, true),
                    variant("control", 0.5, false));

            assertThatThrownBy(
                    () -> service.validateVariants(variants, BigDecimal.ONE, FeatureFlag.ValueType.BOOLEAN))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_VARIANTS);
        }

        @Test
        @DisplayName("ни один вариант не контрольный → INVALID_VARIANTS")
        void noControlVariant_throws() {
            List<VariantRequest> variants = List.of(
                    variant("a", 0.5, false),
                    variant("b", 0.5, false));

            assertThatThrownBy(
                    () -> service.validateVariants(variants, BigDecimal.ONE, FeatureFlag.ValueType.BOOLEAN))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_VARIANTS);
        }

        @Test
        @DisplayName("два контрольных варианта → INVALID_VARIANTS")
        void twoControlVariants_throws() {
            List<VariantRequest> variants = List.of(
                    variant("a", 0.5, true),
                    variant("b", 0.5, true));

            assertThatThrownBy(
                    () -> service.validateVariants(variants, BigDecimal.ONE, FeatureFlag.ValueType.BOOLEAN))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_VARIANTS);
        }

        @Test
        @DisplayName("сумма весов ≠ trafficPercentage → INVALID_VARIANTS")
        void weightSumMismatch_throws() {
            List<VariantRequest> variants = List.of(
                    variant("control", 0.3, true),
                    variant("treatment", 0.3, false));

            assertThatThrownBy(
                    () -> service.validateVariants(variants, BigDecimal.ONE, FeatureFlag.ValueType.BOOLEAN))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_VARIANTS);
        }

        @Test
        @DisplayName("неверный тип значения варианта → INVALID_VARIANTS")
        void invalidVariantValue_throws() {
            List<VariantRequest> variants = List.of(
                    variant("control", 0.5, true),
                    variant("treatment", 0.5, false));

            doThrow(new BusinessException(ErrorCode.INVALID_FLAG_VALUE_TYPE, "bad type"))
                    .when(valueTypeValidator).validateAndSerialize(any(), eq(FeatureFlag.ValueType.NUMBER));

            assertThatThrownBy(
                    () -> service.validateVariants(variants, BigDecimal.ONE, FeatureFlag.ValueType.NUMBER))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_VARIANTS);
        }

        @Test
        @DisplayName("валидные варианты → не бросает исключений")
        void validVariants_ok() {
            List<VariantRequest> variants = List.of(
                    variant("control", 0.5, true),
                    variant("treatment", 0.5, false));

            assertThatCode(
                    () -> service.validateVariants(variants, BigDecimal.ONE, FeatureFlag.ValueType.BOOLEAN))
                            .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("один вариант с полным трафиком → валидно")
        void singleVariantFullTraffic_ok() {
            List<VariantRequest> variants = List.of(variant("control", 0.2, true));

            assertThatCode(
                    () -> service.validateVariants(variants, new BigDecimal("0.2"), FeatureFlag.ValueType.STRING))
                            .doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("validateMetrics")
    class ValidateMetrics {

        @Test
        @DisplayName("null список → ок (проверка отложена до submitForReview)")
        void nullList_ok() {
            assertThatCode(() -> service.validateMetrics(null)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("пустой список → ок (проверка отложена до submitForReview)")
        void emptyList_ok() {
            assertThatCode(() -> service.validateMetrics(List.of())).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("дублирующиеся ключи метрик → INVALID_METRICS")
        void duplicateKeys_throws() {
            List<MetricRequest> metrics = List.of(metric("clicks", true), metric("clicks", false));
            when(metricRepository.existsByMetricKey("clicks")).thenReturn(true);

            assertThatThrownBy(() -> service.validateMetrics(metrics))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INVALID_METRICS);
        }

        @Test
        @DisplayName("более одной primary метрики → INVALID_METRICS")
        void multiplePrimary_throws() {
            List<MetricRequest> metrics = List.of(metric("clicks", true), metric("revenue", true));
            when(metricRepository.existsByMetricKey(anyString())).thenReturn(true);

            assertThatThrownBy(() -> service.validateMetrics(metrics))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.INVALID_METRICS);
        }

        @Test
        @DisplayName("ни одной primary метрики → ок (проверка отложена до submitForReview)")
        void noPrimary_ok() {
            List<MetricRequest> metrics = List.of(metric("clicks", false), metric("revenue", false));
            when(metricRepository.existsByMetricKey(anyString())).thenReturn(true);

            assertThatCode(() -> service.validateMetrics(metrics)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("ровно одна primary метрика → валидно")
        void onePrimary_ok() {
            List<MetricRequest> metrics = List.of(metric("clicks", true), metric("revenue", false));
            when(metricRepository.existsByMetricKey("clicks")).thenReturn(true);
            when(metricRepository.existsByMetricKey("revenue")).thenReturn(true);

            assertThatCode(() -> service.validateMetrics(metrics)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("метрика не существует в каталоге → METRIC_NOT_FOUND")
        void metricNotFound_throws() {
            List<MetricRequest> metrics = List.of(metric("unknown", true));
            when(metricRepository.existsByMetricKey("unknown")).thenReturn(false);

            assertThatThrownBy(() -> service.validateMetrics(metrics))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.METRIC_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("validateVariantWeightSum")
    class ValidateVariantWeightSum {

        private Variant variant(double weight) {
            return Variant.builder().weight(BigDecimal.valueOf(weight)).build();
        }

        @Test
        @DisplayName("сумма весов совпадает с trafficPercentage → не бросает")
        void matchingSum_ok() {
            List<Variant> variants = List.of(variant(0.3), variant(0.2));
            assertThatCode(
                    () -> service.validateVariantWeightSum(variants, new BigDecimal("0.5")))
                            .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("сумма весов не совпадает с trafficPercentage → INVALID_VARIANTS")
        void mismatchedSum_throws() {
            List<Variant> variants = List.of(variant(0.3), variant(0.2));
            assertThatThrownBy(
                    () -> service.validateVariantWeightSum(variants, new BigDecimal("0.8")))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode")
                            .isEqualTo(ErrorCode.INVALID_VARIANTS);
        }
    }

    @Nested
    @DisplayName("validateGuardrails")
    class ValidateGuardrails {

        @Test
        @DisplayName("null или пустой список → ок")
        void nullOrEmpty_ok() {
            assertThatCode(() -> service.validateGuardrails(null)).doesNotThrowAnyException();
            assertThatCode(() -> service.validateGuardrails(List.of())).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("все метрики существуют → ок")
        void allExists_ok() {
            var g1 = new GuardrailRequest("m1", BigDecimal.ONE, 60, "PAUSE");
            when(metricRepository.existsByMetricKey("m1")).thenReturn(true);

            assertThatCode(() -> service.validateGuardrails(List.of(g1))).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("метрика не существует → METRIC_NOT_FOUND")
        void notFound_throws() {
            var g1 = new GuardrailRequest("unknown", BigDecimal.ONE, 60, "PAUSE");
            when(metricRepository.existsByMetricKey("unknown")).thenReturn(false);

            assertThatThrownBy(() -> service.validateGuardrails(List.of(g1)))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.METRIC_NOT_FOUND);
        }
    }
}
