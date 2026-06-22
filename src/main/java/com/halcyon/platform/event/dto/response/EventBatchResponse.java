package com.halcyon.platform.event.dto.response;

import java.util.List;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EventBatchResponse {

    private int accepted;
    private int duplicates;
    private int rejected;
    private List<EventError> errors;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class EventError {

        private int index;
        private String eventId;
        private String reason;
    }
}
