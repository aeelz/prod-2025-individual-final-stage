package com.halcyon.platform.event.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.BaseIntegrationTest;
import com.halcyon.platform.event.dto.response.EventTypeResponse;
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
@DisplayName("Event Type — E2E")
class EventTypeE2eTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String adminToken;
    private String experimenterToken;
    private String viewerToken;

    @BeforeAll
    void setUpUsers() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        adminToken = login("admin@test.com", "adminpass123");

        String expEmail = "etexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "ET Experimenter", expEmail, "EXPERIMENTER");
        acceptInvite((String) expInvite.get("inviteToken"), "exppass123");
        experimenterToken = login(expEmail, "exppass123");

        String viewerEmail = "etvwr" + System.nanoTime() + "@e2e.test";
        Map<?, ?> viewerInvite = createUser(adminToken, "ET Viewer", viewerEmail, "VIEWER");
        acceptInvite((String) viewerInvite.get("inviteToken"), "vwrpass123");
        viewerToken = login(viewerEmail, "vwrpass123");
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

    private String uniqueKey() {
        return "et_" + System.nanoTime();
    }

    private void createEventType(String key) {
        var resp = exchange("/event-types", HttpMethod.POST, adminToken,
                Map.of("eventKey", key, "name", "Event Type " + key),
                EventTypeResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("POST /event-types → 201 admin creates event type with all fields")
    void create_success() {
        String key = uniqueKey();
        var resp = exchange("/event-types", HttpMethod.POST, adminToken,
                Map.of("eventKey", key, "name", "Purchase Event",
                        "description", "Triggered when user makes a purchase",
                        "requiredFields", Map.of("amount", "number", "currency", "string"),
                        "requiresExposure", true),
                EventTypeResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        EventTypeResponse body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body.getEventKey()).isEqualTo(key);
        assertThat(body.getName()).isEqualTo("Purchase Event");
        assertThat(body.getDescription()).isEqualTo("Triggered when user makes a purchase");
        assertThat(body.getRequiresExposure()).isTrue();
        assertThat(body.getIsActive()).isTrue();
        assertThat(body.getId()).isNotNull();
        assertThat(body.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("POST /event-types → 201 minimal fields (only required)")
    void create_minimal() {
        String key = uniqueKey();
        var resp = exchange("/event-types", HttpMethod.POST, adminToken,
                Map.of("eventKey", key, "name", "Minimal Event"),
                EventTypeResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().getEventKey()).isEqualTo(key);
    }

    @Test
    @DisplayName("POST /event-types → 409 duplicate event key")
    void create_conflict() {
        String key = uniqueKey();
        createEventType(key);

        var resp = exchange("/event-types", HttpMethod.POST, adminToken,
                Map.of("eventKey", key, "name", "Duplicate"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertNotNull(resp.getBody());
        assertThat((String) resp.getBody().get("code")).isEqualTo("EVT_001");
    }

    @Test
    @DisplayName("POST /event-types → 403 experimenter cannot create")
    void create_forbidden_experimenter() {
        var resp = exchange("/event-types", HttpMethod.POST, experimenterToken,
                Map.of("eventKey", uniqueKey(), "name", "Bad"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("POST /event-types → 422 invalid key format (uppercase letters)")
    void create_invalidKeyFormat() {
        var resp = exchange("/event-types", HttpMethod.POST, adminToken,
                Map.of("eventKey", "BadKey123", "name", "Bad"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /event-types → 422 missing name field")
    void create_missingName() {
        var resp = exchange("/event-types", HttpMethod.POST, adminToken,
                Map.of("eventKey", uniqueKey()), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("PATCH /event-types/{key} → 200 updates name and description")
    void update_success() {
        String key = uniqueKey();
        createEventType(key);

        var resp = exchange("/event-types/" + key, HttpMethod.PATCH, adminToken,
                Map.of("name", "Updated Name", "description", "Updated desc"),
                EventTypeResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().getName()).isEqualTo("Updated Name");
        assertThat(resp.getBody().getDescription()).isEqualTo("Updated desc");
    }

    @Test
    @DisplayName("PATCH /event-types/{key} → 200 deactivates event type")
    void update_deactivate() {
        String key = uniqueKey();
        createEventType(key);

        var resp = exchange("/event-types/" + key, HttpMethod.PATCH, adminToken,
                Map.of("isActive", false), EventTypeResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().getIsActive()).isFalse();
    }

    @Test
    @DisplayName("PATCH /event-types/{key} → 403 non-admin cannot update")
    void update_forbidden() {
        String key = uniqueKey();
        createEventType(key);

        var resp = exchange("/event-types/" + key, HttpMethod.PATCH, experimenterToken,
                Map.of("name", "Hacked"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("PATCH /event-types/{key} → 404 event type not found")
    void update_notFound() {
        var resp = exchange("/event-types/nonexistent_et_xyz", HttpMethod.PATCH, adminToken,
                Map.of("name", "New Name"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertNotNull(resp.getBody());
        assertThat((String) resp.getBody().get("code")).isEqualTo("EVT_002");
    }

    @Test
    @DisplayName("GET /event-types/{key} → 200 returns event type")
    void getByKey_found() {
        String key = uniqueKey();
        createEventType(key);

        var resp = exchange("/event-types/" + key, HttpMethod.GET, viewerToken, null,
                EventTypeResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().getEventKey()).isEqualTo(key);
        assertThat(resp.getBody().getIsActive()).isTrue();
    }

    @Test
    @DisplayName("GET /event-types/{key} → 404 not found")
    void getByKey_notFound() {
        var resp = exchange("/event-types/totally_missing_et_xyz", HttpMethod.GET, adminToken, null,
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertNotNull(resp.getBody());
        assertThat((String) resp.getBody().get("code")).isEqualTo("EVT_002");
    }

    @Test
    @DisplayName("GET /event-types → 200 returns paginated list")
    void getAll_returnsContent() {
        createEventType(uniqueKey());

        var resp = exchange("/event-types?page=0&size=20", HttpMethod.GET, viewerToken, null,
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        assertThat(body).isNotNull();
        List<?> content = (List<?>) body.get("content");
        assertThat(content).isNotEmpty();
    }
}
