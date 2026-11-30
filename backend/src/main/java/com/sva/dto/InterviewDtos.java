package com.sva.dto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.sva.domain.Interview;
import com.sva.domain.InterviewStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public final class InterviewDtos {

    private InterviewDtos() {
    }

    /** Datas sem fuso (ex.: {@code 2026-09-01T14:00:00}) são interpretadas como UTC. */
    public static Instant parseInstant(String text) {
        try {
            Object parsed = DateTimeFormatter.ISO_DATE_TIME.parseBest(text.strip(), OffsetDateTime::from, LocalDateTime::from);
            return parsed instanceof OffsetDateTime odt ? odt.toInstant() : ((LocalDateTime) parsed).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("data/hora inválida: " + text, e);
        }
    }

    public static class LenientInstantDeserializer extends StdDeserializer<Instant> {
        public LenientInstantDeserializer() {
            super(Instant.class);
        }

        @Override
        public Instant deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            try {
                return parseInstant(p.getValueAsString());
            } catch (IllegalArgumentException | NullPointerException e) {
                return (Instant) ctxt.handleWeirdStringValue(Instant.class, p.getValueAsString(), "data/hora inválida");
            }
        }
    }

    public record InterviewCreate(
            @NotNull(message = "Field required") @Min(value = 1, message = "Input should be greater than 0")
            @Max(value = Integer.MAX_VALUE, message = "Input should be less than or equal to 2147483647") Long applicationId,
            @NotNull(message = "Field required") @JsonDeserialize(using = LenientInstantDeserializer.class) Instant scheduledAt,
            String location,
            String notes) {
    }

    public record InterviewOut(Integer id, Integer applicationId, Integer jobId, Integer candidateId,
                               Integer recruiterId, Instant scheduledAt, String location, String notes,
                               InterviewStatus status, Instant createdAt, String jobTitle, String candidateName) {
        public static InterviewOut from(Interview i, String jobTitle, String candidateName) {
            return new InterviewOut(i.getId(), i.getApplicationId(), i.getJobId(), i.getCandidateId(),
                    i.getRecruiterId(), i.getScheduledAt(), i.getLocation(), i.getNotes(), i.getStatus(),
                    i.getCreatedAt(), jobTitle, candidateName);
        }
    }
}
