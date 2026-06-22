package com.halcyon.platform.flag.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.BaseIntegrationTest;
import com.halcyon.platform.flag.dto.response.FeatureFlagResponse;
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
@DisplayName("Feature Flag — E2E")
class FeatureFlagE2eTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String adminToken;
    private String experimenterToken;
    private String viewerToken;

    @BeforeAll
    void setUpUsers() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        adminToken = login("admin@test.com", "adminpass123");

        String expEmail = "ffexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "FF Experimenter", expEmail, "EXPERIMENTER");
        acceptInvite((String) expInvite.get("inviteToken"), "exppass123");
        experimenterToken = login(expEmail, "exppass123");

        String viewerEmail = "ffvwr" + System.nanoTime() + "@e2e.test";
        Map<?, ?> viewerInvite = createUser(adminToken, "FF Viewer", viewerEmail, "VIEWER");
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

    private void createFlag(String token,
                            String key,
                            String valueType,
                            Object defaultValue) {
        var resp = exchange("/flags", HttpMethod.POST, token,
                Map.of("flagKey", key, "valueType", valueType, "defaultValue", defaultValue),
                FeatureFlagResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    @Test
    @DisplayName("POST /flags → 201 admin creates BOOLEAN flag with description")
    void create_booleanFlag() {
        String key = "bool_ff_" + System.nanoTime();
        var resp = exchange("/flags", HttpMethod.POST, adminToken,
                Map.of("flagKey", key, "valueType", "BOOLEAN", "defaultValue", false,
                        "description", "Test bool flag"),
                FeatureFlagResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        FeatureFlagResponse body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat(body.getFlagKey()).isEqualTo(key);
        assertThat(body.getValueType()).isEqualTo("BOOLEAN");
        assertThat(body.getId()).isNotNull();
        assertThat(body.getCreatedAt()).isNotNull();
        assertThat(body.getDescription()).isEqualTo("Test bool flag");
    }

    @Test
    @DisplayName("POST /flags → 201 experimenter creates STRING flag")
    void create_stringFlag_experimenter() {
        String key = "str_ff_" + System.nanoTime();
        var resp = exchange("/flags", HttpMethod.POST, experimenterToken,
                Map.of("flagKey", key, "valueType", "STRING", "defaultValue", "hello"),
                FeatureFlagResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().getValueType()).isEqualTo("STRING");
        assertThat(resp.getBody().getFlagKey()).isEqualTo(key);
    }

    @Test
    @DisplayName("POST /flags → 201 NUMBER and NUMBER flag types")
    void create_numericFlags() {
        String intKey = "int_ff_" + System.nanoTime();
        var intResp = exchange("/flags", HttpMethod.POST, adminToken,
                Map.of("flagKey", intKey, "valueType", "NUMBER", "defaultValue", 42),
                FeatureFlagResponse.class);
        assertThat(intResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Assertions.assertNotNull(intResp.getBody());
        assertThat(intResp.getBody().getValueType()).isEqualTo("NUMBER");

        String dblKey = "dbl_ff_" + System.nanoTime();
        var dblResp = exchange("/flags", HttpMethod.POST, adminToken,
                Map.of("flagKey", dblKey, "valueType", "NUMBER", "defaultValue", 3.14),
                FeatureFlagResponse.class);
        assertThat(dblResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Assertions.assertNotNull(dblResp.getBody());
        assertThat(dblResp.getBody().getValueType()).isEqualTo("NUMBER");
    }

    @Test
    @DisplayName("POST /flags → 409 duplicate key")
    void create_conflict() {
        String key = "dup_ff_" + System.nanoTime();
        createFlag(adminToken, key, "BOOLEAN", false);

        var resp = exchange("/flags", HttpMethod.POST, adminToken,
                Map.of("flagKey", key, "valueType", "BOOLEAN", "defaultValue", true), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        Assertions.assertNotNull(resp.getBody());
        assertThat((String) resp.getBody().get("code")).isEqualTo("FLAG_001");
    }

    @Test
    @DisplayName("POST /flags → 403 viewer cannot create flag")
    void create_forbidden_viewer() {
        var resp = exchange("/flags", HttpMethod.POST, viewerToken,
                Map.of("flagKey", "vwr_ff_" + System.nanoTime(), "valueType", "BOOLEAN",
                        "defaultValue", false),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("POST /flags → 422 invalid key format (starts with digit)")
    void create_invalidKeyFormat() {
        var resp = exchange("/flags", HttpMethod.POST, adminToken,
                Map.of("flagKey", "1_bad_key", "valueType", "BOOLEAN", "defaultValue", false),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /flags → 422 invalid value type string")
    void create_invalidValueType() {
        var resp = exchange("/flags", HttpMethod.POST, adminToken,
                Map.of("flagKey", "valid_ff_" + System.nanoTime(), "valueType", "NOTATYPE",
                        "defaultValue", false),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("POST /flags → 422 missing required fields")
    void create_missingFields() {
        var resp = exchange("/flags", HttpMethod.POST, adminToken,
                Map.of("flagKey", "partial_ff_" + System.nanoTime()), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("GET /flags/{key} → 200 returns flag details")
    void getByKey_found() {
        String key = "get_ff_" + System.nanoTime();
        createFlag(adminToken, key, "NUMBER", 42);

        var resp = exchange("/flags/" + key, HttpMethod.GET, adminToken, null,
                FeatureFlagResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().getFlagKey()).isEqualTo(key);
        assertThat(resp.getBody().getValueType()).isEqualTo("NUMBER");
    }

    @Test
    @DisplayName("GET /flags/{key} → 200 viewer can read flag")
    void getByKey_viewer() {
        String key = "vwr_get_ff_" + System.nanoTime();
        createFlag(adminToken, key, "BOOLEAN", true);

        var resp = exchange("/flags/" + key, HttpMethod.GET, viewerToken, null,
                FeatureFlagResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().getFlagKey()).isEqualTo(key);
    }

    @Test
    @DisplayName("GET /flags/{key} → 404 not found")
    void getByKey_notFound() {
        var resp = exchange("/flags/totally_missing_flag_xyz", HttpMethod.GET, adminToken, null,
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertNotNull(resp.getBody());
        assertThat((String) resp.getBody().get("code")).isEqualTo("FLAG_003");
    }

    @Test
    @DisplayName("GET /flags → 200 returns paginated list with content and page meta")
    void getAll_returnsContent() {
        createFlag(adminToken, "pg_ff_" + System.nanoTime(), "BOOLEAN", false);

        var resp = exchange("/flags?page=0&size=10", HttpMethod.GET, viewerToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Map<?, ?> body = resp.getBody();
        assertThat(body).isNotNull();
        assertThat((List<?>) body.get("content")).isNotEmpty();
        Map<?, ?> page = (Map<?, ?>) body.get("page");
        assertThat(page).isNotNull();
        assertThat((int) page.get("currentPage")).isEqualTo(0);
    }

    @Test
    @DisplayName("PATCH /flags/{key} → 200 updates default value")
    void update_success() {
        String key = "upd_ff_" + System.nanoTime();
        createFlag(adminToken, key, "BOOLEAN", false);

        var resp = exchange("/flags/" + key, HttpMethod.PATCH, adminToken,
                Map.of("defaultValue", true), FeatureFlagResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resp.getBody()).isNotNull();
        assertThat(resp.getBody().getDefaultValue()).isEqualTo(true);
        assertThat(resp.getBody().getUpdatedAt()).isNotNull();
    }

    @Test
    @DisplayName("PATCH /flags/{key} → 200 viewer can update (no role restriction)")
    void update_viewerAllowed() {
        String key = "vupd_ff_" + System.nanoTime();
        createFlag(adminToken, key, "BOOLEAN", false);

        var resp = exchange("/flags/" + key, HttpMethod.PATCH, viewerToken,
                Map.of("defaultValue", true), FeatureFlagResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().getDefaultValue()).isEqualTo(true);
    }

    @Test
    @DisplayName("PATCH /flags/{key} → 404 flag not found")
    void update_notFound() {
        var resp = exchange("/flags/missing_flag_xyz", HttpMethod.PATCH, adminToken,
                Map.of("defaultValue", true), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("PATCH /flags/{key} → 422 value type mismatch")
    void update_typeMismatch() {
        String key = "tm_ff_" + System.nanoTime();
        createFlag(adminToken, key, "NUMBER", 5);

        var resp = exchange("/flags/" + key, HttpMethod.PATCH, adminToken,
                Map.of("defaultValue", "not_an_integer"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        Assertions.assertNotNull(resp.getBody());
        assertThat((String) resp.getBody().get("code")).isEqualTo("FLAG_002");
    }
}
