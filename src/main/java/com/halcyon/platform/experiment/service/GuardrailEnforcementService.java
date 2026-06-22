package com.halcyon.platform.experiment.service;

import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.model.Guardrail;
import com.halcyon.platform.experiment.domain.model.GuardrailTrigger;
import com.halcyon.platform.experiment.domain.repository.ExperimentRepository;
import com.halcyon.platform.experiment.domain.repository.GuardrailTriggerRepository;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.metric.domain.model.MetricDefinition;
import com.halcyon.platform.metric.domain.repository.MetricDefinitionRepository;
import com.halcyon.platform.metric.service.MetricCalculationService;
import com.halcyon.platform.notification.event.NotificationEventPublisher;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class GuardrailEnforcementService {

    private final ExperimentRepository experimentRepository;
    private final MetricDefinitionRepository metricDefinitionRepository;
    private final MetricCalculationService metricCalculationService;
    private final GuardrailTriggerRepository guardrailTriggerRepository;
    private final ExperimentLifecycleService experimentLifecycleService;
    private final NotificationEventPublisher notificationEventPublisher;
    private final Counter guardrailTriggeredCounter;

    public GuardrailEnforcementService(
                                       ExperimentRepository experimentRepository,
                                       MetricDefinitionRepository metricDefinitionRepository,
                                       MetricCalculationService metricCalculationService,
                                       GuardrailTriggerRepository guardrailTriggerRepository,
                                       ExperimentLifecycleService experimentLifecycleService,
                                       NotificationEventPublisher notificationEventPublisher,
                                       MeterRegistry meterRegistry) {
        this.experimentRepository = experimentRepository;
        this.metricDefinitionRepository = metricDefinitionRepository;
        this.metricCalculationService = metricCalculationService;
        this.guardrailTriggerRepository = guardrailTriggerRepository;
        this.experimentLifecycleService = experimentLifecycleService;
        this.notificationEventPublisher = notificationEventPublisher;
        this.guardrailTriggeredCounter = Counter.builder("halcyon.guardrails.triggered")
                .description("Number of guardrail triggers")
                .register(meterRegistry);
    }

    @Scheduled(fixedDelayString = "${guardrail.check.interval-ms:60000}")
    @Transactional
    public void checkAllGuardrails() {
        List<Experiment> running = experimentRepository.findByStatus(ExperimentStatus.RUNNING);
        if (running.isEmpty()) {
            return;
        }

        log.debug("Guardrail check: {} running experiments", running.size());

        for (Experiment experiment : running) {
            if (experiment.getGuardrails().isEmpty()) {
                continue;
            }

            checkExperimentGuardrails(experiment);
        }
    }

    private void checkExperimentGuardrails(Experiment experiment) {
        for (Guardrail guardrail : experiment.getGuardrails()) {
            if (experiment.getStatus() != ExperimentStatus.RUNNING) {
                log.debug("Experiment {} no longer running, skipping remaining guardrails", experiment.getId());
                return;
            }
            checkSingleGuardrail(experiment, guardrail);
        }
    }

    private void checkSingleGuardrail(Experiment experiment, Guardrail guardrail) {
        MetricDefinition metric = metricDefinitionRepository
                .findByMetricKey(guardrail.getMetricKey())
                .orElse(null);

        if (metric == null) {
            log.warn("Guardrail metric '{}' not found for experiment {}", guardrail.getMetricKey(), experiment.getId());
            return;
        }

        Instant since = Instant.now().minusSeconds(guardrail.getWindowSeconds());
        BigDecimal actualValue = metricCalculationService.compute(experiment, metric, since);

        if (actualValue == null) {
            log.debug("No data for guardrail metric '{}' on experiment {}", guardrail.getMetricKey(), experiment.getId());
            return;
        }

        if (actualValue.compareTo(guardrail.getThreshold()) > 0) {
            log.warn(
                    "Guardrail triggered: experiment={}, metric={}, threshold={}, actual={}",
                    experiment.getId(), guardrail.getMetricKey(), guardrail.getThreshold(), actualValue);
            triggerGuardrail(experiment, guardrail, actualValue);
        }
    }

    private void triggerGuardrail(Experiment experiment, Guardrail guardrail, BigDecimal actualValue) {
        var trigger = GuardrailTrigger.builder()
                .experimentId(experiment.getId())
                .guardrailId(guardrail.getId())
                .metricKey(guardrail.getMetricKey())
                .threshold(guardrail.getThreshold())
                .windowSeconds(guardrail.getWindowSeconds())
                .actualValue(actualValue)
                .action(guardrail.getAction())
                .build();

        guardrailTriggerRepository.save(trigger);
        guardrailTriggeredCounter.increment();

        notificationEventPublisher.publishGuardrailEvent(
                experiment,
                guardrail.getMetricKey(),
                guardrail.getThreshold().toPlainString(),
                actualValue.toPlainString(),
                guardrail.getAction().name());

        try {
            switch (guardrail.getAction()) {
                case PAUSE -> {
                    experimentLifecycleService.pause(experiment.getId());
                    experiment.setStatus(ExperimentStatus.PAUSED);
                    log.info(
                            "Experiment {} paused by guardrail: metric={}, actual={} > threshold={}",
                            experiment.getId(), guardrail.getMetricKey(), actualValue, guardrail.getThreshold());
                }
                case ROLLBACK -> {
                    experimentLifecycleService.rollbackToControl(experiment.getId());
                    experiment.setStatus(ExperimentStatus.ROLLBACK);
                    log.info(
                            "Experiment {} rolled back to control by guardrail: metric={}, actual={} > threshold={}",
                            experiment.getId(), guardrail.getMetricKey(), actualValue, guardrail.getThreshold());
                }
            }
        } catch (Exception e) {
            log.error("Failed to apply guardrail action {} for experiment {}: {}",
                    guardrail.getAction(), experiment.getId(), e.getMessage());
        }
    }
}
