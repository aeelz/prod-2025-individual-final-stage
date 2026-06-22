package com.halcyon.platform.iam.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "Данные для активации аккаунта по invite-токену")
public record AcceptInviteRequest(

                                  @Schema(description = "Invite-токен полученный от Admin",
                                          example = "a1b2c3d4-e5f6-7890-abcd-ef1234567890")
                                  @NotBlank(message = "Invite token is required") String inviteToken,

                                  @Schema(description = "Пароль для нового аккаунта", example = "Secure@2024")
                                  @NotBlank(message = "Password is required")
                                  @Size(min = 8, max = 128, message = "Password must be between 8 and 128 characters")
                                  @Pattern(
                                          regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
                                          message = "Password must contain at least one letter and one digit") String password) {}
