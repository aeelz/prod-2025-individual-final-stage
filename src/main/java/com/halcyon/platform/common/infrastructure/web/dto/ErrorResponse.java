package com.halcyon.platform.common.infrastructure.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;

@Schema(description = "Единый формат ошибки API")
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ErrorResponse(

                            @Schema(description = "Машиночитаемый код ошибки", example = "USR_001") String code,

                            @Schema(description = "Человекочитаемое описание ошибки",
                                    example = "User not found: 550e8400-...") String message,

                            @Schema(description = "HTTP статус код", example = "404") int status,

                            @Schema(description = "Путь запроса вызвавшего ошибку", example = "/users/550e8400-...") String path,

                            @Schema(description = "Время возникновения ошибки",
                                    example = "2024-01-15T10:30:00Z") Instant timestamp,

                            @Schema(description = "Список нарушений валидации. Присутствует только при status=422",
                                    nullable = true) List<FieldViolation> validationErrors) {

    public static ErrorResponse of(String code, String message, int status, String path) {
        return new ErrorResponse(code, message, status, path, Instant.now(), null);
    }

    public static ErrorResponse ofValidation(String path, List<FieldViolation> violations) {
        return new ErrorResponse(
                "VALIDATION_OO1",
                "Request validation failed",
                422,
                path,
                Instant.now(),
                violations);
    }

    @Schema(description = "Нарушение валидации конкретного поля запроса")
    public record FieldViolation(

                                 @Schema(description = "Имя поля", example = "email") String field,

                                 @Schema(description = "Переданное значение, которое не прошло валидацию",
                                         example = "not-an-email",
                                         nullable = true) Object rejectedValue,

                                 @Schema(description = "Причина нарушения",
                                         example = "Must be a valid email address") String message) {}
}
