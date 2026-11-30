package com.sva.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.sva.domain.Job;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;

public final class JobDtos {

    private JobDtos() {
    }

    public record JobCreate(
            @NotBlank(message = "String should have at least 1 character") String title,
            @NotBlank(message = "String should have at least 1 character") String company,
            @NotBlank(message = "String should have at least 1 character") String description,
            String requirements,
            String skillsRequired,
            String location,
            String salaryRange) {

        public JobCreate {
            title = title == null ? null : title.strip();
            company = company == null ? null : company.strip();
            description = description == null ? null : description.strip();
        }
    }

    public record JobOut(Integer id, Integer recruiterId, String title, String company, String description,
                         String requirements, String skillsRequired, String location, String salaryRange,
                         @JsonProperty("is_active") boolean isActive, Instant createdAt) {
        public static JobOut from(Job j) {
            return new JobOut(j.getId(), j.getRecruiterId(), j.getTitle(), j.getCompany(), j.getDescription(),
                    j.getRequirements(), j.getSkillsRequired(), j.getLocation(), j.getSalaryRange(),
                    j.isActive(), j.getCreatedAt());
        }
    }
}
