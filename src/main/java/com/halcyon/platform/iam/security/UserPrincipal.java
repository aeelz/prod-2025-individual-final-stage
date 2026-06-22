package com.halcyon.platform.iam.security;

import com.halcyon.platform.iam.domain.model.User;
import java.util.UUID;

public record UserPrincipal(

                            UUID id,
                            String email,
                            User.Role role) {

    public static UserPrincipal from(User user) {
        return new UserPrincipal(user.getId(), user.getEmail(), user.getRole());
    }
}
