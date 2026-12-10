package com.csitos.assistant.dto;

import java.util.List;

public record AssistantChatResponse(
    String reply,
    String role,
    String mode,
    List<String> sources,
    List<String> suggestions
) {}
