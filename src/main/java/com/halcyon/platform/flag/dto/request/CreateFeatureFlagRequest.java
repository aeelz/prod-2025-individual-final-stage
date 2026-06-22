package com.halcyon.platform.flag.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.flag.domain.model.FeatureFlag;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Запрос на создание feature flag")
public record CreateFeatureFlagRequest(

                                       @Schema(description = "Уникальный ключ флага (строчные буквы, цифры, подчёркивание)",
                                               example = "dark_mode_enabled")
                                       @NotBlank(message = "Flag key is required")
                                       @Size(min = 1, max = 255, message = "Flag key must be between 1 and 255 characters")
                                       @Pattern(
                                               regexp = "^[a-z][a-z0-9_]*$",
                                               message = "Flag key must start with a lowercase letter and contain only lowercase letters, digits, and underscores") String flagKey,

                                       @Schema(description = "Тип значения флага",
                                               example = "BOOLEAN",
                                               allowableValues = {
                                                       "BOOLEAN",
                                                       "STRING",
                                                       "INTEGER",
                                                       "DOUBLE",
                                                       "JSON" })
                                       @NotNull(message = "Value type is required")
                                       @ValidEnum(enumClass = FeatureFlag.ValueType.class) String valueType,

                                       @Schema(description = "Значение флага по умолчанию (тип должен совпадать с valueType)",
                                               example = "false")
                                       @NotNull(message = "Default value is required") Object defaultValue,

                                       @Schema(description = "Описание флага")
                                       @Size(max = 2000,
                                               message = "Description must not exceed 2000 characters") String description){

    public FeatureFlag.ValueType valueTypeAsEnum() {
        return FeatureFlag.ValueType.valueOf(valueType);
    }
}
