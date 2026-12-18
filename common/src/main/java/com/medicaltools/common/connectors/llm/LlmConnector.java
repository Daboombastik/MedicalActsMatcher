package com.medicaltools.common.connectors.llm;

// текст промпта → текст ответа модели; формат запроса/ответа провайдера спрятан в реализации
public interface LlmConnector {
    String complete(String prompt);

    // truncated — модель упёрлась в предел длины ответа: конец ответа потерян
    record Answer(String text, boolean truncated) {}

    // для тех, кому важно знать об обрезке; провайдер, который о ней не сообщает, отвечает "не обрезан"
    default Answer ask(String prompt) {
        return new Answer(complete(prompt), false);
    }
}
