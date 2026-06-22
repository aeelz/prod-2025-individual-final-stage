package com.halcyon.platform.iam.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.iam.domain.model.User;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

@Schema(description = "Данные для создания нового пользователя")
public record CreateUserRequest(

                                @Schema(description = "ФИО сотрудника", example = "Иванов Иван Иванович")
                                @NotBlank(message = "FullName is required")
                                @Size(min = 3, max = 50, message = "FullName must be between 3 and 50 characters")
                                @Pattern(
                                        regexp = "^[a-zA-Zа-яА-ЯёЁ\\s]+$",
                                        message = "FullName may only contain eng & rus letters and spaces") String fullName,

                                @Schema(description = "Корпоративный email", example = "ivanov@lotty.internal")
                                @NotBlank(message = "Email is required")
                                @Size(max = 255, message = "Email must not exceed 255 characters")
                                @Email(
                                        regexp = "^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$",
                                        message = "Must be a valid email address") String email,

                                @Schema(description = "Роль пользователя. Допустимые значения: ADMIN, EXPERIMENTER, APPROVER, VIEWER",
                                        example = "EXPERIMENTER")
                                @NotNull(message = "Role is required")
                                @ValidEnum(enumClass = User.Role.class) String role) {

    public User.Role roleAsEnum() {
        return User.Role.valueOf(role);
    }
}
