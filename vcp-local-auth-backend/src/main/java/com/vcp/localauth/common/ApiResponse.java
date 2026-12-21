package com.vcp.localauth.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Standard JSON response wrapper matching the Node.js Express server contract.
 * <p>
 * Successful responses use {@code { data, message }} while errors use {@code { error }}.
 * Fields that are {@code null} are omitted from serialization to match the Node.js
 * behavior where only relevant fields appear in the JSON output.
 *
 * <pre>
 *   // Success with data only
 *   ApiResponse.success(packageList)         → { "data": [...] }
 *
 *   // Success with data + message
 *   ApiResponse.success(pkg, "Package created successfully")
 *                                            → { "data": {...}, "message": "..." }
 *
 *   // Success with message only
 *   ApiResponse.message("File removed")      → { "message": "File removed" }
 *
 *   // Error
 *   ApiResponse.error("Package not found")   → { "error": "Package not found" }
 * </pre>
 *
 * @param <T> the type of the data payload
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ApiResponse<T> {

    /** The response payload (omitted on errors). */
    private T data;

    /** An informational message (e.g. "Package created successfully"). */
    private String message;

    /** An error description (omitted on success). */
    private String error;

    // ── Static factory methods ────────────────────────────────────────────

    /**
     * Success response with data only: {@code { "data": ... }}.
     */
    public static <T> ApiResponse<T> success(T data) {
        ApiResponse<T> response = new ApiResponse<>();
        response.setData(data);
        return response;
    }

    /**
     * Success response with data and message: {@code { "data": ..., "message": "..." }}.
     */
    public static <T> ApiResponse<T> success(T data, String message) {
        ApiResponse<T> response = new ApiResponse<>();
        response.setData(data);
        response.setMessage(message);
        return response;
    }

    /**
     * Success response with message only: {@code { "message": "..." }}.
     */
    public static <T> ApiResponse<T> message(String message) {
        ApiResponse<T> response = new ApiResponse<>();
        response.setMessage(message);
        return response;
    }

    /**
     * Error response: {@code { "error": "..." }}.
     */
    public static <T> ApiResponse<T> error(String errorMessage) {
        ApiResponse<T> response = new ApiResponse<>();
        response.setError(errorMessage);
        return response;
    }
}
