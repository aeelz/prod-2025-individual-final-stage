package com.halcyon.platform.event.dto.response;

import com.halcyon.platform.iam.dto.response.PageMeta;
import java.util.List;
import org.springframework.data.domain.Page;

public record EventTypeListResponse(

                                    List<EventTypeResponse> content,
                                    PageMeta page) {

    public static EventTypeListResponse of(Page<EventTypeResponse> page) {
        return new EventTypeListResponse(page.getContent(), PageMeta.of(page));
    }
}
