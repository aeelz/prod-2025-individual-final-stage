package com.halcyon.platform.insight.service;

import com.halcyon.platform.common.infrastructure.web.exception.ErrorCode;
import com.halcyon.platform.common.infrastructure.web.exception.NotFoundException;
import com.halcyon.platform.experiment.service.ExperimentService;
import com.halcyon.platform.iam.domain.model.User;
import com.halcyon.platform.iam.service.UserService;
import com.halcyon.platform.insight.domain.model.ReportShareLink;
import com.halcyon.platform.insight.domain.repository.ReportShareLinkRepository;
import com.halcyon.platform.insight.dto.response.ReportShareLinkResponse;
import com.halcyon.platform.report.dto.response.ExperimentReportResponse;
import com.halcyon.platform.report.service.ReportService;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ShareableLinkService {

    private final ReportShareLinkRepository shareLinkRepository;
    private final ExperimentService experimentService;
    private final UserService userService;
    private final ReportService reportService;

    @Transactional
    public ReportShareLinkResponse createLink(UUID experimentId, Instant from, Instant to, UUID createdById) {
        experimentService.findById(experimentId);

        User createdBy = userService.findById(createdById);
        UUID token = UUID.randomUUID();

        ReportShareLink link = ReportShareLink.builder()
                .token(token)
                .experimentId(experimentId)
                .fromTs(from)
                .toTs(to)
                .createdBy(createdBy)
                .build();

        shareLinkRepository.save(link);

        return ReportShareLinkResponse.builder()
                .token(token)
                .experimentId(experimentId)
                .from(from)
                .to(to)
                .createdAt(link.getCreatedAt())
                .shareUrl("/report/shared/" + token)
                .build();
    }

    @Transactional(readOnly = true)
    public ExperimentReportResponse resolveReport(UUID token) {
        ReportShareLink link = shareLinkRepository.findByToken(token)
                .orElseThrow(() -> new NotFoundException(ErrorCode.SHARE_LINK_NOT_FOUND, token.toString()));

        return reportService.getReport(link.getExperimentId(), link.getFromTs(), link.getToTs());
    }
}
