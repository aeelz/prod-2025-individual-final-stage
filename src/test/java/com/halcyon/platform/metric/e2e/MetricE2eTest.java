package com.halcyon.platform.metric.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.BaseIntegrationTest;
import com.halcyon.platform.metric.dto.response.MetricResponse;
import java.util.List;
import java.util.Map;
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
@DisplayName("Metric Definition — E2E")
class MetricE2eTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String adminToken;
    private String experimenterToken;
    private String viewerToken;

    @BeforeAll
    void setUpUsers() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        adminToken = login("admin@test.com", "adminpass123");

        String expEmail = "mexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "Metric Experimenter", expEmail, "EXPERIMENTER");
        acceptInvite((String) expInvite.get("inviteToken"), "exppass123");
        experimenterToken = login(expEmail, "exppass123");

        String viewerEmail = "mvwr" + System.nanoTime() + "@e2e.test";
        Map<?, ?> viewerInvite = createUser(adminToken, "Metric Viewer", viewerEmail, "VIEWER");
        acceptInvite((String) viewerInvite.get("inviteToken"), "vwrpass123");
        viewerToken = login(viewerEmail, "vwrpass123");

        createEventType("purchase", "Purchase");
    }

    private void createEventType(String key, String name) {
        var resp = exchange("/event-types", HttpMethod.POST, adminToken,
                Map.of("eventKey", key, "name", name), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private String login(String email, String password) {
        var resp = restTemplate.postForEntity("/auth/login",
                Map.of("email", email, "password", password), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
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

    private MetricResponse createMetric(String key) {
        var resp = exchange("/metrics", HttpMethod.POST, adminToken,
                Map.of("metricKey", key, "name", "Metric " + key,
                        "aggregation", Map.of("type", "count", "event", "purchase"),
                        "requiresExposure", true),
                MetricResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return resp.getBody();
    }

    @Test
    @DisplayName("POST /metrics → 201 admin creates metric")
    void create_success() {
        String key = "m_create_" + System.nanoTime();
        var resp = exchange("/metrics", HttpMethod.POST, adminToken,
                Map.of("metricKey", key, "name", "Revenue Per User",
                        "description", "Total revenue divided by users",
                        "aggregation", Map.of("type", "average", "event", "purchase", "field", "amount"),
                        "requiresExposure", true),
                MetricResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        MetricResponse body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body.getMetricKey()).isEqualTo(key);
        assertThat(body.getName()).isEqualTo("Revenue Per User");
        assertThat(body.getDescription()).isEqualTo("Total revenue divided by users");
        assertThat(body.getRequiresExposure()).isTrue();
        assertThat(body.getId()).isNotNull();
        System.out.println(body);
        assertThat(body.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("POST /metrics → 409 duplicate metric key")
    void create_conflict() {
        String key = "m_dup_" + System.nanoTime();
        createMetric(key);

        var resp = exchange("/metrics", HttpMethod.POST, adminToken,
                Map.of("metricKey", key, "name", "Duplicate",
                        "aggregation", Map.of("type", "count"),
                        "requiresExposure", false),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertNotNull(resp.getBody());
        assertThat((String) resp.getBody().get("code")).isEqualTo("METRIC_001");
    }

    @Test
    @DisplayName("POST /metrics → 403 experimenter cannot create metric")
    void create_forbidden_experimenter() {
        var resp = exchange("/metrics", HttpMethod.POST, experimenterToken,
                Map.of("metricKey", "exp_metric_" + System.nanoTime(), "name", "Bad",
                        "aggregation", Map.of("type", "count"),
                        "requiresExposure", false),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("POST /metrics → 422 missing required fields")
    void create_missingFields() {
        var resp = exchange("/metrics", HttpMethod.POST, adminToken,
                Map.of("metricKey", "partial_m_" + System.nanoTime()), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("PATCH /metrics/{key} → 200 updates name and description")
    void update_success() {
        String key = "m_upd_" + System.nanoTime();
        createMetric(key);

        var resp = exchange("/metrics/" + key, HttpMethod.PATCH, adminToken,
                Map.of("name", "Updated Name", "description", "Updated description"),
                MetricResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().getName()).isEqualTo("Updated Name");
        assertThat(resp.getBody().getDescription()).isEqualTo("Updated description");
    }

    @Test
    @DisplayName("PATCH /metrics/{key} → 200 updates requiresExposure flag")
    void update_requiresExposure() {
        String key = "m_re_" + System.nanoTime();
        createMetric(key);

        var resp = exchange("/metrics/" + key, HttpMethod.PATCH, adminToken,
                Map.of("requiresExposure", false), MetricResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().getRequiresExposure()).isFalse();
    }

    @Test
    @DisplayName("PATCH /metrics/{key} → 403 non-admin cannot update")
    void update_forbidden() {
        String key = "m_fupd_" + System.nanoTime();
        createMetric(key);

        var resp = exchange("/metrics/" + key, HttpMethod.PATCH, experimenterToken,
                Map.of("name", "Hacked"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("PATCH /metrics/{key} → 404 metric not found")
    void update_notFound() {
        var resp = exchange("/metrics/nonexistent_metric_xyz", HttpMethod.PATCH, adminToken,
                Map.of("name", "New Name"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertNotNull(resp.getBody());
        assertThat((String) resp.getBody().get("code")).isEqualTo("METRIC_002");
    }

    @Test
    @DisplayName("GET /metrics/{key} → 200 returns metric")
    void getByKey_found() {
        String key = "m_get_" + System.nanoTime();
        createMetric(key);

        var resp = exchange("/metrics/" + key, HttpMethod.GET, viewerToken, null,
                MetricResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().getMetricKey()).isEqualTo(key);
    }

    @Test
    @DisplayName("GET /metrics/{key} → 200 seeded metric is accessible")
    void getByKey_seededMetric() {
        var resp = exchange("/metrics/conversion_rate", HttpMethod.GET, adminToken, null,
                MetricResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().getMetricKey()).isEqualTo("conversion_rate");
    }

    @Test
    @DisplayName("GET /metrics/{key} → 404 metric not found")
    void getByKey_notFound() {
        var resp = exchange("/metrics/totally_missing_metric_xyz", HttpMethod.GET, adminToken, null,
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertNotNull(resp.getBody());
        assertThat((String) resp.getBody().get("code")).isEqualTo("METRIC_002");
    }

    @Test
    @DisplayName("GET /metrics → 200 returns paginated list including seeded metrics")
    void getAll_returnsContent() {
        var resp = exchange("/metrics?page=0&size=20", HttpMethod.GET, viewerToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        assertThat(body).isNotNull();
        List<?> content = (List<?>) body.get("content");
        assertThat(content).isNotEmpty();
        assertThat(content.stream()
                .anyMatch(m -> "conversion_rate".equals(((Map<?, ?>) m).get("metricKey")))).isTrue();
    }
}
