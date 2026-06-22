package com.halcyon.platform.flag.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.common.infrastructure.web.exception.ConflictException;
import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.domain.repository.FeatureFlagRepository;
import com.halcyon.platform.flag.dto.request.CreateFeatureFlagRequest;
import com.halcyon.platform.flag.dto.request.UpdateFeatureFlagRequest;
import com.halcyon.platform.flag.dto.response.FeatureFlagResponse;
import com.halcyon.platform.flag.mapper.FeatureFlagMapper;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.UserService;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("FeatureFlagService")
class FeatureFlagServiceTest {

    private FeatureFlagRepository repository;
    private FeatureFlagMapper mapper;
    private ValueTypeValidator valueTypeValidator;
    private UserService userService;
    private FeatureFlagService service;

    private final UUID userId = UUID.randomUUID();
    private final UserPrincipal principal = new UserPrincipal(userId, "test@test.com", User.Role.EXPERIMENTER);

    @BeforeEach
    void setUp() {
        repository = mock(FeatureFlagRepository.class);
        mapper = mock(FeatureFlagMapper.class);
        valueTypeValidator = mock(ValueTypeValidator.class);
        userService = mock(UserService.class);
        var decisionConfigCache = mock(com.halcyon.platform.decide.cache.DecisionConfigCache.class);
        service = new FeatureFlagService(repository, mapper, valueTypeValidator, userService, decisionConfigCache);
    }

    private FeatureFlag buildFlag(String key) {
        return FeatureFlag.builder()
                .id(UUID.randomUUID())
                .key(key)
                .valueType(FeatureFlag.ValueType.STRING)
                .defaultValue("green")
                .build();
    }

    private FeatureFlagResponse buildResponse(FeatureFlag flag) {
        return FeatureFlagResponse.builder()
                .id(flag.getId())
                .flagKey(flag.getKey())
                .valueType(flag.getValueType().name())
                .build();
    }

    @Nested
    @DisplayName("create")
    class Create {

        @Test
        @DisplayName("ключ уже существует → FLAG_KEY_ALREADY_CREATED")
        void duplicateKey_throws() {
            var request = new CreateFeatureFlagRequest("btn_color", "STRING", "green", null);
            when(repository.existsByKey("btn_color")).thenReturn(true);

            assertThatThrownBy(() -> service.create(request, principal))
                    .isInstanceOf(ConflictException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.FLAG_KEY_ALREADY_CREATED);
        }

        @Test
        @DisplayName("успех → флаг создан и сохранён")
        void success() {
            var request = new CreateFeatureFlagRequest("btn_color", "STRING", "green", null);
            FeatureFlag flag = buildFlag("btn_color");
            FeatureFlagResponse response = buildResponse(flag);

            when(repository.existsByKey("btn_color")).thenReturn(false);
            when(userService.findById(userId)).thenReturn(User.builder().id(userId).build());
            when(valueTypeValidator.validateAndSerialize(any(), any())).thenReturn("green");
            when(repository.saveAndFlush(any())).thenReturn(flag);
            when(mapper.toResponse(any())).thenReturn(response);

            FeatureFlagResponse result = service.create(request, principal);

            assertThat(result).isNotNull();
            assertThat(result.getFlagKey()).isEqualTo("btn_color");
            verify(repository).saveAndFlush(any(FeatureFlag.class));
        }
    }

    @Nested
    @DisplayName("getByKey")
    class GetByKey {

        @Test
        @DisplayName("найден → возвращается FeatureFlagResponse")
        void found() {
            FeatureFlag flag = buildFlag("btn_color");
            FeatureFlagResponse response = buildResponse(flag);

            when(repository.findByKey("btn_color")).thenReturn(Optional.of(flag));
            when(mapper.toResponse(any())).thenReturn(response);
            when(valueTypeValidator.validateAndSerialize(any(), any())).thenReturn("green");

            FeatureFlagResponse result = service.getByKey("btn_color");

            assertThat(result).isNotNull();
        }

        @Test
        @DisplayName("не найден → FLAG_NOT_FOUND")
        void notFound() {
            when(repository.findByKey("unknown")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getByKey("unknown"))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.FLAG_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("findByKey")
    class FindByKey {

        @Test
        @DisplayName("найден → возвращает FeatureFlag")
        void found() {
            FeatureFlag flag = buildFlag("btn");
            when(repository.findByKey("btn")).thenReturn(Optional.of(flag));

            assertThat(service.findByKey("btn")).isEqualTo(flag);
        }

        @Test
        @DisplayName("не найден → FLAG_NOT_FOUND")
        void notFound() {
            when(repository.findByKey("x")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.findByKey("x"))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.FLAG_NOT_FOUND);
        }
    }

    @Nested
    @DisplayName("getAll")
    class GetAll {

        @Test
        @DisplayName("with search text → builds search pattern")
        void withSearchText() {
            when(repository.findAllWithSearch(any(), any()))
                    .thenReturn(org.springframework.data.domain.Page.empty());

            service.getAll("test", org.springframework.data.domain.PageRequest.of(0, 10));

            verify(repository).findAllWithSearch(eq("%test%"), any());
        }

        @Test
        @DisplayName("blank search → null pattern")
        void blankSearch() {
            when(repository.findAllWithSearch(any(), any()))
                    .thenReturn(org.springframework.data.domain.Page.empty());

            service.getAll("  ", org.springframework.data.domain.PageRequest.of(0, 10));

            verify(repository).findAllWithSearch(isNull(), any());
        }

        @Test
        @DisplayName("null search → null pattern")
        void nullSearch() {
            when(repository.findAllWithSearch(any(), any()))
                    .thenReturn(org.springframework.data.domain.Page.empty());

            service.getAll(null, org.springframework.data.domain.PageRequest.of(0, 10));

            verify(repository).findAllWithSearch(isNull(), any());
        }
    }

    @Nested
    @DisplayName("updateDefaultValue")
    class UpdateDefaultValue {

        @Test
        @DisplayName("флаг не найден → FLAG_NOT_FOUND")
        void notFound_throws() {
            when(repository.findByKey("x")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.updateDefaultValue("x", new UpdateFeatureFlagRequest("new")))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode").isEqualTo(ErrorCode.FLAG_NOT_FOUND);
        }

        @Test
        @DisplayName("успех → значение обновлено и сохранено")
        void success() {
            FeatureFlag flag = buildFlag("btn");
            FeatureFlagResponse response = buildResponse(flag);

            when(repository.findByKey("btn")).thenReturn(Optional.of(flag));
            when(valueTypeValidator.validateAndSerialize(any(), any())).thenReturn("red");
            when(repository.saveAndFlush(any())).thenReturn(flag);
            when(mapper.toResponse(any())).thenReturn(response);

            FeatureFlagResponse result = service.updateDefaultValue("btn", new UpdateFeatureFlagRequest("red"));

            assertThat(result).isNotNull();
            verify(repository).saveAndFlush(flag);
            assertThat(flag.getDefaultValue()).isEqualTo("red");
        }
    }
}
