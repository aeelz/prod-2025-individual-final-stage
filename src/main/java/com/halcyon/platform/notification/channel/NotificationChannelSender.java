package com.halcyon.platform.notification.channel;

import com.halcyon.platform.notification.enums.ChannelType;

public interface NotificationChannelSender {

    ChannelType getChannelType();

    void send(String config, String subject, String body);
}
