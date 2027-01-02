package sva.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sva.db.Model.Resume;
import sva.db.Model.User;
import sva.db.Store;
import sva.service.ApiException;
import sva.service.Lists;
import sva.service.ResumeService;
import sva.web.Dtos.Msg;

/** Currículos: lista, envio, detalhe, download e exclusão. */
@RestController
public class ResumeController {
    /** Não inclui o caminho do arquivo no servidor. */
    record ResumeDto(int id, String title, List<String> skills, List<String> experience, List<String> education,
                     String text, String fileName, Instant createdAt, String owner) {
        static ResumeDto of(Resume r, String owner) {
            return new ResumeDto(r.id(), r.title(), Lists.parse(r.skills()), Lists.parse(r.experience()),
                    Lists.parse(r.education()), r.rawText(), r.fileName(), r.createdAt(), owner);
        }
    }

    private final ResumeService resumes;
    private final Store store;

    public ResumeController(ResumeService resumes, Store store) {
        this.resumes = resumes;
        this.store = store;
    }

    @GetMapping("/api/resumes")
    List<ResumeDto> list(Request req) {
        return resumes.listMine(req.requireCandidate()).stream().map(r -> ResumeDto.of(r, null)).toList();
    }

    @PostMapping("/api/resumes")
    Msg create(Request req, @RequestParam Map<String, String> v,
               @RequestParam(name = "file", required = false) MultipartFile file) throws IOException {
        User user = req.requireCandidate();
        boolean hasFile = file != null && file.getOriginalFilename() != null && !file.getOriginalFilename().isEmpty();
        resumes.create(user, v.get("title"), Lists.csvToJson(v.getOrDefault("skills", "")),
                Lists.linesToJson(v.getOrDefault("experience", "")),
                Lists.linesToJson(v.getOrDefault("education", "")),
                hasFile ? file.getOriginalFilename() : null, hasFile ? file.getBytes() : null);
        return new Msg("Currículo salvo com sucesso!");
    }

    @PostMapping("/api/resumes/{id}/delete")
    Msg delete(Request req, @PathVariable("id") String id) {
        resumes.delete(Request.id(id), req.requireCandidate());
        return new Msg("Currículo excluído");
    }

    @GetMapping("/api/resumes/{id}")
    ResumeDto detail(Request req, @PathVariable("id") String id) {
        Resume resume = resumes.get(Request.id(id), req.requireUser());
        return ResumeDto.of(resume, store.userById(resume.userId()).map(User::fullName).orElse(null));
    }

    @GetMapping("/api/resumes/{id}/file")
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
