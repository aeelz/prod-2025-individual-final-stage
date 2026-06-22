package com.halcyon.platform.experiment.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Set;
import java.util.UUID;

@Schema(description = "Создание или полная замена группы апруверов для экспериментатора")
public record UpsertApproverGroupRequest(

                                         @Schema(description = "Минимальное число апрувов для перевода эксперимента в APPROVED",
                                                 example = "2")
                                         @NotNull
                                         @Min(1) Integer minApprovals,

                                         @Schema(description = "Множество UUID пользователей-апруверов (не может быть пустым)")
                                         @NotNull
                                         @NotEmpty Set<UUID> approverIds) {}
