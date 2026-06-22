package com.halcyon.platform.learning.controller;

import com.halcyon.platform.iam.security.UserPrincipal;
import com.halcyon.platform.learning.dto.request.CreateLearningRequest;
import com.halcyon.platform.learning.dto.request.UpdateLearningRequest;
import com.halcyon.platform.learning.dto.response.LearningChangeLogResponse;
import com.halcyon.platform.learning.dto.response.LearningResponse;
import com.halcyon.platform.learning.dto.response.SimilarLearningResponse;
import com.halcyon.platform.learning.service.LearningService;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class LearningController {

    private final LearningService learningService;

    @PostMapping("/experiments/{experimentId}/learning")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN','EXPERIMENTER')")
    public LearningResponse create(@PathVariable UUID experimentId,
                                   @Valid @RequestBody CreateLearningRequest request,
                                   @AuthenticationPrincipal UserPrincipal principal) {
        return learningService.create(experimentId, request, principal);
    }

    @PatchMapping("/experiments/{experimentId}/learning")
    @PreAuthorize("hasAnyRole('ADMIN','EXPERIMENTER')")
    public LearningResponse update(@PathVariable UUID experimentId,
                                   @Valid @RequestBody UpdateLearningRequest request,
                                   @AuthenticationPrincipal UserPrincipal principal) {
        return learningService.update(experimentId, request, principal);
    }

    @GetMapping("/experiments/{experimentId}/learning")
    @PreAuthorize("hasAnyRole('ADMIN','EXPERIMENTER','VIEWER','APPROVER')")
    public LearningResponse getByExperimentId(@PathVariable UUID experimentId) {
        return learningService.getByExperimentId(experimentId);
    }

    @GetMapping("/experiments/{experimentId}/learning/history")
    @PreAuthorize("hasAnyRole('ADMIN','EXPERIMENTER','VIEWER','APPROVER')")
    public List<LearningChangeLogResponse> getChangeLog(@PathVariable UUID experimentId) {
        return learningService.getChangeLog(experimentId);
    }

    @GetMapping("/experiments/{experimentId}/similar-learnings")
    @PreAuthorize("hasAnyRole('ADMIN','EXPERIMENTER','VIEWER','APPROVER')")
    public List<SimilarLearningResponse> findSimilar(@PathVariable UUID experimentId) {
        return learningService.findSimilar(experimentId);
    }

    @GetMapping("/learnings")
    @PreAuthorize("hasAnyRole('ADMIN','EXPERIMENTER','VIEWER','APPROVER')")
    public List<LearningResponse> search(
                                         @RequestParam(required = false) String q,
                                         @RequestParam(required = false) String result,
                                         @RequestParam(required = false) String mainMetricKey,
                                         @RequestParam(required = false) UUID ownerId,
                                         @RequestParam(required = false)
                                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
                                         @RequestParam(required = false)
                                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
                                         @RequestParam(required = false) String flagKey) {
        return learningService.search(q, result, mainMetricKey, ownerId, from, to, flagKey);
    }
}
