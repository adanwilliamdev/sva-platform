package sva.view;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import sva.db.Model.*;
import sva.matcher.AiMatcher;
import sva.matcher.AiMatcher.MatchResult;
import sva.web.Request;

class ViewsTest {
    private static final String XSS = "<script>alert(1)</script>";
    private static final User RECRUITER = new User(1, "r@x.com", "rec", "h", XSS, "recruiter", true, Instant.now());
    private static final User CANDIDATE = new User(2, "c@x.com", "cand", "h", "Ana Maria", "candidate", true, Instant.now());

    private static Request req(User u) {
        Request r = new Request("GET", "/", "127.0.0.1", () -> u);
        r.flash = "error|" + XSS;
        r.csrf = "tok_abc-123";
        r.unreadFn = x -> 3;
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

        clean(AuthViews.home(req(null), new PlatformStats(3, 2, 1, 5)));
        clean(AuthViews.login(req(null), XSS, XSS));
        clean(AuthViews.register(req(null), Map.of("full_name", XSS, "email", XSS), XSS));
        clean(Layout.error(req(null), 404, XSS));
        clean(Layout.error(null, 500, XSS));
        Page<Job> page = new Page<>(List.of(job), 25, 2, 10, XSS, XSS);
        clean(JobViews.jobs(req(CANDIDATE), page, List.of(resume), Set.of()));
        clean(JobViews.jobs(req(CANDIDATE), page, List.of(), Set.of(1)));
        clean(JobViews.jobs(req(RECRUITER), new Page<>(List.of(), 0, 1, 10, "", ""), List.of(), Set.of()));
        MatchResult preview = AiMatcher.calculateCompatibility(
                new AiMatcher.ResumeData("[\"Java\"]", null, null, "Java dev"),
                new AiMatcher.JobData(XSS, XSS, "[\"Java\",\"SQL\"]", null));
        clean(JobViews.jobDetail(req(CANDIDATE), job, List.of(resume), null, 1, preview));
        clean(JobViews.jobDetail(req(CANDIDATE), job, List.of(resume), "pending", null, null));
        clean(JobViews.jobDetail(req(null), job, List.of(), null, null, null));
        clean(JobViews.jobDetail(req(RECRUITER), job, List.of(), null, null, null));
        clean(JobViews.postJob(req(RECRUITER), Map.of("title", XSS), XSS));
        clean(ResumeViews.resumes(req(CANDIDATE), List.of(resume), Map.of("title", XSS), XSS));
        clean(ResumeViews.resumeDetail(req(RECRUITER), resume, XSS));
        clean(DashboardViews.candidateDashboard(req(CANDIDATE), List.of(resume), List.of(new MyApplication(app, XSS, XSS, XSS)), List.of(ivv)));
        clean(DashboardViews.candidateDashboard(req(CANDIDATE), List.of(), List.of(), List.of()));
        clean(DashboardViews.recruiterDashboard(req(RECRUITER), an, List.of(ivv)));
        clean(ApplicationViews.candidateApplications(req(CANDIDATE), List.of(new MyApplication(app, XSS, XSS, XSS)), java.util.Set.of()));
        clean(ApplicationViews.recruiterApplications(req(RECRUITER), List.of(job, job), job, List.of(new JobApplication(app, XSS)),
                List.of(new JobApplication(app, XSS)), "", Map.of(1, List.of(ivv)), Map.of(1, preview), "America/Sao_Paulo"));
        clean(ApplicationViews.recruiterApplications(req(RECRUITER), List.of(), null, List.of(), List.of(), "", Map.of(), Map.of(), "UTC"));
        clean(ChatViews.chat(req(CANDIDATE), List.of(conv), conv));
        clean(ChatViews.chat(req(RECRUITER), List.of(), null));
        String msgs = ChatViews.chatMessages(req(CANDIDATE), List.of(new Message(1, 1, 2, XSS, false, Instant.now())), 2);
        assertFalse(msgs.contains(XSS));
        assertTrue(msgs.contains("http-equiv=\"refresh\""));
    }

    @Test
    void csrfTokenIsInjectedInEveryPostForm() {
        String html = JobViews.jobDetail(req(CANDIDATE), new Job(1, 1, "T", "C", "D", null, null, null, null, true, Instant.now()),
                List.of(new Resume(1, 2, "R", null, null, null, null, null, null, Instant.now())), null, 1,
                AiMatcher.calculateCompatibility(new AiMatcher.ResumeData("[]", null, null, "x"),
                        new AiMatcher.JobData("T", "D", null, null)));
        int posts = html.split("method=\"post\"", -1).length - 1;
        int tokens = html.split("name=\"_csrf\" value=\"tok_abc-123\"", -1).length - 1;
        assertTrue(posts >= 2, "esperava formulários POST");
        assertTrue(posts == tokens, "todo POST precisa do token (" + posts + " vs " + tokens + ")");
        assertFalse(JobViews.jobs(req(CANDIDATE), new Page<>(List.of(), 0, 1, 10, "", ""), List.of(), Set.of())
                .contains("method=\"get\"><input type=\"hidden\" name=\"_csrf\""), "GET não recebe token");
    }

    @Test
    void editJobAndFilterTabsAreEscaped() {
        Job job = new Job(1, 1, XSS, XSS, XSS, "[\"a\"]", "[\"Java\"]", XSS, XSS, true, Instant.now());
        clean(JobViews.editJob(req(RECRUITER), job, JobViews.jobValues(job), XSS));
    }
}
