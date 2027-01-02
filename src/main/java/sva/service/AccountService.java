package sva.service;

import java.util.List;
import java.util.UUID;
import sva.db.Model.Resume;
import sva.db.Model.User;
import sva.db.Store;
import sva.security.Passwords;

/** Encerramento de conta. */
public final class AccountService {
    private final Store store;
    private final FileProcessor files;

    public AccountService(Store store, FileProcessor files) {
        this.store = store;
        this.files = files;
    }

    /**
     * Candidato: apaga tudo. Recrutador: anonimiza, preservando candidaturas, entrevistas e conversas dos
     * candidatos.
     */
    public void delete(User user, String password) {
        if (!Passwords.matches(password, user.hashedPassword())) {
            throw ApiException.badRequest("Senha incorreta. A conta não foi excluída.");
        }
        if (user.isRecruiter()) {
            store.anonymizeRecruiter(user.id(), UUID.randomUUID().toString());
            return;
        }
        List<Resume> resumes = store.resumesOfUser(user.id());
        store.deleteAccount(user.id());
        resumes.stream().map(Resume::fileUrl).filter(f -> f != null && !f.isEmpty()).forEach(files::delete);
    }
}
