package com.halcyon.platform.decide.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Настройка глобальной политики участия субъектов в экспериментах")
public record UpsertParticipationPolicyRequest(

                                               @Schema(description = "Максимальное число одновременно активных экспериментов для одного субъекта",
                                                       example = "5")
                                               @NotNull(message = "maxConcurrentExperiments is required")
                                               @Min(value = 1, message = "maxConcurrentExperiments must be at least 1")
                                               @Max(value = 100,
                                                       message = "maxConcurrentExperiments must not exceed 100") Integer maxConcurrentExperiments,

                                               @Schema(description = "Минимальная пауза (в секундах) между завершением одного эксперимента и попаданием в следующий",
                                                       example = "0")
                                               @NotNull(message = "cooldownSeconds is required")
                                               @Min(value = 0,
                                                       message = "cooldownSeconds must be non-negative") Integer cooldownSeconds) {}
