package com.vcp.localauth.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for POST /api/local-auth/register.
 * <p>
 * Matches the Node.js Express contract:
 * <pre>
 * {
 *   "username":    "jdoe",
 *   "email":       "jdoe@example.com",
 *   "password":    "secret123",
 *   "firstName":   "John",
 *   "lastName":    "Doe",
 *   "roleId":      4,
 *   "phone":       "555-1234",
 *   "address":     "123 Main St",
 *   "description": "Engineer"
 * }
 * </pre>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RegisterRequest {

    @NotBlank(message = "Username is required")
    @Size(min = 3, max = 100, message = "Username must be between 3 and 100 characters")
    private String username;

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email address")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, message = "Password must be at least 8 characters")
    @Pattern(regexp = "^(?=.*[A-Z])(?=.*[a-z])(?=.*\\d)(?=.*[@#-])[A-Za-z\\d@#-]+$",
             message = "Password needs a capital letter, a small letter, a number and one of @ - #, and may contain only letters, numbers and @ - #")
    private String password;

    private String firstName;

    private String lastName;

    /** Optional role ID — defaults to viewer (4); admin/sysadmin roles are blocked. */
    private Integer roleId;

    private String phone;

    private String address;

    private String description;
}
