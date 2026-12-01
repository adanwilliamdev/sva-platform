package sva.view;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import sva.db.Model.*;
import sva.web.Request;

class ViewsTest {
    private static final String XSS = "<script>alert(1)</script>";
    private static final User RECRUITER = new User(1, "r@x.com", "rec", "h", XSS, "recruiter", true, Instant.now());
    private static final User CANDIDATE = new User(2, "c@x.com", "cand", "h", "Ana Maria", "candidate", true, Instant.now());

    private static Request req(User u) {
        Request r = new Request("GET", "/", "127.0.0.1", () -> u);
        r.flash = "error|" + XSS;
        return r;
    }

    private static void clean(String html) {
        assertFalse(html.contains(XSS), "XSS sem escape");
        assertTrue(html.startsWith("<!doctype html>"));
    }

    @Test
    void everyPageRendersAndEscapes() {
        Job job = new Job(1, 1, XSS, XSS, XSS, "[\"a\"]", "[\"Java\",\"SQL\"]", XSS, XSS, true, Instant.now());
        Resume resume = new Resume(1, 2, XSS, "[\"Java\"]", "[\"" + XSS + "\"]", "[]", XSS, "x", XSS, Instant.now());
        Application app = new Application(1, 1, 2, 1, "reviewed", 87.5, Instant.now());
        Interview iv = new Interview(1, 1, 1, 2, 1, Instant.now(), XSS, XSS, "scheduled", Instant.now());
        InterviewView ivv = new InterviewView(iv, XSS, XSS);
        ConversationView conv = new ConversationView(1, 1, XSS, 2, XSS, 1, XSS, XSS, Instant.now(), 2, Instant.now());
        RecruiterAnalytics an = new RecruiterAnalytics(2, 1, 3, 33.33, 70.5, new StatusBreakdown(1, 1, 1, 0),
                List.of(new TrendPoint("2026-12-01", 2), new TrendPoint("2026-12-02", 0)),
                List.of(new JobSummary(1, XSS, XSS, true, 3, 70.5)),
                List.of(new TopCandidate(1, XSS, XSS, 1, "accepted", 90)));

        clean(Views.home(req(null)));
        clean(Views.login(req(null), XSS, XSS));
        clean(Views.register(req(null), Map.of("full_name", XSS, "email", XSS), XSS));
        clean(Views.error(req(null), 404, XSS));
        clean(Views.error(null, 500, XSS));
        clean(Views.jobs(req(CANDIDATE), List.of(job), List.of(resume), Set.of()));
        clean(Views.jobs(req(CANDIDATE), List.of(job), List.of(), Set.of(1)));
        clean(Views.jobs(req(RECRUITER), List.of(job), List.of(), Set.of()));
        clean(Views.postJob(req(RECRUITER), Map.of("title", XSS), XSS));
        clean(Views.resumes(req(CANDIDATE), List.of(resume), Map.of("title", XSS), XSS));
        clean(Views.resumeDetail(req(RECRUITER), resume, XSS));
        clean(Views.candidateDashboard(req(CANDIDATE), List.of(resume), List.of(new MyApplication(app, XSS, XSS, XSS)), List.of(ivv)));
        clean(Views.candidateDashboard(req(CANDIDATE), List.of(), List.of(), List.of()));
        clean(Views.recruiterDashboard(req(RECRUITER), an, List.of(ivv)));
        clean(Views.candidateApplications(req(CANDIDATE), List.of(new MyApplication(app, XSS, XSS, XSS))));
        clean(Views.recruiterApplications(req(RECRUITER), List.of(job, job), job, List.of(new JobApplication(app, XSS)),
                Map.of(1, List.of(ivv)), "America/Sao_Paulo"));
        clean(Views.recruiterApplications(req(RECRUITER), List.of(), null, List.of(), Map.of(), "UTC"));
        clean(Views.chat(req(CANDIDATE), List.of(conv), conv));
        clean(Views.chat(req(RECRUITER), List.of(), null));
        String msgs = Views.chatMessages(req(CANDIDATE), List.of(new Message(1, 1, 2, XSS, false, Instant.now())), 2);
        assertFalse(msgs.contains(XSS));
        assertTrue(msgs.contains("http-equiv=\"refresh\""));
    }
}
