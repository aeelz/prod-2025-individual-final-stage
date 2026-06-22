package com.halcyon.platform.experiment.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.model.Guardrail;
import com.halcyon.platform.experiment.domain.model.GuardrailTrigger;
import com.halcyon.platform.experiment.domain.repository.ExperimentRepository;
import com.halcyon.platform.experiment.domain.repository.GuardrailTriggerRepository;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.metric.domain.model.MetricDefinition;
import com.halcyon.platform.metric.domain.repository.MetricDefinitionRepository;
import com.halcyon.platform.metric.service.MetricCalculationService;
import com.halcyon.platform.notification.event.NotificationEventPublisher;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("GuardrailEnforcementService")
class GuardrailEnforcementServiceTest {

    private ExperimentRepository experimentRepository;
    private MetricDefinitionRepository metricDefinitionRepository;
    private MetricCalculationService metricCalculationService;
    private GuardrailTriggerRepository guardrailTriggerRepository;
    private ExperimentLifecycleService experimentLifecycleService;
    private GuardrailEnforcementService service;

    @BeforeEach
    void setUp() {
        experimentRepository = mock(ExperimentRepository.class);
        metricDefinitionRepository = mock(MetricDefinitionRepository.class);
        metricCalculationService = mock(MetricCalculationService.class);
        guardrailTriggerRepository = mock(GuardrailTriggerRepository.class);
        experimentLifecycleService = mock(ExperimentLifecycleService.class);
        NotificationEventPublisher notificationEventPublisher = mock(NotificationEventPublisher.class);

        service = new GuardrailEnforcementService(
                experimentRepository,
                metricDefinitionRepository,
                metricCalculationService,
                guardrailTriggerRepository,
                experimentLifecycleService,
                notificationEventPublisher,
                new SimpleMeterRegistry());
    }

    private Experiment runningExperiment() {
        return Experiment.builder()
                .id(UUID.randomUUID())
                .status(ExperimentStatus.RUNNING)
                .featureFlag(FeatureFlag.builder()
                        .key("btn_color")
                        .valueType(FeatureFlag.ValueType.BOOLEAN)
                        .defaultValue("false")
                        .build())
                .owner(User.builder().id(UUID.randomUUID()).build())
                .name("Test Exp")
                .trafficPercentage(new BigDecimal("0.5"))
                .salt("salt")
                .build();
    }

    private Guardrail pauseGuardrail(String metricKey, BigDecimal threshold, int windowSeconds) {
        return Guardrail.builder()
                .id(UUID.randomUUID())
                .metricKey(metricKey)
                .threshold(threshold)
                .windowSeconds(windowSeconds)
                .action(Guardrail.Action.PAUSE)
                .build();
    }

    private Guardrail rollbackGuardrail(String metricKey, BigDecimal threshold, int windowSeconds) {
        return Guardrail.builder()
                .id(UUID.randomUUID())
                .metricKey(metricKey)
                .threshold(threshold)
                .windowSeconds(windowSeconds)
                .action(Guardrail.Action.ROLLBACK)
                .build();
    }

    private MetricDefinition metricDefinition(String key) {
        return MetricDefinition.builder()
                .id(UUID.randomUUID())
                .metricKey(key)
                .name("Error Rate")
                .aggregation("{\"type\":\"ratio\",\"numerator_event\":\"error\",\"denominator_event\":\"request\"}")
                .build();
    }

    @Nested
    @DisplayName("checkAllGuardrails")
    class CheckAllGuardrails {

        @Test
        @DisplayName("нет запущенных экспериментов → проверки не выполняются")
        void noRunningExperiments_skipsAll() {
            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of());

            service.checkAllGuardrails();

            verifyNoInteractions(metricDefinitionRepository, metricCalculationService,
                    guardrailTriggerRepository, experimentLifecycleService);
        }

        @Test
        @DisplayName("эксперимент без guardrails → метрики не запрашиваются")
        void experimentWithNoGuardrails_skipsMetricLookup() {
            Experiment exp = runningExperiment();

            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp));

            service.checkAllGuardrails();

            verifyNoInteractions(metricDefinitionRepository, metricCalculationService,
                    guardrailTriggerRepository, experimentLifecycleService);
        }

        @Test
        @DisplayName("MetricDefinition не найдена для guardrail → пропускается без действий")
        void metricDefinitionNotFound_skips() {
            Experiment exp = runningExperiment();
            Guardrail guardrail = pauseGuardrail("error_rate", new BigDecimal("0.05"), 600);
            exp.addGuardrail(guardrail);

            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp));
            when(metricDefinitionRepository.findByMetricKey("error_rate")).thenReturn(Optional.empty());

            service.checkAllGuardrails();

            verifyNoInteractions(guardrailTriggerRepository, experimentLifecycleService);
            verify(metricCalculationService, never()).compute(any(), any(), any());
        }

        @Test
        @DisplayName("вычисленное значение метрики null → guardrail не срабатывает")
        void metricValueNull_noAction() {
            Experiment exp = runningExperiment();
            Guardrail guardrail = pauseGuardrail("error_rate", new BigDecimal("0.05"), 600);
            exp.addGuardrail(guardrail);

            MetricDefinition metric = metricDefinition("error_rate");
            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp));
            when(metricDefinitionRepository.findByMetricKey("error_rate")).thenReturn(Optional.of(metric));
            when(metricCalculationService.compute(eq(exp), eq(metric), any())).thenReturn(null);

            service.checkAllGuardrails();

            verifyNoInteractions(guardrailTriggerRepository, experimentLifecycleService);
        }

        @Test
        @DisplayName("значение метрики равно порогу → guardrail НЕ срабатывает (только >)")
        void metricValueEqualsThreshold_noAction() {
            Experiment exp = runningExperiment();
            BigDecimal threshold = new BigDecimal("0.05");
            Guardrail guardrail = pauseGuardrail("error_rate", threshold, 600);
            exp.addGuardrail(guardrail);

            MetricDefinition metric = metricDefinition("error_rate");
            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp));
            when(metricDefinitionRepository.findByMetricKey("error_rate")).thenReturn(Optional.of(metric));
            when(metricCalculationService.compute(eq(exp), eq(metric), any())).thenReturn(threshold);

            service.checkAllGuardrails();

            verifyNoInteractions(guardrailTriggerRepository, experimentLifecycleService);
        }

        @Test
        @DisplayName("значение метрики ниже порога → guardrail не срабатывает")
        void metricBelowThreshold_noAction() {
            Experiment exp = runningExperiment();
            Guardrail guardrail = pauseGuardrail("error_rate", new BigDecimal("0.10"), 600);
            exp.addGuardrail(guardrail);

            MetricDefinition metric = metricDefinition("error_rate");
            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp));
            when(metricDefinitionRepository.findByMetricKey("error_rate")).thenReturn(Optional.of(metric));
            when(metricCalculationService.compute(eq(exp), eq(metric), any()))
                    .thenReturn(new BigDecimal("0.03"));

            service.checkAllGuardrails();

            verifyNoInteractions(guardrailTriggerRepository, experimentLifecycleService);
        }

        @Test
        @DisplayName("метрика превышает порог, действие PAUSE → эксперимент ставится на паузу, триггер сохраняется")
        void metricAboveThreshold_pauseAction_pausesAndSavesTrigger() {
            Experiment exp = runningExperiment();
            UUID expId = exp.getId();
            Guardrail guardrail = pauseGuardrail("error_rate", new BigDecimal("0.05"), 600);
            exp.addGuardrail(guardrail);

            MetricDefinition metric = metricDefinition("error_rate");
            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp));
            when(metricDefinitionRepository.findByMetricKey("error_rate")).thenReturn(Optional.of(metric));
            when(metricCalculationService.compute(eq(exp), eq(metric), any()))
                    .thenReturn(new BigDecimal("0.12"));

            service.checkAllGuardrails();

            verify(guardrailTriggerRepository).save(any(GuardrailTrigger.class));
            verify(experimentLifecycleService).pause(expId);
        }

        @Test
        @DisplayName("метрика превышает порог, действие ROLLBACK → откат к контролю, триггер сохраняется")
        void metricAboveThreshold_rollbackAction_rollbacksAndSavesTrigger() {
            Experiment exp = runningExperiment();
            UUID expId = exp.getId();
            Guardrail guardrail = rollbackGuardrail("error_rate", new BigDecimal("0.05"), 600);
            exp.addGuardrail(guardrail);

            MetricDefinition metric = metricDefinition("error_rate");
            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp));
            when(metricDefinitionRepository.findByMetricKey("error_rate")).thenReturn(Optional.of(metric));
            when(metricCalculationService.compute(eq(exp), eq(metric), any()))
                    .thenReturn(new BigDecimal("0.20"));

            service.checkAllGuardrails();

            verify(guardrailTriggerRepository).save(any(GuardrailTrigger.class));
            verify(experimentLifecycleService).rollbackToControl(expId);
        }

        @Test
        @DisplayName("сохраняется триггер с корректными метаданными")
        void triggerSavedWithCorrectMetadata() {
            Experiment exp = runningExperiment();
            BigDecimal threshold = new BigDecimal("0.05");
            BigDecimal actualValue = new BigDecimal("0.12");
            Guardrail guardrail = pauseGuardrail("error_rate", threshold, 600);
            exp.addGuardrail(guardrail);

            MetricDefinition metric = metricDefinition("error_rate");
            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp));
            when(metricDefinitionRepository.findByMetricKey("error_rate")).thenReturn(Optional.of(metric));
            when(metricCalculationService.compute(any(), any(), any())).thenReturn(actualValue);

            service.checkAllGuardrails();

            verify(guardrailTriggerRepository).save(argThat(t -> t.getExperimentId().equals(exp.getId())
                    && t.getMetricKey().equals("error_rate")
                    && t.getThreshold().compareTo(threshold) == 0
                    && t.getActualValue().compareTo(actualValue) == 0
                    && t.getAction() == Guardrail.Action.PAUSE
                    && t.getWindowSeconds() == 600));
        }

        @Test
        @DisplayName("после срабатывания первого guardrail оставшиеся для того же эксперимента пропускаются")
        void afterFirstTrigger_remainingGuardrailsSkipped() {
            Experiment exp = runningExperiment();
            Guardrail guardrail1 = pauseGuardrail("error_rate", new BigDecimal("0.05"), 600);
            Guardrail guardrail2 = pauseGuardrail("latency_p95", new BigDecimal("500"), 300);
            exp.addGuardrail(guardrail1);
            exp.addGuardrail(guardrail2);

            MetricDefinition metric1 = metricDefinition("error_rate");
            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp));
            when(metricDefinitionRepository.findByMetricKey("error_rate")).thenReturn(Optional.of(metric1));
            when(metricCalculationService.compute(any(), eq(metric1), any()))
                    .thenReturn(new BigDecimal("0.12"));

            service.checkAllGuardrails();

            verify(experimentLifecycleService, times(1)).pause(exp.getId());
            verify(metricDefinitionRepository, never()).findByMetricKey("latency_p95");
        }

        @Test
        @DisplayName("исключение в lifecycle action → поглощается, остальные эксперименты продолжают проверяться")
        void lifecycleServiceThrows_exceptionSwallowed() {
            Experiment exp = runningExperiment();
            Guardrail guardrail = pauseGuardrail("error_rate", new BigDecimal("0.05"), 600);
            exp.addGuardrail(guardrail);

            MetricDefinition metric = metricDefinition("error_rate");
            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp));
            when(metricDefinitionRepository.findByMetricKey("error_rate")).thenReturn(Optional.of(metric));
            when(metricCalculationService.compute(any(), any(), any()))
                    .thenReturn(new BigDecimal("0.12"));
            when(experimentLifecycleService.pause(any()))
                    .thenThrow(new RuntimeException("DB connection lost"));

            service.checkAllGuardrails();

            verify(guardrailTriggerRepository).save(any(GuardrailTrigger.class));
        }

        @Test
        @DisplayName("несколько запущенных экспериментов — каждый проверяется независимо")
        void multipleRunningExperiments_eachCheckedIndependently() {
            Experiment exp1 = runningExperiment();
            Guardrail guardrail1 = pauseGuardrail("error_rate", new BigDecimal("0.05"), 600);
            exp1.addGuardrail(guardrail1);

            Experiment exp2 = runningExperiment();
            Guardrail guardrail2 = pauseGuardrail("error_rate", new BigDecimal("0.05"), 600);
            exp2.addGuardrail(guardrail2);

            MetricDefinition metric = metricDefinition("error_rate");
            when(experimentRepository.findByStatus(ExperimentStatus.RUNNING)).thenReturn(List.of(exp1, exp2));
            when(metricDefinitionRepository.findByMetricKey("error_rate")).thenReturn(Optional.of(metric));

            when(metricCalculationService.compute(eq(exp1), eq(metric), any()))
                    .thenReturn(new BigDecimal("0.12"));
            when(metricCalculationService.compute(eq(exp2), eq(metric), any()))
                    .thenReturn(new BigDecimal("0.01"));

            service.checkAllGuardrails();

            verify(experimentLifecycleService, times(1)).pause(exp1.getId());
            verify(experimentLifecycleService, never()).pause(exp2.getId());
        }
    }
}
