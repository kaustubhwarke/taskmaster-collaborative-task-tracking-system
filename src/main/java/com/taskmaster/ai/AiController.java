package com.taskmaster.ai;

import com.taskmaster.ai.dto.AiGenerationRequest;
import com.taskmaster.ai.dto.AiGenerationResult;
import com.taskmaster.ai.dto.AiStatusResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiController {

    private final AiSuggestionService aiSuggestionService;

    @GetMapping("/status")
    public AiStatusResponse status() {
        return aiSuggestionService.status();
    }

    /**
     * Purely assistive: returns generated text without persisting it. The client shows it to the
     * user, who accepts/edits it and then submits the normal task create/update call.
     */
    @PostMapping("/suggest-description")
    public AiGenerationResult suggestDescription(@RequestBody AiGenerationRequest request) {
        return aiSuggestionService.suggestDescription(request);
    }
}
