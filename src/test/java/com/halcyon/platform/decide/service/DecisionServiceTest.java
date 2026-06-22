package com.halcyon.platform.decide.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.halcyon.platform.decide.cache.DecisionConfigCache;
import com.halcyon.platform.decide.cache.ExperimentDecisionInfo;
import com.halcyon.platform.decide.cache.FlagDecisionInfo;
import com.halcyon.platform.decide.cache.PolicyInfo;
import com.halcyon.platform.decide.cache.VariantDecisionInfo;
import com.halcyon.platform.decide.domain.model.Decision;
import com.halcyon.platform.decide.domain.model.SubjectParticipation;
import com.halcyon.platform.decide.domain.repository.DecisionRepository;
import com.halcyon.platform.decide.domain.repository.SubjectParticipationRepository;
import com.halcyon.platform.decide.dto.request.DecideRequest;
import com.halcyon.platform.decide.dto.response.DecideResponse;
import com.halcyon.platform.decide.util.MurmurHash3;
import com.halcyon.platform.dsl.service.TargetingEngine;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.service.ValueTypeValidator;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("DecisionService")
class DecisionServiceTest {

    private DecisionConfigCache decisionConfigCache;
    private DecisionRepository decisionRepository;
    private ValueTypeValidator valueTypeValidator;
    private SubjectParticipationRepository participationRepository;
    private TargetingEngine targetingEngine;
    private DecisionService service;

    private static final String SUBJECT_ID = "user-42";
    private static final String FLAG_KEY = "btn_color";
    private static final PolicyInfo DEFAULT_POLICY = new PolicyInfo(5, 0);

    @BeforeEach
    void setUp() {
        decisionConfigCache = mock(DecisionConfigCache.class);
        decisionRepository = mock(DecisionRepository.class);
        valueTypeValidator = mock(ValueTypeValidator.class);
        participationRepository = mock(SubjectParticipationRepository.class);
        targetingEngine = mock(TargetingEngine.class);

        service = new DecisionService(decisionConfigCache, decisionRepository,
                valueTypeValidator, participationRepository, targetingEngine, new SimpleMeterRegistry());

        when(decisionRepository.save(any())).thenAnswer(inv -> {
            Decision d = inv.getArgument(0);
            if (d.getId() == null) {
                try {
                    var field = Decision.class.getDeclaredField("id");
                    field.setAccessible(true);
                    field.set(d, UUID.randomUUID());
                } catch (Exception ignored) {}
            }
            return d;
        });
        when(decisionConfigCache.loadPolicy()).thenReturn(DEFAULT_POLICY);
    }

    private FlagDecisionInfo booleanFlag() {
        return new FlagDecisionInfo(UUID.randomUUID(), FLAG_KEY, "false", FeatureFlag.ValueType.BOOLEAN);
    }

    private ExperimentDecisionInfo runningExperiment() {
        return runningExperiment(UUID.randomUUID(), FLAG_KEY, List.of(), 0, BigDecimal.ZERO);
    }

    private ExperimentDecisionInfo
            runningExperiment(UUID expId, String flagKey, List<String> domains, int priority, BigDecimal bid) {
        VariantDecisionInfo control = new VariantDecisionInfo(
                UUID.randomUUID(), "control", "false", new BigDecimal("0.5"), true);
        VariantDecisionInfo treatment = new VariantDecisionInfo(
                UUID.randomUUID(), "treatment", "true", new BigDecimal("0.5"), false);
        return new ExperimentDecisionInfo(expId, ExperimentStatus.RUNNING,
                new BigDecimal("1.0"), domains, priority, bid, "fixed-salt", null, List.of(control, treatment));
    }

    private ExperimentDecisionInfo rollbackExperiment() {
        ExperimentDecisionInfo exp = runningExperiment();
        return new ExperimentDecisionInfo(exp.id(), ExperimentStatus.ROLLBACK,
                exp.trafficPercentage(), exp.conflictDomains(), exp.priority(), exp.bid(), exp.salt(), exp.targetingRules(),
                exp.variants());
    }

    private ExperimentDecisionInfo rollbackExperimentNoControl() {
        VariantDecisionInfo v = new VariantDecisionInfo(
                UUID.randomUUID(), "a", "x", new BigDecimal("1.0"), false);
        return new ExperimentDecisionInfo(UUID.randomUUID(), ExperimentStatus.ROLLBACK,
                new BigDecimal("1.0"), List.of(), 0, BigDecimal.ZERO, "s", null, List.of(v));
    }

    private DecideRequest request(String... keys) {
        return new DecideRequest(SUBJECT_ID, Map.of("country", "RU"), List.of(keys));
    }

    @Nested
    @DisplayName("decide — несколько флагов в одном запросе")
    class DecideMultiFlag {

        @Test
        @DisplayName("два флага → два решения в ответе")
        void twoFlags_twoDecisions() {
            String flagKey2 = "dark_mode";
            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(null);
            when(decisionConfigCache.findFlag(flagKey2)).thenReturn(null);

            DecideResponse response = service.decide(new DecideRequest(
                    SUBJECT_ID, null, List.of(FLAG_KEY, flagKey2)));

            assertThat(response.getDecisions()).containsKeys(FLAG_KEY, flagKey2);
        }

        @Test
        @DisplayName("неизвестный флаг → reason=DEFAULT, value=null")
        void unknownFlag_returnsNullDefault() {
            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(null);

            DecideResponse response = service.decide(request(FLAG_KEY));

            DecideResponse.FlagDecision decision = response.getDecisions().get(FLAG_KEY);
            assertThat(decision.getReason()).isEqualTo(Decision.Reason.DEFAULT);
            assertThat(decision.getValue()).isNull();
        }
    }

    @Nested
    @DisplayName("нет активного эксперимента")
    class NoExperiment {

        @Test
        @DisplayName("известный флаг, нет эксперимента → reason=DEFAULT, дефолтное значение")
        void knownFlag_noExperiment_returnsDefault() {
            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(null);
            when(valueTypeValidator.deserialize("false", FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            DecideResponse response = service.decide(request(FLAG_KEY));

            DecideResponse.FlagDecision d = response.getDecisions().get(FLAG_KEY);
            assertThat(d.getReason()).isEqualTo(Decision.Reason.DEFAULT);
            assertThat(d.getValue()).isEqualTo(false);
        }
    }

    @Nested
    @DisplayName("эксперимент в статусе ROLLBACK")
    class RollbackExperiment {

        @Test
        @DisplayName("ROLLBACK с контрольным вариантом → reason=ROLLBACK, возвращается контрольное значение")
        void rollback_returnsControlVariant() {
            ExperimentDecisionInfo exp = rollbackExperiment();
            VariantDecisionInfo control = exp.variants().stream().filter(VariantDecisionInfo::control).findFirst().orElseThrow();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(valueTypeValidator.deserialize(control.value(), FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            DecideResponse response = service.decide(request(FLAG_KEY));

            DecideResponse.FlagDecision d = response.getDecisions().get(FLAG_KEY);
            assertThat(d.getReason()).isEqualTo(Decision.Reason.ROLLBACK);
            assertThat(d.getValue()).isEqualTo(false);
            assertThat(d.getExperimentId()).isEqualTo(exp.id());
        }

        @Test
        @DisplayName("ROLLBACK без контрольного варианта → reason=ROLLBACK, дефолтное значение флага")
        void rollback_noControl_returnsDefault() {
            ExperimentDecisionInfo exp = rollbackExperimentNoControl();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(valueTypeValidator.deserialize("false", FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            DecideResponse response = service.decide(request(FLAG_KEY));

            DecideResponse.FlagDecision d = response.getDecisions().get(FLAG_KEY);
            assertThat(d.getReason()).isEqualTo(Decision.Reason.ROLLBACK);
        }

        @Test
        @DisplayName("ROLLBACK: новые субъекты не записываются в участие")
        void rollback_doesNotRecordParticipation() {
            ExperimentDecisionInfo exp = rollbackExperiment();
            VariantDecisionInfo control = exp.variants().stream().filter(VariantDecisionInfo::control).findFirst().orElseThrow();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(valueTypeValidator.deserialize(control.value(), FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            service.decide(request(FLAG_KEY));

            verify(participationRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("stickiness — «прилипание» субъекта к варианту")
    class Stickiness {

        @Test
        @DisplayName("субъект с активным участием → возвращает тот же вариант (sticky)")
        void activeParticipation_returnsSticky() {
            ExperimentDecisionInfo exp = runningExperiment();
            VariantDecisionInfo assigned = exp.variants().get(1);

            SubjectParticipation participation = SubjectParticipation.builder()
                    .subjectId(SUBJECT_ID).experimentId(exp.id())
                    .variantId(assigned.id()).build();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id()))
                    .thenReturn(participation);
            when(valueTypeValidator.deserialize(assigned.value(), FeatureFlag.ValueType.BOOLEAN)).thenReturn(true);

            DecideResponse response = service.decide(request(FLAG_KEY));

            DecideResponse.FlagDecision d = response.getDecisions().get(FLAG_KEY);
            assertThat(d.getReason()).isEqualTo(Decision.Reason.EXPERIMENT);
            assertThat(d.getVariantKey()).isEqualTo("treatment");
        }

        @Test
        @DisplayName("sticky variant not found → returns default")
        void stickyVariantNotFound_returnsDefault() {
            ExperimentDecisionInfo exp = runningExperiment();
            UUID missingVariantId = UUID.randomUUID();

            SubjectParticipation participation = SubjectParticipation.builder()
                    .subjectId(SUBJECT_ID).experimentId(exp.id())
                    .variantId(missingVariantId).build();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id()))
                    .thenReturn(participation);
            when(valueTypeValidator.deserialize("false", FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isEqualTo(Decision.Reason.DEFAULT);
        }

        @Test
        @DisplayName("участие есть, но уже освобождено (releasedAt != null) → проходит дальше к таргетингу")
        void releasedParticipation_bypassesStickyCheck() {
            ExperimentDecisionInfo exp = runningExperiment();
            VariantDecisionInfo assigned = exp.variants().get(1);

            SubjectParticipation released = SubjectParticipation.builder()
                    .subjectId(SUBJECT_ID).experimentId(exp.id())
                    .variantId(assigned.id()).releasedAt(Instant.now().minusSeconds(10)).build();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id()))
                    .thenReturn(released);
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize(anyString(), any())).thenReturn("someVal");

            service.decide(request(FLAG_KEY));

            verify(participationRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("conflict domain and priority")
    class ConflictDomain {

        private static final String DOMAIN_A = "checkout";
        private static final String DOMAIN_B = "payments";

        @Test
        @DisplayName("субъект уже в другом эксперименте (любого из доменов) → DOMAIN_CONFLICT")
        void alreadyInDomain_returnsDomainConflict() {
            ExperimentDecisionInfo exp = runningExperiment(UUID.randomUUID(), FLAG_KEY, List.of(DOMAIN_A, DOMAIN_B), 10,
                    BigDecimal.ZERO);
            UUID otherExpId = UUID.randomUUID();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(0);
            when(participationRepository.findActiveExperimentIdInAnyDomain(eq(SUBJECT_ID), any())).thenReturn(otherExpId);
            when(valueTypeValidator.deserialize("false", FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isEqualTo(Decision.Reason.DOMAIN_CONFLICT);
        }

        @Test
        @DisplayName("батч запрос: равные приоритеты → побеждает большая ставка (bid)")
        void batchRequest_equalPriority_higherBidWins() {
            String f1 = "f1";
            String f2 = "f2";
            ExperimentDecisionInfo exp1 = runningExperiment(UUID.randomUUID(), f1, List.of(DOMAIN_A), 10,
                    BigDecimal.valueOf(100));
            ExperimentDecisionInfo exp2 = runningExperiment(UUID.randomUUID(), f2, List.of(DOMAIN_A), 10,
                    BigDecimal.valueOf(200));

            when(decisionConfigCache.findFlag(f1))
                    .thenReturn(new FlagDecisionInfo(UUID.randomUUID(), f1, "f", FeatureFlag.ValueType.STRING));
            when(decisionConfigCache.findFlag(f2))
                    .thenReturn(new FlagDecisionInfo(UUID.randomUUID(), f2, "f", FeatureFlag.ValueType.STRING));
            when(decisionConfigCache.findRunningExperiment(f1)).thenReturn(exp1);
            when(decisionConfigCache.findRunningExperiment(f2)).thenReturn(exp2);
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize(anyString(), any())).thenReturn("val");

            DecideResponse response = service.decide(request(f1, f2));

            assertThat(response.getDecisions().get(f2).getReason()).isEqualTo(Decision.Reason.EXPERIMENT);
            assertThat(response.getDecisions().get(f1).getReason()).isEqualTo(Decision.Reason.DOMAIN_CONFLICT);
        }

        @Test
        @DisplayName("батч запрос: проигравший получает metadata с ID победителя")
        void batchRequest_recordsLostToMetadata() {
            String f1 = "f1";
            String f2 = "f2";
            ExperimentDecisionInfo lowExp = runningExperiment(UUID.randomUUID(), f1, List.of(DOMAIN_A), 10, BigDecimal.ZERO);
            ExperimentDecisionInfo highExp = runningExperiment(UUID.randomUUID(), f2, List.of(DOMAIN_A), 50, BigDecimal.ZERO);

            when(decisionConfigCache.findFlag(f1))
                    .thenReturn(new FlagDecisionInfo(UUID.randomUUID(), f1, "f", FeatureFlag.ValueType.STRING));
            when(decisionConfigCache.findFlag(f2))
                    .thenReturn(new FlagDecisionInfo(UUID.randomUUID(), f2, "f", FeatureFlag.ValueType.STRING));
            when(decisionConfigCache.findRunningExperiment(f1)).thenReturn(lowExp);
            when(decisionConfigCache.findRunningExperiment(f2)).thenReturn(highExp);
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize(anyString(), any())).thenReturn("val");

            service.decide(request(f1, f2));

            verify(decisionRepository).save(argThat(d -> d.getFlagKey().equals(f1) &&
                    d.getReason() == Decision.Reason.DOMAIN_CONFLICT &&
                    d.getMetadata() != null && d.getMetadata().contains(highExp.id().toString())));
        }
    }

    @Nested
    @DisplayName("checkNewSubjectEligibility")
    class Eligibility {

        @Test
        @DisplayName("субъект достиг лимита одновременных экспериментов → MAX_EXPERIMENTS")
        void maxConcurrentReached_returnsMaxExperiments() {
            ExperimentDecisionInfo exp = runningExperiment();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(decisionConfigCache.loadPolicy()).thenReturn(new PolicyInfo(5, 3600));
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(5);
            when(valueTypeValidator.deserialize("false", FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isEqualTo(Decision.Reason.MAX_EXPERIMENTS);
        }

        @Test
        @DisplayName("субъект на cooldown → COOLDOWN")
        void onCooldown_returnsCooldown() {
            ExperimentDecisionInfo exp = runningExperiment();
            Instant lastRelease = Instant.now().minusSeconds(30);

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(decisionConfigCache.loadPolicy()).thenReturn(new PolicyInfo(5, 3600));
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(0);
            when(participationRepository.findReleaseTime(SUBJECT_ID)).thenReturn(lastRelease);
            when(valueTypeValidator.deserialize("false", FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isEqualTo(Decision.Reason.COOLDOWN);
        }

        @Test
        @DisplayName("cooldown configured but no previous release → eligible")
        void cooldownConfiguredNoPreviousRelease_eligible() {
            ExperimentDecisionInfo exp = runningExperiment();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(decisionConfigCache.loadPolicy()).thenReturn(new PolicyInfo(5, 3600));
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(0);
            when(participationRepository.findReleaseTime(SUBJECT_ID)).thenReturn(null);
            when(participationRepository.existsBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(false);
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize(anyString(), any())).thenReturn(true);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isNotEqualTo(Decision.Reason.COOLDOWN);
        }

        @Test
        @DisplayName("cooldown настроен, но прошёл → субъект может участвовать")
        void cooldownExpired_subjectEligible() {
            ExperimentDecisionInfo exp = runningExperiment();
            Instant lastRelease = Instant.now().minusSeconds(7200);

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(decisionConfigCache.loadPolicy()).thenReturn(new PolicyInfo(5, 3600));
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(0);
            when(participationRepository.findReleaseTime(SUBJECT_ID)).thenReturn(lastRelease);
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize(anyString(), any())).thenReturn(true);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isNotEqualTo(Decision.Reason.COOLDOWN);
        }
    }

    @Nested
    @DisplayName("targeting")
    class Targeting {

        @Test
        @DisplayName("таргетинг не совпадает → reason=DEFAULT")
        void targetingMismatch_returnsDefault() {
            ExperimentDecisionInfo exp = runningExperiment();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(0);
            when(targetingEngine.evaluate(any(), any())).thenReturn(false);
            when(valueTypeValidator.deserialize("false", FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isEqualTo(Decision.Reason.DEFAULT);
        }
    }

    @Nested
    @DisplayName("traffic sampling")
    class TrafficSampling {

        @Test
        @DisplayName("субъект вне трафика эксперимента → reason=TRAFFIC_EXCLUDED")
        void outsideTraffic_returnsTrafficExcluded() {
            VariantDecisionInfo v = new VariantDecisionInfo(
                    UUID.randomUUID(), "c", "false", new BigDecimal("0.0001"), true);
            ExperimentDecisionInfo exp = new ExperimentDecisionInfo(
                    UUID.randomUUID(), ExperimentStatus.RUNNING,
                    new BigDecimal("0.0001"), List.of(), 0, BigDecimal.ZERO, "salt", null, List.of(v));

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(0);
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize("false", FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            double actualPercentage = MurmurHash3.percentage(exp.salt(), SUBJECT_ID);
            if (actualPercentage < 0.0001) {
                return;
            }

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isEqualTo(Decision.Reason.TRAFFIC_EXCLUDED);
        }
    }

    @Nested
    @DisplayName("успешное назначение варианта")
    class SuccessfulAssignment {

        @Test
        @DisplayName("новый субъект попадает в трафик → reason=EXPERIMENT, участие записано")
        void newSubject_getsVariant_participationRecorded() {
            ExperimentDecisionInfo exp = runningExperiment();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(0);
            when(participationRepository.existsBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(false);
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize(anyString(), any())).thenReturn(true);

            DecideResponse response = service.decide(request(FLAG_KEY));

            DecideResponse.FlagDecision d = response.getDecisions().get(FLAG_KEY);
            assertThat(d.getReason()).isEqualTo(Decision.Reason.EXPERIMENT);
            assertThat(d.getExperimentId()).isEqualTo(exp.id());
            verify(participationRepository).save(any(SubjectParticipation.class));
        }

        @Test
        @DisplayName("эксперимент без вариантов → reason=DEFAULT (assignment failed)")
        void noVariants_returnsDefault() {
            ExperimentDecisionInfo exp = new ExperimentDecisionInfo(
                    UUID.randomUUID(), ExperimentStatus.RUNNING,
                    new BigDecimal("1.0"), List.of(), 0, BigDecimal.ZERO, "s", null, List.of());

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(0);
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize("false", FeatureFlag.ValueType.BOOLEAN)).thenReturn(false);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isEqualTo(Decision.Reason.DEFAULT);
        }

        @Test
        @DisplayName("already recorded participation → skips save")
        void alreadyRecorded_skipsSave() {
            ExperimentDecisionInfo exp = runningExperiment();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(0);
            when(participationRepository.existsBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(true);
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize(anyString(), any())).thenReturn(true);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isEqualTo(Decision.Reason.EXPERIMENT);
            verify(participationRepository, never()).save(any(SubjectParticipation.class));
        }

        @Test
        @DisplayName("recordParticipation failure → logged but no exception")
        void recordParticipationFailure_logged() {
            ExperimentDecisionInfo exp = runningExperiment();

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(0);
            when(participationRepository.existsBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(false);
            when(participationRepository.save(any(SubjectParticipation.class)))
                    .thenThrow(new RuntimeException("DB error"));
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize(anyString(), any())).thenReturn(true);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isEqualTo(Decision.Reason.EXPERIMENT);
        }

        @Test
        @DisplayName("дефолтная политика — лимит 5, cooldown 0")
        void defaultPolicy_appliedWhenNotInDb() {
            ExperimentDecisionInfo exp = runningExperiment();
            when(decisionConfigCache.loadPolicy()).thenReturn(new PolicyInfo(5, 0));

            when(decisionConfigCache.findFlag(FLAG_KEY)).thenReturn(booleanFlag());
            when(decisionConfigCache.findRunningExperiment(FLAG_KEY)).thenReturn(exp);
            when(participationRepository.findActiveExperimentIdInAnyDomain(anyString(), any())).thenReturn(null);
            when(participationRepository.findBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(null);
            when(participationRepository.countActiveBySubjectId(SUBJECT_ID)).thenReturn(4);
            when(participationRepository.existsBySubjectIdAndExperimentId(SUBJECT_ID, exp.id())).thenReturn(false);
            when(targetingEngine.evaluate(any(), any())).thenReturn(true);
            when(valueTypeValidator.deserialize(anyString(), any())).thenReturn(true);

            DecideResponse response = service.decide(request(FLAG_KEY));

            assertThat(response.getDecisions().get(FLAG_KEY).getReason()).isEqualTo(Decision.Reason.EXPERIMENT);
        }
    }

    @Nested
    @DisplayName("findById")
    class FindById {

        @Test
        @DisplayName("found → returns decision")
        void found() {
            UUID decisionId = UUID.randomUUID();
            Decision d = Decision.builder().subjectId("s").flagKey("k").value("v")
                    .reason(Decision.Reason.DEFAULT).build();
            when(decisionRepository.findById(decisionId)).thenReturn(java.util.Optional.of(d));

            assertThat(service.findById(decisionId)).isEqualTo(d);
        }

        @Test
        @DisplayName("not found → DECISION_NOT_FOUND")
        void notFound() {
            UUID decisionId = UUID.randomUUID();
            when(decisionRepository.findById(decisionId)).thenReturn(java.util.Optional.empty());

            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.findById(decisionId))
                    .isInstanceOf(com.halcyon.platform.common.infrastructure.web.exception.NotFoundException.class)
                    .extracting("errorCode")
                    .isEqualTo(com.halcyon.platform.common.infrastructure.web.exception.ErrorCode.DECISION_NOT_FOUND);
        }
    }
}
