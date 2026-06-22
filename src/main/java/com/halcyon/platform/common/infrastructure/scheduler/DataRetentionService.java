package com.halcyon.platform.common.infrastructure.scheduler;

import com.halcyon.platform.decide.domain.repository.DecisionRepository;
import com.halcyon.platform.event.domain.repository.EventRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class DataRetentionService {

    private final DecisionRepository decisionRepository;
    private final EventRepository eventRepository;

    @Value("${app.retention.decisions-days:90}")
    private int decisionRetentionDays;

    @Value("${app.retention.events-days:180}")
    private int eventRetentionDays;

    @Value("${app.retention.batch-size:5000}")
    private int batchSize;

    @Scheduled(cron = "${app.retention.cron:0 0 3 * * ?}")
    @Transactional
    public void cleanupOldData() {
        Instant decisionCutoff = Instant.now().minus(decisionRetentionDays, ChronoUnit.DAYS);
        int deletedDecisions = decisionRepository.deleteOlderThan(decisionCutoff, batchSize);
        if (deletedDecisions > 0) {
            log.info("Data retention: deleted {} decisions older than {} days", deletedDecisions,
                    decisionRetentionDays);
        }

        Instant eventCutoff = Instant.now().minus(eventRetentionDays, ChronoUnit.DAYS);
        int deletedEvents = eventRepository.deleteOlderThan(eventCutoff, batchSize);
        if (deletedEvents > 0) {
            log.info("Data retention: deleted {} events older than {} days", deletedEvents, eventRetentionDays);
        }
    }
}
