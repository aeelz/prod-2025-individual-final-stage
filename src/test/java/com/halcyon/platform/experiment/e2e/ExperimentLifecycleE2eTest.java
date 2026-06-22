package com.halcyon.platform.experiment.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.BaseIntegrationTest;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
import com.halcyon.platform.experiment.dto.response.ExperimentVersionResponse;
import com.halcyon.platform.experiment.dto.response.GuardrailTriggerResponse;
import com.halcyon.platform.experiment.dto.response.VariantResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jetbrains.annotations.NotNull;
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
@DisplayName("Experiment Lifecycle — E2E")
class ExperimentLifecycleE2eTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String adminToken;
    private String experimenterToken;
    private String approverToken;
    private UUID experimenterId;

    @BeforeAll
    void setUpUsers() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        adminToken = login("admin@test.com", "adminpass123");

        String expEmail = "elexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "EL Experimenter", expEmail, "EXPERIMENTER");
        experimenterId = UUID.fromString((String) expInvite.get("userId"));
        acceptInvite((String) expInvite.get("inviteToken"), "exppass123");
        experimenterToken = login(expEmail, "exppass123");

        String approverEmail = "elapr" + System.nanoTime() + "@e2e.test";
        Map<?, ?> approverInvite = createUser(adminToken, "EL Approver", approverEmail, "APPROVER");
        acceptInvite((String) approverInvite.get("inviteToken"), "aprpass123");
        approverToken = login(approverEmail, "aprpass123");
    }

    private String login(String email, String password) {
        var resp = restTemplate.postForEntity("/auth/login",
                Map.of("email", email, "password", password), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        return (String) resp.getBody().get("accessToken");
    }

    private Map<?, ?> createUser(String token, String fullName, String email, String role) {
        var resp = exchange("/users", HttpMethod.POST, token,
                Map.of("fullName", fullName, "email", email, "role", role), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return resp.getBody();
    }

    private void acceptInvite(String inviteToken, String password) {
        var resp = restTemplate.postForEntity("/invites/accept",
                Map.of("inviteToken", inviteToken, "password", password), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private String createFlag(String token) {
        String key = "flag" + System.nanoTime();
        var resp = exchange("/flags", HttpMethod.POST, token,
                Map.of("flagKey", key, "valueType", "BOOLEAN", "defaultValue", false), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return key;
    }

    private ExperimentResponse createExperiment(String token, String flagKey) {
        return createExperiment(token, flagKey, "Test Exp " + System.nanoTime(), true);
    }

    private ExperimentResponse createExperiment(
                                                String token,
                                                String flagKey,
                                                String name,
                                                boolean includeMetrics) {
        var variants = List.of(
                Map.of("variantKey", "control", "value", false, "weight", "0.25", "isControl", true),
                Map.of("variantKey", "treatment", "value", true, "weight", "0.25", "isControl", false));
        var body = Map.of(
                "flagKey", flagKey,
                "name", name,
                "trafficPercentage", "0.5",
                "conflictDomains", List.of(),
                "priority", 0,
                "bid", java.math.BigDecimal.ZERO,
                "variants", variants,
                "metrics",
                includeMetrics
                        ? List.of(Map.of("metricKey", "conversion_rate", "isPrimary", true))
                        : List.of());
        var resp = exchange("/experiments", HttpMethod.POST, token, body, ExperimentResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody();
    }

    private ExperimentResponse submitForReview(String token, UUID experimentId) {
        var resp = exchange("/experiments/" + experimentId + "/submit-review",
                HttpMethod.POST, token, null, ExperimentResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody();
    }

    private ExperimentResponse review(
                                      String token,
                                      UUID experimentId,
                                      String decision,
                                      String comment) {
        Map<String, Object> body = comment != null
                ? Map.of("decision", decision, "comment", comment)
                : Map.of("decision", decision);
        var resp = exchange("/experiments/" + experimentId + "/review",
                HttpMethod.POST, token, body, ExperimentResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody();
    }

    private ExperimentResponse approve(UUID experimentId) {
        return review(approverToken, experimentId, "APPROVED", null);
    }

    private ExperimentResponse start(UUID experimentId) {
        var resp = exchange("/experiments/" + experimentId + "/start",
                HttpMethod.POST, adminToken, null, ExperimentResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody();
    }

    private ExperimentResponse buildApprovedExperiment() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        submitForReview(experimenterToken, exp.id());
        return approve(exp.id());
    }

    private ExperimentResponse buildRunningExperiment() {
        ExperimentResponse approved = buildApprovedExperiment();
        return start(approved.id());
    }

    private void createCompletedLearning(UUID experimentId) {
        var resp = exchange("/experiments/" + experimentId + "/learning",
                HttpMethod.POST, experimenterToken,
                Map.of("hypothesis", "E2E test hypothesis", "complete", true), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private ExperimentResponse getExperiment(UUID id) {
        var resp = exchange("/experiments/" + id, HttpMethod.GET, adminToken, null,
                ExperimentResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody();
    }

    private <T> ResponseEntity<T> exchange(
                                           String path,
                                           HttpMethod method,
                                           String token,
                                           Object body,
                                           Class<T> type) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null)
            headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange(path, method, new HttpEntity<>(body, headers), type);
    }

    @Test
    @DisplayName("POST /experiments → 200 creates experiment in DRAFT")
    void create_success() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        assertThat(exp.id()).isNotNull();
        assertThat(exp.status()).isEqualTo("DRAFT");
        assertThat(exp.flagKey()).isEqualTo(flagKey);
        assertThat(exp.variants()).hasSize(2);
        assertThat(exp.metrics()).hasSize(1);
        assertThat(exp.version()).isEqualTo(1);
        assertThat(exp.ownerId()).isEqualTo(experimenterId);
    }

    @Test
    @DisplayName("POST /experiments → 404 when feature flag not found")
    void create_flagNotFound() {
        var variants = List.of(
                Map.of("variantKey", "ctrl", "value", false, "weight", "0.5", "isControl", true));
        var metrics = List.of(Map.of("metricKey", "m1", "isPrimary", true));
        var body = Map.of(
                "flagKey", "nonexistent_flag_xyz",
                "name", "X",
                "trafficPercentage", "0.5",
                "variants", variants,
                "metrics", metrics);

        var resp = exchange("/experiments", HttpMethod.POST, experimenterToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("POST /experiments → 401 without auth token")
    void create_unauthorized() {
        var resp = exchange("/experiments", HttpMethod.POST, null, Map.of(), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("POST /experiments → 403 for APPROVER role")
    void create_forbiddenForApprover() {
        String flagKey = createFlag(adminToken);
        var variants = List.of(
                Map.of("variantKey", "ctrl", "value", false, "weight", "0.5", "isControl", true));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "X",
                "trafficPercentage", "0.5",
                "variants", variants,
                "metrics", List.of());

        var resp = exchange("/experiments", HttpMethod.POST, approverToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("POST /experiments → 422 when variant weights don't sum to trafficPercentage")
    void create_invalidVariantWeights() {
        String flagKey = createFlag(experimenterToken);

        var variants = List.of(
                Map.of("variantKey", "ctrl", "value", false, "weight", "0.3", "isControl", true),
                Map.of("variantKey", "treat", "value", true, "weight", "0.3", "isControl", false));
        var metrics = List.of(Map.of("metricKey", "revenue", "isPrimary", true));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "X",
                "trafficPercentage", "0.5",
                "variants", variants,
                "metrics", metrics);

        var resp = exchange("/experiments", HttpMethod.POST, experimenterToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /experiments → 422 when no control variant")
    void create_noControlVariant() {
        String flagKey = createFlag(experimenterToken);
        var variants = List.of(
                Map.of("variantKey", "ctrl", "value", false, "weight", "0.25", "isControl", false),
                Map.of("variantKey", "treat", "value", true, "weight", "0.25", "isControl", false));
        var metrics = List.of(Map.of("metricKey", "revenue", "isPrimary", true));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "X",
                "trafficPercentage", "0.5",
                "variants", variants,
                "metrics", metrics);

        var resp = exchange("/experiments", HttpMethod.POST, experimenterToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /experiments → 422 when two variants have the same key")
    void create_duplicateVariantKeys() {
        String flagKey = createFlag(experimenterToken);
        var variants = List.of(
                Map.of("variantKey", "dup", "value", false, "weight", "0.25", "isControl", true),
                Map.of("variantKey", "dup", "value", true, "weight", "0.25", "isControl", false));
        var metrics = List.of(Map.of("metricKey", "revenue", "isPrimary", true));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "X",
                "trafficPercentage", "0.5",
                "variants", variants,
                "metrics", metrics);

        var resp = exchange("/experiments", HttpMethod.POST, experimenterToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /experiments → 422 when variant value type mismatches flag type (BOOLEAN flag, string value)")
    void create_variantValueTypeMismatch() {
        String flagKey = createFlag(experimenterToken);
        var variants = List.of(
                Map.of("variantKey", "ctrl", "value", "not-a-boolean", "weight", "0.25",
                        "isControl", true),
                Map.of("variantKey", "treat", "value", "also-not-boolean", "weight", "0.25",
                        "isControl", false));
        var metrics = List.of(Map.of("metricKey", "revenue", "isPrimary", true));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "X",
                "trafficPercentage", "0.5",
                "variants", variants,
                "metrics", metrics);

        var resp = exchange("/experiments", HttpMethod.POST, experimenterToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /experiments → 422 when two metrics have the same key")
    void create_duplicateMetricKeys() {
        String flagKey = createFlag(experimenterToken);
        var variants = List.of(
                Map.of("variantKey", "ctrl", "value", false, "weight", "0.25", "isControl", true),
                Map.of("variantKey", "treat", "value", true, "weight", "0.25", "isControl", false));
        var metrics = List.of(
                Map.of("metricKey", "dup", "isPrimary", true),
                Map.of("metricKey", "dup", "isPrimary", false));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "X",
                "trafficPercentage", "0.5",
                "variants", variants,
                "metrics", metrics);

        var resp = exchange("/experiments", HttpMethod.POST, experimenterToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("GET /experiments/{id} → 200 returns full experiment details")
    void getById_success() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse created = createExperiment(experimenterToken, flagKey);

        ExperimentResponse fetched = getExperiment(created.id());

        assertThat(fetched.id()).isEqualTo(created.id());
        assertThat(fetched.name()).isEqualTo(created.name());
        assertThat(fetched.flagKey()).isEqualTo(flagKey);
        assertThat(fetched.variants()).hasSize(2);
        assertThat(fetched.metrics()).hasSize(1);
        assertThat(fetched.metrics().getFirst().isPrimary()).isTrue();
    }

    @Test
    @DisplayName("GET /experiments/{id} → 404 when experiment not found")
    void getById_notFound() {
        var resp = exchange("/experiments/" + UUID.randomUUID(),
                HttpMethod.GET, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("GET /experiments → 200 returns paginated list")
    void getAll_paginated() {
        String flagKey = createFlag(experimenterToken);
        createExperiment(experimenterToken, flagKey);

        var resp = exchange("/experiments?page=0&size=50",
                HttpMethod.GET, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody()).containsKey("content");
        assertThat(resp.getBody()).containsKey("page");
    }

    @Test
    @DisplayName("GET /experiments?flagKey=X → 200 filters by flag key")
    void getAll_filteredByFlagKey() {
        String flagKey = createFlag(experimenterToken);
        createExperiment(experimenterToken, flagKey);

        var resp = exchange("/experiments?flagKey=" + flagKey + "&page=0&size=10",
                HttpMethod.GET, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        @SuppressWarnings("unchecked")
        var content = (List<?>) resp.getBody().get("content");
        assertThat(content).isNotEmpty();
    }

    @Test
    @DisplayName("GET /experiments?status=DRAFT → 200 filters by status")
    void getAll_filteredByStatus() {
        String flagKey = createFlag(experimenterToken);
        createExperiment(experimenterToken, flagKey);

        var resp = exchange("/experiments?status=DRAFT&page=0&size=50",
                HttpMethod.GET, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        @SuppressWarnings("unchecked")
        var content = (List<?>) resp.getBody().get("content");
        assertThat(content).isNotEmpty();
    }

    @Test
    @DisplayName("PATCH /experiments/{id} → 200 updates name and bumps version")
    void update_success() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        assertThat(exp.version()).isEqualTo(1);

        var resp = exchange("/experiments/" + exp.id(), HttpMethod.PATCH, experimenterToken,
                Map.of("name", "Updated Name", "description", "New description"),
                ExperimentResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().name()).isEqualTo("Updated Name");
        assertThat(resp.getBody().description()).isEqualTo("New description");
        assertThat(resp.getBody().version()).isEqualTo(2);
    }

    @Test
    @DisplayName("PATCH /experiments/{id} → 409 when experiment is not editable (APPROVED)")
    void update_notEditable() {
        ExperimentResponse approved = buildApprovedExperiment();

        var resp = exchange("/experiments/" + approved.id(), HttpMethod.PATCH, experimenterToken,
                Map.of("name", "Should Fail"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("PATCH /experiments/{id} → 404 when not found")
    void update_notFound() {
        var resp = exchange("/experiments/" + UUID.randomUUID(), HttpMethod.PATCH, experimenterToken,
                Map.of("name", "X"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("DELETE /experiments/{id} → 204 deletes DRAFT experiment")
    void delete_success() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        var delResp = exchange("/experiments/" + exp.id(),
                HttpMethod.DELETE, experimenterToken, null, Void.class);
        assertThat(delResp.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        var getResp = exchange("/experiments/" + exp.id(),
                HttpMethod.GET, adminToken, null, Map.class);
        assertThat(getResp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("DELETE /experiments/{id} → 409 when experiment is not editable (APPROVED)")
    void delete_notEditable() {
        ExperimentResponse approved = buildApprovedExperiment();

        var resp = exchange("/experiments/" + approved.id(),
                HttpMethod.DELETE, experimenterToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /submit-review → 200 moves DRAFT → IN_REVIEW")
    void submitForReview_success() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        ExperimentResponse submitted = submitForReview(experimenterToken, exp.id());

        assertThat(submitted.status()).isEqualTo("IN_REVIEW");
        assertThat(submitted.id()).isEqualTo(exp.id());
    }

    @Test
    @DisplayName("POST /submit-review → 409 when already IN_REVIEW")
    void submitForReview_alreadyInReview() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        submitForReview(experimenterToken, exp.id());

        var resp = exchange("/experiments/" + exp.id() + "/submit-review",
                HttpMethod.POST, experimenterToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /submit-review → 422 when experiment has no metrics")
    void submitForReview_noMetrics() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey, "No Metrics Exp", false);

        var resp = exchange("/experiments/" + exp.id() + "/submit-review",
                HttpMethod.POST, experimenterToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /submit-review → 422 when no primary metric")
    void submitForReview_noPrimaryMetric() {
        String flagKey = createFlag(experimenterToken);
        var body = getSubmitReviewBody(flagKey);
        var createResp = exchange("/experiments", HttpMethod.POST, experimenterToken, body,
                ExperimentResponse.class);
        assertThat(createResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(createResp.getBody());
        UUID experimentId = createResp.getBody().id();

        var resp = exchange("/experiments/" + experimentId + "/submit-review",
                HttpMethod.POST, experimenterToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    private static @NotNull Map<String, Object> getSubmitReviewBody(String flagKey) {
        var variants = List.of(
                Map.of("variantKey", "ctrl", "value", false, "weight", "0.25", "isControl", true),
                Map.of("variantKey", "treat", "value", true, "weight", "0.25", "isControl", false));
        var metrics = List.of(Map.of("metricKey", "conversion_rate", "isPrimary", false));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "No Primary Metric Exp",
                "trafficPercentage", "0.5",
                "variants", variants,
                "metrics", metrics);
        return body;
    }

    @Test
    @DisplayName("POST /submit-review → 409 when experiment is not in DRAFT status")
    void submitForReview_invalidTransition() {
        ExperimentResponse approved = buildApprovedExperiment();

        var resp = exchange("/experiments/" + approved.id() + "/submit-review",
                HttpMethod.POST, experimenterToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /review APPROVED → experiment becomes APPROVED (1 approver, default minApprovals=1)")
    void review_approved() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        submitForReview(experimenterToken, exp.id());

        ExperimentResponse reviewed = approve(exp.id());

        assertThat(reviewed.status()).isEqualTo("APPROVED");
        assertThat(reviewed.reviews()).hasSize(1);
        assertThat(reviewed.reviews().getFirst().decision()).isEqualTo("APPROVED");
    }

    @Test
    @DisplayName("POST /review CHANGES_REQUESTED → experiment moves back to DRAFT")
    void review_changesRequested() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        submitForReview(experimenterToken, exp.id());

        ExperimentResponse reviewed = review(approverToken, exp.id(), "CHANGES_REQUESTED",
                "Please fix the description");

        assertThat(reviewed.status()).isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("POST /review REJECTED → experiment becomes REJECTED")
    void review_rejected() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        submitForReview(experimenterToken, exp.id());

        ExperimentResponse reviewed = review(approverToken, exp.id(), "REJECTED",
                "Does not meet criteria");

        assertThat(reviewed.status()).isEqualTo("REJECTED");
    }

    @Test
    @DisplayName("POST /review → 403 when owner tries to review own experiment")
    void review_ownerCannotReviewOwnExperiment() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        submitForReview(experimenterToken, exp.id());

        var body = Map.of("decision", "APPROVED");
        var resp = exchange("/experiments/" + exp.id() + "/review",
                HttpMethod.POST, experimenterToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("POST /review → 409 when experiment not in IN_REVIEW status")
    void review_wrongStatus() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        var body = Map.of("decision", "APPROVED");
        var resp = exchange("/experiments/" + exp.id() + "/review",
                HttpMethod.POST, approverToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /review CHANGES_REQUESTED → 422 when comment is missing")
    void review_changesRequestedRequiresComment() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        submitForReview(experimenterToken, exp.id());

        var body = Map.of("decision", "CHANGES_REQUESTED");
        var resp = exchange("/experiments/" + exp.id() + "/review",
                HttpMethod.POST, approverToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /review REJECTED → 422 when comment is missing")
    void review_rejectedRequiresComment() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        submitForReview(experimenterToken, exp.id());

        var body = Map.of("decision", "REJECTED");
        var resp = exchange("/experiments/" + exp.id() + "/review",
                HttpMethod.POST, approverToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /start → 200 moves APPROVED → RUNNING and sets startedAt")
    void start_success() {
        ExperimentResponse approved = buildApprovedExperiment();

        ExperimentResponse running = start(approved.id());

        assertThat(running.status()).isEqualTo("RUNNING");
        assertThat(running.startedAt()).isNotNull();
    }

    @Test
    @DisplayName("POST /start → 409 when another experiment is already RUNNING for the same flag")
    void start_conflictingActiveExperiment() {
        ExperimentResponse running1 = buildRunningExperiment();
        String sharedFlagKey = running1.flagKey();

        ExperimentResponse exp2 = createExperiment(experimenterToken, sharedFlagKey);
        submitForReview(experimenterToken, exp2.id());
        approve(exp2.id());

        var resp = exchange("/experiments/" + exp2.id() + "/start",
                HttpMethod.POST, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /start → 409 when experiment is not APPROVED (still in DRAFT)")
    void start_notApproved() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        var resp = exchange("/experiments/" + exp.id() + "/start",
                HttpMethod.POST, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /pause → 200 moves RUNNING → PAUSED")
    void pause_success() {
        ExperimentResponse running = buildRunningExperiment();

        var resp = exchange("/experiments/" + running.id() + "/pause",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().status()).isEqualTo("PAUSED");
    }

    @Test
    @DisplayName("POST /pause → 409 when experiment is not RUNNING")
    void pause_notRunning() {
        ExperimentResponse approved = buildApprovedExperiment();

        var resp = exchange("/experiments/" + approved.id() + "/pause",
                HttpMethod.POST, experimenterToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /resume → 200 moves PAUSED → RUNNING")
    void resume_success() {
        ExperimentResponse running = buildRunningExperiment();
        exchange("/experiments/" + running.id() + "/pause",
                HttpMethod.POST, experimenterToken, null, Void.class);

        var resp = exchange("/experiments/" + running.id() + "/resume",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().status()).isEqualTo("RUNNING");
    }

    @Test
    @DisplayName("POST /resume → 409 when experiment is not PAUSED")
    void resume_notPaused() {
        ExperimentResponse running = buildRunningExperiment();

        var resp = exchange("/experiments/" + running.id() + "/resume",
                HttpMethod.POST, experimenterToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /rollback → 200 moves RUNNING → ROLLBACK")
    void rollback_fromRunning() {
        ExperimentResponse running = buildRunningExperiment();

        var resp = exchange("/experiments/" + running.id() + "/rollback",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().status()).isEqualTo("ROLLBACK");
    }

    @Test
    @DisplayName("POST /rollback → 409 when experiment is PAUSED (cannot rollback from PAUSED)")
    void rollback_fromPaused_conflict() {
        ExperimentResponse running = buildRunningExperiment();
        exchange("/experiments/" + running.id() + "/pause",
                HttpMethod.POST, experimenterToken, null, Void.class);

        var resp = exchange("/experiments/" + running.id() + "/rollback",
                HttpMethod.POST, experimenterToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /complete NO_EFFECT → 200 moves RUNNING → COMPLETED with completedAt")
    void complete_noEffect() {
        ExperimentResponse running = buildRunningExperiment();
        createCompletedLearning(running.id());

        var body = Map.of("outcome", "NO_EFFECT", "comment", "No significant effect observed");
        var resp = exchange("/experiments/" + running.id() + "/complete",
                HttpMethod.POST, experimenterToken, body, ExperimentResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().status()).isEqualTo("COMPLETED");
        assertThat(resp.getBody().outcome()).isEqualTo("NO_EFFECT");
        assertThat(resp.getBody().completedAt()).isNotNull();
    }

    @Test
    @DisplayName("POST /complete ROLLOUT_WINNER → 200 sets winnerVariantId")
    void complete_rolloutWinner() {
        ExperimentResponse running = buildRunningExperiment();
        createCompletedLearning(running.id());
        UUID treatmentVariantId = running.variants().stream()
                .filter(v -> Boolean.FALSE.equals(v.isControl()))
                .findFirst()
                .map(VariantResponse::id)
                .orElseThrow();

        var body = Map.of(
                "outcome", "ROLLOUT_WINNER",
                "comment", "Treatment wins",
                "winnerVariantId", treatmentVariantId.toString());
        var resp = exchange("/experiments/" + running.id() + "/complete",
                HttpMethod.POST, experimenterToken, body, ExperimentResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().status()).isEqualTo("COMPLETED");
        assertThat(resp.getBody().outcome()).isEqualTo("ROLLOUT_WINNER");
        assertThat(resp.getBody().winnerVariantId()).isEqualTo(treatmentVariantId);
    }

    @Test
    @DisplayName("POST /complete ROLLBACK outcome → 200 from ROLLBACK status")
    void complete_rollbackOutcome() {
        ExperimentResponse running = buildRunningExperiment();
        createCompletedLearning(running.id());
        exchange("/experiments/" + running.id() + "/rollback",
                HttpMethod.POST, experimenterToken, null, Void.class);

        var body = Map.of("outcome", "ROLLBACK", "comment", "Rolled back due to issues");
        var resp = exchange("/experiments/" + running.id() + "/complete",
                HttpMethod.POST, experimenterToken, body, ExperimentResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().status()).isEqualTo("COMPLETED");
        assertThat(resp.getBody().outcome()).isEqualTo("ROLLBACK");
    }

    @Test
    @DisplayName("POST /complete ROLLOUT_WINNER → 422 when winnerVariantId is missing")
    void complete_rolloutWinnerMissingVariantId() {
        ExperimentResponse running = buildRunningExperiment();
        createCompletedLearning(running.id());

        var body = Map.of("outcome", "ROLLOUT_WINNER", "comment", "Treatment wins");
        var resp = exchange("/experiments/" + running.id() + "/complete",
                HttpMethod.POST, experimenterToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /complete ROLLOUT_WINNER → 404 when winnerVariantId doesn't exist")
    void complete_rolloutWinnerInvalidVariantId() {
        ExperimentResponse running = buildRunningExperiment();
        createCompletedLearning(running.id());

        var body = Map.of(
                "outcome", "ROLLOUT_WINNER",
                "comment", "Treatment wins",
                "winnerVariantId", UUID.randomUUID().toString());
        var resp = exchange("/experiments/" + running.id() + "/complete",
                HttpMethod.POST, experimenterToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("POST /complete → 409 when experiment is not in a terminal-ready status (DRAFT)")
    void complete_invalidStatus() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        var body = Map.of("outcome", "NO_EFFECT", "comment", "Done");
        var resp = exchange("/experiments/" + exp.id() + "/complete",
                HttpMethod.POST, experimenterToken, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /archive → 200 moves COMPLETED → ARCHIVED")
    void archive_success() {
        ExperimentResponse running = buildRunningExperiment();
        createCompletedLearning(running.id());
        exchange("/experiments/" + running.id() + "/complete",
                HttpMethod.POST, experimenterToken,
                Map.of("outcome", "NO_EFFECT", "comment", "Done"), Void.class);

        var resp = exchange("/experiments/" + running.id() + "/archive",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody().status()).isEqualTo("ARCHIVED");
    }

    @Test
    @DisplayName("POST /archive → 409 when experiment is not COMPLETED (still RUNNING)")
    void archive_notCompleted() {
        ExperimentResponse running = buildRunningExperiment();

        var resp = exchange("/experiments/" + running.id() + "/archive",
                HttpMethod.POST, experimenterToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("POST /rework → 200 moves REJECTED → DRAFT and clears reviews")
    void rework_success() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        submitForReview(experimenterToken, exp.id());
        review(approverToken, exp.id(), "REJECTED", "Rejected for rework test");

        var resp = exchange("/experiments/" + exp.id() + "/rework",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().status()).isEqualTo("DRAFT");
    }

    @Test
    @DisplayName("POST /rework → 409 when experiment is not REJECTED")
    void rework_notRejected() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        var resp = exchange("/experiments/" + exp.id() + "/rework",
                HttpMethod.POST, experimenterToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("GET /versions → returns version snapshots for each change")
    void getVersionHistory() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        exchange("/experiments/" + exp.id(), HttpMethod.PATCH, experimenterToken,
                Map.of("name", "Updated Name"), Void.class);

        var resp = exchange("/experiments/" + exp.id() + "/versions",
                HttpMethod.GET, adminToken, null, ExperimentVersionResponse[].class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).hasSize(2);
        assertThat(resp.getBody()[0].version()).isEqualTo(1);
        assertThat(resp.getBody()[1].version()).isEqualTo(2);
        assertThat(resp.getBody()[0].changedById()).isNotNull();
    }

    @Test
    @DisplayName("GET /guardrail-triggers → 200 returns empty list initially")
    void getGuardrailTriggers_empty() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        var resp = exchange("/experiments/" + exp.id() + "/guardrail-triggers",
                HttpMethod.GET, adminToken, null, GuardrailTriggerResponse[].class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isEmpty();
    }

    @Test
    @DisplayName("Full lifecycle: DRAFT → IN_REVIEW → APPROVED → RUNNING → PAUSED → RUNNING → COMPLETED(NO_EFFECT) → ARCHIVED")
    void fullLifecycle_noEffect() {
        String flagKey = createFlag(experimenterToken);

        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);
        assertThat(exp.status()).isEqualTo("DRAFT");

        exp = submitForReview(experimenterToken, exp.id());
        assertThat(exp.status()).isEqualTo("IN_REVIEW");

        exp = approve(exp.id());
        assertThat(exp.status()).isEqualTo("APPROVED");

        exp = start(exp.id());
        assertThat(exp.status()).isEqualTo("RUNNING");
        assertThat(exp.startedAt()).isNotNull();

        exp = exchange("/experiments/" + exp.id() + "/pause",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class).getBody();
        Assertions.assertNotNull(exp);
        assertThat(exp.status()).isEqualTo("PAUSED");

        exp = exchange("/experiments/" + exp.id() + "/resume",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class).getBody();
        Assertions.assertNotNull(exp);
        assertThat(exp.status()).isEqualTo("RUNNING");

        createCompletedLearning(exp.id());
        exp = exchange("/experiments/" + exp.id() + "/complete",
                HttpMethod.POST, experimenterToken,
                Map.of("outcome", "NO_EFFECT", "comment", "No significant effect"),
                ExperimentResponse.class).getBody();
        Assertions.assertNotNull(exp);
        assertThat(exp.status()).isEqualTo("COMPLETED");
        assertThat(exp.completedAt()).isNotNull();

        exp = exchange("/experiments/" + exp.id() + "/archive",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class).getBody();
        Assertions.assertNotNull(exp);
        assertThat(exp.status()).isEqualTo("ARCHIVED");
    }

    @Test
    @DisplayName("Full lifecycle: DRAFT → IN_REVIEW → REJECTED → DRAFT (rework) → IN_REVIEW → APPROVED → RUNNING → ROLLBACK → COMPLETED → ARCHIVED")
    void fullLifecycle_rejectionAndRollback() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        submitForReview(experimenterToken, exp.id());

        review(approverToken, exp.id(), "REJECTED", "Needs work");
        exp = getExperiment(exp.id());
        assertThat(exp.status()).isEqualTo("REJECTED");

        exp = exchange("/experiments/" + exp.id() + "/rework",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class).getBody();
        Assertions.assertNotNull(exp);
        assertThat(exp.status()).isEqualTo("DRAFT");

        submitForReview(experimenterToken, exp.id());
        exp = approve(exp.id());
        assertThat(exp.status()).isEqualTo("APPROVED");

        exp = start(exp.id());
        assertThat(exp.status()).isEqualTo("RUNNING");

        exp = exchange("/experiments/" + exp.id() + "/rollback",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class).getBody();
        Assertions.assertNotNull(exp);
        assertThat(exp.status()).isEqualTo("ROLLBACK");

        createCompletedLearning(exp.id());
        exp = exchange("/experiments/" + exp.id() + "/complete",
                HttpMethod.POST, experimenterToken,
                Map.of("outcome", "ROLLBACK", "comment", "Rolled back due to issues"),
                ExperimentResponse.class).getBody();
        Assertions.assertNotNull(exp);
        assertThat(exp.status()).isEqualTo("COMPLETED");
        assertThat(exp.outcome()).isEqualTo("ROLLBACK");

        exp = exchange("/experiments/" + exp.id() + "/archive",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class).getBody();
        Assertions.assertNotNull(exp);
        assertThat(exp.status()).isEqualTo("ARCHIVED");
    }

    @Test
    @DisplayName("Full lifecycle: DRAFT → IN_REVIEW → CHANGES_REQUESTED → DRAFT → IN_REVIEW → APPROVED → RUNNING → COMPLETED(ROLLOUT_WINNER)")
    void fullLifecycle_changesRequestedThenRolloutWinner() {
        String flagKey = createFlag(experimenterToken);
        ExperimentResponse exp = createExperiment(experimenterToken, flagKey);

        submitForReview(experimenterToken, exp.id());

        review(approverToken, exp.id(), "CHANGES_REQUESTED", "Add more metrics");
        exp = getExperiment(exp.id());
        assertThat(exp.status()).isEqualTo("DRAFT");

        submitForReview(experimenterToken, exp.id());
        exp = approve(exp.id());
        assertThat(exp.status()).isEqualTo("APPROVED");

        exp = start(exp.id());
        assertThat(exp.status()).isEqualTo("RUNNING");

        UUID treatmentId = exp.variants().stream()
                .filter(v -> Boolean.FALSE.equals(v.isControl()))
                .findFirst()
                .map(VariantResponse::id)
                .orElseThrow();

        createCompletedLearning(exp.id());
        exp = exchange("/experiments/" + exp.id() + "/complete",
                HttpMethod.POST, experimenterToken,
                Map.of("outcome", "ROLLOUT_WINNER", "comment", "Treatment won",
                        "winnerVariantId", treatmentId.toString()),
                ExperimentResponse.class).getBody();
        Assertions.assertNotNull(exp);
        assertThat(exp.status()).isEqualTo("COMPLETED");
        assertThat(exp.outcome()).isEqualTo("ROLLOUT_WINNER");
        assertThat(exp.winnerVariantId()).isEqualTo(treatmentId);

        exp = exchange("/experiments/" + exp.id() + "/archive",
                HttpMethod.POST, experimenterToken, null, ExperimentResponse.class).getBody();
        Assertions.assertNotNull(exp);
        assertThat(exp.status()).isEqualTo("ARCHIVED");
    }
}
