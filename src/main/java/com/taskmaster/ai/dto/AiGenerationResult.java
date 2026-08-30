package com.taskmaster.ai.dto;

import java.time.Instant;

public record AiGenerationResult(String generatedText, String providerName, Instant generatedAt) {
}
