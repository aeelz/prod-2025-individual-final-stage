package com.halcyon.platform.event.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Запрос на создание типа события")
public record CreateEventTypeRequest(

                                     @Schema(description = "Уникальный ключ типа события (строчные буквы, цифры, подчёркивание)",
                                             example = "purchase")
                                     @NotBlank(message = "eventKey is required")
                                     @Size(max = 255, message = "eventKey must not exceed 255 characters")
                                     @Pattern(
                                             regexp = "^[a-z][a-z0-9_]*$",
                                             message = "eventKey must start with a lowercase letter and contain only lowercase letters, digits, and underscores") String eventKey,

                                     @Schema(description = "Человекочитаемое название типа события", example = "Покупка")
                                     @NotBlank(message = "name is required")
                                     @Size(max = 500, message = "name must not exceed 500 characters") String name,

                                     @Schema(description = "Описание типа события")
                                     @Size(max = 5000,
                                             message = "description must not exceed 5000 characters") String description,

                                     @Schema(description = "JSON-схема обязательных полей (произвольный объект)") Object requiredFields,

                                     @Schema(description = "Требует ли событие предшествующего exposure",
                                             example = "false") Boolean requiresExposure) {}
