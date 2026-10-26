package com.medicaltools.common.connectors.llm;

// текст промпта → текст ответа модели; формат запроса/ответа провайдера спрятан в реализации
public interface LlmConnector {
    String complete(String prompt);
}
