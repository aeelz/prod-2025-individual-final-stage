package com.halcyon.platform.iam.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.PrintWriter;
import java.io.StringWriter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.AuthenticationException;

@DisplayName("RestAuthenticationEntryPoint")
class RestAuthenticationEntryPointTest {

    @Test
    @DisplayName("commence → sets 401 status, JSON content-type, writes error body")
    void commence_writes401() throws Exception {
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        when(objectMapper.writeValueAsString(any())).thenReturn("{\"code\":\"AUTH_004\"}");

        RestAuthenticationEntryPoint entryPoint = new RestAuthenticationEntryPoint(objectMapper);

        HttpServletRequest request = mock(HttpServletRequest.class);
        HttpServletResponse response = mock(HttpServletResponse.class);
        AuthenticationException exception = mock(AuthenticationException.class);

        StringWriter sw = new StringWriter();
        when(request.getRequestURI()).thenReturn("/api/secured");
        when(response.getWriter()).thenReturn(new PrintWriter(sw));

        entryPoint.commence(request, response, exception);

        verify(response).setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        verify(response).setContentType("application/json");
        verify(response).setCharacterEncoding("UTF-8");
        verify(objectMapper).writeValueAsString(any());
    }
}
