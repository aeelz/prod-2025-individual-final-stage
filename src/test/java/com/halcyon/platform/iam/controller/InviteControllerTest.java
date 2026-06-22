package com.halcyon.platform.iam.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.halcyon.platform.iam.domain.model.InviteToken;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.dto.request.AcceptInviteRequest;
import com.halcyon.platform.iam.dto.request.PageRequest;
import com.halcyon.platform.iam.dto.response.InviteHistoryResponse;
import com.halcyon.platform.iam.dto.response.InviteInfoResponse;
import com.halcyon.platform.iam.dto.response.InviteListResponse;
import com.halcyon.platform.iam.dto.response.InviteResponse;
import com.halcyon.platform.iam.dto.response.PageMeta;
import com.halcyon.platform.iam.dto.response.TokenResponse;
import com.halcyon.platform.iam.dto.response.UserResponse;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.InviteService;
import com.halcyon.platform.iam.service.UserService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@DisplayName("InviteController")
class InviteControllerTest {

    private InviteService inviteService;
    private UserService userService;
    private InviteController controller;

    private final UUID userId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();
    private final UserPrincipal admin = new UserPrincipal(adminId, "admin@test.com", User.Role.ADMIN);

    @BeforeEach
    void setUp() {
        inviteService = mock(InviteService.class);
        userService = mock(UserService.class);
        controller = new InviteController(inviteService, userService);
    }

    @Test
    @DisplayName("accept → делегирует userService.acceptInvite и возвращает 200")
    void accept_delegates() {
        TokenResponse tokenResponse = new TokenResponse("access", "refresh");
        when(userService.acceptInvite("token", "pass")).thenReturn(tokenResponse);

        ResponseEntity<TokenResponse> response = controller.accept(new AcceptInviteRequest("token", "pass"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(tokenResponse);
        verify(userService).acceptInvite("token", "pass");
    }

    @Test
    @DisplayName("resendInvite → делегирует inviteService.resendInvite и возвращает 201")
    void resendInvite_delegates() {
        InviteResponse inviteResponse = new InviteResponse(userId, "new-token", "note");
        when(inviteService.resendInvite(userId, admin)).thenReturn(inviteResponse);

        ResponseEntity<InviteResponse> response = controller.resendInvite(userId, admin);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isEqualTo(inviteResponse);
        verify(inviteService).resendInvite(userId, admin);
    }

    @Test
    @DisplayName("revokeInvite → делегирует inviteService.revokeInvite и возвращает 204")
    void revokeInvite_delegates() {
        ResponseEntity<Void> response = controller.revokeInvite(userId, admin);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(inviteService).revokeInvite(userId, admin);
    }

    @Test
    @DisplayName("getInviteByUser → делегирует inviteService.getInviteByUserId и возвращает 200")
    void getInviteByUser_delegates() {
        InviteInfoResponse infoResponse = new InviteInfoResponse(
                UUID.randomUUID(), null, InviteToken.Status.PENDING, null, null, null, null, null, null);
        when(inviteService.getInviteByUserId(userId)).thenReturn(infoResponse);

        ResponseEntity<InviteInfoResponse> response = controller.getInviteByUser(userId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(infoResponse);
        verify(inviteService).getInviteByUserId(userId);
    }

    @Test
    @DisplayName("getAllInvites → делегирует inviteService.getAllInvites и возвращает 200")
    void getAllInvites_delegates() {
        PageRequest pageRequest = new PageRequest();
        pageRequest.setPage(0);
        pageRequest.setSize(10);
        PageMeta meta = new PageMeta(0, 0, 0, 10, false, false);
        InviteListResponse listResponse = new InviteListResponse(List.of(), meta);

        when(inviteService.getAllInvites(eq(InviteToken.Status.PENDING), any())).thenReturn(listResponse);

        ResponseEntity<InviteListResponse> response = controller.getAllInvites(InviteToken.Status.PENDING, pageRequest);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(inviteService).getAllInvites(eq(InviteToken.Status.PENDING), any());
    }

    @Test
    @DisplayName("getUserInviteHistory → делегирует inviteService.getInviteHistoryByUserId и возвращает 200")
    void getUserInviteHistory_delegates() {
        UserResponse userResponse = new UserResponse(userId, "Test", "t@t.com", User.Role.EXPERIMENTER, false, null);
        InviteHistoryResponse historyResponse = new InviteHistoryResponse(userResponse, 0, List.of());
        when(inviteService.getInviteHistoryByUserId(userId)).thenReturn(historyResponse);

        ResponseEntity<InviteHistoryResponse> response = controller.getUserInviteHistory(userId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(historyResponse);
        verify(inviteService).getInviteHistoryByUserId(userId);
    }
}
