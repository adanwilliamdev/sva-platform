package com.sva.dto;

import com.sva.domain.Resume;
import java.time.Instant;

public final class ResumeDtos {

    private ResumeDtos() {
    }

    /** O caminho do arquivo em disco (file_url) não é exposto. */
    public record ResumeOut(Integer id, Integer userId, String title, String skills, String experience,
                            String education, String rawText, String fileName, Instant createdAt) {
        public static ResumeOut from(Resume r) {
            return new ResumeOut(r.getId(), r.getUserId(), r.getTitle(), r.getSkills(), r.getExperience(),
                    r.getEducation(), r.getRawText(), r.getFileName(), r.getCreatedAt());
        }
    }
}
