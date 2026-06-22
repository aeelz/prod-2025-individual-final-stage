package com.halcyon.platform.iam.config;

import static org.mockito.Mockito.*;

import com.halcyon.platform.iam.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;

@DisplayName("AdminBootstrap")
class AdminBootstrapTest {

    @Test
    @DisplayName("run → delegates to userService.bootstrapAdmin()")
    void run_delegatesToBootstrap() throws Exception {
        UserService userService = mock(UserService.class);
        AdminBootstrap bootstrap = new AdminBootstrap(userService);

        bootstrap.run(mock(ApplicationArguments.class));

        verify(userService).bootstrapAdmin();
    }
}
