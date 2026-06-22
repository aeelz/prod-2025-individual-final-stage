package com.halcyon.platform.common.infrastructure.web.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {

    INVALID_CREDENTIALS("AUTH_001", "Invalid email or password", HttpStatus.UNAUTHORIZED),
    ACCOUNT_NOT_ACTIVE("AUTH_002", "Account is not active", HttpStatus.UNAUTHORIZED),
    TOKEN_EXPIRED("AUTH_003", "Token has expired", HttpStatus.UNAUTHORIZED),
    TOKEN_INVALID("AUTH_004", "Token is invalid", HttpStatus.UNAUTHORIZED),
    TOKEN_REVOKED("AUTH_005", "Token has been revoked", HttpStatus.UNAUTHORIZED),

    ACCESS_DENIED("AUTHZ_001", "Access denied", HttpStatus.FORBIDDEN),
    CANNOT_MODIFY_SELF("AUTHZ_002", "Cannot perform this action on yourself", HttpStatus.FORBIDDEN),
    TOKEN_OWNER_MISMATCH("AUTHZ_003", "Token does not belong to you", HttpStatus.FORBIDDEN),

    USER_NOT_FOUND("USR_001", "User not found", HttpStatus.NOT_FOUND),
    INVITE_TOKEN_NOT_FOUND("USR_002", "Invite token not found", HttpStatus.NOT_FOUND),
    REFRESH_TOKEN_NOT_FOUND("USR_003", "Refresh token not found", HttpStatus.NOT_FOUND),

    EMAIL_ALREADY_REGISTERED("USR_004", "Email is already registered", HttpStatus.CONFLICT),

    INVITE_TOKEN_ALREADY_USED("USR_005", "Invite token has already been used", HttpStatus.UNPROCESSABLE_ENTITY),
    INVITE_TOKEN_EXPIRED("USR_006", "Invite token has expired", HttpStatus.UNPROCESSABLE_ENTITY),
    USER_ALREADY_INACTIVE("USR_007", "User is already inactive", HttpStatus.UNPROCESSABLE_ENTITY),
    USER_ALREADY_ACTIVE("USR_008", "User is already active, invite cannot be reissued", HttpStatus.UNPROCESSABLE_ENTITY),
    INVITE_TOKEN_ALREADY_REVOKED("USR_009", "Invite token has already been revoked", HttpStatus.UNPROCESSABLE_ENTITY),

    FLAG_KEY_ALREADY_CREATED("FLAG_001", "Feature flag with this key already exists", HttpStatus.CONFLICT),
    INVALID_FLAG_VALUE_TYPE("FLAG_002", "Invalid feature flag value type", HttpStatus.UNPROCESSABLE_ENTITY),
    FLAG_NOT_FOUND("FLAG_003", "Feature flag not found", HttpStatus.NOT_FOUND),

    INVALID_VARIANTS("EXP_001", "Invalid variants", HttpStatus.UNPROCESSABLE_ENTITY),
    INVALID_METRICS("EXP_002", "Invalid metrics", HttpStatus.UNPROCESSABLE_ENTITY),
    EXPERIMENT_NOT_FOUND("EXP_003", "Experiment not found", HttpStatus.NOT_FOUND),
    CANNOT_MODIFY_EXPERIMENT("EXP_004", "Cannot modify experiment", HttpStatus.CONFLICT),
    TRANSITION_NOT_ALLOWED("EXP_005", "Transition not allowed", HttpStatus.CONFLICT),
    INVALID_EXPERIMENT("EXP_006", "Invalid experiment", HttpStatus.UNPROCESSABLE_ENTITY),
    REVIEW_NOT_ALLOWED("EXP_007", "Review not allowed", HttpStatus.FORBIDDEN),
    INVALID_REVIEW_REQUEST("EXP_008", "Invalid review request", HttpStatus.UNPROCESSABLE_ENTITY),
    REVIEWER_ALREADY_VOTED("EXP_012", "Reviewer has already submitted a review for this experiment", HttpStatus.CONFLICT),
    INVALID_START_REQUEST("EXP_009", "Invalid start request", HttpStatus.CONFLICT),
    INVALID_COMPLETE_REQUEST("EXP_010", "Invalid complete request", HttpStatus.UNPROCESSABLE_ENTITY),
    VARIANT_NOT_FOUND("EXP_011", "Variant not found", HttpStatus.NOT_FOUND),

    METRIC_ALREADY_EXISTS("METRIC_001", "Metric already exists", HttpStatus.CONFLICT),
    METRIC_NOT_FOUND("METRIC_002", "Metric not found", HttpStatus.NOT_FOUND),
    INVALID_AGGREGATION_CONFIG("METRIC_003", "Invalid aggregation configuration", HttpStatus.UNPROCESSABLE_ENTITY),
    METRIC_IN_USE("METRIC_004", "Metric aggregation cannot be changed while used by a running experiment", HttpStatus.CONFLICT),

    APPROVER_GROUP_NOT_FOUND("AG_001", "Approver group not found", HttpStatus.NOT_FOUND),
    APPROVER_GROUP_MIN_APPROVALS_VIOLATION("AG_002", "minApprovals cannot exceed the number of members",
            HttpStatus.UNPROCESSABLE_ENTITY),
    APPROVER_ALREADY_IN_GROUP("AG_003", "User is already a member of this approver group", HttpStatus.CONFLICT),
    APPROVER_NOT_IN_GROUP("AG_004", "User is not a member of this approver group", HttpStatus.NOT_FOUND),

    DECISION_NOT_FOUND("DEC_001", "Decision not found", HttpStatus.NOT_FOUND),

    EVENT_TYPE_ALREADY_EXISTS("EVT_001", "Event type with this key already exists", HttpStatus.CONFLICT),
    EVENT_TYPE_NOT_FOUND("EVT_002", "Event type not found", HttpStatus.NOT_FOUND),

    INVALID_DSL_SYNTAX("DSL_001", "Invalid DSL syntax", HttpStatus.BAD_REQUEST),

    LEARNING_NOT_FOUND("LRN_001", "Learning not found", HttpStatus.NOT_FOUND),
    LEARNING_ALREADY_EXISTS("LRN_002", "Learning already exists for this experiment", HttpStatus.CONFLICT),
    LEARNING_REQUIRED_FOR_COMPLETION("LRN_003",
            "A learning record is required before completing this experiment", HttpStatus.CONFLICT),

    NOTIFICATION_CHANNEL_NOT_FOUND("NTF_001", "Notification channel not found", HttpStatus.NOT_FOUND),
    NOTIFICATION_RULE_NOT_FOUND("NTF_002", "Notification rule not found", HttpStatus.NOT_FOUND),
    INVALID_CHANNEL_TYPE("NTF_003", "Invalid channel type", HttpStatus.UNPROCESSABLE_ENTITY),
    INVALID_NOTIFICATION_EVENT_TYPE("NTF_004", "Invalid notification event type", HttpStatus.UNPROCESSABLE_ENTITY),
    INVALID_SOURCE_TYPE("NTF_005", "Invalid source type", HttpStatus.UNPROCESSABLE_ENTITY),

    INVALID_SEGMENT_KEY("INS_001", "Segment property key is required", HttpStatus.BAD_REQUEST),
    SHARE_LINK_NOT_FOUND("INS_002", "Report share link not found", HttpStatus.NOT_FOUND),

    INTERNAL_ERROR("SYS_001", "An unexpected error occurred", HttpStatus.INTERNAL_SERVER_ERROR);

    private final String code;
    private final String defaultMessage;
    private final HttpStatus httpStatus;
}
