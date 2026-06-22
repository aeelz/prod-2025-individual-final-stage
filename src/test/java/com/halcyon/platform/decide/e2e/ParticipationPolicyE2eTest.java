package com.halcyon.platform.decide.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.BaseIntegrationTest;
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
@DisplayName("Participation Policy — E2E")
class ParticipationPolicyE2eTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String adminToken;
    private String experimenterToken;
    private String viewerToken;

    @BeforeAll
    void setUpUsers() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        adminToken = login("admin@test.com", "adminpass123");

        String expEmail = "ppexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "PP Experimenter", expEmail, "EXPERIMENTER");
        acceptInvite((String) expInvite.get("inviteToken"), "exppass123");
        experimenterToken = login(expEmail, "exppass123");

        String viewerEmail = "ppvwr" + System.nanoTime() + "@e2e.test";
        Map<?, ?> viewerInvite = createUser(adminToken, "PP Viewer", viewerEmail, "VIEWER");
        acceptInvite((String) viewerInvite.get("inviteToken"), "vwrpass123");
        viewerToken = login(viewerEmail, "vwrpass123");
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

    @Test
    @DisplayName("GET /participation-policy → 200 admin can read policy")
    void get_admin() {
        var resp = exchange("/participation-policy", HttpMethod.GET, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("maxConcurrentExperiments")).isNotNull();
        assertThat(body.get("cooldownSeconds")).isNotNull();
    }

    @Test
    @DisplayName("GET /participation-policy → 200 experimenter can read policy")
    void get_experimenter() {
        var resp = exchange("/participation-policy", HttpMethod.GET, experimenterToken, null,
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
    }

    @Test
    @DisplayName("GET /participation-policy → 200 viewer can read policy")
    void get_viewer() {
        var resp = exchange("/participation-policy", HttpMethod.GET, viewerToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    @DisplayName("GET /participation-policy → 401 unauthenticated")
    void get_unauthenticated() {
        var resp = exchange("/participation-policy", HttpMethod.GET, null, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    @DisplayName("PUT /participation-policy → 200 admin updates policy")
    void upsert_success() {
        var resp = exchange("/participation-policy", HttpMethod.PUT, adminToken,
                Map.of("maxConcurrentExperiments", 3, "cooldownSeconds", 60), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body.get("maxConcurrentExperiments")).isEqualTo(3);
        assertThat(body.get("cooldownSeconds")).isEqualTo(60);
    }

    @Test
    @DisplayName("PUT /participation-policy → 200 admin sets minimal valid values")
    void upsert_minimalValues() {
        var resp = exchange("/participation-policy", HttpMethod.PUT, adminToken,
                Map.of("maxConcurrentExperiments", 1, "cooldownSeconds", 0), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        Assertions.assertNotNull(body);
        assertThat(body.get("maxConcurrentExperiments")).isEqualTo(1);
        assertThat(body.get("cooldownSeconds")).isEqualTo(0);
    }

    @Test
    @DisplayName("PUT /participation-policy → 403 experimenter cannot update")
    void upsert_forbidden_experimenter() {
        var resp = exchange("/participation-policy", HttpMethod.PUT, experimenterToken,
                Map.of("maxConcurrentExperiments", 5, "cooldownSeconds", 0), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("PUT /participation-policy → 403 viewer cannot update")
    void upsert_forbidden_viewer() {
        var resp = exchange("/participation-policy", HttpMethod.PUT, viewerToken,
                Map.of("maxConcurrentExperiments", 5, "cooldownSeconds", 0), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("PUT /participation-policy → 422 maxConcurrentExperiments below minimum")
    void upsert_invalidMin() {
        var resp = exchange("/participation-policy", HttpMethod.PUT, adminToken,
                Map.of("maxConcurrentExperiments", 0, "cooldownSeconds", 0), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("PUT /participation-policy → 422 cooldownSeconds is negative")
    void upsert_negativeCooldown() {
        var resp = exchange("/participation-policy", HttpMethod.PUT, adminToken,
                Map.of("maxConcurrentExperiments", 5, "cooldownSeconds", -1), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("PUT /participation-policy → 422 missing required fields")
    void upsert_missingFields() {
        var resp = exchange("/participation-policy", HttpMethod.PUT, adminToken,
                Map.of("maxConcurrentExperiments", 5), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }
}
