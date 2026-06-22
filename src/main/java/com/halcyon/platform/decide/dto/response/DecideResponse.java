package com.halcyon.platform.decide.dto.response;

import com.halcyon.platform.decide.domain.model.Decision;
import java.util.Map;
import java.util.UUID;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DecideResponse {

    private Map<String, FlagDecision> decisions;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class FlagDecision {

        private Object value;
        private UUID decisionId;
        private UUID experimentId;
        private String variantKey;
        private Decision.Reason reason;
    }
}
