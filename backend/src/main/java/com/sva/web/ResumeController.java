package com.sva.web;

import com.sva.domain.User;
import com.sva.domain.UserType;
import com.sva.dto.MessageResponse;
import com.sva.dto.ResumeDtos.ResumeOut;
import com.sva.security.CurrentUser;
import com.sva.security.Roles;
import com.sva.service.ResumeService;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/resumes")
public class ResumeController {

    private final ResumeService resumes;

    public ResumeController(ResumeService resumes) {
        this.resumes = resumes;
    }

    /** Cria um currículo (multipart/form-data) com arquivo PDF/DOCX opcional. */
    @PostMapping(value = {"", "/"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResumeOut create(@CurrentUser User user,
                            @RequestParam String title,
                            @RequestParam(required = false) String skills,
                            @RequestParam(required = false) String experience,
                            @RequestParam(required = false) String education,
                            @RequestParam(required = false) MultipartFile file) {
        Roles.require(user, UserType.CANDIDATE, "Only candidates can create resumes");
        return ResumeOut.from(resumes.create(user, title, skills, experience, education, file));
    }

    @GetMapping({"", "/"})
    public List<ResumeOut> listMine(@CurrentUser User user) {
        return resumes.listMine(user).stream().map(ResumeOut::from).toList();
    }

    @GetMapping("/{id}")
    public ResumeOut get(@PathVariable int id, @CurrentUser User user) {
        return ResumeOut.from(resumes.get(Ids.check(id, "resume_id"), user));
    }

    @DeleteMapping("/{id}")
    public MessageResponse delete(@PathVariable int id, @CurrentUser User user) {
        resumes.delete(Ids.check(id, "resume_id"), user);
        return new MessageResponse("Resume deleted successfully");
    }
}
