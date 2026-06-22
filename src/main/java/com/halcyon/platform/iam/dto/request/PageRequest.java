package com.halcyon.platform.iam.dto.request;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;
import org.springdoc.core.annotations.ParameterObject;

@ParameterObject
@Getter
@Setter
@Schema(description = "Параметры пагинации")
public class PageRequest {

    @Parameter(description = "Номер страницы (начиная с 0)", example = "0")
    @Schema(description = "Номер страницы (начиная с 0)", example = "0", minimum = "0")
    @Min(value = 0, message = "Page number must be >= 0")
    private int page = 0;

    @Parameter(description = "Размер страницы", example = "20")
    @Schema(description = "Количество элементов на странице", example = "20", minimum = "1", maximum = "100")
    @Min(value = 1, message = "Page size must be >= 1")
    @Max(value = 100, message = "Page size must be <= 100")
    private int size = 20;
}
