package com.halcyon.platform.notification.service;

import com.halcyon.platform.notification.event.PlatformNotificationEvent;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public class NotificationMessageRenderer {

    public String renderSubject(String template, PlatformNotificationEvent event) {
        if (template != null && !template.isBlank()) {
            return replacePlaceholders(template, event);
        }
        return buildDefaultSubject(event);
    }

    public String renderBody(String template, PlatformNotificationEvent event) {
        if (template != null && !template.isBlank()) {
            return replacePlaceholders(template, event);
        }
        return buildDefaultBody(event);
    }

    private String buildDefaultSubject(PlatformNotificationEvent event) {
        String experimentName = event.getExperimentName() != null
                ? event.getExperimentName()
                : "Unknown";
        return "[%s] %s".formatted(event.getSeverity(), event.getEventType())
                + " — " + experimentName;
    }

    private String buildDefaultBody(PlatformNotificationEvent event) {
        var sb = new StringBuilder();
        sb.append("Event: ").append(event.getEventType()).append("\n");
        sb.append("Severity: ").append(event.getSeverity()).append("\n");

        if (event.getExperimentName() != null) {
            sb.append("Experiment: ").append(event.getExperimentName()).append("\n");
        }
        if (event.getExperimentId() != null) {
            sb.append("Experiment ID: ").append(event.getExperimentId()).append("\n");
        }
        if (event.getFlagKey() != null) {
            sb.append("Flag: ").append(event.getFlagKey()).append("\n");
        }

        Map<String, String> metadata = event.getMetadata();
        if (metadata != null && !metadata.isEmpty()) {
            sb.append("\nDetails:\n");
            metadata.forEach((k, v) -> sb.append("  ").append(k).append(": ").append(v).append("\n"));
        }

        return sb.toString();
    }

    private String replacePlaceholders(String template, PlatformNotificationEvent event) {
        String result = template;
        result = result.replace("{{eventType}}", str(event.getEventType()));
        result = result.replace("{{severity}}", str(event.getSeverity()));
        result = result.replace("{{experimentName}}", str(event.getExperimentName()));
        result = result.replace("{{experimentId}}", str(event.getExperimentId()));
        result = result.replace("{{flagKey}}", str(event.getFlagKey()));
        result = result.replace("{{sourceType}}", str(event.getSourceType()));
        result = result.replace("{{sourceId}}", str(event.getSourceId()));

        Map<String, String> metadata = event.getMetadata();
        if (metadata != null) {
            for (Map.Entry<String, String> entry : metadata.entrySet()) {
                result = result.replace("{{" + entry.getKey() + "}}", str(entry.getValue()));
            }
        }

        return result;
    }

    private String str(Object value) {
        return value != null
                ? value.toString()
                : "";
    }
}
