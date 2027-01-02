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

    private final int maxPerUser;

    public ResumeService(Store store, FileProcessor files, int maxPerUser) {
        this.store = store;
        this.files = files;
        this.maxPerUser = maxPerUser;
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
        Limits.check("skills", skills, Limits.SHORT_TEXT);
        Limits.check("experience", experience, Limits.LONG_TEXT);
        Limits.check("education", education, Limits.LONG_TEXT);
        checkQuota(candidate.id()); // antes de gravar o arquivo
        String rawText = "";
        String fileUrl = null;
        String storedName = null;
        if (fileName != null && !fileName.isEmpty() && content != null) {
            files.validate(fileName, content.length);
            files.validateContent(fileName, content);
            try {
                fileUrl = files.save(content, candidate.id(), fileName);
            } catch (IOException e) {
                throw new IllegalStateException("Falha ao gravar o arquivo enviado", e);
            }
            storedName = shortName(fileName);
        }
        try {
            if (fileUrl != null) {
                rawText = files.extractText(fileName, content);
            }
            if (rawText.isEmpty() && skills != null && !skills.isEmpty()) {
                rawText = AiMatcher.textFromSkills(skills);
            }
            String text = rawText.replace("\u0000", "");
            if (text.length() > Limits.RAW_TEXT) {
                text = text.substring(0, Limits.RAW_TEXT);
            }
            String finalText = text, url = fileUrl, name = storedName;
            return store.db().transaction(() -> {
                store.lockUser(candidate.id()); // envios simultâneos não furam o limite
                checkQuota(candidate.id());
                return store.insertResume(candidate.id(), cleanTitle, skills, experience, education,
                        finalText, url, name);
            });
        } catch (RuntimeException | Error e) { // sem registro no banco, o arquivo ficaria órfão
            if (fileUrl != null) {
                files.delete(fileUrl);
            }
            throw e;
        }
    }

    private void checkQuota(int userId) {
        if (store.resumeCount(userId) >= maxPerUser) {
            throw ApiException.conflict("Limite de " + maxPerUser + " currículos atingido. Exclua um para continuar.");
        }
    }

    /** Nome sem diretórios e dentro do limite da coluna (255), preservando a extensão. */
    static String shortName(String fileName) {
        String name = fileName.substring(Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\')) + 1);
        if (name.length() <= 255) {
            return name;
        }
        String extension = FileProcessor.extension(name);
        int end = 255 - extension.length();
        if (Character.isHighSurrogate(name.charAt(end - 1))) {
            end--; // não corta um emoji ao meio
        }
        return name.substring(0, end) + extension;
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
