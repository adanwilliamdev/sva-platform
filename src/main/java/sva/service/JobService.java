package sva.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import sva.db.Model.Job;
import sva.db.Model.Page;
import sva.db.Model.Resume;
import sva.db.Model.User;
import sva.db.Store;

public final class JobService {
    private final Store store;

    public JobService(Store store) {
        this.store = store;
    }

    public Job create(User recruiter, String title, String company, String description, String requirements,
                      String skills, String location, String salary) {
        requireApproved(recruiter);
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
        checkTextLengths(description, requirements, skills);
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
        requireApproved(recruiter);
        checkOptionalLengths(location, salary);
        checkTextLengths(description, requirements, skills);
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

    public static void requireApproved(User recruiter) {
        if (!recruiter.approved()) {
            throw ApiException.forbidden("Sua conta de recrutador ainda aguarda aprovação.");
        }
    }

    private static void checkTextLengths(String description, String requirements, String skills) {
        Limits.check("description", description, Limits.LONG_TEXT);
        Limits.check("requirements", requirements, Limits.LONG_TEXT);
        Limits.check("skills_required", skills, Limits.SHORT_TEXT);
    }

    public sva.db.Model.PlatformStats stats() { return store.platformStats(); }

    public static final int PAGE_SIZE = 10;

    /** Busca vagas ativas por texto (título, empresa, descrição, habilidades) e local, paginadas. */
    public Page<Job> search(String q, String location, int page) {
        return search(q, location, page, null, List.of());
    }

    /**
     * Como acima, com piso salarial opcional e, se houver currículos em {@code rankBy}, ordenando pela maior
     * compatibilidade. Esses dois critérios são calculados em Java sobre todas as vagas encontradas.
     */
    public Page<Job> search(String q, String location, int page, Integer minSalary, List<Resume> rankBy) {
        String query = q == null ? "" : q.strip();
        String loc = location == null ? "" : location.strip();
        if (minSalary == null && rankBy.isEmpty()) {
            int total = store.countJobs(query, loc);
            int current = clamp(page, total);
            return new Page<>(store.searchJobs(query, loc, PAGE_SIZE, (current - 1) * PAGE_SIZE), total,
                    current, PAGE_SIZE, query, loc);
        }
        List<Job> found = new ArrayList<>(store.searchJobs(query, loc, Integer.MAX_VALUE, 0));
        if (minSalary != null) {
            found.removeIf(j -> Salary.floor(j.salaryRange()) < minSalary);
        }
        if (!rankBy.isEmpty()) {
            Map<Integer, Double> score = new HashMap<>();
            for (Job j : found) {
                for (Resume r : rankBy) {
                    score.merge(j.id(), MatchService.cachedScore(r, j), Math::max);
                }
            }
            found.sort(Comparator.comparingDouble((Job j) -> score.get(j.id())).reversed());
        }
        int current = clamp(page, found.size());
        return new Page<>(found.subList(Math.min((current - 1) * PAGE_SIZE, found.size()),
                Math.min(current * PAGE_SIZE, found.size())), found.size(), current, PAGE_SIZE, query, loc);
    }

    private static int clamp(int page, int total) {
        return Math.max(1, Math.min(page, (total + PAGE_SIZE - 1) / PAGE_SIZE));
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
        if (active) {
            requireApproved(user);
        }
        store.setJobActive(id, active);
        return "Vaga " + (active ? "reativada" : "encerrada") + " com sucesso";
    }
}
