package com.halcyon.platform.experiment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.halcyon.platform.common.infrastructure.web.exception.BusinessException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.dsl.service.TargetingEngine;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.domain.model.ExperimentMetric;
import com.halcyon.platform.experiment.domain.model.ExperimentVersion;
import com.halcyon.platform.experiment.domain.model.Variant;
import com.halcyon.platform.experiment.domain.repository.ExperimentRepository;
import com.halcyon.platform.experiment.domain.repository.ExperimentVersionRepository;
import com.halcyon.platform.experiment.domain.repository.GuardrailTriggerRepository;
import com.halcyon.platform.experiment.dto.request.CreateExperimentRequest;
import com.halcyon.platform.experiment.dto.request.ExperimentSearchRequest;
import com.halcyon.platform.experiment.dto.request.MetricRequest;
import com.halcyon.platform.experiment.dto.request.UpdateExperimentRequest;
import com.halcyon.platform.experiment.dto.request.VariantRequest;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
import com.halcyon.platform.experiment.enums.ExperimentStatus;
import com.halcyon.platform.experiment.mapper.ExperimentMapper;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.service.FeatureFlagService;
import com.halcyon.platform.flag.service.ValueTypeValidator;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.UserService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("ExperimentService")
class ExperimentServiceTest {

    private ExperimentRepository experimentRepository;
    private ExperimentValidationService validationService;
    private FeatureFlagService featureFlagService;
    private UserService userService;
    private TargetingEngine targetingEngine;
    private ObjectMapper objectMapper;
    private ValueTypeValidator valueTypeValidator;
    private ExperimentMapper experimentMapper;
    private ExperimentVersionRepository versionRepository;
    private GuardrailTriggerRepository guardrailTriggerRepository;
    private ExperimentService service;

    private final UUID experimentId = UUID.randomUUID();
    private final UUID ownerId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        experimentRepository = mock(ExperimentRepository.class);
        validationService = mock(ExperimentValidationService.class);
        featureFlagService = mock(FeatureFlagService.class);
        userService = mock(UserService.class);
        targetingEngine = mock(TargetingEngine.class);
        objectMapper = mock(ObjectMapper.class);
        valueTypeValidator = mock(ValueTypeValidator.class);
        experimentMapper = mock(ExperimentMapper.class);
        versionRepository = mock(ExperimentVersionRepository.class);
        guardrailTriggerRepository = mock(GuardrailTriggerRepository.class);

        service = new ExperimentService(
                experimentRepository,
                validationService,
                featureFlagService,
                userService,
                targetingEngine,
                objectMapper,
                valueTypeValidator,
                experimentMapper,
                versionRepository,
                guardrailTriggerRepository);
    }

    private FeatureFlag booleanFlag() {
        return FeatureFlag.builder()
                .key("btn_color")
                .valueType(FeatureFlag.ValueType.BOOLEAN)
                .defaultValue("false")
                .build();
    }

    private User owner() {
        return User.builder().id(ownerId).build();
    }

    private UserPrincipal ownerPrincipal() {
        return new UserPrincipal(ownerId, "owner@test.com", User.Role.EXPERIMENTER);
    }

    private Experiment draftExperiment() {
        return Experiment.builder()
                .id(experimentId)
                .status(ExperimentStatus.DRAFT)
                .featureFlag(booleanFlag())
                .owner(owner())
                .name("Test Exp")
                .trafficPercentage(new BigDecimal("0.5"))
                .conflictDomains(new ArrayList<>())
                .bid(BigDecimal.ZERO)
                .salt("testsalt")
                .build();
    }

    private Experiment runningExperiment() {
        Experiment exp = draftExperiment();
        exp.setStatus(ExperimentStatus.RUNNING);
        return exp;
    }

    private ExperimentResponse stubResponse() {
        return ExperimentResponse.builder().id(experimentId).status("DRAFT").build();
    }

    private CreateExperimentRequest createRequest() {
        List<VariantRequest> variants = List.of(
                new VariantRequest("control", "false", new BigDecimal("0.25"), true),
                new VariantRequest("treatment", "true", new BigDecimal("0.25"), false));
        List<MetricRequest> metrics = List.of(new MetricRequest("clicks", true));
        return new CreateExperimentRequest(
                "btn_color", "Test Exp", null,
                new BigDecimal("0.5"), new ArrayList<>(), 0, BigDecimal.ZERO, null, variants, metrics, null);
    }

    private void stubMapperAndPersistence(Experiment savedExp) throws JsonProcessingException {
        when(experimentMapper.toVariant(any())).thenReturn(
                Variant.builder()
                        .id(UUID.randomUUID()).key("control").isControl(true)
                        .value("false").weight(new BigDecimal("0.25")).build());
        when(experimentMapper.toMetric(any())).thenReturn(
                ExperimentMetric.builder().key("clicks").isPrimary(true).build());
        when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
        when(objectMapper.writeValueAsString(any())).thenReturn("{}");
        when(valueTypeValidator.validateAndSerialize(any(), any())).thenReturn("serialized");
        when(experimentRepository.save(any())).thenReturn(savedExp);
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("флаг не найден → FLAG_NOT_FOUND")
        void flagNotFound_throws() {
            when(featureFlagService.findByKey("btn_color"))
                    .thenThrow(new NotFoundException(ErrorCode.FLAG_NOT_FOUND, "btn_color"));

            assertThatThrownBy(() -> service.create(createRequest(), ownerPrincipal()))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.FLAG_NOT_FOUND);
        }

        @Test
        @DisplayName("владелец не найден → USER_NOT_FOUND")
        void ownerNotFound_throws() {
            when(featureFlagService.findByKey("btn_color")).thenReturn(booleanFlag());
            when(userService.findById(ownerId))
                    .thenThrow(new NotFoundException(ErrorCode.USER_NOT_FOUND, ownerId.toString()));

            assertThatThrownBy(() -> service.create(createRequest(), ownerPrincipal()))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.USER_NOT_FOUND);
        }

        @Test
        @DisplayName("валидация вариантов падает → INVALID_VARIANTS пробрасывается")
        void invalidVariants_throws() {
            when(featureFlagService.findByKey("btn_color")).thenReturn(booleanFlag());
            when(userService.findById(ownerId)).thenReturn(owner());
            doThrow(new BusinessException(ErrorCode.INVALID_VARIANTS, "bad variants"))
                    .when(validationService).validateVariants(any(), any(), any());

            assertThatThrownBy(() -> service.create(createRequest(), ownerPrincipal()))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_VARIANTS);
        }

        @Test
        @DisplayName("targeting engine отклоняет правила → INVALID_DSL_SYNTAX пробрасывается")
        void invalidTargetingRules_throws() {
            when(featureFlagService.findByKey("btn_color")).thenReturn(booleanFlag());
            when(userService.findById(ownerId)).thenReturn(owner());
            doThrow(new BusinessException(ErrorCode.INVALID_DSL_SYNTAX, "bad dsl"))
                    .when(targetingEngine).validateRules(any());

            assertThatThrownBy(() -> service.create(createRequest(), ownerPrincipal()))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }

        @Test
        @DisplayName("успех → эксперимент сохранён, версия-снапшот создана")
        void success_experimentSavedWithVersionSnapshot() throws JsonProcessingException {
            Experiment savedExp = draftExperiment();
            when(featureFlagService.findByKey("btn_color")).thenReturn(booleanFlag());
            when(userService.findById(ownerId)).thenReturn(owner());
            stubMapperAndPersistence(savedExp);

            ExperimentResponse response = service.create(createRequest(), ownerPrincipal());

            assertThat(response).isNotNull();
            assertThat(response.id()).isEqualTo(experimentId);
            verify(validationService).validateGuardrails(any());
            verify(experimentRepository).save(any(Experiment.class));
            verify(versionRepository).save(any(ExperimentVersion.class));
        }

        @Test
        @DisplayName("новый эксперимент создаётся в статусе DRAFT")
        void newExperiment_statusIsDraft() throws JsonProcessingException {
            Experiment savedExp = draftExperiment();
            when(featureFlagService.findByKey("btn_color")).thenReturn(booleanFlag());
            when(userService.findById(ownerId)).thenReturn(owner());
            stubMapperAndPersistence(savedExp);

            service.create(createRequest(), ownerPrincipal());

            verify(experimentRepository).save(argThat(e -> e.getStatus() == ExperimentStatus.DRAFT));
        }

        @Test
        @DisplayName("salt генерируется автоматически (не null, не пустой)")
        void saltIsAutoGenerated() throws JsonProcessingException {
            Experiment savedExp = draftExperiment();
            when(featureFlagService.findByKey("btn_color")).thenReturn(booleanFlag());
            when(userService.findById(ownerId)).thenReturn(owner());
            stubMapperAndPersistence(savedExp);

            service.create(createRequest(), ownerPrincipal());

            verify(experimentRepository).save(argThat(e -> e.getSalt() != null && !e.getSalt().isBlank()));
        }
    }

    @Nested
    @DisplayName("update")
    class Update {

        @Test
        @DisplayName("эксперимент не найден → EXPERIMENT_NOT_FOUND")
        void notFound_throws() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(experimentId,
                    new UpdateExperimentRequest("name", null, null, null, null, null, null, null, null, null),
                    ownerPrincipal()))
                            .isInstanceOf(NotFoundException.class)
                            .extracting("errorCode").isEqualTo(ErrorCode.EXPERIMENT_NOT_FOUND);
        }

        @Test
        @DisplayName("эксперимент заморожен (RUNNING) → CANNOT_MODIFY_EXPERIMENT")
        void frozenExperiment_throws() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(runningExperiment()));

            assertThatThrownBy(() -> service.update(experimentId,
                    new UpdateExperimentRequest("name", null, null, null, null, null, null, null, null, null),
                    ownerPrincipal()))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode").isEqualTo(ErrorCode.CANNOT_MODIFY_EXPERIMENT);
        }

        @Test
        @DisplayName("PAUSED эксперимент заморожен → CANNOT_MODIFY_EXPERIMENT")
        void pausedExperiment_frozen_throws() {
            Experiment exp = draftExperiment();
            exp.setStatus(ExperimentStatus.PAUSED);
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));

            assertThatThrownBy(() -> service.update(experimentId,
                    new UpdateExperimentRequest("name", null, null, null, null, null, null, null, null, null),
                    ownerPrincipal()))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode").isEqualTo(ErrorCode.CANNOT_MODIFY_EXPERIMENT);
        }

        @Test
        @DisplayName("обновление name и description в DRAFT → поля обновлены")
        void updateNameAndDescription_success() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(experimentRepository.save(any())).thenReturn(exp);
            when(userService.findById(ownerId)).thenReturn(owner());
            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
            when(objectMapper.writeValueAsString(any())).thenReturn("{}");

            service.update(experimentId,
                    new UpdateExperimentRequest("New Name", "New Desc", null, null, null, null, null, null, null, null),
                    ownerPrincipal());

            assertThat(exp.getName()).isEqualTo("New Name");
            assertThat(exp.getDescription()).isEqualTo("New Desc");
            verify(experimentRepository).save(exp);
        }

        @Test
        @DisplayName("null поля в запросе не перезаписывают существующие значения")
        void nullFieldsDoNotOverwrite() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            exp.setName("Original Name");
            exp.setDescription("Original Desc");
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(experimentRepository.save(any())).thenReturn(exp);
            when(userService.findById(ownerId)).thenReturn(owner());
            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
            when(objectMapper.writeValueAsString(any())).thenReturn("{}");

            service.update(experimentId,
                    new UpdateExperimentRequest(null, null, null, null, null, null, null, null, null, null),
                    ownerPrincipal());

            assertThat(exp.getName()).isEqualTo("Original Name");
            assertThat(exp.getDescription()).isEqualTo("Original Desc");
        }

        @Test
        @DisplayName("невалидные варианты при обновлении → INVALID_VARIANTS")
        void updateWithInvalidVariants_throws() {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            doThrow(new BusinessException(ErrorCode.INVALID_VARIANTS, "bad"))
                    .when(validationService).validateVariants(any(), any(), any());

            List<VariantRequest> badVariants = List.of(
                    new VariantRequest("a", "v", BigDecimal.ONE, true));

            assertThatThrownBy(() -> service.update(experimentId,
                    new UpdateExperimentRequest(null, null, null, null, null, null, null, badVariants, null, null),
                    ownerPrincipal()))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode").isEqualTo(ErrorCode.INVALID_VARIANTS);
        }

        @Test
        @DisplayName("версия инкрементируется при каждом обновлении")
        void versionIncrements() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            int originalVersion = exp.getVersion();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(experimentRepository.save(any())).thenReturn(exp);
            when(userService.findById(ownerId)).thenReturn(owner());
            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
            when(objectMapper.writeValueAsString(any())).thenReturn("{}");

            service.update(experimentId,
                    new UpdateExperimentRequest("name", null, null, null, null, null, null, null, null, null),
                    ownerPrincipal());

            assertThat(exp.getVersion()).isEqualTo(originalVersion + 1);
        }

        @Test
        @DisplayName("обновление trafficPercentage изменяет поле")
        void updateTrafficPercentage() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            BigDecimal newTraffic = new BigDecimal("0.8");
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(experimentRepository.save(any())).thenReturn(exp);
            when(userService.findById(ownerId)).thenReturn(owner());
            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
            when(objectMapper.writeValueAsString(any())).thenReturn("{}");

            service.update(experimentId,
                    new UpdateExperimentRequest(null, null, newTraffic, null, null, null, null, null, null, null),
                    ownerPrincipal());

            assertThat(exp.getTrafficPercentage()).isEqualByComparingTo(newTraffic);
        }

        @Test
        @DisplayName("снапшот версии сохраняется после обновления")
        void versionSnapshotSaved() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(experimentRepository.save(any())).thenReturn(exp);
            when(userService.findById(ownerId)).thenReturn(owner());
            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
            when(objectMapper.writeValueAsString(any())).thenReturn("{}");

            service.update(experimentId,
                    new UpdateExperimentRequest("v2", null, null, null, null, null, null, null, null, null),
                    ownerPrincipal());

            verify(versionRepository).save(any(ExperimentVersion.class));
        }
    }

    @Nested
    @DisplayName("delete")
    class Delete {

        @Test
        @DisplayName("не найден → EXPERIMENT_NOT_FOUND")
        void notFound_throws() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.delete(experimentId))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.EXPERIMENT_NOT_FOUND);
        }

        @Test
        @DisplayName("заморожен (RUNNING) → CANNOT_MODIFY_EXPERIMENT")
        void frozen_throws() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(runningExperiment()));

            assertThatThrownBy(() -> service.delete(experimentId))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.CANNOT_MODIFY_EXPERIMENT);
        }

        @Test
        @DisplayName("заморожен (COMPLETED) → CANNOT_MODIFY_EXPERIMENT")
        void completedFrozen_throws() {
            Experiment exp = draftExperiment();
            exp.setStatus(ExperimentStatus.COMPLETED);
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));

            assertThatThrownBy(() -> service.delete(experimentId))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.CANNOT_MODIFY_EXPERIMENT);
        }

        @Test
        @DisplayName("статус DRAFT → эксперимент удалён")
        void draft_deleted() {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));

            service.delete(experimentId);

            verify(experimentRepository).delete(exp);
        }

        @Test
        @DisplayName("статус REJECTED → удалён (редактируемый статус)")
        void rejected_deleted() {
            Experiment exp = draftExperiment();
            exp.setStatus(ExperimentStatus.REJECTED);
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));

            service.delete(experimentId);

            verify(experimentRepository).delete(exp);
        }
    }

    @Nested
    @DisplayName("getById")
    class GetById {

        @Test
        @DisplayName("не найден → EXPERIMENT_NOT_FOUND")
        void notFound_throws() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getById(experimentId))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.EXPERIMENT_NOT_FOUND);
        }

        @Test
        @DisplayName("найден → возвращается ExperimentResponse")
        void found_returnsResponse() {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());

            ExperimentResponse response = service.getById(experimentId);

            assertThat(response).isNotNull();
            assertThat(response.id()).isEqualTo(experimentId);
        }
    }

    @Nested
    @DisplayName("findById")
    class FindById {

        @Test
        @DisplayName("существующий id → возвращается объект эксперимента")
        void found_returnsExperiment() {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));

            Experiment found = service.findById(experimentId);

            assertThat(found).isEqualTo(exp);
        }

        @Test
        @DisplayName("несуществующий id → EXPERIMENT_NOT_FOUND")
        void missing_throws() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.findById(experimentId))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.EXPERIMENT_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("getAll")
    class GetAll {

        @Test
        @DisplayName("search with text → sets search pattern")
        void withSearchText() {
            var searchReq = new ExperimentSearchRequest(null, null, "test");
            var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
            when(experimentRepository.findAllFiltered(any(), any(), any(), any()))
                    .thenReturn(org.springframework.data.domain.Page.empty());

            service.getAll(searchReq, pageable);

            verify(experimentRepository).findAllFiltered(
                    eq(null), eq(null), eq("%test%"), any());
        }

        @Test
        @DisplayName("blank search → null pattern")
        void blankSearch() {
            var searchReq = new ExperimentSearchRequest("flag1", null, "  ");
            var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
            when(experimentRepository.findAllFiltered(any(), any(), any(), any()))
                    .thenReturn(org.springframework.data.domain.Page.empty());

            service.getAll(searchReq, pageable);

            verify(experimentRepository).findAllFiltered(
                    eq("flag1"), eq(null), isNull(), any());
        }

        @Test
        @DisplayName("null search → null pattern")
        void nullSearch() {
            var searchReq = new ExperimentSearchRequest(null, null, null);
            var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
            when(experimentRepository.findAllFiltered(any(), any(), any(), any()))
                    .thenReturn(org.springframework.data.domain.Page.empty());

            service.getAll(searchReq, pageable);

            verify(experimentRepository).findAllFiltered(
                    eq(null), eq(null), isNull(), any());
        }

        @Test
        @DisplayName("with status filter → passes status enum")
        void withStatusFilter() {
            var searchReq = new ExperimentSearchRequest(null, "DRAFT", null);
            var pageable = org.springframework.data.domain.PageRequest.of(0, 10);
            when(experimentRepository.findAllFiltered(any(), any(), any(), any()))
                    .thenReturn(org.springframework.data.domain.Page.empty());

            service.getAll(searchReq, pageable);

            verify(experimentRepository).findAllFiltered(
                    eq(null), eq(ExperimentStatus.DRAFT), isNull(), any());
        }
    }

    @Nested
    @DisplayName("getGuardrailTriggers")
    class GetGuardrailTriggers {

        @Test
        @DisplayName("эксперимент не найден → NotFoundException")
        void notFound_throws() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getGuardrailTriggers(experimentId))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.EXPERIMENT_NOT_FOUND);
        }

        @Test
        @DisplayName("нет триггеров → возвращается пустой список")
        void noTriggers_returnsEmpty() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(draftExperiment()));
            when(guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId))
                    .thenReturn(List.of());

            var result = service.getGuardrailTriggers(experimentId);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("triggers present → maps to GuardrailTriggerResponse")
        void triggersPresent_mapsCorrectly() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(draftExperiment()));
            var trigger = com.halcyon.platform.experiment.domain.model.GuardrailTrigger.builder()
                    .id(UUID.randomUUID()).experimentId(experimentId).guardrailId(UUID.randomUUID())
                    .metricKey("error_rate").threshold(new BigDecimal("0.05"))
                    .windowSeconds(3600).actualValue(new BigDecimal("0.08"))
                    .action(com.halcyon.platform.experiment.domain.model.Guardrail.Action.PAUSE)
                    .triggeredAt(java.time.Instant.now())
                    .build();
            when(guardrailTriggerRepository.findByExperimentIdOrderByTriggeredAtDesc(experimentId))
                    .thenReturn(List.of(trigger));

            var result = service.getGuardrailTriggers(experimentId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).metricKey()).isEqualTo("error_rate");
            assertThat(result.get(0).action()).isEqualTo("PAUSE");
        }
    }

    @Nested
    @DisplayName("getVersionHistory")
    class GetVersionHistory {

        @Test
        @DisplayName("эксперимент не найден → NotFoundException")
        void notFound_throws() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getVersionHistory(experimentId))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.EXPERIMENT_NOT_FOUND);
        }

        @Test
        @DisplayName("нет версий → возвращается пустой список")
        void noVersions_returnsEmpty() {
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(draftExperiment()));
            when(versionRepository.findByExperimentIdOrderByVersionAsc(experimentId))
                    .thenReturn(List.of());

            var result = service.getVersionHistory(experimentId);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("versions present → maps with parsed snapshot")
        void versionsPresent_mapsCorrectly() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));

            User changer = owner();
            var version = ExperimentVersion.builder()
                    .id(UUID.randomUUID()).experiment(exp)
                    .version(1).configSnapshot("{\"name\":\"Test\"}")
                    .changedBy(changer).changedAt(java.time.Instant.now())
                    .build();
            when(versionRepository.findByExperimentIdOrderByVersionAsc(experimentId))
                    .thenReturn(List.of(version));
            when(objectMapper.readTree("{\"name\":\"Test\"}"))
                    .thenReturn(new com.fasterxml.jackson.databind.ObjectMapper().readTree("{\"name\":\"Test\"}"));

            var result = service.getVersionHistory(experimentId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).version()).isEqualTo(1);
            assertThat(result.get(0).changedById()).isEqualTo(ownerId);
        }

        @Test
        @DisplayName("invalid snapshot JSON → raw string returned")
        void invalidSnapshotJson() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));

            User changer = owner();
            var version = ExperimentVersion.builder()
                    .id(UUID.randomUUID()).experiment(exp)
                    .version(1).configSnapshot("{bad")
                    .changedBy(changer).changedAt(java.time.Instant.now())
                    .build();
            when(versionRepository.findByExperimentIdOrderByVersionAsc(experimentId))
                    .thenReturn(List.of(version));
            when(objectMapper.readTree("{bad"))
                    .thenThrow(new com.fasterxml.jackson.core.JsonParseException(null, "bad"));

            var result = service.getVersionHistory(experimentId);

            assertThat(result).hasSize(1);
            assertThat(result.get(0).configSnapshot()).isEqualTo("{bad");
        }
    }

    @Nested
    @DisplayName("update edge cases")
    class UpdateEdgeCases {

        @Test
        @DisplayName("update with targeting rules → serializes and validates")
        void updateTargetingRules() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(experimentRepository.save(any())).thenReturn(exp);
            when(userService.findById(ownerId)).thenReturn(owner());
            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
            when(objectMapper.writeValueAsString(any())).thenReturn("{\"country\":\"US\"}");

            service.update(experimentId,
                    new UpdateExperimentRequest(null, null, null, null, null, null,
                            java.util.Map.of("country", "US"), null, null, null),
                    ownerPrincipal());

            verify(targetingEngine).validateRules("{\"country\":\"US\"}");
        }

        @Test
        @DisplayName("update with metrics → validates and replaces")
        void updateMetrics() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(experimentRepository.save(any())).thenReturn(exp);
            when(userService.findById(ownerId)).thenReturn(owner());
            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
            when(experimentMapper.toMetric(any())).thenReturn(
                    ExperimentMetric.builder().key("revenue").isPrimary(true).build());
            when(objectMapper.writeValueAsString(any())).thenReturn("{}");

            List<MetricRequest> metrics = List.of(new MetricRequest("revenue", true));
            service.update(experimentId,
                    new UpdateExperimentRequest(null, null, null, null, null, null, null, null, metrics, null),
                    ownerPrincipal());

            verify(validationService).validateMetrics(metrics);
        }

        @Test
        @DisplayName("update with guardrails → replaces guardrails")
        void updateGuardrails() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(experimentRepository.save(any())).thenReturn(exp);
            when(userService.findById(ownerId)).thenReturn(owner());
            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
            when(experimentMapper.toGuardrail(any())).thenReturn(
                    com.halcyon.platform.experiment.domain.model.Guardrail.builder()
                            .metricKey("err").threshold(BigDecimal.ONE).windowSeconds(60)
                            .action(com.halcyon.platform.experiment.domain.model.Guardrail.Action.PAUSE)
                            .build());
            when(objectMapper.writeValueAsString(any())).thenReturn("{}");

            var guardrails = List.of(
                    new com.halcyon.platform.experiment.dto.request.GuardrailRequest(
                            "err", BigDecimal.ONE, 60, "PAUSE"));
            service.update(experimentId,
                    new UpdateExperimentRequest(null, null, null, null, null, null, null, null, null, guardrails),
                    ownerPrincipal());

            verify(validationService).validateGuardrails(guardrails);
            verify(experimentMapper).toGuardrail(any());
        }

        @Test
        @DisplayName("update variants with explicit trafficPercentage → uses new traffic")
        void updateVariantsWithNewTraffic() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(experimentRepository.save(any())).thenReturn(exp);
            when(userService.findById(ownerId)).thenReturn(owner());
            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
            when(experimentMapper.toVariant(any())).thenReturn(
                    Variant.builder().key("a").value("v").weight(BigDecimal.ONE).build());
            when(valueTypeValidator.validateAndSerialize(any(), any())).thenReturn("v");
            when(objectMapper.writeValueAsString(any())).thenReturn("{}");

            BigDecimal newTraffic = new BigDecimal("0.9");
            List<VariantRequest> variants = List.of(new VariantRequest("a", "v", BigDecimal.ONE, true));
            service.update(experimentId,
                    new UpdateExperimentRequest(null, null, newTraffic, null, null, null, null, variants, null, null),
                    ownerPrincipal());

            verify(validationService).validateVariants(variants, newTraffic, FeatureFlag.ValueType.BOOLEAN);
        }

        @Test
        @DisplayName("serializeTargetingRules with invalid json → BusinessException")
        void serializeInvalidTargetingRules() throws JsonProcessingException {
            Experiment exp = draftExperiment();
            when(experimentRepository.findById(experimentId)).thenReturn(Optional.of(exp));
            when(objectMapper.writeValueAsString(any()))
                    .thenThrow(new com.fasterxml.jackson.core.JsonGenerationException("fail",
                            (com.fasterxml.jackson.core.JsonGenerator) null));

            assertThatThrownBy(() -> service.update(experimentId,
                    new UpdateExperimentRequest(null, null, null, null, null, null, "rules", null, null, null),
                    ownerPrincipal()))
                            .isInstanceOf(BusinessException.class)
                            .extracting("errorCode").isEqualTo(ErrorCode.INVALID_DSL_SYNTAX);
        }
    }

    @Nested
    @DisplayName("create edge cases")
    class CreateEdgeCases {

        @Test
        @DisplayName("null metrics and guardrails → no NPE")
        void nullMetricsAndGuardrails() throws JsonProcessingException {
            var request = new CreateExperimentRequest(
                    "btn_color", "Test", null,
                    new BigDecimal("0.5"), new ArrayList<>(), 0, BigDecimal.ZERO, null,
                    List.of(new VariantRequest("c", "v", new BigDecimal("0.5"), true)),
                    null, null);

            Experiment savedExp = draftExperiment();
            when(featureFlagService.findByKey("btn_color")).thenReturn(booleanFlag());
            when(userService.findById(ownerId)).thenReturn(owner());
            stubMapperAndPersistence(savedExp);

            ExperimentResponse response = service.create(request, ownerPrincipal());

            assertThat(response).isNotNull();
        }

        @Test
        @DisplayName("saveVersionSnapshot failure → logged but no exception")
        void versionSnapshotFailure() throws JsonProcessingException {
            Experiment savedExp = draftExperiment();
            when(featureFlagService.findByKey("btn_color")).thenReturn(booleanFlag());
            when(userService.findById(ownerId)).thenReturn(owner());
            when(experimentMapper.toVariant(any())).thenReturn(
                    Variant.builder().key("c").value("v").weight(BigDecimal.ONE).build());
            when(experimentMapper.toMetric(any())).thenReturn(
                    ExperimentMetric.builder().key("clicks").isPrimary(true).build());
            when(valueTypeValidator.validateAndSerialize(any(), any())).thenReturn("v");
            when(experimentRepository.save(any())).thenReturn(savedExp);

            when(experimentMapper.toExperimentResponse(any(), any(), any(), any())).thenReturn(stubResponse());
            when(objectMapper.writeValueAsString(any()))
                    .thenThrow(new com.fasterxml.jackson.core.JsonGenerationException("fail",
                            (com.fasterxml.jackson.core.JsonGenerator) null));

            ExperimentResponse response = service.create(createRequest(), ownerPrincipal());

            assertThat(response).isNotNull();
            verify(versionRepository, never()).save(any());
        }
    }
}
