package com.sva.web;

import com.sva.domain.User;
import com.sva.domain.UserType;
import com.sva.dto.JobDtos.JobCreate;
import com.sva.dto.JobDtos.JobOut;
import com.sva.dto.MessageResponse;
import com.sva.security.CurrentUser;
import com.sva.security.Roles;
import com.sva.service.JobService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/jobs")
public class JobController {

    private final JobService jobs;

    public JobController(JobService jobs) {
        this.jobs = jobs;
    }

    @PostMapping({"", "/"})
    public JobOut create(@CurrentUser User user, @Valid @RequestBody JobCreate data) {
        Roles.require(user, UserType.RECRUITER, "Only recruiters can post jobs");
        return JobOut.from(jobs.create(user, data));
    }

    /** Listagem pública de vagas. */
    @GetMapping({"", "/"})
    public List<JobOut> list(@RequestParam(defaultValue = "0") int skip,
                             @RequestParam(defaultValue = "100") int limit,
                             @RequestParam(name = "active_only", defaultValue = "true") boolean activeOnly) {
        if (skip < 0) {
            throw ApiException.unprocessable("skip: Input should be greater than or equal to 0");
        }
        if (limit < 1) {
            throw ApiException.unprocessable("limit: Input should be greater than or equal to 1");
        }
        if (limit > 500) {
            throw ApiException.unprocessable("limit: Input should be less than or equal to 500");
        }
        return jobs.list(skip, limit, activeOnly).stream().map(JobOut::from).toList();
    }

    // "/recruiter" é literal e tem precedência sobre "/{id}".
    @GetMapping("/recruiter")
    public List<JobOut> recruiterJobs(@CurrentUser User user) {
        Roles.require(user, UserType.RECRUITER, "Only recruiters can access");
        return jobs.listOfRecruiter(user).stream().map(JobOut::from).toList();
    }

    @GetMapping("/{id}")
    public JobOut get(@PathVariable int id, @CurrentUser User user) {
        return JobOut.from(jobs.get(Ids.check(id, "job_id")));
    }

    /** Encerra ({@code is_active=0}) ou reabre ({@code is_active=1}) uma vaga. */
    @PutMapping("/{id}")
    public MessageResponse setStatus(@PathVariable int id, @RequestParam("is_active") boolean isActive,
                                     @CurrentUser User user) {
        return new MessageResponse(jobs.setActive(Ids.check(id, "job_id"), isActive, user));
    }
}
