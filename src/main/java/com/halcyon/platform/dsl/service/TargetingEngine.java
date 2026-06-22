package com.halcyon.platform.dsl.service;

import com.halcyon.platform.dsl.evaluator.TargetingEvaluator;
import com.halcyon.platform.dsl.model.TargetingNode;
import com.halcyon.platform.dsl.parser.TargetingParser;
import com.halcyon.platform.dsl.parser.TargetingValidator;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class TargetingEngine {

    private final TargetingParser parser;
    private final TargetingEvaluator evaluator;
    private final TargetingValidator validator;

    public boolean evaluate(String rulesJson, Map<String, Object> attributes) {
        if (rulesJson == null || rulesJson.isBlank()) {
            return true;
        }

        if (attributes == null || attributes.isEmpty()) {
            log.trace("Targeting: no attributes provided");
            return false;
        }

        try {
            TargetingNode node = parser.parse(rulesJson);
            boolean result = evaluator.evaluate(node, attributes);

            log.trace("Targeting evaluated: result={}", result);

            return result;
        } catch (Exception e) {
            log.warn("Targeting evaluation failed, defaulting to false {}", e.getMessage());
            return false;
        }
    }

    public void validateRules(String rulesJson) {
        if (rulesJson == null || rulesJson.isBlank()) {
            return;
        }

        TargetingNode node = parser.parse(rulesJson);
        validator.validateOrThrow(node);
    }

    public TargetingNode parse(String rulesJson) {
        return parser.parse(rulesJson);
    }
}
