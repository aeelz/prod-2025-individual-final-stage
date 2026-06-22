package com.halcyon.platform.iam.scheduler;

import com.halcyon.platform.iam.domain.repository.InviteTokenRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class InviteTokenScheduler {

    private final InviteTokenRepository inviteTokenRepository;

    @Scheduled(fixedDelayString = "${app.invite.expiry-check-interval:PT10M}")
    @Transactional
    public void markExpiredInvites() {
        int updated = inviteTokenRepository.markExpired(Instant.now());
        if (updated > 0) {
            log.info("Marked {} invite token(s) as EXPIRED", updated);
        }
    }
}
