package com.halcyon.platform.iam.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.iam.domain.model.User;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("UserPrincipal")
class UserPrincipalTest {

    @Test
    @DisplayName("from(User) maps id, email and role correctly")
    void fromUser_mapsAllFields() {
        UUID id = UUID.randomUUID();
        User user = User.builder()
                .id(id)
                .email("admin@example.com")
                .role(User.Role.ADMIN)
                .build();

        UserPrincipal principal = UserPrincipal.from(user);

        assertThat(principal.id()).isEqualTo(id);
        assertThat(principal.email()).isEqualTo("admin@example.com");
        assertThat(principal.role()).isEqualTo(User.Role.ADMIN);
    }

    @Test
    @DisplayName("from(User) works for all roles")
    void fromUser_allRoles() {
        for (User.Role role : User.Role.values()) {
            User user = User.builder()
                    .id(UUID.randomUUID())
                    .email("user@test.com")
                    .role(role)
                    .build();
            assertThat(UserPrincipal.from(user).role()).isEqualTo(role);
        }
    }
}
