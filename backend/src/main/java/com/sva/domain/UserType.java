package com.sva.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.Arrays;
import java.util.Optional;

/** Tipo de usuário. Persistido e serializado pelo valor ("candidate"), não pelo nome da constante. */
public enum UserType {
    CANDIDATE("candidate"),
    RECRUITER("recruiter");

    private final String value;

    UserType(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }

    @JsonCreator
    public static UserType fromValue(String value) {
        return parse(value).orElseThrow(() -> new IllegalArgumentException("valor inválido: " + value));
    }

    public static Optional<UserType> parse(String value) {
        return Arrays.stream(values()).filter(e -> e.value.equals(value)).findFirst();
    }

    /** Mapeia a coluna VARCHAR (valor em minúsculas) para o enum. */
    @Converter(autoApply = true)
    public static class DbConverter implements AttributeConverter<UserType, String> {
        @Override
        public String convertToDatabaseColumn(UserType attribute) {
            return attribute == null ? null : attribute.value;
        }

        @Override
        public UserType convertToEntityAttribute(String dbData) {
            return dbData == null ? null : fromValue(dbData);
        }
    }
}
