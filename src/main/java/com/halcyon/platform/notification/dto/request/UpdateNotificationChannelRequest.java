package com.halcyon.platform.notification.dto.request;

import com.halcyon.platform.common.infrastructure.web.validation.ValidEnum;
import com.halcyon.platform.notification.enums.ChannelType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to update a notification channel")
public record UpdateNotificationChannelRequest(

                                               @Schema(description = "Channel name")
                                               @Size(max = 255, message = "name must not exceed 255 characters") String name,

                                               @Schema(description = "Channel type: TELEGRAM, SLACK, EMAIL")
                                               @ValidEnum(enumClass = ChannelType.class) String channelType,

                                               @Schema(description = "Channel-specific configuration as JSON string") String config,

                                               @Schema(description = "Whether the channel is active") Boolean isActive) {

    public ChannelType channelTypeAsEnum() {
        return ChannelType.valueOf(channelType);
    }
}
