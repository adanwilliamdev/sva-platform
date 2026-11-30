package com.sva.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.Optional;

/** Status de uma candidatura. Persistido e serializado pelo valor ("pending"), não pelo nome da constante. */
public enum ApplicationStatus {
    PENDING("pending"),
    REVIEWED("reviewed"),
    ACCEPTED("accepted"),
    REJECTED("rejected");

    private final String value;

    ApplicationStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }

    @JsonCreator
    public static ApplicationStatus fromValue(String value) {
        return parse(value).orElseThrow(() -> new IllegalArgumentException("valor inválido: " + value));
    }

    public static Optional<ApplicationStatus> parse(String value) {
        return Arrays.stream(values()).filter(e -> e.value.equals(value)).findFirst();
    }

    /** Mapeia a coluna VARCHAR (valor em minúsculas) para o enum. */
    @Converter(autoApply = true)
    public static class DbConverter implements AttributeConverter<ApplicationStatus, String> {
        @Override
        public String convertToDatabaseColumn(ApplicationStatus attribute) {
            return attribute == null ? null : attribute.value;
        }

        @Override
        public ApplicationStatus convertToEntityAttribute(String dbData) {
            return dbData == null ? null : fromValue(dbData);
        }
    }
}
