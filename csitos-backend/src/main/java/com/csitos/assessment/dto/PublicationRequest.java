package com.csitos.assessment.dto;

import jakarta.validation.constraints.NotNull;

public record PublicationRequest(@NotNull Boolean published) { }
