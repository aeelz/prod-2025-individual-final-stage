package com.halcyon.platform.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.notification.enums.NotificationEventType;
import com.halcyon.platform.notification.enums.NotificationSeverity;
import com.halcyon.platform.notification.enums.SourceType;
import com.halcyon.platform.notification.event.PlatformNotificationEvent;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("NotificationMessageRenderer")
class NotificationMessageRendererTest {

    private NotificationMessageRenderer renderer;

    @BeforeEach
    void setUp() {
        renderer = new NotificationMessageRenderer();
    }

    private PlatformNotificationEvent buildEvent() {
        return PlatformNotificationEvent.builder()
                .eventType(NotificationEventType.EXPERIMENT_STARTED)
                .severity(NotificationSeverity.INFO)
                .sourceType(SourceType.EXPERIMENT)
                .sourceId(UUID.randomUUID())
                .experimentId(UUID.randomUUID())
                .experimentName("My Experiment")
                .flagKey("my_flag")
                .build();
    }

    @Nested
    @DisplayName("default rendering")
    class DefaultRendering {

        @Test
        @DisplayName("subject includes severity and event type")
        void defaultSubject() {
            var event = buildEvent();
            String subject = renderer.renderSubject(null, event);

            assertThat(subject).contains("INFO");
            assertThat(subject).contains("EXPERIMENT_STARTED");
            assertThat(subject).contains("My Experiment");
        }

        @Test
        @DisplayName("body includes event details")
        void defaultBody() {
            var event = buildEvent();
            String body = renderer.renderBody(null, event);

            assertThat(body).contains("EXPERIMENT_STARTED");
            assertThat(body).contains("INFO");
            assertThat(body).contains("My Experiment");
            assertThat(body).contains("my_flag");
        }
    }

    @Nested
    @DisplayName("template rendering")
    class TemplateRendering {

        @Test
        @DisplayName("replaces placeholders in template")
        void replacesPlaceholders() {
            var event = buildEvent();
            String template = "Experiment {{experimentName}} ({{flagKey}}) is now {{eventType}}";
            String result = renderer.renderSubject(template, event);

            assertThat(result).isEqualTo("Experiment My Experiment (my_flag) is now EXPERIMENT_STARTED");
        }

        @Test
        @DisplayName("replaces metadata placeholders")
        void replacesMetadataPlaceholders() {
            var event = buildEvent();
            event.setMetadata(Map.of("metricKey", "error_rate", "threshold", "0.05"));
            String template = "Guardrail triggered: {{metricKey}} exceeded {{threshold}}";
            String result = renderer.renderBody(template, event);

            assertThat(result).isEqualTo("Guardrail triggered: error_rate exceeded 0.05");
        }
    }

    @Nested
    @DisplayName("null handling")
    class NullHandling {

        @Test
        @DisplayName("null experiment name → empty string in output")
        void nullExperimentName() {
            var event = buildEvent();
            event.setExperimentName(null);
            String subject = renderer.renderSubject("Name: {{experimentName}}", event);

            assertThat(subject).isEqualTo("Name: ");
        }

        @Test
        @DisplayName("blank template → default rendering")
        void blankTemplate() {
            var event = buildEvent();
            String subject = renderer.renderSubject("  ", event);

            assertThat(subject).contains("EXPERIMENT_STARTED");
        }
    }
}
