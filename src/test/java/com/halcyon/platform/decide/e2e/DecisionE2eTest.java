package com.halcyon.platform.decide.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.BaseIntegrationTest;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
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
@DisplayName("Decision — E2E")
class DecisionE2eTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String adminToken;
    private String experimenterToken;
    private String approverToken;

    private String defaultFlagKey;

    private String experimentFlagKey;
    private UUID runningExperimentId;

    @BeforeAll
    void setUpUsers() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        adminToken = login("admin@test.com", "adminpass123");

        String expEmail = "decexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "Dec Experimenter", expEmail, "EXPERIMENTER");
        acceptInvite((String) expInvite.get("inviteToken"), "exppass123");
        experimenterToken = login(expEmail, "exppass123");

        String aprEmail = "decapr" + System.nanoTime() + "@e2e.test";
        Map<?, ?> aprInvite = createUser(adminToken, "Dec Approver", aprEmail, "APPROVER");
        acceptInvite((String) aprInvite.get("inviteToken"), "aprpass123");
        approverToken = login(aprEmail, "aprpass123");

        defaultFlagKey = createFlag(adminToken);
        experimentFlagKey = createFlag(adminToken);
        ExperimentResponse exp = buildRunningExperiment(experimentFlagKey);
        runningExperimentId = exp.id();
    }

    private String login(String email, String password) {
        var resp = restTemplate.postForEntity("/auth/login",
                Map.of("email", email, "password", password), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        return (String) resp.getBody().get("accessToken");
    }

    private Map<?, ?> createUser(String token, String fullName, String email, String role) {
        var resp = exchange("/users", token,
                Map.of("fullName", fullName, "email", email, "role", role), Map.class);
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

    private String createFlag(String token) {
        String key = "dec_flag_" + System.nanoTime();
        var resp = exchange("/flags", token,
                Map.of("flagKey", key, "valueType", "BOOLEAN", "defaultValue", (Object) false),
                Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return key;
    }

    private ExperimentResponse buildRunningExperiment(String flagKey) {
        return buildRunningExperiment(flagKey, null, 0);
    }

    private ExperimentResponse buildRunningExperiment(String flagKey, String domain, int priority) {
        var variants = List.of(
                Map.of("variantKey", "control", "value", false, "weight", "0.5", "isControl", true),
                Map.of("variantKey", "treatment", "value", true, "weight", "0.5", "isControl", false));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "Decision Test Exp " + System.nanoTime(),
                "trafficPercentage", "1.0",
                "conflictDomains", domain != null
                        ? List.of(domain)
                        : List.of(),
                "priority", priority,
                "bid", java.math.BigDecimal.ZERO,
                "variants", variants,
                "metrics", List.of(Map.of("metricKey", "conversion_rate", "isPrimary", true)));
        var resp = exchange("/experiments", experimenterToken, body,
                ExperimentResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        ExperimentResponse exp = resp.getBody();

        Assertions.assertNotNull(exp);
        exchange("/experiments/" + exp.id() + "/submit-review", experimenterToken,
                null, ExperimentResponse.class);
        exchange("/experiments/" + exp.id() + "/review", approverToken,
                Map.of("decision", "APPROVED"), ExperimentResponse.class);
        var startResp = exchange("/experiments/" + exp.id() + "/start", adminToken,
                null, ExperimentResponse.class);
        assertThat(startResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return startResp.getBody();
    }

    @Test
    @DisplayName("POST /decide → 200 handles domain conflicts with priority in batch")
    void decide_conflictDomain_priorityResolution() {
        String domain = "checkout_" + System.nanoTime();
        String lowPrioFlag = createFlag(adminToken);
        String highPrioFlag = createFlag(adminToken);

        buildRunningExperiment(lowPrioFlag, domain, 10);
        ExperimentResponse highExp = buildRunningExperiment(highPrioFlag, domain, 100);

        Map<String, Object> body = decide("subject-conflict-" + System.nanoTime(),
                List.of(lowPrioFlag, highPrioFlag));

        @SuppressWarnings("unchecked")
        Map<String, Map<String, Object>> decisions = (Map<String, Map<String, Object>>) body.get("decisions");

        assertThat(decisions.get(highPrioFlag).get("reason")).isEqualTo("EXPERIMENT");
        assertThat(decisions.get(highPrioFlag).get("experimentId")).isEqualTo(highExp.id().toString());
        assertThat(decisions.get(lowPrioFlag).get("reason")).isEqualTo("DOMAIN_CONFLICT");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> decide(String subjectId, List<String> flagKeys) {
        var resp = exchange("/decide", adminToken,
                Map.of("subjectId", subjectId, "flagKeys", flagKeys), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return (Map<String, Object>) resp.getBody();
    }

    @Test
    @DisplayName("POST /decide → 200 returns DEFAULT reason when no running experiment")
    void decide_defaultReason_noExperiment() {
        Map<String, Object> body = decide("subject-default", List.of(defaultFlagKey));

        assertThat(body).containsKey("decisions");
        @SuppressWarnings("unchecked")
        Map<String, Object> decisions = (Map<String, Object>) body.get("decisions");
        assertThat(decisions).containsKey(defaultFlagKey);
        Map<?, ?> decision = (Map<?, ?>) decisions.get(defaultFlagKey);
        assertThat(decision.get("reason")).isEqualTo("DEFAULT");
        assertThat(decision.get("decisionId")).isNotNull();
    }

    @Test
    @DisplayName("POST /decide → 200 returns DEFAULT when flag key does not exist")
    void decide_unknownFlag_defaultValue() {
        String unknownKey = "unknown_flag_" + UUID.randomUUID().toString().replace("-", "_");
        Map<String, Object> body = decide("subject-unknown-flag", List.of(unknownKey));

        Map<?, ?> decisions = (Map<?, ?>) body.get("decisions");
        Map<?, ?> decision = (Map<?, ?>) decisions.get(unknownKey);
        assertThat(decision.get("reason")).isEqualTo("DEFAULT");
        assertThat(decision.get("value")).isNull();
    }

    @Test
    @DisplayName("POST /decide → 200 returns EXPERIMENT reason for running experiment (100% traffic)")
    void decide_experimentReason_runningExperiment() {
        Map<String, Object> body = decide("subject-exp-1", List.of(experimentFlagKey));

        Map<?, ?> decisions = (Map<?, ?>) body.get("decisions");
        Map<?, ?> decision = (Map<?, ?>) decisions.get(experimentFlagKey);
        assertThat(decision.get("reason")).isEqualTo("EXPERIMENT");
        assertThat(decision.get("experimentId")).isEqualTo(runningExperimentId.toString());
        assertThat(decision.get("variantKey")).isIn("control", "treatment");
        assertThat(decision.get("decisionId")).isNotNull();
    }

    @Test
    @DisplayName("POST /decide → 200 sticky assignment returns same variant on repeated calls")
    void decide_stickyAssignment() {
        String stickySubject = "sticky-subject-" + System.nanoTime();

        Map<String, Object> first = decide(stickySubject, List.of(experimentFlagKey));
        Map<?, ?> firstDecision = (Map<?, ?>) ((Map<?, ?>) first.get("decisions"))
                .get(experimentFlagKey);
        String firstVariant = (String) firstDecision.get("variantKey");

        Map<String, Object> second = decide(stickySubject, List.of(experimentFlagKey));
        Map<?, ?> secondDecision = (Map<?, ?>) ((Map<?, ?>) second.get("decisions"))
                .get(experimentFlagKey);
        String secondVariant = (String) secondDecision.get("variantKey");

        assertThat(firstVariant).isNotNull();
        assertThat(secondVariant).isEqualTo(firstVariant);
    }

    @Test
    @DisplayName("POST /decide → 200 multiple flags decided in one request")
    void decide_multipleFlags() {
        Map<String, Object> body = decide("subject-multi",
                List.of(defaultFlagKey, experimentFlagKey));

        @SuppressWarnings("unchecked")
        Map<String, Object> decisions = (Map<String, Object>) body.get("decisions");
        assertThat(decisions).containsKeys(defaultFlagKey, experimentFlagKey);
    }

    @Test
    @DisplayName("POST /decide → 422 missing subjectId")
    void decide_missingSubjectId() {
        var resp = exchange("/decide", adminToken,
                Map.of("flagKeys", List.of(defaultFlagKey)), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /decide → 422 empty flagKeys list")
    void decide_emptyFlagKeys() {
        var resp = exchange("/decide", adminToken,
                Map.of("subjectId", "some-subject", "flagKeys", List.of()), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /decide → 200 public access")
    void decide_publicAccess() {
        var resp = exchange("/decide", null,
                Map.of("subjectId", "subject-x", "flagKeys", List.of(defaultFlagKey)), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
