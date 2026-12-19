package com.ahmadanka.ticket_sales.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "username must not be empty")
        @Size(min = 3, max = 50, message = "username must be 3 to 50 characters")
        @Pattern(regexp = "^[A-Za-z0-9_.-]+$", message = "username may only contain letters, digits, _ . -")
        String username,

        @NotBlank(message = "password must not be empty")
        @Size(min = 8, max = 72, message = "password must be 8 to 72 characters")
        String password
) {
}
