package com.halcyon.platform.iam.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Данные для входа")
public record LoginRequest(

                           @Schema(description = "Email сотрудника", example = "ivanov@lotty.internal")
                           @NotBlank(message = "Email is required")
                           @Size(max = 255, message = "Email must not exceed 255 characters")
                           @Email(
                                   regexp = "^[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}$",
                                   message = "Must be a valid email address") String email,

                           @Schema(description = "Пароль", example = "Secure@2024")
                           @NotBlank(message = "Password is required")
                           @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters")
                           @Pattern(
                                   regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
                                   message = "Password must contain at least one letter and one digit") String password) {}
