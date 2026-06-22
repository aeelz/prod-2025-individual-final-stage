package com.halcyon.platform.report.e2e;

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
@DisplayName("Experiment Report — E2E")
class ReportE2eTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String adminToken;
    private String experimenterToken;
    private String approverToken;
    private String viewerToken;

    private UUID runningExperimentId;

    @BeforeAll
    void setUpUsers() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        adminToken = login("admin@test.com", "adminpass123");

        String expEmail = "rptexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "Rpt Experimenter", expEmail, "EXPERIMENTER");
        acceptInvite((String) expInvite.get("inviteToken"), "exppass123");
        experimenterToken = login(expEmail, "exppass123");

        String aprEmail = "rptapr" + System.nanoTime() + "@e2e.test";
        Map<?, ?> aprInvite = createUser(adminToken, "Rpt Approver", aprEmail, "APPROVER");
        acceptInvite((String) aprInvite.get("inviteToken"), "aprpass123");
        approverToken = login(aprEmail, "aprpass123");

        String viewerEmail = "rptvwr" + System.nanoTime() + "@e2e.test";
        Map<?, ?> viewerInvite = createUser(adminToken, "Rpt Viewer", viewerEmail, "VIEWER");
        acceptInvite((String) viewerInvite.get("inviteToken"), "vwrpass123");
        viewerToken = login(viewerEmail, "vwrpass123");

        runningExperimentId = buildRunningExperiment();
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

    private <T> ResponseEntity<T> exchange(String path,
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

    private UUID buildRunningExperiment() {
        String flagKey = "rpt_flag_" + System.nanoTime();
        var flagResp = exchange("/flags", HttpMethod.POST, adminToken,
                Map.of("flagKey", flagKey, "valueType", "BOOLEAN", "defaultValue", false),
                Map.class);
        assertThat(flagResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        var variants = List.of(
                Map.of("variantKey", "control", "value", false, "weight", "0.5", "isControl", true),
                Map.of("variantKey", "treatment", "value", true, "weight", "0.5", "isControl", false));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "Report Test Exp " + System.nanoTime(),
                "trafficPercentage", "1.0",
                "variants", variants,
                "metrics", List.of(Map.of("metricKey", "conversion_rate", "isPrimary", true)));
        var resp = exchange("/experiments", HttpMethod.POST, experimenterToken, body,
                ExperimentResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        UUID expId = resp.getBody().id();

        exchange("/experiments/" + expId + "/submit-review", HttpMethod.POST, experimenterToken,
                null, ExperimentResponse.class);
        exchange("/experiments/" + expId + "/review", HttpMethod.POST, approverToken,
                Map.of("decision", "APPROVED"), ExperimentResponse.class);
        var startResp = exchange("/experiments/" + expId + "/start", HttpMethod.POST, adminToken,
                null, ExperimentResponse.class);
        assertThat(startResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return expId;
    }

    @Test
    @DisplayName("GET /experiments/{id}/report → 200 returns report for running experiment")
    void getReport_runningExperiment() {
        var resp = exchange("/experiments/" + runningExperimentId + "/report",
                HttpMethod.GET, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("experimentId")).isEqualTo(runningExperimentId.toString());
        assertThat(body.get("status")).isEqualTo("RUNNING");
        assertThat(body.get("experimentName")).isNotNull();
        List<?> variants = (List<?>) body.get("variants");
        assertThat(variants).hasSize(2);
    }

    @Test
    @DisplayName("GET /experiments/{id}/report → 200 viewer can access report")
    void getReport_viewerCanAccess() {
        var resp = exchange("/experiments/" + runningExperimentId + "/report",
                HttpMethod.GET, viewerToken, null, Map.class);

        Assertions.assertNotNull(resp);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
    }

    @Test
    @DisplayName("GET /experiments/{id}/report → 200 report has reportFrom and reportTo")
    void getReport_hasTimestamps() {
        var resp = exchange("/experiments/" + runningExperimentId + "/report",
                HttpMethod.GET, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        assertThat(body.get("reportFrom")).isNotNull();
        assertThat(body.get("reportTo")).isNotNull();
    }

    @Test
    @DisplayName("GET /experiments/{id}/report?from=...&to=... → 200 report with explicit window")
    void getReport_withDateRange() {
        String from = "2020-01-01T00:00:00Z";
        String to = "2099-01-01T00:00:00Z";

        var resp = exchange(
                "/experiments/" + runningExperimentId + "/report?from=" + from + "&to=" + to,
                HttpMethod.GET, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
    }

    @Test
    @DisplayName("GET /experiments/{id}/report → 404 experiment not found")
    void getReport_notFound() {
        UUID fakeId = UUID.randomUUID();
        var resp = exchange("/experiments/" + fakeId + "/report",
                HttpMethod.GET, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertNotNull(resp.getBody());
        assertThat((String) resp.getBody().get("code")).isEqualTo("EXP_003");
    }

    @Test
    @DisplayName("GET /experiments/{id}/report → 401 unauthenticated")
    void getReport_unauthenticated() {
        var resp = exchange("/experiments/" + runningExperimentId + "/report",
                HttpMethod.GET, null, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
