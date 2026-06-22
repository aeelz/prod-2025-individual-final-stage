package com.halcyon.platform.iam.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import org.springframework.data.domain.Page;

@Schema(description = "Постраничный список invite-токенов")
public record InviteListResponse(

                                 @Schema(description = "Список инвайтов текущей страницы") List<InviteInfoResponse> invites,

                                 PageMeta page) {

    public static InviteListResponse of(Page<InviteInfoResponse> page) {
        return new InviteListResponse(page.getContent(), PageMeta.of(page));
    }
}
