package com.halcyon.platform.iam.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.iam.domain.repository.InviteTokenRepository;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("InviteTokenScheduler")
class InviteTokenSchedulerTest {

    @Test
    @DisplayName("markExpiredInvites → вызывает repository.markExpired с текущим временем")
    void markExpiredInvites_callsRepository() {
        InviteTokenRepository repository = mock(InviteTokenRepository.class);
        when(repository.markExpired(any(Instant.class))).thenReturn(0);

        InviteTokenScheduler scheduler = new InviteTokenScheduler(repository);
        scheduler.markExpiredInvites();

        verify(repository).markExpired(any(Instant.class));
    }

    @Test
    @DisplayName("markExpiredInvites → когда updated=0 не логирует (не падает)")
    void markExpiredInvites_zeroUpdated() {
        InviteTokenRepository repository = mock(InviteTokenRepository.class);
        when(repository.markExpired(any())).thenReturn(0);

        InviteTokenScheduler scheduler = new InviteTokenScheduler(repository);
        scheduler.markExpiredInvites();

        verify(repository, times(1)).markExpired(any());
    }

    @Test
    @DisplayName("markExpiredInvites → когда updated>0 не падает")
    void markExpiredInvites_someUpdated() {
        InviteTokenRepository repository = mock(InviteTokenRepository.class);
        when(repository.markExpired(any())).thenReturn(5);

        InviteTokenScheduler scheduler = new InviteTokenScheduler(repository);
        scheduler.markExpiredInvites();

        verify(repository).markExpired(any(Instant.class));
    }
}
