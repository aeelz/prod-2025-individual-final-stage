package com.halcyon.platform.experiment.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.UUID;

public record VariantResponse(

                              UUID id,
                              String variantKey,
                              Object value,
                              BigDecimal weight,
                              @JsonProperty("isControl") Boolean isControl) {}
