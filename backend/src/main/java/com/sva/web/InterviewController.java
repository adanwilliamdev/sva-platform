package com.sva.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.sva.domain.User;
import com.sva.domain.UserType;
import com.sva.dto.InterviewDtos.InterviewCreate;
import com.sva.dto.InterviewDtos.InterviewOut;
import com.sva.dto.MessageResponse;
import com.sva.security.CurrentUser;
import com.sva.security.Roles;
import com.sva.service.InterviewService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/interviews")
public class InterviewController {

    private final InterviewService interviews;

    public InterviewController(InterviewService interviews) {
        this.interviews = interviews;
    }

    @PostMapping({"", "/"})
    public InterviewOut schedule(@CurrentUser User user, @Valid @RequestBody InterviewCreate data) {
        Roles.require(user, UserType.RECRUITER, "Only recruiters can schedule interviews");
        return interviews.schedule(user, data);
    }

    /** Entrevistas do usuário logado (como candidato ou como recrutador). */
    @GetMapping("/my")
    public List<InterviewOut> mine(@CurrentUser User user) {
        return interviews.mine(user);
    }

    /** Atualização parcial: só os campos enviados são alterados. */
    @PutMapping("/{id}")
    public InterviewOut update(@PathVariable int id, @RequestBody JsonNode body, @CurrentUser User user) {
        return interviews.update(Ids.check(id, "interview_id"), body, user);
    }

    @DeleteMapping("/{id}")
    public MessageResponse cancel(@PathVariable int id, @CurrentUser User user) {
        return new MessageResponse(interviews.cancel(Ids.check(id, "interview_id"), user));
    }
}
