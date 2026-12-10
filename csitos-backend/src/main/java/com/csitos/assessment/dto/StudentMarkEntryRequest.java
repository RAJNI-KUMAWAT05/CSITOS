package com.csitos.assessment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record StudentMarkEntryRequest(
        @NotNull @Positive Long studentId,
        @NotNull @DecimalMin("0.0") @Digits(integer = 5, fraction = 2) BigDecimal obtainedMarks,
        @Size(max = 1000) String remarks
) { }
