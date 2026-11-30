package com.sva.web;

import com.sva.domain.ApplicationStatus;
import com.sva.domain.User;
import com.sva.domain.UserType;
import com.sva.dto.ApplicationDtos.ApplicationCreate;
import com.sva.dto.ApplicationDtos.ApplicationOut;
import com.sva.dto.ApplicationDtos.JobApplicationOut;
import com.sva.dto.ApplicationDtos.MyApplicationOut;
import com.sva.dto.MessageResponse;
import com.sva.security.CurrentUser;
import com.sva.security.Roles;
import com.sva.service.ApplicationService;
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
@RequestMapping("/applications")
public class ApplicationController {

    private final ApplicationService applications;

    public ApplicationController(ApplicationService applications) {
        this.applications = applications;
    }

    @PostMapping({"", "/"})
    public ApplicationOut apply(@CurrentUser User user, @Valid @RequestBody ApplicationCreate data) {
        Roles.require(user, UserType.CANDIDATE, "Only candidates can apply");
        return ApplicationOut.from(applications.apply(user, data));
    }

    /** Candidaturas do usuário logado, já com título/empresa/local da vaga. */
    @GetMapping("/my")
    public List<MyApplicationOut> mine(@CurrentUser User user) {
        return applications.mine(user);
    }

    @GetMapping("/job/{jobId}")
    public List<JobApplicationOut> forJob(@PathVariable int jobId, @CurrentUser User user) {
        return applications.forJob(Ids.check(jobId, "job_id"), user);
    }

    @PutMapping("/{id}/status")
    public MessageResponse updateStatus(@PathVariable int id, @RequestParam String status, @CurrentUser User user) {
        ApplicationStatus parsed = ApplicationStatus.parse(status).orElseThrow(() -> ApiException.unprocessable(
                "status: Input should be 'pending', 'reviewed', 'accepted' or 'rejected'"));
        return new MessageResponse(applications.updateStatus(Ids.check(id, "application_id"), parsed, user));
    }
}
