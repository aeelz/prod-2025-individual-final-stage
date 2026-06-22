package com.halcyon.platform.iam.validation;

import com.halcyon.platform.iam.domain.model.InviteToken;
import java.util.Arrays;
import java.util.stream.Collectors;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

@Component
public class InviteStatusConverter implements Converter<String, InviteToken.Status> {

    private static final String ALLOWED = Arrays.stream(InviteToken.Status.values())
            .map(Enum::name)
            .collect(Collectors.joining(", "));

    @Override
    public InviteToken.Status convert(String value) {
        try {
            return InviteToken.Status.valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "Invalid status '%s'. Must be one of: %s".formatted(value, ALLOWED));
        }
    }
}
