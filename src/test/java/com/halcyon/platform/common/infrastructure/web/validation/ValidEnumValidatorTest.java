package com.halcyon.platform.common.infrastructure.web.validation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.halcyon.platform.experiment.enums.ExperimentStatus;
import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ValidEnumValidator")
class ValidEnumValidatorTest {

    private ValidEnumValidator validator;
    private ConstraintValidatorContext context;

    @BeforeEach
    void setUp() {
        validator = new ValidEnumValidator();
        context = mock(ConstraintValidatorContext.class);

        ValidEnum annotation = mock(ValidEnum.class);
        doReturn(ExperimentStatus.class).when(annotation).enumClass();
        validator.initialize(annotation);
    }

    @Test
    @DisplayName("null value → valid (nullable)")
    void nullIsValid() {
        assertThat(validator.isValid(null, context)).isTrue();
    }

    @Test
    @DisplayName("valid enum name → true")
    void validName() {
        assertThat(validator.isValid("DRAFT", context)).isTrue();
        assertThat(validator.isValid("RUNNING", context)).isTrue();
    }

    @Test
    @DisplayName("invalid enum name → false with custom message")
    void invalidName() {
        ConstraintValidatorContext.ConstraintViolationBuilder builder = mock(
                ConstraintValidatorContext.ConstraintViolationBuilder.class);
        when(context.buildConstraintViolationWithTemplate(anyString())).thenReturn(builder);

        assertThat(validator.isValid("INVALID_STATUS", context)).isFalse();
        verify(context).disableDefaultConstraintViolation();
        verify(context).buildConstraintViolationWithTemplate(contains("Must be one of:"));
    }
}
