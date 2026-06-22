package com.halcyon.platform.insight.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.insight.service.ShareableLinkService;
import com.halcyon.platform.report.dto.response.ExperimentReportResponse;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

@DisplayName("SharedReportController")
class SharedReportControllerTest {

    private ShareableLinkService shareableLinkService;
    private SharedReportController controller;

    @BeforeEach
    void setUp() {
        shareableLinkService = mock(ShareableLinkService.class);
        controller = new SharedReportController(shareableLinkService);
    }

    @Test
    @DisplayName("валидный token → 200 с телом отчёта")
    void validToken_returns200() {
        UUID token = UUID.randomUUID();
        UUID experimentId = UUID.randomUUID();
        ExperimentReportResponse report = ExperimentReportResponse.builder()
                .experimentId(experimentId)
                .experimentName("My Experiment")
                .status("COMPLETED")
                .variants(List.of())
                .guardrailTriggers(List.of())
                .build();
        when(shareableLinkService.resolveReport(token)).thenReturn(report);

        var result = controller.getSharedReport(token);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getExperimentId()).isEqualTo(experimentId);
        assertThat(result.getBody().getExperimentName()).isEqualTo("My Experiment");
    }

    @Test
    @DisplayName("неизвестный token → бросает NotFoundException (→ 404)")
    void unknownToken_throwsNotFoundException() {
        UUID token = UUID.randomUUID();
        when(shareableLinkService.resolveReport(token))
                .thenThrow(new NotFoundException(ErrorCode.SHARE_LINK_NOT_FOUND, token.toString()));

        assertThatThrownBy(() -> controller.getSharedReport(token))
                .isInstanceOf(NotFoundException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.SHARE_LINK_NOT_FOUND);
    }
}
