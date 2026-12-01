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
            throw ApiException.unprocessable("description: String should have at least 1 character");
        }
        return store.insertJob(recruiter.id(), title, company, description, requirements, skills,
                Lists.blankToNull(location), Lists.blankToNull(salary));
    }

    public List<Job> listActive() { return store.jobs(true, 200); }

    public List<Job> listOfRecruiter(User recruiter) { return store.jobsOfRecruiter(recruiter.id()); }

    public Job get(int id) {
        return store.job(id).orElseThrow(() -> ApiException.notFound("Job not found"));
    }

    public String setActive(int id, boolean active, User user) {
        Job job = get(id);
        if (job.recruiterId() != user.id()) {
            throw ApiException.forbidden("Not authorized");
        }
        store.setJobActive(id, active);
        return "Vaga " + (active ? "reativada" : "encerrada") + " com sucesso";
    }
}
