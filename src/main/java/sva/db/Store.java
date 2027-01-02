package sva.db;

import static sva.db.Db.dbl;
import static sva.db.Db.instant;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import sva.db.Db.RowMapper;
import sva.db.Model.*;

/** Todas as consultas SQL da aplicação (um único ponto de acesso ao banco). */
public final class Store {

    private final Db db;

    public Store(Db db) {
        this.db = db;
    }

    public Db db() { return db; }

    // ------------------------------------------------------------------ mapeadores

    private static final RowMapper<User> USER = rs -> new User(rs.getInt("id"), rs.getString("email"),
            rs.getString("username"), rs.getString("hashed_password"), rs.getString("full_name"),
            rs.getString("user_type"), rs.getBoolean("is_active"), instant(rs, "created_at"),
            rs.getInt("session_version"), rs.getObject("email_verified_at") != null,
            rs.getObject("approved_at") != null);

    private static final RowMapper<Job> JOB = rs -> new Job(rs.getInt("id"), rs.getInt("recruiter_id"),
            rs.getString("title"), rs.getString("company"), rs.getString("description"), rs.getString("requirements"),
            rs.getString("skills_required"), rs.getString("location"), rs.getString("salary_range"),
            rs.getBoolean("is_active"), instant(rs, "created_at"));

    private static final RowMapper<Resume> RESUME = rs -> new Resume(rs.getInt("id"), rs.getInt("user_id"),
            rs.getString("title"), rs.getString("skills"), rs.getString("experience"), rs.getString("education"),
            rs.getString("raw_text"), rs.getString("file_url"), rs.getString("file_name"), instant(rs, "created_at"));

    private static Application app(ResultSet rs) throws SQLException {
        return new Application(rs.getInt("id"), rs.getInt("job_id"), rs.getInt("candidate_id"), rs.getInt("resume_id"),
                rs.getString("status"), dbl(rs, "compatibility_score"), instant(rs, "applied_at"));
    }

    private static final RowMapper<Application> APPLICATION = Store::app;

    private static Interview interview(ResultSet rs) throws SQLException {
        return new Interview(rs.getInt("id"), rs.getInt("application_id"), rs.getInt("job_id"),
                rs.getInt("candidate_id"), rs.getInt("recruiter_id"), instant(rs, "scheduled_at"),
                rs.getString("location"), rs.getString("notes"), rs.getString("status"), instant(rs, "created_at"));
    }

    private static final RowMapper<Interview> INTERVIEW = Store::interview;

    private static final RowMapper<Conversation> CONVERSATION = rs -> new Conversation(rs.getInt("id"),
            rs.getInt("job_id"), rs.getInt("candidate_id"), rs.getInt("recruiter_id"), instant(rs, "created_at"));

    private static final RowMapper<Message> MESSAGE = rs -> new Message(rs.getInt("id"), rs.getInt("conversation_id"),
            rs.getInt("sender_id"), rs.getString("message"), rs.getBoolean("is_read"), instant(rs, "created_at"));

    // ------------------------------------------------------------------ users

    public Optional<User> userById(int id) {
        return db.queryOne("select * from users where id = ?", USER, id);
    }

    public Optional<User> userByUsername(String username) {
        return db.queryOne("select * from users where username = ?", USER, username);
    }

    public boolean userExists(String email, String username) {
        return db.queryOne("select 1 from users where email = ? or username = ?", rs -> 1, email, username).isPresent();
    }

    public User insertUser(String email, String username, String hash, String fullName, String type) {
        return db.queryOne("""
                insert into users (email, username, hashed_password, full_name, user_type)
                values (?, ?, ?, ?, ?) returning *""", USER, email, username, hash, fullName, type).orElseThrow();
    }

    public Optional<User> userByEmail(String email) {
        return db.queryOne("select * from users where email = ?", USER, email);
    }

    public void insertPasswordReset(String tokenHash, int userId, Instant expires) {
        db.update("delete from password_resets where user_id = ?", userId);
        db.update("insert into password_resets (token_hash, user_id, expires_at) values (?, ?, ?)",
                tokenHash, userId, expires);
    }

    /**
     * Consome o token (uso único), troca a senha e encerra as sessões numa só instrução, portanto atômica:
     * se a troca falhar, o token continua válido. Devolve {@code false} se o link é inválido ou expirou.
     */
    public boolean resetPassword(String tokenHash, String passwordHash) {
        return db.queryOne("""
                with t as (delete from password_resets where token_hash = ? and expires_at > now()
                           returning user_id)
                update users set hashed_password = ?, session_version = session_version + 1,
                                 email_verified_at = coalesce(email_verified_at, now())
                  from t where users.id = t.user_id
                returning users.id""", rs -> 1, tokenHash, passwordHash).isPresent();
    }

    /** Apaga a conta e tudo ligado a ela num único comando (atômico). */
    public void deleteAccount(int id) {
        db.update("""
                with j as (select id from jobs where recruiter_id = ?),
                     a as (select id from applications where candidate_id = ? or job_id in (select id from j)),
                     c as (select id from conversations where candidate_id = ? or recruiter_id = ? or job_id in (select id from j)),
                     d1 as (delete from messages where conversation_id in (select id from c)),
                     d2 as (delete from conversations where id in (select id from c)),
                     d3 as (delete from interviews where application_id in (select id from a)),
                     d4 as (delete from applications where id in (select id from a)),
                     d5 as (delete from resumes where user_id = ?),
                     d6 as (delete from jobs where id in (select id from j)),
                     d7 as (delete from password_resets where user_id = ?)
                delete from users where id = ?""", id, id, id, id, id, id, id);
    }

    /** Só regrava o hash (mesma senha, mais iterações): não encerra sessões. */
    public void rehashPassword(int userId, String oldHash, String newHash) {
        db.update("update users set hashed_password = ? where id = ? and hashed_password = ?", newHash, userId, oldHash);
    }

    public void insertEmailVerification(String tokenHash, int userId, Instant expires) {
        db.transaction(() -> {
            db.update("delete from email_verifications where user_id = ?", userId);
            return db.update("insert into email_verifications (token_hash, user_id, expires_at) values (?, ?, ?)",
                    tokenHash, userId, expires);
        });
    }

    public boolean verifyEmail(String tokenHash) {
        return db.queryOne("""
                with t as (delete from email_verifications where token_hash = ? and expires_at > now()
                           returning user_id)
                update users set email_verified_at = now() from t where users.id = t.user_id
                returning users.id""", rs -> 1, tokenHash).isPresent();
    }

    public List<User> pendingRecruiters() {
        return db.query("""
                select * from users where user_type = 'recruiter' and approved_at is null and is_active
                   and email_verified_at is not null order by id""", USER);
    }

    public boolean approveRecruiter(int id) {
        return db.update("""
                update users set approved_at = now() where id = ? and user_type = 'recruiter'
                   and approved_at is null and is_active and email_verified_at is not null""", id) == 1;
    }

    public boolean rejectRecruiter(int id) {
        return db.update("""
                update users set is_active = false, session_version = session_version + 1
                 where id = ? and user_type = 'recruiter' and approved_at is null and is_active""", id) == 1;
    }

    /** Usado pelos dados de demonstração e testes. */
    public void trustUser(int id) {
        db.update("update users set email_verified_at = now(), approved_at = now() where id = ?", id);
    }

    /**
     * Encerra a conta de um recrutador sem apagar o histórico dos candidatos: fecha as vagas, cancela as
     * entrevistas agendadas e remove os dados pessoais. {@code suffix} deve ser aleatório.
     */
    public void anonymizeRecruiter(int id, String suffix) {
        db.transaction(() -> {
            db.update("update interviews set status = 'cancelled' where recruiter_id = ? and status = 'scheduled'", id);
            db.update("update jobs set is_active = false where recruiter_id = ?", id);
            db.update("delete from password_resets where user_id = ?", id);
            db.update("delete from email_verifications where user_id = ?", id);
            return db.update("""
                    update users set email = ?, username = ?, hashed_password = '!', full_name = 'Conta excluída',
                           is_active = false, approved_at = null, deleted_at = now(),
                           session_version = session_version + 1
                     where id = ?""", "removido-" + suffix + "@invalid", "removido-" + suffix, id);
        });
    }

    /** Trava a linha do usuário até o fim da transação (serializa cadastros simultâneos de currículo). */
    public void lockUser(int id) {
        db.query("select id from users where id = ? for update", rs -> 1, id);
    }

    public int resumeCount(int userId) {
        return db.queryOne("select count(*) from resumes where user_id = ?", rs -> rs.getInt(1), userId).orElse(0);
    }

    /** Currículos das candidaturas indicadas, numa só consulta; a chave é o id do currículo. */
    public java.util.Map<Integer, Resume> resumesByIds(java.util.Collection<Integer> ids) {
        java.util.Map<Integer, Resume> out = new java.util.HashMap<>();
        if (!ids.isEmpty()) {
            String marks = String.join(",", java.util.Collections.nCopies(ids.size(), "?"));
            db.query("select * from resumes where id in (" + marks + ")", RESUME, ids.toArray())
                    .forEach(r -> out.put(r.id(), r));
        }
        return out;
    }

    public void revokeSessions(int userId) {
        db.update("update users set session_version = session_version + 1 where id = ?", userId);
    }

    // ------------------------------------------------------------------ jobs

    public Job insertJob(int recruiterId, String title, String company, String description, String requirements,
                         String skills, String location, String salary) {
        return db.queryOne("""
                insert into jobs (recruiter_id, title, company, description, requirements, skills_required,
                                  location, salary_range, is_active)
                values (?, ?, ?, ?, ?, ?, ?, ?, true) returning *""", JOB,
                recruiterId, title, company, description, requirements, skills, location, salary).orElseThrow();
    }

    public List<Job> jobs(boolean activeOnly, int limit) {
        return db.query("select * from jobs " + (activeOnly ? "where is_active = true " : "") + "order by id limit ?",
                JOB, limit);
    }

    private static final String JOB_FILTER = """
             where is_active = true
               and (?::text = '' or unaccent(title) ilike unaccent(?) or unaccent(company) ilike unaccent(?)
                    or unaccent(description) ilike unaccent(?)
                    or unaccent(coalesce(skills_required, '')) ilike unaccent(?))
               and (?::text = '' or unaccent(coalesce(location, '')) ilike unaccent(?))""";

    /** Escapa curingas do LIKE para tratar a busca do usuário como texto literal. */
    public static String likePattern(String s) {
        return "%" + s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    // O text block perde a indentação inicial, então o espaço antes do WHERE precisa vir daqui
    // (sem ele o SQL vira "from jobswhere" e /jobs responde 500).
    static String searchSql() {
        return "select * from jobs " + JOB_FILTER + " order by created_at desc, id desc limit ? offset ?";
    }

    static String countSql() {
        return "select count(*) from jobs " + JOB_FILTER;
    }

    public List<Job> searchJobs(String q, String location, int limit, int offset) {
        String pq = likePattern(q);
        return db.query(searchSql(), JOB,
                q, pq, pq, pq, pq, location, likePattern(location), limit, offset);
    }

    public int countJobs(String q, String location) {
        String pq = likePattern(q);
        return db.queryOne(countSql(), rs -> rs.getInt(1),
                q, pq, pq, pq, pq, location, likePattern(location)).orElse(0);
    }

    public List<Job> jobsOfRecruiter(int recruiterId) {
        return db.query("select * from jobs where recruiter_id = ? order by id", JOB, recruiterId);
    }

    public Optional<Job> job(int id) {
        return db.queryOne("select * from jobs where id = ?", JOB, id);
    }

    public void setJobActive(int id, boolean active) {
        db.update("update jobs set is_active = ? where id = ?", active, id);
    }

    public void updateJob(int id, String title, String company, String description, String requirements,
                          String skills, String location, String salary) {
        db.update("""
                update jobs set title = ?, company = ?, description = ?, requirements = ?, skills_required = ?,
                                location = ?, salary_range = ? where id = ?""",
                title, company, description, requirements, skills, location, salary, id);
    }

    /** Números reais da plataforma (vagas ativas, candidatos, recrutadores, candidaturas). */
    public PlatformStats platformStats() {
        return db.queryOne("""
                select (select count(*) from jobs where is_active) as jobs,
                       (select count(*) from users where user_type = 'candidate') as candidates,
                       (select count(*) from users where user_type = 'recruiter') as recruiters,
                       (select count(*) from applications) as applications""",
                rs -> new PlatformStats(rs.getInt("jobs"), rs.getInt("candidates"), rs.getInt("recruiters"),
                        rs.getInt("applications"))).orElse(new PlatformStats(0, 0, 0, 0));
    }

    // ------------------------------------------------------------------ resumes

    public Resume insertResume(int userId, String title, String skills, String experience, String education,
                               String rawText, String fileUrl, String fileName) {
        return db.queryOne("""
                insert into resumes (user_id, title, skills, experience, education, raw_text, file_url, file_name)
                values (?, ?, ?, ?, ?, ?, ?, ?) returning *""", RESUME,
                userId, title, skills, experience, education, rawText, fileUrl, fileName).orElseThrow();
    }

    public List<Resume> resumesOfUser(int userId) {
        return db.query("select * from resumes where user_id = ? order by id", RESUME, userId);
    }

    public Optional<Resume> resume(int id) {
        return db.queryOne("select * from resumes where id = ?", RESUME, id);
    }

    public Optional<Resume> resumeOfUser(int id, int userId) {
        return db.queryOne("select * from resumes where id = ? and user_id = ?", RESUME, id, userId);
    }

    public void deleteResume(int id) {
        db.update("delete from resumes where id = ?", id);
    }

    public boolean resumeUsedInApplications(int resumeId) {
        return db.queryOne("select 1 from applications where resume_id = ? limit 1", rs -> 1, resumeId).isPresent();
    }

    public boolean resumeUsedInRecruiterJob(int resumeId, int recruiterId) {
        return db.queryOne("""
                select 1 from applications a join jobs j on j.id = a.job_id
                 where a.resume_id = ? and j.recruiter_id = ? limit 1""", rs -> 1, resumeId, recruiterId).isPresent();
    }

    // ------------------------------------------------------------------ applications

    public boolean applicationExists(int jobId, int candidateId) {
        return db.queryOne("select 1 from applications where job_id = ? and candidate_id = ?", rs -> 1,
                jobId, candidateId).isPresent();
    }

    public Application insertApplication(int jobId, int candidateId, int resumeId, double score) {
        return db.queryOne("""
                insert into applications (job_id, candidate_id, resume_id, status, compatibility_score)
                values (?, ?, ?, 'pending', ?) returning *""", APPLICATION, jobId, candidateId, resumeId, score)
                .orElseThrow();
    }

    public Optional<Application> application(int id) {
        return db.queryOne("select * from applications where id = ?", APPLICATION, id);
    }

    public void deleteApplication(int id) {
        db.update("delete from applications where id = ?", id);
    }

    public int interviewCountOfApplication(int applicationId) {
        return db.queryOne("select count(*) from interviews where application_id = ?", rs -> rs.getInt(1),
                applicationId).orElse(0);
    }

    /** Só muda se o status ainda for {@code from}; devolve {@code false} se outra requisição mudou antes. */
    public boolean setApplicationStatus(int id, String from, String to) {
        return db.update("update applications set status = ? where id = ? and status = ?", to, id, from) == 1;
    }

    public List<MyApplication> applicationsOfCandidate(int candidateId) {
        return db.query("""
                select a.*, j.title as j_title, j.company as j_company, j.location as j_location
                  from applications a join jobs j on j.id = a.job_id
                 where a.candidate_id = ? order by a.id""",
                rs -> new MyApplication(app(rs), rs.getString("j_title"), rs.getString("j_company"),
                        rs.getString("j_location")), candidateId);
    }

    public List<JobApplication> applicationsOfJob(int jobId) {
        return db.query("""
                select a.*, u.full_name as c_name from applications a
                  left join users u on u.id = a.candidate_id
                 where a.job_id = ? order by a.id""",
                rs -> new JobApplication(app(rs), rs.getString("c_name")), jobId);
    }

    // ------------------------------------------------------------------ interviews

    public Interview insertInterview(int applicationId, int jobId, int candidateId, int recruiterId, Instant when,
                                     String location, String notes) {
        return db.queryOne("""
                insert into interviews (application_id, job_id, candidate_id, recruiter_id, scheduled_at, location,
                                        notes, status)
                values (?, ?, ?, ?, ?, ?, ?, 'scheduled') returning *""", INTERVIEW,
                applicationId, jobId, candidateId, recruiterId, when, location, notes).orElseThrow();
    }

    public Optional<Interview> interview(int id) {
        return db.queryOne("select * from interviews where id = ?", INTERVIEW, id);
    }

    /** Só entrevistas agendadas mudam de status; devolve {@code false} se já estava encerrada. */
    public boolean closeInterview(int id, String status) {
        return db.update("update interviews set status = ? where id = ? and status = 'scheduled'", status, id) == 1;
    }

    public boolean hasScheduledInterview(int applicationId) {
        return db.queryOne("select 1 from interviews where application_id = ? and status = 'scheduled' limit 1",
                rs -> 1, applicationId).isPresent();
    }

    /**
     * Garante no banco uma única entrevista agendada por candidatura. Falha com violação de integridade se
     * já houver duplicadas (criadas por versões anteriores).
     */
    public void ensureSingleScheduledInterviewIndex() {
        db.update("create unique index if not exists uq_interviews_scheduled "
                + "on interviews (application_id) where status = 'scheduled'");
    }

    public List<InterviewView> interviewsOf(int userId, boolean recruiter) {
        return db.query("""
                select i.*, j.title as j_title, u.full_name as c_name
                  from interviews i join jobs j on j.id = i.job_id join users u on u.id = i.candidate_id
                 where i.%s = ? order by i.id""".formatted(recruiter ? "recruiter_id" : "candidate_id"),
                rs -> new InterviewView(interview(rs), rs.getString("j_title"), rs.getString("c_name")), userId);
    }

    // ------------------------------------------------------------------ chat

    public Optional<Integer> firstCandidateOfJob(int jobId, Integer candidateFilter) {
        return candidateFilter == null
                ? db.queryOne("select candidate_id from applications where job_id = ? order by id limit 1",
                        rs -> rs.getInt(1), jobId)
                : db.queryOne("""
                        select candidate_id from applications where job_id = ? and candidate_id = ?
                         order by id limit 1""", rs -> rs.getInt(1), jobId, candidateFilter);
    }

    public Optional<Conversation> conversation(int jobId, int candidateId, int recruiterId) {
        return db.queryOne("""
                select * from conversations where job_id = ? and candidate_id = ? and recruiter_id = ?""",
                CONVERSATION, jobId, candidateId, recruiterId);
    }

    public Optional<Conversation> conversation(int id) {
        return db.queryOne("select * from conversations where id = ?", CONVERSATION, id);
    }

    public Conversation insertConversation(int jobId, int candidateId, int recruiterId) {
        return db.queryOne("""
                insert into conversations (job_id, candidate_id, recruiter_id) values (?, ?, ?) returning *""",
                CONVERSATION, jobId, candidateId, recruiterId).orElseThrow();
    }

    public List<ConversationView> conversationsOf(int userId, boolean recruiter) {
        String sql = """
                select c.id, c.job_id, j.title, c.candidate_id, cu.full_name as cname, c.recruiter_id,
                       ru.full_name as rname, lm.message, lm.created_at as lm_at, coalesce(un.total, 0) as unread,
                       c.created_at
                  from conversations c
                  join jobs j on j.id = c.job_id
                  join users cu on cu.id = c.candidate_id
                  join users ru on ru.id = c.recruiter_id
                  left join (select distinct on (conversation_id) conversation_id, message, created_at
                               from messages order by conversation_id, created_at desc, id desc) lm
                         on lm.conversation_id = c.id
                  left join (select conversation_id, count(*) as total from messages
                              where sender_id <> ? and is_read = false group by conversation_id) un
                         on un.conversation_id = c.id
                 where c.%s = ?
                 order by coalesce(lm.created_at, c.created_at) desc, c.id desc
                """.formatted(recruiter ? "recruiter_id" : "candidate_id");
        return db.query(sql, rs -> new ConversationView(rs.getInt("id"), rs.getInt("job_id"), rs.getString("title"),
                rs.getInt("candidate_id"), rs.getString("cname"), rs.getInt("recruiter_id"), rs.getString("rname"),
                rs.getString("message"), instant(rs, "lm_at"), rs.getLong("unread"), instant(rs, "created_at")),
                userId, userId);
    }

    public int markRead(int conversationId, int userId) {
        return db.update("""
                update messages set is_read = true
                 where conversation_id = ? and sender_id <> ? and is_read = false""", conversationId, userId);
    }

    /** As {@code limit} mensagens mais recentes com id menor que {@code beforeId}, em ordem cronológica. */
    public List<Message> messages(int conversationId, int beforeId, int limit) {
        return db.query("""
                select * from (select * from messages where conversation_id = ? and id < ?
                                order by id desc limit ?) m order by id""", MESSAGE, conversationId, beforeId, limit);
    }

    public Message insertMessage(int conversationId, int senderId, String text) {
        return db.queryOne("""
                insert into messages (conversation_id, sender_id, message, is_read) values (?, ?, ?, false)
                returning *""", MESSAGE, conversationId, senderId, text).orElseThrow();
    }

    public long unreadCount(int userId) {
        return db.queryOne("""
                select count(*) from messages m join conversations c on c.id = m.conversation_id
                 where m.is_read = false and m.sender_id <> ? and (c.candidate_id = ? or c.recruiter_id = ?)""",
                rs -> rs.getLong(1), userId, userId, userId).orElse(0L);
    }

    // ------------------------------------------------------------------ analytics

    public List<JobSummary> jobSummaries(int recruiterId) {
        return db.query("""
                select j.id, j.title, j.company, j.is_active, count(a.id) as n,
                       coalesce(avg(coalesce(a.compatibility_score, 0)), 0) as avg_score
                  from jobs j left join applications a on a.job_id = j.id
                 where j.recruiter_id = ?
                 group by j.id, j.title, j.company, j.is_active
                 order by count(a.id) desc, j.id""",
                rs -> new JobSummary(rs.getInt("id"), rs.getString("title"), rs.getString("company"),
                        rs.getBoolean("is_active"), rs.getInt("n"), rs.getDouble("avg_score")), recruiterId);
    }

    public java.util.Map<String, Integer> statusCounts(int recruiterId) {
        java.util.Map<String, Integer> map = new java.util.HashMap<>();
        db.query("""
                select a.status, count(*) as n from applications a join jobs j on j.id = a.job_id
                 where j.recruiter_id = ? group by a.status""",
                rs -> map.put(rs.getString("status"), rs.getInt("n")), recruiterId);
        return map;
    }

    public Double averageScore(int recruiterId) {
        return db.queryOne("""
                select avg(a.compatibility_score) as avg_score from applications a join jobs j on j.id = a.job_id
                 where j.recruiter_id = ?""", rs -> dbl(rs, "avg_score"), recruiterId).orElse(null);
    }

    public List<Instant> applicationDatesSince(int recruiterId, Instant since) {
        return db.query("""
                select a.applied_at from applications a join jobs j on j.id = a.job_id
                 where j.recruiter_id = ? and a.applied_at >= ?""", rs -> instant(rs, "applied_at"),
                recruiterId, since);
    }

    public List<TopCandidate> topCandidates(int recruiterId, int limit) {
        return db.query("""
                select a.id, u.full_name, j.title, a.job_id, a.status, a.candidate_id,
                       coalesce(a.compatibility_score, 0) as score
                  from applications a join jobs j on j.id = a.job_id left join users u on u.id = a.candidate_id
                 where j.recruiter_id = ?
                 order by coalesce(a.compatibility_score, 0) desc, a.id limit ?""",
                rs -> {
                    String name = rs.getString("full_name");
                    return new TopCandidate(rs.getInt("id"),
                            name != null && !name.isEmpty() ? name : "Candidato #" + rs.getInt("candidate_id"),
                            rs.getString("title"), rs.getInt("job_id"), rs.getString("status"), rs.getDouble("score"));
                }, recruiterId, limit);
    }
}
