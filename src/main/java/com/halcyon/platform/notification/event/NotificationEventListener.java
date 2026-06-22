package com.halcyon.platform.notification.event;

import com.halcyon.platform.notification.service.NotificationDispatchService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventListener {

    private final NotificationDispatchService dispatchService;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleNotificationEvent(PlatformNotificationEvent event) {
        log.debug("Received notification event: type={}, experimentId={}",
                event.getEventType(), event.getExperimentId());
        try {
            dispatchService.dispatch(event);
        } catch (Exception e) {
            log.error("Failed to dispatch notification for event type={}: {}",
                    event.getEventType(), e.getMessage(), e);
        }
    }
}
