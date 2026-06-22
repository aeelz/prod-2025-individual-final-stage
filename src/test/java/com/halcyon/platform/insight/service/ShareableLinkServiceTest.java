package com.halcyon.platform.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.experiment.domain.model.Experiment;
import com.halcyon.platform.experiment.service.ExperimentService;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.service.UserService;
import com.halcyon.platform.insight.domain.model.ReportShareLink;
import com.halcyon.platform.insight.domain.repository.ReportShareLinkRepository;
import com.halcyon.platform.insight.dto.response.ReportShareLinkResponse;
import com.halcyon.platform.report.dto.response.ExperimentReportResponse;
import com.halcyon.platform.report.service.ReportService;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

@DisplayName("ShareableLinkService")
class ShareableLinkServiceTest {

    private ReportShareLinkRepository shareLinkRepository;
    private ExperimentService experimentService;
    private UserService userService;
    private ReportService reportService;
    private ShareableLinkService service;

    @BeforeEach
    void setUp() {
        shareLinkRepository = mock(ReportShareLinkRepository.class);
        experimentService = mock(ExperimentService.class);
        userService = mock(UserService.class);
        reportService = mock(ReportService.class);
        service = new ShareableLinkService(shareLinkRepository, experimentService, userService, reportService);
    }

    private final UUID experimentId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();

    private User user() {
        return User.builder().id(userId).build();
    }

    private Experiment experiment() {
        return Experiment.builder().id(experimentId).name("Test Experiment").build();
    }

    @Nested
    @DisplayName("createLink")
    class CreateLink {

        @Test
        @DisplayName("создаёт ссылку и возвращает token + shareUrl")
        void createsLink_returnsToken() {
            when(experimentService.findById(experimentId)).thenReturn(experiment());
            when(userService.findById(userId)).thenReturn(user());
            when(shareLinkRepository.save(any())).thenAnswer(inv -> {
                ReportShareLink link = inv.getArgument(0);
                return link;
            });

            ReportShareLinkResponse response = service.createLink(experimentId, null, null, userId);

            assertThat(response.getToken()).isNotNull();
            assertThat(response.getExperimentId()).isEqualTo(experimentId);
            assertThat(response.getShareUrl()).startsWith("/report/shared/");
            verify(shareLinkRepository).save(any(ReportShareLink.class));
        }

        @Test
        @DisplayName("эксперимент не найден → бросает NotFoundException")
        void experimentNotFound_throws() {
            when(experimentService.findById(experimentId))
                    .thenThrow(new NotFoundException(ErrorCode.EXPERIMENT_NOT_FOUND, experimentId.toString()));

            assertThatThrownBy(() -> service.createLink(experimentId, null, null, userId))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.EXPERIMENT_NOT_FOUND);
        }

        @Test
        @DisplayName("from/to сохраняются в ответе")
        void fromTo_savedInResponse() {
            Instant from = Instant.now().minusSeconds(3600);
            Instant to = Instant.now();
            when(experimentService.findById(experimentId)).thenReturn(experiment());
            when(userService.findById(userId)).thenReturn(user());
            when(shareLinkRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

            ReportShareLinkResponse response = service.createLink(experimentId, from, to, userId);

            assertThat(response.getFrom()).isEqualTo(from);
            assertThat(response.getTo()).isEqualTo(to);
        }
    }

    @Nested
    @DisplayName("resolveReport")
    class ResolveReport {

        @Test
        @DisplayName("валидный token → делегирует в ReportService и возвращает отчёт")
        void validToken_returnsReport() {
            UUID token = UUID.randomUUID();
            ReportShareLink link = ReportShareLink.builder()
                    .token(token)
                    .experimentId(experimentId)
                    .fromTs(null)
                    .toTs(null)
                    .build();
            ExperimentReportResponse report = ExperimentReportResponse.builder()
                    .experimentId(experimentId)
                    .experimentName("Test")
                    .status("COMPLETED")
                    .variants(List.of())
                    .guardrailTriggers(List.of())
                    .build();
            when(shareLinkRepository.findByToken(token)).thenReturn(Optional.of(link));
            when(reportService.getReport(experimentId, null, null)).thenReturn(report);

            ExperimentReportResponse result = service.resolveReport(token);

            assertThat(result.getExperimentId()).isEqualTo(experimentId);
            verify(reportService).getReport(experimentId, null, null);
        }

        @Test
        @DisplayName("неизвестный token → SHARE_LINK_NOT_FOUND")
        void unknownToken_throws() {
            UUID token = UUID.randomUUID();
            when(shareLinkRepository.findByToken(token)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.resolveReport(token))
                    .isInstanceOf(NotFoundException.class)
                    .extracting("errorCode")
                    .isEqualTo(ErrorCode.SHARE_LINK_NOT_FOUND);
        }
    }
}
