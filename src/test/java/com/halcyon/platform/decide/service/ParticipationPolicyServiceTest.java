package com.halcyon.platform.decide.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.decide.domain.model.ParticipationPolicy;
import com.halcyon.platform.decide.domain.repository.ParticipationPolicyRepository;
import com.halcyon.platform.decide.dto.request.UpsertParticipationPolicyRequest;
import com.halcyon.platform.decide.dto.response.ParticipationPolicyResponse;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("ParticipationPolicyService")
class ParticipationPolicyServiceTest {

    private ParticipationPolicyRepository repository;
    private ParticipationPolicyService service;

    @BeforeEach
    void setUp() {
        repository = mock(ParticipationPolicyRepository.class);
        var decisionConfigCache = mock(com.halcyon.platform.decide.cache.DecisionConfigCache.class);
        service = new ParticipationPolicyService(repository, decisionConfigCache);
    }

    @Nested
    @DisplayName("get")
    class Get {

        @Test
        @DisplayName("existing global policy → returns it")
        void existingPolicy() {
            ParticipationPolicy policy = ParticipationPolicy.builder()
                    .id(UUID.randomUUID())
                    .maxConcurrentExperiments(3)
                    .cooldownSeconds(120)
                    .isGlobal(true)
                    .build();
            when(repository.findByIsGlobalTrue()).thenReturn(Optional.of(policy));

            ParticipationPolicyResponse response = service.get();

            assertThat(response.maxConcurrentExperiments()).isEqualTo(3);
            assertThat(response.cooldownSeconds()).isEqualTo(120);
            assertThat(response.isGlobal()).isTrue();
            assertThat(response.id()).isEqualTo(policy.getId());
        }

        @Test
        @DisplayName("no global policy → returns defaults")
        void noPolicy_defaults() {
            when(repository.findByIsGlobalTrue()).thenReturn(Optional.empty());

            ParticipationPolicyResponse response = service.get();

            assertThat(response.maxConcurrentExperiments()).isEqualTo(5);
            assertThat(response.cooldownSeconds()).isEqualTo(0);
        }
    }

    @Nested
    @DisplayName("upsert")
    class Upsert {

        @Test
        @DisplayName("create new policy → saved with correct values")
        void createNew() {
            when(repository.findByIsGlobalTrue()).thenReturn(Optional.empty());
            when(repository.save(any())).thenAnswer(inv -> {
                ParticipationPolicy p = inv.getArgument(0);
                p.setId(UUID.randomUUID());
                return p;
            });

            ParticipationPolicyResponse response = service.upsert(
                    new UpsertParticipationPolicyRequest(10, 300));

            assertThat(response.maxConcurrentExperiments()).isEqualTo(10);
            assertThat(response.cooldownSeconds()).isEqualTo(300);
        }

        @Test
        @DisplayName("update existing policy → values overwritten")
        void updateExisting() {
            ParticipationPolicy existing = ParticipationPolicy.builder()
                    .id(UUID.randomUUID())
                    .maxConcurrentExperiments(5)
                    .cooldownSeconds(0)
                    .isGlobal(true)
                    .build();
            when(repository.findByIsGlobalTrue()).thenReturn(Optional.of(existing));
            when(repository.save(any())).thenReturn(existing);

            ParticipationPolicyResponse response = service.upsert(
                    new UpsertParticipationPolicyRequest(2, 60));

            assertThat(response.maxConcurrentExperiments()).isEqualTo(2);
            assertThat(response.cooldownSeconds()).isEqualTo(60);
            assertThat(existing.getMaxConcurrentExperiments()).isEqualTo(2);
            assertThat(existing.getCooldownSeconds()).isEqualTo(60);
        }
    }
}
