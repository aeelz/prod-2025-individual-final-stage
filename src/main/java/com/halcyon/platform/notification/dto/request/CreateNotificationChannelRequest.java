package com.halcyon.platform.notification.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.notification.enums.ChannelType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to create a notification channel")
public record CreateNotificationChannelRequest(

                                               @Schema(description = "Channel name", example = "Team Alerts")
                                               @NotBlank(message = "name is required")
                                               @Size(max = 255, message = "name must not exceed 255 characters") String name,

                                               @Schema(description = "Channel type: TELEGRAM, SLACK, EMAIL", example = "SLACK")
                                               @NotBlank(message = "channelType is required")
                                               @ValidEnum(enumClass = ChannelType.class) String channelType,

                                               @Schema(description = "Channel-specific configuration as JSON string") String config) {

    public ChannelType channelTypeAsEnum() {
        return ChannelType.valueOf(channelType);
    }
}
