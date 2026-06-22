package com.halcyon.platform.decide.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.Map;

@Schema(description = "Запрос на получение решений по набору флагов для субъекта")
public record DecideRequest(

                            @Schema(description = "Идентификатор субъекта (пользователь, устройство и т.д.)",
                                    example = "user-42")
                            @NotBlank(message = "subjectId is required") String subjectId,

                            @Schema(description = "Атрибуты субъекта для таргетинга (произвольный набор пар ключ-значение)",
                                    example = "{\"country\": \"RU\", \"plan\": \"premium\"}") Map<String, Object> attributes,

                            @Schema(description = "Список ключей флагов, по которым нужно принять решение",
                                    example = "[\"dark_mode_enabled\", \"new_checkout\"]")
                            @NotEmpty(message = "flagKeys must not be empty") List<String> flagKeys) {}
