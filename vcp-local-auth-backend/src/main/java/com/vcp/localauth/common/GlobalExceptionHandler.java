package com.vcp.localauth.common;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * Global exception handler that converts exceptions into {@link ApiResponse#error(String)}
 * JSON matching the Node.js Express error contract: {@code { "error": "..." }}.
 *
 * <p>Handles:
 * <ul>
 *   <li>{@link ResponseStatusException} — service-layer business errors (409 Conflict, 401 Unauthorized, etc.)</li>
 *   <li>{@link MethodArgumentNotValidException} — Jakarta Bean Validation failures ({@code @NotBlank}, {@code @Email}, etc.)</li>
 *   <li>{@link Exception} — catch-all for unexpected server errors</li>
 * </ul>
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * Handle {@link ResponseStatusException} thrown by service methods.
     * <p>
     * Returns the HTTP status and reason from the exception as an error JSON response.
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ApiResponse<Void>> handleResponseStatus(ResponseStatusException ex) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        String reason = ex.getReason() != null ? ex.getReason() : status.getReasonPhrase();
        return ResponseEntity.status(status).body(ApiResponse.error(reason));
    }

    /**
     * Handle Jakarta Bean Validation failures from {@code @Valid} annotations.
     * <p>
     * Returns 400 with the first field validation error message, matching
     * the Node.js behavior of returning a single error string.
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(MethodArgumentNotValidException ex) {
        String message = "Validation failed";
        if (ex.getBindingResult().hasFieldErrors()) {
            FieldError fieldError = ex.getBindingResult().getFieldErrors().get(0);
            message = fieldError.getDefaultMessage();
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(ApiResponse.error(message));
    }

    /**
     * Catch-all for unexpected exceptions.
     * <p>
     * Logs the full stack trace and returns a generic 500 error to the client
     * without leaking internal details.
     */
    /**
     * The browser closed the connection (tab closed, page reloaded, network change), usually while a
     * live-update stream was being written. Nothing can be sent back, so return no body and log at debug
     * level. Without this, the catch-all below tried to write JSON to a text/event-stream response and
     * logged two stack traces for a normal disconnect.
     */
    @ExceptionHandler({org.springframework.web.context.request.async.AsyncRequestNotUsableException.class,
                       org.apache.catalina.connector.ClientAbortException.class})
    public void handleClientGone(Exception ex) {
        log.debug("[GlobalExceptionHandler] Client disconnected: {}", ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGeneric(Exception ex) {
        if (isClientDisconnect(ex)) {
            log.debug("[GlobalExceptionHandler] Client disconnected: {}", ex.getMessage());
            return null; // response already committed or connection gone; nothing to write
        }
        log.error("[GlobalExceptionHandler] Unexpected error: {}", ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(ApiResponse.error("An unexpected error occurred. Please try again."));
    }

    /** True when the exception (or a cause) is the client closing the connection. */
    private static boolean isClientDisconnect(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof org.apache.catalina.connector.ClientAbortException
                    || t instanceof org.springframework.web.context.request.async.AsyncRequestNotUsableException) {
                return true;
            }
            if (t instanceof java.io.IOException) {
                String m = String.valueOf(t.getMessage()).toLowerCase(java.util.Locale.ROOT);
                if (m.contains("connection was aborted") || m.contains("broken pipe")
                        || m.contains("connection reset") || m.contains("forcibly closed")) {
                    return true;
                }
            }
            if (t.getCause() == t) break;
        }
        return false;
    }
}
