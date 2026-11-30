package com.sva.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.Optional;

/** Status de uma entrevista. Persistido e serializado pelo valor ("scheduled"), não pelo nome da constante. */
public enum InterviewStatus {
    SCHEDULED("scheduled"),
    COMPLETED("completed"),
    CANCELLED("cancelled");

    private final String value;

    InterviewStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }

    @JsonCreator
    public static InterviewStatus fromValue(String value) {
        return parse(value).orElseThrow(() -> new IllegalArgumentException("valor inválido: " + value));
    }

    public static Optional<InterviewStatus> parse(String value) {
        return Arrays.stream(values()).filter(e -> e.value.equals(value)).findFirst();
    }

    /** Mapeia a coluna VARCHAR (valor em minúsculas) para o enum. */
    @Converter(autoApply = true)
    public static class DbConverter implements AttributeConverter<InterviewStatus, String> {
        @Override
        public String convertToDatabaseColumn(InterviewStatus attribute) {
            return attribute == null ? null : attribute.value;
        }

        @Override
        public InterviewStatus convertToEntityAttribute(String dbData) {
            return dbData == null ? null : fromValue(dbData);
        }
    }
}
