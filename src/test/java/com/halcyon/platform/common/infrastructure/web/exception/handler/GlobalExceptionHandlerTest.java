package com.halcyon.platform.common.infrastructure.web.exception.handler;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.common.infrastructure.web.dto.ErrorResponse;
import com.halcyon.platform.common.infrastructure.web.exception.*;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.mockito.Mockito;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@DisplayName("GlobalExceptionHandler")
class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
        request = new MockHttpServletRequest();
        request.setRequestURI("/test/path");
    }

    @Nested
    @DisplayName("handleAppException")
    class HandleAppException {

        @Test
        @DisplayName("NotFoundException → 404")
        void notFound() {
            AppException ex = new NotFoundException(ErrorCode.EXPERIMENT_NOT_FOUND, "exp-123");
            ResponseEntity<ErrorResponse> response = handler.handleAppException(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("EXP_003");
            assertThat(response.getBody().path()).isEqualTo("/test/path");
        }

        @Test
        @DisplayName("ConflictException → 409")
        void conflict() {
            AppException ex = new ConflictException(ErrorCode.FLAG_KEY_ALREADY_CREATED, "btn_color");
            ResponseEntity<ErrorResponse> response = handler.handleAppException(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("FLAG_001");
        }

        @Test
        @DisplayName("BusinessException → 422")
        void business() {
            AppException ex = new BusinessException(ErrorCode.INVALID_FLAG_VALUE_TYPE, "bad value");
            ResponseEntity<ErrorResponse> response = handler.handleAppException(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        }

        @Test
        @DisplayName("ForbiddenException → 403")
        void forbidden() {
            AppException ex = new ForbiddenException(ErrorCode.ACCESS_DENIED);
            ResponseEntity<ErrorResponse> response = handler.handleAppException(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        @DisplayName("AuthException → 401")
        void auth() {
            AppException ex = new AuthException(ErrorCode.TOKEN_INVALID);
            ResponseEntity<ErrorResponse> response = handler.handleAppException(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        @DisplayName("5xx error code → logs as error")
        void serverError() {
            AppException ex = new AppException(ErrorCode.INTERNAL_ERROR, "something broke");
            ResponseEntity<ErrorResponse> response = handler.handleAppException(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("SYS_001");
        }
    }

    @Nested
    @DisplayName("handleValidation")
    class HandleValidation {

        @Test
        @DisplayName("MethodArgumentNotValidException → 422 with field violations")
        void validationError() throws NoSuchMethodException {
            BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new Object(), "request");
            bindingResult.addError(new FieldError("request", "name", "bad", false,
                    null, null, "must not be blank"));

            MethodArgumentNotValidException ex = new MethodArgumentNotValidException(
                    new MethodParameter(
                            Object.class.getMethod("toString"), -1),
                    bindingResult);

            ResponseEntity<ErrorResponse> response = handler.handleValidation(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().validationErrors()).hasSize(1);
            assertThat(response.getBody().validationErrors().getFirst().field()).isEqualTo("name");
        }
    }

    @Nested
    @DisplayName("handleConstraintViolation")
    class HandleConstraintViolation {

        @Test
        @DisplayName("ConstraintViolationException → 422")
        void constraintViolation() {
            @SuppressWarnings("unchecked")
            ConstraintViolation<Object> violation = Mockito.mock(ConstraintViolation.class);
            Path path = Mockito.mock(Path.class);
            Mockito.when(path.toString()).thenReturn("create.name");
            Mockito.when(violation.getPropertyPath()).thenReturn(path);
            Mockito.when(violation.getInvalidValue()).thenReturn("");
            Mockito.when(violation.getMessage()).thenReturn("must not be blank");

            ConstraintViolationException ex = new ConstraintViolationException(Set.of(violation));

            ResponseEntity<ErrorResponse> response = handler.handleConstraintViolation(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().validationErrors()).hasSize(1);
            assertThat(response.getBody().validationErrors().getFirst().field()).isEqualTo("name");
        }
    }

    @Nested
    @DisplayName("other handlers")
    class OtherHandlers {

        @Test
        @DisplayName("AuthenticationException → 401")
        void authenticationException() throws Exception {
            AuthenticationException ex = new AuthenticationException("unauthorized") {};
            ResponseEntity<ErrorResponse> response = handler.handleAuthentication(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("AUTH_004");
        }

        @Test
        @DisplayName("AccessDeniedException → 403")
        void accessDenied() {
            AccessDeniedException ex = new AccessDeniedException("Access denied");
            ResponseEntity<ErrorResponse> response = handler.handleAccessDenied(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("AUTHZ_001");
        }

        @Test
        @DisplayName("HttpMessageNotReadableException → 400")
        void notReadable() {
            HttpMessageNotReadableException ex = new HttpMessageNotReadableException(
                    "bad json", new MockHttpInputMessage(new byte[0]));
            ResponseEntity<ErrorResponse> response = handler.handleNotReadable(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("REQ_001");
        }

        @Test
        @DisplayName("MethodArgumentTypeMismatchException → 400")
        void typeMismatch() {
            MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                    "abc", UUID.class, "id", null, new IllegalArgumentException("bad"));
            ResponseEntity<ErrorResponse> response = handler.handleTypeMismatch(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("REQ_002");
            assertThat(response.getBody().message()).contains("id").contains("UUID");
        }

        @Test
        @DisplayName("MethodArgumentTypeMismatchException with null requiredType")
        void typeMismatchNullType() {
            MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                    "abc", null, "id", null, new IllegalArgumentException("bad"));
            ResponseEntity<ErrorResponse> response = handler.handleTypeMismatch(ex, request);

            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().message()).contains("unknown");
        }

        @Test
        @DisplayName("MissingServletRequestParameterException → 400")
        void missingParam() {
            MissingServletRequestParameterException ex = new MissingServletRequestParameterException("page", "int");
            ResponseEntity<ErrorResponse> response = handler.handleMissingParam(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("REQ_003");
            assertThat(response.getBody().message()).contains("page");
        }

        @Test
        @DisplayName("HttpRequestMethodNotSupportedException → 405")
        void methodNotSupported() {
            HttpRequestMethodNotSupportedException ex = new HttpRequestMethodNotSupportedException(
                    "PATCH", List.of("GET", "POST"));
            ResponseEntity<ErrorResponse> response = handler.handleMethodNotSupported(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("REQ_004");
        }

        @Test
        @DisplayName("HttpMediaTypeNotSupportedException → 415")
        void unsupportedMediaType() {
            HttpMediaTypeNotSupportedException ex = new HttpMediaTypeNotSupportedException(
                    MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON));
            ResponseEntity<ErrorResponse> response = handler.handleUnsupportedMediaType(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("REQ_005");
        }

        @Test
        @DisplayName("NoResourceFoundException → 404")
        void noResource() {
            NoResourceFoundException ex = new NoResourceFoundException(
                    org.springframework.http.HttpMethod.GET, "/unknown");
            ResponseEntity<ErrorResponse> response = handler.handleNoResource(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("REQ_006");
        }

        @Test
        @DisplayName("unexpected Exception → 500")
        void unexpected() {
            Exception ex = new RuntimeException("boom");
            ResponseEntity<ErrorResponse> response = handler.handleUnexpected(ex, request);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
            Assertions.assertNotNull(response.getBody());
            assertThat(response.getBody().code()).isEqualTo("SYS_001");
        }
    }
}
