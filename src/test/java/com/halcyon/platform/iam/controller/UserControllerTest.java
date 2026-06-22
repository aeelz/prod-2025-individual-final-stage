package com.halcyon.platform.iam.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.dto.request.CreateUserRequest;
import com.halcyon.platform.iam.dto.request.PageRequest;
import com.halcyon.platform.iam.dto.response.InviteResponse;
import com.halcyon.platform.iam.dto.response.PageMeta;
import com.halcyon.platform.iam.dto.response.UserListResponse;
import com.halcyon.platform.iam.dto.response.UserResponse;
import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.iam.service.UserService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@DisplayName("UserController")
class UserControllerTest {

    private UserService userService;
    private UserController controller;

    private final UUID userId = UUID.randomUUID();
    private final UUID adminId = UUID.randomUUID();
    private final UserPrincipal admin = new UserPrincipal(adminId, "admin@test.com", User.Role.ADMIN);

    @BeforeEach
    void setUp() {
        userService = mock(UserService.class);
        controller = new UserController(userService);
    }

    private UserResponse userResponse() {
        return new UserResponse(userId, "Test", "t@t.com", User.Role.EXPERIMENTER, true, null);
    }

    @Test
    @DisplayName("createUser → делегирует и возвращает 201")
    void createUser_delegates() {
        var request = new CreateUserRequest("John Doe", "john@test.com", "EXPERIMENTER");
        InviteResponse inviteResponse = new InviteResponse(userId, "token", "note");

        when(userService.createUser(request, admin)).thenReturn(inviteResponse);

        ResponseEntity<InviteResponse> response = controller.createUser(request, admin);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isEqualTo(inviteResponse);
        verify(userService).createUser(request, admin);
    }

    @Test
    @DisplayName("getUserById → делегирует и возвращает 200")
    void getUserById_delegates() {
        when(userService.getUserById(userId)).thenReturn(userResponse());

        ResponseEntity<UserResponse> response = controller.getUserById(userId);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        verify(userService).getUserById(userId);
    }

    @Test
    @DisplayName("getCurrentUser → делегирует и возвращает 200")
    void getCurrentUser_delegates() {
        when(userService.getCurrentUser(admin)).thenReturn(userResponse());

        ResponseEntity<UserResponse> response = controller.getCurrentUser(admin);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(userService).getCurrentUser(admin);
    }

    @Test
    @DisplayName("getAllUsers → делегирует с pageable и возвращает 200")
    void getAllUsers_delegates() {
        PageRequest pageRequest = new PageRequest();
        pageRequest.setPage(0);
        pageRequest.setSize(10);
        PageMeta meta = new PageMeta(0, 0, 0, 10, false, false);
        UserListResponse listResponse = new UserListResponse(List.of(), meta);

        when(userService.getAllUsers(any())).thenReturn(listResponse);

        ResponseEntity<UserListResponse> response = controller.getAllUsers(pageRequest);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(userService).getAllUsers(any(org.springframework.data.domain.Pageable.class));
    }

    @Test
    @DisplayName("updateUser → делегирует и возвращает 200")
    void updateUser_delegates() {
        var request = new CreateUserRequest("John", "j@t.com", "APPROVER");
        when(userService.updateUser(request, userId, admin)).thenReturn(userResponse());

        ResponseEntity<UserResponse> response = controller.updateUser(userId, request, admin);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(userService).updateUser(request, userId, admin);
    }

    @Test
    @DisplayName("activateUser → делегирует и возвращает 200")
    void activateUser_delegates() {
        when(userService.activate(userId, admin)).thenReturn(userResponse());

        ResponseEntity<UserResponse> response = controller.activateUser(userId, admin);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(userService).activate(userId, admin);
    }

    @Test
    @DisplayName("deactivateUser → делегирует и возвращает 204")
    void deactivateUser_delegates() {
        ResponseEntity<Void> response = controller.deactivateUser(userId, admin);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        verify(userService).deactivate(userId, admin);
    }
}
