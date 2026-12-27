package sva.service;

import java.io.IOException;
import java.util.List;
import sva.db.Model.Resume;
import sva.db.Model.User;
import sva.db.Store;
import sva.matcher.AiMatcher;

public final class ResumeService {
    private final Store store;
    private final FileProcessor files;

    public ResumeService(Store store, FileProcessor files) {
        this.store = store;
        this.files = files;
    }

    /** {@code fileName}/{@code content} nulos significam "sem arquivo". */
    public Resume create(User candidate, String title, String skills, String experience, String education,
                         String fileName, byte[] content) {
        String cleanTitle = title == null ? "" : title.strip();
        if (cleanTitle.isEmpty()) {
            throw ApiException.unprocessable("Informe o título");
        }
        if (cleanTitle.length() > 255) {
            throw ApiException.unprocessable("O título pode ter até 255 caracteres");
        }
        String rawText = "";
        String fileUrl = null;
        String storedName = null;
        if (fileName != null && !fileName.isEmpty() && content != null) {
            files.validate(fileName, content.length);
            try {
                fileUrl = files.save(content, candidate.id(), fileName);
            } catch (IOException e) {
                throw new IllegalStateException("Falha ao gravar o arquivo enviado", e);
            }
            rawText = files.extractText(fileName, content);
            storedName = fileName.substring(Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\')) + 1);
        }
        if (rawText.isEmpty() && skills != null && !skills.isEmpty()) {
            rawText = AiMatcher.textFromSkills(skills);
        }
        return store.insertResume(candidate.id(), cleanTitle, skills, experience, education,
                rawText.replace("\u0000", ""), fileUrl, storedName);
    }

    public List<Resume> listMine(User user) { return store.resumesOfUser(user.id()); }

    public Resume get(int id, User user) {
        Resume resume = store.resume(id).orElseThrow(() -> ApiException.notFound("Currículo não encontrado"));
        if (user.isRecruiter()) {
            if (!store.resumeUsedInRecruiterJob(id, user.id())) {
                throw ApiException.forbidden("Você não tem permissão para esta ação");
            }
        } else if (resume.userId() != user.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        return resume;
    }

    public void delete(int id, User user) {
        Resume resume = store.resume(id).orElseThrow(() -> ApiException.notFound("Currículo não encontrado"));
        if (resume.userId() != user.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        if (store.resumeUsedInApplications(id)) {
            throw ApiException.conflict("Este currículo está vinculado a candidaturas e não pode ser excluído.");
        }
        store.deleteResume(id);
        if (resume.fileUrl() != null && !resume.fileUrl().isEmpty()) {
            files.delete(resume.fileUrl());
        }
    }
}
