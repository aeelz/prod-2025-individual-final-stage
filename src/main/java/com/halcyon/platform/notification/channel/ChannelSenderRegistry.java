package com.halcyon.platform.notification.channel;

import com.halcyon.platform.notification.enums.ChannelType;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

@Component
public class ChannelSenderRegistry {

    private final Map<ChannelType, NotificationChannelSender> senders;

    public ChannelSenderRegistry(List<NotificationChannelSender> senderList) {
        this.senders = senderList.stream()
                .collect(Collectors.toMap(NotificationChannelSender::getChannelType, Function.identity()));
    }

    public NotificationChannelSender getSender(ChannelType channelType) {
        NotificationChannelSender sender = senders.get(channelType);
        if (sender == null) {
            throw new IllegalArgumentException("No sender registered for channel type: " + channelType);
        }
        return sender;
    }
}
