package com.grivetyglobals.invoiceiq.exception;

import com.grivetyglobals.invoiceiq.dto.error.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AUD-010 (ISO A.8.26, A.8.28 / SOC 2 CC6.6, CC7.2):
 * NEVER echoes raw RuntimeException, SQL, AWS S3, or stack trace messages to clients.
 * Always returns { errorCode, message, timestamp, correlationId } and emits structured Log4j2 diagnostics.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LogManager.getLogger(GlobalExceptionHandler.class);

    private String correlationId() {
        String cid = MDC.get("correlationId");
        return cid != null ? cid : "";
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationExceptions(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        error -> error.getDefaultMessage() != null ? error.getDefaultMessage() : "Invalid value",
                        (m1, m2) -> m1 + "; " + m2));

        log.warn("validation_failed method={} path={} invalidFields={} correlationId={}",
                request.getMethod(), request.getRequestURI(), errors.keySet(), correlationId());

        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode("VALIDATION_ERROR")
                .error("Validation Failed")
                .message("One or more fields failed validation.")
                .status(HttpStatus.BAD_REQUEST.value())
                .path(request.getRequestURI())
                .correlationId(correlationId())
                .timestamp(Instant.now())
                .details(errors)
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(AppException.class)
    public ResponseEntity<ApiErrorResponse> handleAppException(AppException ex, HttpServletRequest request) {
        HttpStatus status = ex.getStatus() != null ? ex.getStatus() : HttpStatus.BAD_REQUEST;
        String errorCode = status == HttpStatus.NOT_FOUND ? "RESOURCE_NOT_FOUND" : "BUSINESS_ERROR";
        if (status.is5xxServerError()) {
            log.error("business_error method={} path={} status={} errorCode={} message={} correlationId={}",
                    request.getMethod(), request.getRequestURI(), status.value(), errorCode, ex.getMessage(), correlationId(), ex);
        } else {
            log.warn("business_error method={} path={} status={} errorCode={} message={} correlationId={}",
                    request.getMethod(), request.getRequestURI(), status.value(), errorCode, ex.getMessage(), correlationId());
        }
        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode(errorCode)
                .error(status.getReasonPhrase())
                .message(ex.getMessage())
                .status(status.value())
                .path(request.getRequestURI())
                .correlationId(correlationId())
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(status).body(body);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiErrorResponse> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        log.warn("invalid_argument method={} path={} reason={} correlationId={}",
                request.getMethod(), request.getRequestURI(), ex.getMessage(), correlationId());
        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode("BAD_REQUEST")
                .error("Bad Request")
                .message("The request contains invalid parameters.")
                .status(HttpStatus.BAD_REQUEST.value())
                .path(request.getRequestURI())
                .correlationId(correlationId())
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleMaxUploadSize(MaxUploadSizeExceededException ex, HttpServletRequest request) {
        log.warn("payload_too_large method={} path={} maxUploadSize={} correlationId={}",
                request.getMethod(), request.getRequestURI(), ex.getMaxUploadSize(), correlationId());
        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode("PAYLOAD_TOO_LARGE")
                .error("Payload Too Large")
                .message("Uploaded file exceeds the maximum allowed size.")
                .status(HttpStatus.PAYLOAD_TOO_LARGE.value())
                .path(request.getRequestURI())
                .correlationId(correlationId())
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(body);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDeniedException(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("access_denied method={} path={} reason={} correlationId={}",
                request.getMethod(), request.getRequestURI(), ex.getMessage(), correlationId());
        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode("ACCESS_DENIED")
                .error("Access Denied")
                .message("You do not have permission to perform this action.")
                .status(HttpStatus.FORBIDDEN.value())
                .path(request.getRequestURI())
                .correlationId(correlationId())
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    @ExceptionHandler(LockedException.class)
    public ResponseEntity<ApiErrorResponse> handleLockedException(LockedException ex, HttpServletRequest request) {
        log.warn("account_locked method={} path={} correlationId={}",
                request.getMethod(), request.getRequestURI(), correlationId());
        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode("ACCOUNT_LOCKED")
                .error("Account Locked")
                .message("Account is temporarily locked due to repeated failed sign-in attempts. Please try again later.")
                .status(HttpStatus.LOCKED.value())
                .path(request.getRequestURI())
                .correlationId(correlationId())
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.LOCKED).body(body);
    }

    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<ApiErrorResponse> handleDisabledException(DisabledException ex, HttpServletRequest request) {
        log.warn("account_disabled method={} path={} correlationId={}",
                request.getMethod(), request.getRequestURI(), correlationId());
        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode("ACCOUNT_DISABLED")
                .error("Account Disabled")
                .message("Your account is disabled. Please contact an administrator.")
                .status(HttpStatus.FORBIDDEN.value())
                .path(request.getRequestURI())
                .correlationId(correlationId())
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> handleBadCredentialsException(BadCredentialsException ex, HttpServletRequest request) {
        log.warn("invalid_credentials method={} path={} correlationId={}",
                request.getMethod(), request.getRequestURI(), correlationId());
        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode("INVALID_CREDENTIALS")
                .error("Unauthorized")
                .message("Invalid email, password, or MFA verification code.")
                .status(HttpStatus.UNAUTHORIZED.value())
                .path(request.getRequestURI())
                .correlationId(correlationId())
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        Throwable root = ex.getMostSpecificCause();
        log.warn("data_integrity_violation method={} path={} causeType={} correlationId={}",
                request.getMethod(), request.getRequestURI(),
                root != null ? root.getClass().getSimpleName() : ex.getClass().getSimpleName(),
                correlationId());
        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode("DATA_CONFLICT")
                .error("Conflict")
                .message("The operation could not be completed due to a data constraint conflict.")
                .status(HttpStatus.CONFLICT.value())
                .path(request.getRequestURI())
                .correlationId(correlationId())
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableMessage(HttpMessageNotReadableException ex, HttpServletRequest request) {
        String cid = correlationId();
        log.warn("malformed_request_body method={} path={} correlationId={}",
                request.getMethod(), request.getRequestURI(), cid);
        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode("BAD_REQUEST")
                .error("Bad Request")
                .message("Invalid request format or missing required field. Reference: " + cid)
                .status(HttpStatus.BAD_REQUEST.value())
                .path(request.getRequestURI())
                .correlationId(cid)
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler({RuntimeException.class, Exception.class})
    public ResponseEntity<ApiErrorResponse> handleAllUncaughtException(Exception ex, HttpServletRequest request) {
        String cid = correlationId();
        log.error("unhandled_exception method={} path={} type={} correlationId={}",
                request.getMethod(), request.getRequestURI(), ex.getClass().getSimpleName(), cid, ex);
        String msg = cid.isBlank()
                ? "An unexpected error occurred. Please contact support."
                : "An unexpected error occurred. Support reference: " + cid;
        ApiErrorResponse body = ApiErrorResponse.builder()
                .errorCode("INTERNAL_SERVER_ERROR")
                .error("Internal Server Error")
                .message(msg)
                .status(HttpStatus.INTERNAL_SERVER_ERROR.value())
                .path(request.getRequestURI())
                .correlationId(cid)
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }
}
