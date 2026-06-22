package com.halcyon.platform.notification.dto.response;

import com.halcyon.platform.iam.dto.response.PageMeta;
import java.util.List;
import org.springframework.data.domain.Page;

public record NotificationLogListResponse(

                                          List<NotificationLogResponse> content,
                                          PageMeta page) {

    public static NotificationLogListResponse of(Page<NotificationLogResponse> page) {
        return new NotificationLogListResponse(page.getContent(), PageMeta.of(page));
    }
}
