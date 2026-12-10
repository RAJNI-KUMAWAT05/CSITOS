package com.csitos.assessment.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record BulkStudentMarksRequest(@NotEmpty @Size(max = 1000) List<@Valid StudentMarkEntryRequest> marks) { }
