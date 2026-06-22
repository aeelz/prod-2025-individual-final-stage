package com.halcyon.platform.decide.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Текущая глобальная политика участия субъектов в экспериментах")
public record ParticipationPolicyResponse(

                                          @Schema(description = "Идентификатор записи политики") UUID id,

                                          @Schema(description = "Максимальное число одновременно активных экспериментов для одного субъекта",
                                                  example = "5") Integer maxConcurrentExperiments,

                                          @Schema(description = "Минимальная пауза (в секундах) между завершением одного эксперимента и попаданием в следующий",
                                                  example = "0") Integer cooldownSeconds,

                                          @Schema(description = "Является ли политика глобальной") Boolean isGlobal,

                                          @Schema(description = "Время создания записи") Instant createdAt) {}
