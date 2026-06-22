package com.halcyon.platform.event.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.BaseIntegrationTest;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@DisplayName("Event Ingestion — E2E")
class EventE2eTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String adminToken;
    private String experimenterToken;
    private String approverToken;

    private String activeEventTypeKey;
    private UUID validDecisionId;

    @BeforeAll
    void setUpUsers() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        adminToken = login("admin@test.com", "adminpass123");

        String expEmail = "evtexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "Evt Experimenter", expEmail, "EXPERIMENTER");
        acceptInvite((String) expInvite.get("inviteToken"), "exppass123");
        experimenterToken = login(expEmail, "exppass123");

        String aprEmail = "evtapr" + System.nanoTime() + "@e2e.test";
        Map<?, ?> aprInvite = createUser(adminToken, "Evt Approver", aprEmail, "APPROVER");
        acceptInvite((String) aprInvite.get("inviteToken"), "aprpass123");
        approverToken = login(aprEmail, "aprpass123");

        activeEventTypeKey = "evt_" + System.nanoTime();
        createEventType(activeEventTypeKey);

        String flagKey = createFlag();
        buildRunningExperiment(flagKey);

        validDecisionId = getDecisionId(flagKey);
    }

    private String login(String email, String password) {
        var resp = restTemplate.postForEntity("/auth/login",
                Map.of("email", email, "password", password), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        return (String) resp.getBody().get("accessToken");
    }

    private Map<?, ?> createUser(String token, String fullName, String email, String role) {
        var resp = exchange("/users", token, Map.of("fullName", fullName, "email", email, "role", role), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return resp.getBody();
    }

    private void acceptInvite(String inviteToken, String password) {
        var resp = restTemplate.postForEntity("/invites/accept",
                Map.of("inviteToken", inviteToken, "password", password), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private <T> ResponseEntity<T> exchange(String path,
                                           String token,
                                           Object body,
                                           Class<T> type) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null)
            headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers), type);
    }

    private void createEventType(String key) {
        var resp = exchange("/event-types", adminToken,
                Map.of("eventKey", key, "name", "Event " + key), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private String createFlag() {
        String key = "evt_flag_" + System.nanoTime();
        var resp = exchange("/flags", adminToken,
                Map.of("flagKey", key, "valueType", "BOOLEAN", "defaultValue", false), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return key;
    }

    private void buildRunningExperiment(String flagKey) {
        var variants = List.of(
                Map.of("variantKey", "control", "value", false, "weight", "0.5", "isControl", true),
                Map.of("variantKey", "treatment", "value", true, "weight", "0.5", "isControl", false));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "Event Test Exp " + System.nanoTime(),
                "trafficPercentage", "1.0",
                "variants", variants,
                "metrics", List.of(Map.of("metricKey", "conversion_rate", "isPrimary", true)));
        var resp = exchange("/experiments", experimenterToken, body,
                ExperimentResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        UUID expId = resp.getBody().id();

        exchange("/experiments/" + expId + "/submit-review", experimenterToken,
                null, ExperimentResponse.class);
        exchange("/experiments/" + expId + "/review", approverToken,
                Map.of("decision", "APPROVED"), ExperimentResponse.class);
        var startResp = exchange("/experiments/" + expId + "/start", adminToken,
                null, ExperimentResponse.class);
        assertThat(startResp.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @SuppressWarnings("unchecked")
    private UUID getDecisionId(String flagKey) {
        var resp = exchange("/decide", adminToken,
                Map.of("subjectId", "evt-subject-setup", "flagKeys", List.of(flagKey)), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<String, Object> decisions = (Map<String, Object>) resp.getBody().get("decisions");
        Map<String, Object> decision = (Map<String, Object>) decisions.get(flagKey);
        return UUID.fromString((String) decision.get("decisionId"));
    }

    private Map<String, Object> eventItem(UUID eventId, String eventTypeKey, UUID decisionId) {
        return Map.of(
                "eventId", eventId.toString(),
                "eventTypeKey", eventTypeKey,
                "subjectId", "evt-subject-1",
                "decisionId", decisionId.toString(),
                "timestamp", Instant.now().toString());
    }

    @Test
    @DisplayName("POST /events → 200 single valid event is accepted")
    void ingest_singleEventAccepted() {
        var resp = exchange("/events", adminToken,
                Map.of("events", List.of(eventItem(UUID.randomUUID(), activeEventTypeKey,
                        validDecisionId))),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        Assertions.assertNotNull(body);
        assertThat((int) body.get("accepted")).isEqualTo(1);
        assertThat((int) body.get("duplicates")).isEqualTo(0);
        assertThat((int) body.get("rejected")).isEqualTo(0);
    }

    @Test
    @DisplayName("POST /events → 200 duplicate eventId is counted as duplicate")
    void ingest_duplicateEvent() {
        UUID fixedEventId = UUID.randomUUID();
        var item = eventItem(fixedEventId, activeEventTypeKey, validDecisionId);
        exchange("/events", adminToken, Map.of("events", List.of(item)), Map.class);

        var resp = exchange("/events", adminToken,
                Map.of("events", List.of(item)), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        Assertions.assertNotNull(body);
        assertThat((int) body.get("duplicates")).isEqualTo(1);
        assertThat((int) body.get("accepted")).isEqualTo(0);
    }

    @Test
    @DisplayName("POST /events → 200 unknown event type is rejected")
    void ingest_unknownEventType() {
        var item = eventItem(UUID.randomUUID(), "totally_unknown_type_xyz", validDecisionId);

        var resp = exchange("/events", adminToken,
                Map.of("events", List.of(item)), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        Assertions.assertNotNull(body);
        assertThat((int) body.get("rejected")).isEqualTo(1);
        assertThat((int) body.get("accepted")).isEqualTo(0);
        List<?> errors = (List<?>) body.get("errors");
        assertThat(errors).hasSize(1);
    }

    @Test
    @DisplayName("POST /events → 200 nonexistent decisionId is rejected")
    void ingest_unknownDecisionId() {
        var item = eventItem(UUID.randomUUID(), activeEventTypeKey, UUID.randomUUID());

        var resp = exchange("/events", adminToken,
                Map.of("events", List.of(item)), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        Assertions.assertNotNull(body);
        assertThat((int) body.get("rejected")).isEqualTo(1);
    }

    @Test
    @DisplayName("POST /events → 200 mixed batch with accepted, duplicate and rejected events")
    void ingest_mixedBatch() {
        UUID sharedId = UUID.randomUUID();
        List<Map<String, Object>> events = List.of(
                eventItem(UUID.randomUUID(), activeEventTypeKey, validDecisionId),
                eventItem(sharedId, activeEventTypeKey, validDecisionId),
                eventItem(sharedId, activeEventTypeKey, validDecisionId),
                eventItem(UUID.randomUUID(), "no_such_type_xyz", validDecisionId));

        var resp = exchange("/events", adminToken, Map.of("events", events),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        Assertions.assertNotNull(body);
        assertThat((int) body.get("accepted")).isEqualTo(2);
        assertThat((int) body.get("duplicates")).isEqualTo(1);
        assertThat((int) body.get("rejected")).isEqualTo(1);
    }

    @Test
    @DisplayName("POST /events → 422 missing events list")
    void ingest_missingEventsList() {
        var resp = exchange("/events", adminToken, Map.of(), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /events → 422 empty events list")
    void ingest_emptyEventsList() {
        var resp = exchange("/events", adminToken,
                Map.of("events", List.of()), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /events → 200 public access")
    void ingest_publicAccess() {
        var resp = exchange("/events", null,
                Map.of("events", List.of(eventItem(UUID.randomUUID(), activeEventTypeKey,
                        validDecisionId))),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
