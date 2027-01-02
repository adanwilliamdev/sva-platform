package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import sva.db.Model.Resume;
import sva.db.Model.User;
import sva.db.Store;
import sva.service.*;
import sva.view.ResumeViews;

/** Currículos: lista, envio, detalhe, download e exclusão. */
@Controller
public class ResumeController {
    private final ResumeService resumes;
    private final Store store;

    public ResumeController(ResumeService resumes, Store store) {
        this.resumes = resumes;
        this.store = store;
    }

    @GetMapping("/resume")
    ResponseEntity<String> list(Request req) {
        return Web.html(ResumeViews.resumes(req, resumes.listMine(req.requireCandidate()), Map.of(), null));
    }

    @PostMapping("/resume")
    ResponseEntity<String> create(Request req, HttpServletRequest http, @RequestParam Map<String, String> v,
                                  @RequestParam(name = "file", required = false) MultipartFile file) throws IOException {
        User user = req.requireCandidate();
        boolean hasFile = file != null && file.getOriginalFilename() != null && !file.getOriginalFilename().isEmpty();
        try {
            resumes.create(user, v.get("title"), Lists.csvToJson(v.getOrDefault("skills", "")),
                    Lists.linesToJson(v.getOrDefault("experience", "")),
                    Lists.linesToJson(v.getOrDefault("education", "")),
                    hasFile ? file.getOriginalFilename() : null, hasFile ? file.getBytes() : null);
            return Web.ok(http, "/resume", "Currículo salvo com sucesso!");
        } catch (ApiException e) {
            return Web.html(e.status(), ResumeViews.resumes(req, resumes.listMine(user), v, e.getMessage()));
        }
    }

    @PostMapping("/resume/{id}/delete")
    ResponseEntity<String> delete(Request req, HttpServletRequest http, @PathVariable("id") String id) {
        resumes.delete(Request.id(id), req.requireCandidate());
        return Web.ok(http, "/resume", "Currículo excluído");
    }

    @GetMapping("/resumes/{id}")
    ResponseEntity<String> detail(Request req, @PathVariable("id") String id) {
        Resume resume = resumes.get(Request.id(id), req.requireUser());
        String owner = store.userById(resume.userId()).map(User::fullName).orElse(null);
        return Web.html(ResumeViews.resumeDetail(req, resume, owner));
    }

    @GetMapping("/resumes/{id}/file")
    ResponseEntity<byte[]> download(Request req, @PathVariable("id") String id) throws IOException {
        Resume resume = resumes.get(Request.id(id), req.requireUser());
        Path file = resume.fileUrl() == null ? null : Path.of(resume.fileUrl());
        if (file == null || !Files.isRegularFile(file)) {
            throw ApiException.notFound("Arquivo não encontrado");
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(resume.fileName(), StandardCharsets.UTF_8).build().toString())
                .body(Files.readAllBytes(file));
    }
}
