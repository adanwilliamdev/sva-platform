package com.sva.service;

import com.sva.domain.Resume;
import com.sva.domain.User;
import com.sva.domain.UserType;
import com.sva.matcher.AiMatcher;
import com.sva.repository.ApplicationRepository;
import com.sva.repository.ResumeRepository;
import com.sva.web.ApiException;
import java.io.IOException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ResumeService {

    private final ResumeRepository resumes;
    private final ApplicationRepository applications;
    private final FileProcessor files;

    public ResumeService(ResumeRepository resumes, ApplicationRepository applications, FileProcessor files) {
        this.resumes = resumes;
        this.applications = applications;
        this.files = files;
    }

    public Resume create(User candidate, String title, String skills, String experience, String education,
                         MultipartFile file) {
        String cleanTitle = title == null ? "" : title.strip();
        if (cleanTitle.isEmpty()) {
            throw ApiException.unprocessable("title: String should have at least 1 character");
        }

        String rawText = "";
        String fileUrl = null;
        String fileName = null;
        if (file != null && file.getOriginalFilename() != null && !file.getOriginalFilename().isEmpty()) {
            String original = file.getOriginalFilename();
            files.validate(original, file.getSize());
            try {
                byte[] content = file.getBytes();
                fileUrl = files.save(content, candidate.getId(), original);
                rawText = files.extractText(original, content);
            } catch (IOException e) {
                throw new IllegalStateException("Falha ao ler o arquivo enviado", e);
            }
            fileName = original;
        }

        // Sem arquivo (ou sem texto extraído): usa as skills como texto base (lista JSON ou texto livre).
        if (rawText.isEmpty() && skills != null && !skills.isEmpty()) {
            rawText = AiMatcher.textFromSkills(skills);
        }

        Resume resume = new Resume();
        resume.setUserId(candidate.getId());
        resume.setTitle(cleanTitle);
        resume.setSkills(skills);
        resume.setExperience(experience);
        resume.setEducation(education);
        resume.setRawText(rawText.replace("\u0000", ""));
        resume.setFileUrl(fileUrl);
        resume.setFileName(fileName);
        return resumes.save(resume);
    }

    public List<Resume> listMine(User user) {
        return resumes.findByUserIdOrderByIdAsc(user.getId());
    }

    public Resume get(int id, User user) {
        Resume resume = resumes.findById(id).orElseThrow(() -> ApiException.notFound("Resume not found"));
        if (user.getUserType() == UserType.RECRUITER) {
            // Recrutador só vê currículos de candidatos que se candidataram a uma vaga dele.
            if (!applications.resumeUsedInRecruiterJob(id, user.getId())) {
                throw ApiException.forbidden("Not authorized");
            }
        } else if (!resume.getUserId().equals(user.getId())) {
            throw ApiException.forbidden("Not authorized");
        }
        return resume;
    }

    public void delete(int id, User user) {
        Resume resume = resumes.findById(id).orElseThrow(() -> ApiException.notFound("Resume not found"));
        if (!resume.getUserId().equals(user.getId())) {
            throw ApiException.forbidden("Not authorized");
        }
        if (applications.existsByResumeId(id)) {
            throw ApiException.conflict("Este currículo está vinculado a candidaturas e não pode ser excluído.");
        }
        String fileUrl = resume.getFileUrl();
        resumes.delete(resume);
        if (fileUrl != null && !fileUrl.isEmpty()) {
            files.delete(fileUrl);
        }
    }
}
