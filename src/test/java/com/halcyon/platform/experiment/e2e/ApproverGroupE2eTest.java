package com.halcyon.platform.experiment.e2e;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.BaseIntegrationTest;
import com.halcyon.platform.experiment.dto.response.ApproverGroupResponse;
import com.halcyon.platform.experiment.dto.response.ExperimentResponse;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
@DisplayName("ApproverGroup — E2E")
class ApproverGroupE2eTest extends BaseIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    private String adminToken;
    private String approver1Token;
    private String experimenterToken;
    private UUID experimenterId;
    private UUID approverId1;
    private UUID approverId2;

    @BeforeAll
    void setUpUsers() {
        restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
        adminToken = login("admin@test.com", "adminpass123");

        String expEmail = "agexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "AG Experimenter", expEmail, "EXPERIMENTER");
        experimenterId = UUID.fromString((String) expInvite.get("userId"));
        acceptInvite((String) expInvite.get("inviteToken"), "exppass123");
        experimenterToken = login(expEmail, "exppass123");

        String apr1Email = "agapr1" + System.nanoTime() + "@e2e.test";
        Map<?, ?> apr1Invite = createUser(adminToken, "AG Approver", apr1Email, "APPROVER");
        approverId1 = UUID.fromString((String) apr1Invite.get("userId"));
        acceptInvite((String) apr1Invite.get("inviteToken"), "apr1pass123");
        approver1Token = login(apr1Email, "apr1pass123");

        String apr2Email = "agapr2" + System.nanoTime() + "@e2e.test";
        Map<?, ?> apr2Invite = createUser(adminToken, "AG Approver", apr2Email, "APPROVER");
        approverId2 = UUID.fromString((String) apr2Invite.get("userId"));
        acceptInvite((String) apr2Invite.get("inviteToken"), "apr2pass123");
        login(apr2Email, "apr2pass123");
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
        String key = "agflag" + System.nanoTime();
        var resp = exchange("/flags", HttpMethod.POST, token,
                Map.of("flagKey", key, "valueType", "BOOLEAN", "defaultValue", false), Map.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return key;
    }

    private ExperimentResponse createAndSubmitExperiment(String expToken, String flagKey) {
        var variants = List.of(
                Map.of("variantKey", "ctrl", "value", false, "weight", "0.25", "isControl", true),
                Map.of("variantKey", "treat", "value", true, "weight", "0.25", "isControl", false));
        var metrics = List.of(Map.of("metricKey", "conversion_rate", "isPrimary", true));
        var body = Map.of(
                "flagKey", flagKey,
                "name", "AG Test Exp " + System.nanoTime(),
                "trafficPercentage", "0.5",
                "conflictDomains", List.of(),
                "priority", 0,
                "bid", java.math.BigDecimal.ZERO,
                "variants", variants,
                "metrics", metrics);

        var createResp = exchange("/experiments", HttpMethod.POST, expToken, body,
                ExperimentResponse.class);
        assertThat(createResp.getStatusCode()).isEqualTo(HttpStatus.OK);

        Assertions.assertNotNull(createResp.getBody());
        var submitResp = exchange("/experiments/" + createResp.getBody().id() + "/submit-review",
                HttpMethod.POST, expToken, null, ExperimentResponse.class);
        assertThat(submitResp.getStatusCode()).isEqualTo(HttpStatus.OK);

        return submitResp.getBody();
    }

    private ApproverGroupResponse upsertGroup(UUID targetExperimenterId,
                                              int minApprovals,
                                              Set<UUID> approverIds) {
        var resp = exchange("/approver-groups/" + targetExperimenterId, HttpMethod.PUT, adminToken,
                Map.of("minApprovals", minApprovals, "approverIds", approverIds),
                ApproverGroupResponse.class);
        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        return resp.getBody();
    }

    private void deleteGroupIfExists(UUID targetExperimenterId) {
        exchange("/approver-groups/" + targetExperimenterId, HttpMethod.DELETE, adminToken, null,
                Void.class);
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
    @DisplayName("PUT /approver-groups/{id} → 200 creates group with single approver")
    void upsert_createNew() {
        String freshEmail = "upsertexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "Upsert Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));

        ApproverGroupResponse group = upsertGroup(freshExpId, 1, Set.of(approverId1));

        assertThat(group.id()).isNotNull();
        assertThat(group.experimenterId()).isEqualTo(freshExpId);
        assertThat(group.minApprovals()).isEqualTo(1);
        assertThat(group.approverIds()).containsExactlyInAnyOrder(approverId1);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("PUT /approver-groups/{id} → 200 replaces existing group (upsert semantics)")
    void upsert_replacesExisting() {
        String freshEmail = "upsert2exp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "Upsert Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));

        upsertGroup(freshExpId, 1, Set.of(approverId1));

        ApproverGroupResponse updated = upsertGroup(freshExpId, 2, Set.of(approverId1, approverId2));

        assertThat(updated.minApprovals()).isEqualTo(2);
        assertThat(updated.approverIds()).containsExactlyInAnyOrder(approverId1, approverId2);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("PUT /approver-groups/{id} → 422 when minApprovals exceeds member count")
    void upsert_minApprovalsExceedsMembers() {
        var resp = exchange("/approver-groups/" + experimenterId, HttpMethod.PUT, adminToken,
                Map.of("minApprovals", 3, "approverIds", Set.of(approverId1)),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    }

    @Test
    @DisplayName("PUT /approver-groups/{id} → 404 when experimenter user not found")
    void upsert_experimenterNotFound() {
        var resp = exchange("/approver-groups/" + UUID.randomUUID(), HttpMethod.PUT, adminToken,
                Map.of("minApprovals", 1, "approverIds", Set.of(approverId1)),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("PUT /approver-groups/{id} → 403 when called by non-ADMIN")
    void upsert_forbidden() {
        var resp = exchange("/approver-groups/" + experimenterId, HttpMethod.PUT, experimenterToken,
                Map.of("minApprovals", 1, "approverIds", Set.of(approverId1)),
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    @DisplayName("GET /approver-groups/{id} → 200 returns group info")
    void get_success() {
        String freshEmail = "getexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "Get Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));
        upsertGroup(freshExpId, 1, Set.of(approverId1));

        var resp = exchange("/approver-groups/" + freshExpId, HttpMethod.GET, adminToken, null,
                ApproverGroupResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().experimenterId()).isEqualTo(freshExpId);
        assertThat(resp.getBody().approverIds()).contains(approverId1);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("GET /approver-groups/{id} → 404 when group not found")
    void get_notFound() {
        var resp = exchange("/approver-groups/" + UUID.randomUUID(), HttpMethod.GET, adminToken, null,
                Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("GET /approver-groups/{id} → 200 accessible by APPROVER role")
    void get_accessibleByApprover() {
        String freshEmail = "getbyapr" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "GetByApr Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));
        upsertGroup(freshExpId, 1, Set.of(approverId1));

        var resp = exchange("/approver-groups/" + freshExpId, HttpMethod.GET, approver1Token, null,
                ApproverGroupResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("DELETE /approver-groups/{id} → 204 deletes the group")
    void delete_success() {
        String freshEmail = "delexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "Delete Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));
        upsertGroup(freshExpId, 1, Set.of(approverId1));

        var delResp = exchange("/approver-groups/" + freshExpId, HttpMethod.DELETE, adminToken, null,
                Void.class);
        assertThat(delResp.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        var getResp = exchange("/approver-groups/" + freshExpId, HttpMethod.GET, adminToken, null,
                Map.class);
        assertThat(getResp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("DELETE /approver-groups/{id} → 404 when group not found")
    void delete_notFound() {
        var resp = exchange("/approver-groups/" + UUID.randomUUID(), HttpMethod.DELETE, adminToken,
                null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("DELETE /approver-groups/{id} → 403 when called by non-ADMIN")
    void delete_forbidden() {
        String freshEmail = "delforbexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "DelForb Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));
        upsertGroup(freshExpId, 1, Set.of(approverId1));

        var resp = exchange("/approver-groups/" + freshExpId, HttpMethod.DELETE, experimenterToken,
                null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("POST /members/{memberId} → 200 adds approver to group")
    void addMember_success() {
        String freshEmail = "addmexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "AddMember Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));
        upsertGroup(freshExpId, 1, Set.of(approverId1));

        var resp = exchange("/approver-groups/" + freshExpId + "/members/" + approverId2,
                HttpMethod.POST, adminToken, null, ApproverGroupResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().approverIds())
                .containsExactlyInAnyOrder(approverId1, approverId2);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("POST /members/{memberId} → 409 when approver is already in group")
    void addMember_alreadyInGroup() {
        String freshEmail = "admdupexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "AddDup Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));
        upsertGroup(freshExpId, 1, Set.of(approverId1));

        var resp = exchange("/approver-groups/" + freshExpId + "/members/" + approverId1,
                HttpMethod.POST, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("POST /members/{memberId} → 404 when member user not found")
    void addMember_memberNotFound() {
        String freshEmail = "addnotfoundexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "AddNotFound Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));
        upsertGroup(freshExpId, 1, Set.of(approverId1));

        var resp = exchange("/approver-groups/" + freshExpId + "/members/" + UUID.randomUUID(),
                HttpMethod.POST, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("POST /members/{memberId} → 404 when group does not exist")
    void addMember_groupNotFound() {
        var resp = exchange("/approver-groups/" + UUID.randomUUID() + "/members/" + approverId1,
                HttpMethod.POST, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    @DisplayName("DELETE /members/{memberId} → 200 removes approver from group")
    void removeMember_success() {
        String freshEmail = "remexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "Remove Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));
        upsertGroup(freshExpId, 1, Set.of(approverId1, approverId2));

        var resp = exchange("/approver-groups/" + freshExpId + "/members/" + approverId2,
                HttpMethod.DELETE, adminToken, null, ApproverGroupResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().approverIds()).containsExactly(approverId1);
        assertThat(resp.getBody().approverIds()).doesNotContain(approverId2);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("DELETE /members/{memberId} → 422 when removal would violate minApprovals")
    void removeMember_violatesMinApprovals() {
        String freshEmail = "remminexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "RemMin Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));
        upsertGroup(freshExpId, 2, Set.of(approverId1, approverId2));

        var resp = exchange("/approver-groups/" + freshExpId + "/members/" + approverId2,
                HttpMethod.DELETE, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("DELETE /members/{memberId} → 404 when member not in group")
    void removeMember_notInGroup() {
        String freshEmail = "remnotinexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> invite = createUser(adminToken, "RemNotIn Experimenter", freshEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) invite.get("userId"));
        upsertGroup(freshExpId, 1, Set.of(approverId1));

        var resp = exchange("/approver-groups/" + freshExpId + "/members/" + approverId2,
                HttpMethod.DELETE, adminToken, null, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("Review: approver NOT in group → 403")
    void review_approverNotInGroup() {
        String freshExpEmail = "ragnexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "RAGN Experimenter", freshExpEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) expInvite.get("userId"));
        acceptInvite((String) expInvite.get("inviteToken"), "ragnpass123");
        String freshExpToken = login(freshExpEmail, "ragnpass123");

        String apr3Email = "ragnapr3" + System.nanoTime() + "@e2e.test";
        Map<?, ?> apr3Invite = createUser(adminToken, "RAGN Approver", apr3Email, "APPROVER");
        acceptInvite((String) apr3Invite.get("inviteToken"), "apr3pass123");
        String approver3Token = login(apr3Email, "apr3pass123");

        upsertGroup(freshExpId, 1, Set.of(approverId1));

        String flagKey = createFlag(freshExpToken);
        ExperimentResponse exp = createAndSubmitExperiment(freshExpToken, flagKey);

        var body = Map.of("decision", "APPROVED");
        var resp = exchange("/experiments/" + exp.id() + "/review",
                HttpMethod.POST, approver3Token, body, Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("Review: with minApprovals=2, single APPROVED vote keeps experiment IN_REVIEW")
    void review_requiresTwoApprovals() {
        String freshExpEmail = "ra2exp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "RA Experimenter", freshExpEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) expInvite.get("userId"));
        acceptInvite((String) expInvite.get("inviteToken"), "ra2pass123");
        String freshExpToken = login(freshExpEmail, "ra2pass123");

        String apr3Email = "ra2apr3" + System.nanoTime() + "@e2e.test";
        Map<?, ?> apr3Invite = createUser(adminToken, "RA Approver", apr3Email, "APPROVER");
        UUID approverId3 = UUID.fromString((String) apr3Invite.get("userId"));
        acceptInvite((String) apr3Invite.get("inviteToken"), "ra2apr3pass");
        String approver3Token = login(apr3Email, "ra2apr3pass");

        upsertGroup(freshExpId, 2, Set.of(approverId1, approverId3));

        String flagKey = createFlag(freshExpToken);
        ExperimentResponse exp = createAndSubmitExperiment(freshExpToken, flagKey);

        var body1 = Map.of("decision", "APPROVED");
        var resp1 = exchange("/experiments/" + exp.id() + "/review",
                HttpMethod.POST, approver1Token, body1, ExperimentResponse.class);
        assertThat(resp1.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp1.getBody());
        assertThat(resp1.getBody().status()).isEqualTo("IN_REVIEW");

        var body2 = Map.of("decision", "APPROVED");
        var resp2 = exchange("/experiments/" + exp.id() + "/review",
                HttpMethod.POST, approver3Token, body2, ExperimentResponse.class);
        assertThat(resp2.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp2.getBody());
        assertThat(resp2.getBody().status()).isEqualTo("APPROVED");

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("Review: approver IN group → 200 APPROVED")
    void review_approverInGroup_allowed() {
        String freshExpEmail = "raigexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "RAIG Experimenter", freshExpEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) expInvite.get("userId"));
        acceptInvite((String) expInvite.get("inviteToken"), "raigpass123");
        String freshExpToken = login(freshExpEmail, "raigpass123");

        upsertGroup(freshExpId, 1, Set.of(approverId1));

        String flagKey = createFlag(freshExpToken);
        ExperimentResponse exp = createAndSubmitExperiment(freshExpToken, flagKey);

        var body = Map.of("decision", "APPROVED");
        var resp = exchange("/experiments/" + exp.id() + "/review",
                HttpMethod.POST, approver1Token, body, ExperimentResponse.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertNotNull(resp.getBody());
        assertThat(resp.getBody().status()).isEqualTo("APPROVED");

        deleteGroupIfExists(freshExpId);
    }

    @Test
    @DisplayName("Review: duplicate vote from same reviewer → 409")
    void review_duplicateVote_conflict() {
        String freshExpEmail = "rdvexp" + System.nanoTime() + "@e2e.test";
        Map<?, ?> expInvite = createUser(adminToken, "RDV Experimenter", freshExpEmail, "EXPERIMENTER");
        UUID freshExpId = UUID.fromString((String) expInvite.get("userId"));
        acceptInvite((String) expInvite.get("inviteToken"), "rdvpass123");
        String freshExpToken = login(freshExpEmail, "rdvpass123");

        String apr3Email = "rdvapr3" + System.nanoTime() + "@e2e.test";
        Map<?, ?> apr3Invite = createUser(adminToken, "RDV Approver", apr3Email, "APPROVER");
        UUID approverId3 = UUID.fromString((String) apr3Invite.get("userId"));
        acceptInvite((String) apr3Invite.get("inviteToken"), "rdvapr3pass");

        upsertGroup(freshExpId, 2, Set.of(approverId1, approverId3));

        String flagKey = createFlag(freshExpToken);
        ExperimentResponse exp = createAndSubmitExperiment(freshExpToken, flagKey);

        exchange("/experiments/" + exp.id() + "/review",
                HttpMethod.POST, approver1Token, Map.of("decision", "APPROVED"), Void.class);

        var resp = exchange("/experiments/" + exp.id() + "/review",
                HttpMethod.POST, approver1Token, Map.of("decision", "APPROVED"), Map.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

        deleteGroupIfExists(freshExpId);
    }
}
