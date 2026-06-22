package com.halcyon.platform.common.infrastructure.web.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

public class ValidEnumValidator implements ConstraintValidator<ValidEnum, String> {

    private Set<String> validValues;
    private String allowedValuesMessage;

    @Override
    public void initialize(ValidEnum annotation) {
        Enum<?>[] constants = annotation.enumClass().getEnumConstants();

        validValues = Arrays.stream(constants)
                .map(Enum::name)
                .collect(Collectors.toSet());

        allowedValuesMessage = Arrays.stream(constants)
                .map(Enum::name)
                .collect(Collectors.joining(", "));
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return true;
        }

        if (validValues.contains(value)) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(
                "Must be one of: " + allowedValuesMessage).addConstraintViolation();

        return false;
    }
}
