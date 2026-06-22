package com.halcyon.platform.flag.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.halcyon.platform.flag.domain.model.FeatureFlag;
import com.halcyon.platform.flag.dto.response.FeatureFlagResponse;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("FeatureFlagMapperImpl")
class FeatureFlagMapperTest {

    private FeatureFlagMapper mapper;

    @BeforeEach
    void setUp() {
        mapper = new FeatureFlagMapperImpl();
    }

    @Test
    @DisplayName("maps FeatureFlag → FeatureFlagResponse")
    void maps() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();

        FeatureFlag flag = FeatureFlag.builder()
                .id(id).key("btn_color")
                .valueType(FeatureFlag.ValueType.STRING)
                .defaultValue("red")
                .description("Button color")
                .createdAt(now).updatedAt(now)
                .build();

        FeatureFlagResponse response = mapper.toResponse(flag);

        assertThat(response.getId()).isEqualTo(id);
        assertThat(response.getFlagKey()).isEqualTo("btn_color");
        assertThat(response.getValueType()).isEqualTo("STRING");
        assertThat(response.getDescription()).isEqualTo("Button color");
        assertThat(response.getCreatedAt()).isEqualTo(now);
        assertThat(response.getUpdatedAt()).isEqualTo(now);
        assertThat(response.getDefaultValue()).isNull();
    }

    @Test
    @DisplayName("null → null")
    void nullInput() {
        assertThat(mapper.toResponse(null)).isNull();
    }

    @Test
    @DisplayName("null valueType → null string")
    void nullValueType() {
        FeatureFlag flag = FeatureFlag.builder()
                .id(UUID.randomUUID()).key("k").build();

        FeatureFlagResponse response = mapper.toResponse(flag);

        assertThat(response.getValueType()).isNull();
    }
}
