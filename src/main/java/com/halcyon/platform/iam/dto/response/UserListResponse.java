package com.halcyon.platform.iam.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.data.domain.Page;

@Schema(description = "Постраничный список пользователей")
public record UserListResponse(

                               @Schema(description = "Список пользователей текущей страницы") List<UserResponse> users,

                               PageMeta page) {

    public static UserListResponse of(Page<UserResponse> page) {
        return new UserListResponse(page.getContent(), PageMeta.of(page));
    }
}
