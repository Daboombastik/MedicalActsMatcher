package com.medicaltools.matcher;

import com.medicaltools.common.connectors.llm.LlmConnector;

// всегда отвечает заданным текстом, запоминает последний промпт
class FakeLlmConnector implements LlmConnector {

    private final String answer;
    String lastPrompt;

    FakeLlmConnector(String answer) {
        this.answer = answer;
    }

    @Override
    public String complete(String prompt) {
        lastPrompt = prompt;
        return answer;
    }
}
