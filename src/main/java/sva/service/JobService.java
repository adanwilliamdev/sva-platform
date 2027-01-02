package sva.service;

import java.util.List;
import sva.db.Model.Job;
import sva.db.Model.User;
import sva.db.Store;

public final class JobService {
    private final Store store;

    public JobService(Store store) {
        this.store = store;
    }

    public Job create(User recruiter, String title, String company, String description, String requirements,
                      String skills, String location, String salary) {
        title = title == null ? "" : title.strip();
        company = company == null ? "" : company.strip();
        description = description == null ? "" : description.strip();
        if (title.isEmpty() || title.length() > 255) {
            throw ApiException.unprocessable("title: informe de 1 a 255 caracteres");
        }
        if (company.isEmpty() || company.length() > 255) {
            throw ApiException.unprocessable("company: informe de 1 a 255 caracteres");
        }
        if (description.isEmpty()) {
            throw ApiException.unprocessable("Informe a descrição");
        }
        checkOptionalLengths(location, salary);
        return store.insertJob(recruiter.id(), title, company, description, requirements, skills,
                Lists.blankToNull(location), Lists.blankToNull(salary));
    }

    public Job update(int id, User recruiter, String title, String company, String description,
                      String requirements, String skills, String location, String salary) {
        Job current = get(id);
        if (current.recruiterId() != recruiter.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        title = title == null ? "" : title.strip();
        company = company == null ? "" : company.strip();
        description = description == null ? "" : description.strip();
        if (title.isEmpty() || title.length() > 255) {
            throw ApiException.unprocessable("title: informe de 1 a 255 caracteres");
        }
        if (company.isEmpty() || company.length() > 255) {
            throw ApiException.unprocessable("company: informe de 1 a 255 caracteres");
        }
        if (description.isEmpty()) {
            throw ApiException.unprocessable("Informe a descrição");
        }
        checkOptionalLengths(location, salary);
        store.updateJob(id, title, company, description, requirements, skills,
                Lists.blankToNull(location), Lists.blankToNull(salary));
        return get(id);
    }

    /** Limites das colunas VARCHAR(255): sem isso o banco recusa e a página responde 500. */
    static void checkOptionalLengths(String location, String salary) {
        if (location != null && location.strip().length() > 255) {
            throw ApiException.unprocessable("location: no máximo 255 caracteres");
        }
        if (salary != null && salary.strip().length() > 255) {
            throw ApiException.unprocessable("salary_range: no máximo 255 caracteres");
        }
    }

    public sva.db.Model.PlatformStats stats() { return store.platformStats(); }

    public static final int PAGE_SIZE = 10;

    /** Busca vagas ativas por texto (título, empresa, descrição, habilidades) e local, paginadas. */
    public sva.db.Model.Page<Job> search(String q, String location, int page) {
        String query = q == null ? "" : q.strip();
        String loc = location == null ? "" : location.strip();
        int total = store.countJobs(query, loc);
        int pages = Math.max(1, (total + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.min(Math.max(page, 1), pages);
        return new sva.db.Model.Page<>(store.searchJobs(query, loc, PAGE_SIZE, (current - 1) * PAGE_SIZE), total,
                current, PAGE_SIZE, query, loc);
    }

    public List<Job> listActive() { return store.jobs(true, 200); }

    public List<Job> listOfRecruiter(User recruiter) { return store.jobsOfRecruiter(recruiter.id()); }

    public Job get(int id) {
        return store.job(id).orElseThrow(() -> ApiException.notFound("Vaga não encontrada"));
    }

    public String setActive(int id, boolean active, User user) {
        Job job = get(id);
        if (job.recruiterId() != user.id()) {
            throw ApiException.forbidden("Você não tem permissão para esta ação");
        }
        store.setJobActive(id, active);
        return "Vaga " + (active ? "reativada" : "encerrada") + " com sucesso";
    }
}
