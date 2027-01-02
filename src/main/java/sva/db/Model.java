package sva.db;

import java.time.Instant;

/** Entidades e projeções (records imutáveis). Status/tipos são as mesmas strings guardadas no banco. */
public final class Model {
    private Model() {}

    public static final String CANDIDATE = "candidate";
    public static final String RECRUITER = "recruiter";

    public static final String PENDING = "pending";
    public static final String REVIEWED = "reviewed";
    public static final String ACCEPTED = "accepted";
    public static final String REJECTED = "rejected";

    public static final String SCHEDULED = "scheduled";
    public static final String COMPLETED = "completed";
    public static final String CANCELLED = "cancelled";

    public record User(int id, String email, String username, String hashedPassword, String fullName,
                       String userType, boolean active, Instant createdAt, int sessionVersion,
                       boolean emailVerified, boolean approved) {
        public User(int id, String email, String username, String hashedPassword, String fullName,
                    String userType, boolean active, Instant createdAt) {
            this(id, email, username, hashedPassword, fullName, userType, active, createdAt, 0, true, true);
        }
        public boolean isRecruiter() { return RECRUITER.equals(userType); }
        public boolean isCandidate() { return CANDIDATE.equals(userType); }
        public String firstName() {
            String n = fullName == null ? "" : fullName.strip();
            int sp = n.indexOf(' ');
            return sp > 0 ? n.substring(0, sp) : n;
        }
    }

    public record Job(int id, int recruiterId, String title, String company, String description,
                      String requirements, String skillsRequired, String location, String salaryRange,
                      boolean active, Instant createdAt) {}

    public record Resume(int id, int userId, String title, String skills, String experience, String education,
                         String rawText, String fileUrl, String fileName, Instant createdAt) {}

    public record Application(int id, int jobId, int candidateId, int resumeId, String status,
                              Double score, Instant appliedAt) {
        public double scoreOrZero() { return score == null ? 0 : score; }
    }

    /** Candidatura do candidato, com dados da vaga. */
    public record MyApplication(Application app, String jobTitle, String jobCompany, String jobLocation) {}

    /** Candidatura vista pelo recrutador, com o nome do candidato. */
    public record JobApplication(Application app, String candidateName) {}

    public record Interview(int id, int applicationId, int jobId, int candidateId, int recruiterId,
                            Instant scheduledAt, String location, String notes, String status, Instant createdAt) {}

    public record InterviewView(Interview interview, String jobTitle, String candidateName) {}

    public record Conversation(int id, int jobId, int candidateId, int recruiterId, Instant createdAt) {}

    public record ConversationView(int id, int jobId, String jobTitle, int candidateId, String candidateName,
                                   int recruiterId, String recruiterName, String lastMessage, Instant lastMessageTime,
                                   long unread, Instant createdAt) {
        public String otherName(int userId) { return userId == recruiterId ? candidateName : recruiterName; }
    }

    public record Message(int id, int conversationId, int senderId, String message, boolean read, Instant createdAt) {}

    /** Página de resultados de uma listagem. */
    public record Page<T>(java.util.List<T> items, int total, int page, int pageSize, String q, String location) {
        public int pages() { return Math.max(1, (total + pageSize - 1) / pageSize); }
        public boolean hasPrev() { return page > 1; }
        public boolean hasNext() { return page < pages(); }
    }

    public record PlatformStats(int activeJobs, int candidates, int recruiters, int applications) {}

    // --- analytics ---
    public record JobSummary(int jobId, String title, String company, boolean active, int applications, double avgScore) {}
    public record TopCandidate(int applicationId, String candidateName, String jobTitle, int jobId, String status, double score) {}
    public record TrendPoint(String date, int count) {}
    public record StatusBreakdown(int pending, int reviewed, int accepted, int rejected) {}
    public record RecruiterAnalytics(int totalJobs, int activeJobs, int totalApplications, double approvalRate,
                                     double avgScore, StatusBreakdown status, java.util.List<TrendPoint> trend7d,
                                     java.util.List<JobSummary> topJobs, java.util.List<TopCandidate> topCandidates) {}
}
