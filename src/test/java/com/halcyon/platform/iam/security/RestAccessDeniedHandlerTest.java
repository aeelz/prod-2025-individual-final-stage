package com.halcyon.platform.iam.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.PrintWriter;
import java.io.StringWriter;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

@DisplayName("RestAccessDeniedHandler")
class RestAccessDeniedHandlerTest {

    @Test
    @DisplayName("handle → sets 403 status, JSON content-type, writes error body")
    void handle_writes403() throws Exception {
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"code\":\"AUTHZ_001\"}");

        RestAccessDeniedHandler handler = new RestAccessDeniedHandler(objectMapper);

        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        AccessDeniedException exception = new AccessDeniedException("forbidden");

        StringWriter sw = new StringWriter();
        when(request.getRequestURI()).thenReturn("/api/admin");
        when(response.getWriter()).thenReturn(new PrintWriter(sw));

        handler.handle(request, response, exception);

        verify(response).setStatus(HttpServletResponse.SC_FORBIDDEN);
        verify(response).setContentType("application/json");
        verify(response).setCharacterEncoding("UTF-8");
        verify(objectMapper).writeValueAsString(any());

        String body = sw.toString();
        Assertions.assertThat(body).contains("AUTHZ_001");
    }
}
