package com.halcyon.platform.iam.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

@Schema(description = "Метаданные пагинации")
public record PageMeta(

                       @Schema(description = "Общее количество элементов", example = "42") long totalCount,

                       @Schema(description = "Общее количество страниц", example = "3") int totalPages,

                       @Schema(description = "Номер текущей страницы (начиная с 0)", example = "0") int currentPage,

                       @Schema(description = "Размер страницы", example = "20") int pageSize,

                       @Schema(description = "Есть ли следующая страница", example = "true") boolean hasNext,

                       @Schema(description = "Есть ли предыдущая страница", example = "false") boolean hasPrevious) {

    public static PageMeta of(Page<?> page) {
        return new PageMeta(
                page.getTotalElements(),
                page.getTotalPages(),
                page.getNumber(),
                page.getSize(),
                page.hasNext(),
                page.hasPrevious());
    }
}
