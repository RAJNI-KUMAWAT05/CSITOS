package com.csitos.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StudentPasswordResetRequest(
        @NotBlank @Size(min = 8, max = 72) String temporaryPassword
) { }
