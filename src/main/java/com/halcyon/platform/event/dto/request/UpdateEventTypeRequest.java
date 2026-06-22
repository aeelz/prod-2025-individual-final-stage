package com.halcyon.platform.event.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Частичное обновление типа события (все поля опциональны)")
public record UpdateEventTypeRequest(

                                     @Schema(description = "Новое название")
                                     @Size(max = 500, message = "name must not exceed 500 characters") String name,

                                     @Schema(description = "Новое описание")
                                     @Size(max = 5000,
                                             message = "description must not exceed 5000 characters") String description,

                                     @Schema(description = "Новая JSON-схема обязательных полей") Object requiredFields,

                                     @Schema(description = "Требует ли событие предшествующего exposure") Boolean requiresExposure,

                                     @Schema(description = "Активен ли тип события") Boolean isActive) {}
