package com.medicaltools.common.connectors.llm;

// текст промпта → текст ответа модели; формат запроса/ответа провайдера спрятан в реализации
public interface LlmConnector {

    // truncated — модель упёрлась в предел длины ответа: конец ответа потерян
    record Answer(String text, boolean truncated) {
        public static Answer of(String text) {
            return new Answer(text, false);
        }
    }

    Answer complete(String prompt);
}
