package com.csitos.assistant.controller;

import com.csitos.assistant.dto.AssistantChatRequest;
import com.csitos.assistant.dto.AssistantChatResponse;
import com.csitos.assistant.service.SmartAssistantService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {

    private final SmartAssistantService assistantService;

    public AssistantController(SmartAssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @GetMapping("/suggestions")
    public List<String> suggestions(Authentication authentication) {
        return assistantService.suggestionsFor(authentication);
    }

    @PostMapping("/chat")
    public AssistantChatResponse chat(
            Authentication authentication,
            @Valid @RequestBody AssistantChatRequest request
    ) {
        return assistantService.chat(authentication, request);
    }
}
