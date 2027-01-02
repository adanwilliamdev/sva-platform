package sva.service;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import sva.db.Model.Job;
import sva.db.Model.Resume;
import sva.db.Model.User;
import sva.db.Store;
import sva.matcher.AiMatcher;
import sva.matcher.AiMatcher.JobData;
import sva.matcher.AiMatcher.MatchResult;
import sva.matcher.AiMatcher.ResumeData;

/** Cálculo de compatibilidade currículo × vaga, com explicação (habilidades que casam e que faltam). */
public final class MatchService {
    private final Store store;

    public MatchService(Store store) {
        this.store = store;
    }

    public static MatchResult compute(Resume resume, Job job) {
        return AiMatcher.calculateCompatibility(
                new ResumeData(resume.skills(), resume.experience(), resume.education(), resume.rawText()),
                new JobData(job.title(), job.description(), job.skillsRequired(), job.requirements()));
    }

    private static final int CACHE_SIZE = 50_000;
    /** Currículo é imutável; a vaga entra pelo conteúdo, então editá-la invalida a entrada. */
    private record Key(int resumeId, int jobId, int jobContent) {}
    private static final Map<Key, Double> SCORES = new LinkedHashMap<>(256, 0.75f, true) {
        private static final long serialVersionUID = 1L;

        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Double> eldest) {
            return size() > CACHE_SIZE;
        }
    };

    /** Score com cache em memória (vale por instância), para ordenar muitas vagas. */
    public static double cachedScore(Resume resume, Job job) {
        Key key = new Key(resume.id(), job.id(),
                Objects.hash(job.title(), job.description(), job.skillsRequired(), job.requirements()));
        synchronized (SCORES) {
            Double hit = SCORES.get(key);
            if (hit != null) {
                return hit;
            }
        }
        double score = compute(resume, job).score(); // fora do lock: é a parte cara
        synchronized (SCORES) {
            SCORES.put(key, score);
        }
        return score;
    }

    /** Habilidades exigidas pela vaga que o currículo não cobre (comparação sem diferenciar maiúsculas). */
    public static List<String> missingSkills(MatchResult result) {
        Set<String> matched = new HashSet<>();
        result.breakdown().matchedSkillNames().forEach(s -> matched.add(s.toLowerCase(Locale.ROOT)));
        return result.breakdown().jobSkills().stream().filter(s -> !matched.contains(s.toLowerCase(Locale.ROOT))).toList();
    }

    /** Prévia para o candidato antes de se candidatar (só com os próprios currículos). */
    public MatchResult preview(User candidate, int jobId, int resumeId) {
        Job job = store.job(jobId).orElseThrow(() -> ApiException.notFound("Vaga não encontrada"));
        Resume resume = store.resumeOfUser(resumeId, candidate.id())
                .orElseThrow(() -> ApiException.notFound("Currículo não encontrado"));
        return compute(resume, job);
    }
}
