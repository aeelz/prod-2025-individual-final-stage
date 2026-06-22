package com.halcyon.platform.iam.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.domain.repository.UserRepository;
import com.halcyon.platform.iam.util.JwtUtil;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

@DisplayName("JwtAuthFilter")
class JwtAuthFilterTest {

    private JwtUtil jwtUtil;
    private UserRepository userRepository;
    private JwtAuthFilter filter;

    private HttpServletRequest request;
    private HttpServletResponse response;
    private FilterChain chain;

    @BeforeEach
    void setUp() {
        jwtUtil = mock(JwtUtil.class);
        userRepository = mock(UserRepository.class);
        filter = new JwtAuthFilter(jwtUtil, userRepository);

        request = mock(HttpServletRequest.class);
        response = mock(HttpServletResponse.class);
        chain = mock(FilterChain.class);

        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("нет заголовка Authorization → filter продолжает, authentication не установлена")
    void noAuthHeader() throws Exception {
        when(request.getHeader("Authorization")).thenReturn(null);

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("заголовок не начинается с 'Bearer ' → filter продолжает без аутентификации")
    void notBearerHeader() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Basic dXNlcjpwYXNz");

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("невалидный JWT → JwtException поглощается, filter продолжает без аутентификации")
    void invalidJwt() throws Exception {
        when(request.getHeader("Authorization")).thenReturn("Bearer bad.jwt.token");
        when(jwtUtil.parseAndValidate("bad.jwt.token")).thenThrow(new JwtException("invalid"));

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("валидный JWT, активный пользователь → authentication установлена")
    void validJwt_activeUser() throws Exception {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .id(userId)
                .email("u@test.com")
                .role(User.Role.EXPERIMENTER)
                .active(true)
                .build();

        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn(userId.toString());

        when(request.getHeader("Authorization")).thenReturn("Bearer valid.jwt");
        when(jwtUtil.parseAndValidate("valid.jwt")).thenReturn(claims);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal())
                .isInstanceOf(UserPrincipal.class);
    }

    @Test
    @DisplayName("валидный JWT, неактивный пользователь → authentication не установлена")
    void validJwt_inactiveUser() throws Exception {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .id(userId)
                .email("u@test.com")
                .role(User.Role.EXPERIMENTER)
                .active(false)
                .build();

        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn(userId.toString());

        when(request.getHeader("Authorization")).thenReturn("Bearer valid.jwt");
        when(jwtUtil.parseAndValidate("valid.jwt")).thenReturn(claims);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("UUID subject невалидный → IllegalArgumentException поглощается")
    void invalidUuidSubject() throws Exception {
        Claims claims = mock(Claims.class);
        when(claims.getSubject()).thenReturn("not-a-uuid");

        when(request.getHeader("Authorization")).thenReturn("Bearer valid.jwt");
        when(jwtUtil.parseAndValidate("valid.jwt")).thenReturn(claims);

        filter.doFilterInternal(request, response, chain);

        verify(chain).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
