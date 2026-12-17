package com.ahmadanka.ticket_sales.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReserveRequest(
        @NotBlank(message = "customer must not be empty")
        @Size(max = 100, message = "customer must be at most 100 characters")
        String customer
) {}