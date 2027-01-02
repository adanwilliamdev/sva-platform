package sva.service;

import java.util.regex.Pattern;
import sva.db.Db;
import sva.db.Model;
import sva.db.Model.User;
import sva.db.Store;
import sva.security.Jwt;
import sva.security.Passwords;

public final class AuthService {
    static final String DUPLICATE = "E-mail ou usuário já cadastrado";
    static final String BAD_CREDENTIALS = "Usuário ou senha incorretos";
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final Store store;
    private final Jwt jwt;
    private volatile String dummyHash;

    public AuthService(Store store, Jwt jwt) {
        this.store = store;
        this.jwt = jwt;
    }

    /** E-mail ainda não confirmado (a senha estava correta). */
    public static final class UnverifiedEmail extends ApiException {
        private static final long serialVersionUID = 1L;
        private final transient User user;

        UnverifiedEmail(User user) {
            super(401, "Confirme seu e-mail para entrar. Enviamos um novo link.");
            this.user = user;
        }

        public User user() { return user; }
    }

    public void sendVerification(User user, String baseUrl, Notifier notifier) {
        String token = newToken();
        store.insertEmailVerification(sha256(token), user.id(), java.time.Instant.now().plusSeconds(86_400));
        notifier.emailVerification(user.email(), baseUrl + "/verify-email?token=" + token);
    }

    public void verifyEmail(String token) {
        if (!store.verifyEmail(sha256(token))) {
            throw ApiException.badRequest("Link inválido ou expirado. Entre com sua senha para receber outro.");
        }
    }

    private static String newToken() {
        byte[] random = new byte[32];
        new java.security.SecureRandom().nextBytes(random);
        return java.util.HexFormat.of().formatHex(random);
    }

    public User register(String email, String username, String fullName, String password, String userType) {
        email = email == null ? "" : email.strip().toLowerCase();
        username = username == null ? "" : username.strip();
        fullName = fullName == null ? "" : fullName.strip();
        if (email.isEmpty() || !EMAIL.matcher(email).matches() || email.length() > 320) {
            throw ApiException.unprocessable("email: o e-mail é inválido");
        }
        if (username.isEmpty() || username.length() > 64) {
            throw ApiException.unprocessable("username: informe até 64 caracteres");
        }
        if (fullName.isEmpty() || fullName.length() > 200) {
            throw ApiException.unprocessable("full_name: informe até 200 caracteres");
        }
        if (password == null || password.length() < 6) {
            throw ApiException.unprocessable("password: a senha deve ter pelo menos 6 caracteres");
        }
        if (Passwords.tooLong(password)) {
            throw ApiException.unprocessable("password: a senha deve ter no máximo 128 bytes");
        }
        if (!Model.CANDIDATE.equals(userType) && !Model.RECRUITER.equals(userType)) {
            throw ApiException.unprocessable("user_type: escolha candidato ou recrutador");
        }
        if (username.toLowerCase().startsWith("removido-")) {
            throw ApiException.unprocessable("username: este prefixo é reservado");
        }
        if (store.userExists(email, username)) {
            throw ApiException.badRequest(DUPLICATE);
        }
        try {
            return store.insertUser(email, username, Passwords.hash(password), fullName, userType);
        } catch (RuntimeException e) { // corrida entre duas requisições com o mesmo e-mail/usuário
            if (Db.isIntegrityViolation(e)) {
                throw ApiException.badRequest(DUPLICATE);
            }
            throw e;
        }
    }

    /** Valida as credenciais e devolve o token de sessão. */
    public String login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            throw ApiException.unauthorized(BAD_CREDENTIALS);
        }
        User user = store.userByUsername(username.strip()).orElse(null);
        if (user == null) {
            Passwords.matches(password, dummyHash()); // mesmo tempo de resposta com/sem usuário
            throw ApiException.unauthorized(BAD_CREDENTIALS);
        }
        if (!Passwords.matches(password, user.hashedPassword())) {
            throw ApiException.unauthorized(BAD_CREDENTIALS);
        }
        if (!user.active()) {
            throw ApiException.unauthorized("Conta desativada");
        }
        if (Passwords.needsRehash(user.hashedPassword())) {
            store.rehashPassword(user.id(), user.hashedPassword(), Passwords.hash(password));
        }
        if (!user.emailVerified()) {
            throw new UnverifiedEmail(user);
        }
        return jwt.create(user.username(), user.sessionVersion());
    }

    /** Não revela se o e-mail existe: quem chama mostra sempre a mesma resposta. */
    public void requestPasswordReset(String email, String baseUrl, Notifier notifier) {
        store.userByEmail(email.strip().toLowerCase()).filter(User::active).ifPresent(user -> {
            String token = newToken();
            store.insertPasswordReset(sha256(token), user.id(), java.time.Instant.now().plusSeconds(3600));
            notifier.passwordReset(user.email(), baseUrl + "/reset-password?token=" + token);
        });
    }

    public void resetPassword(String token, String password) {
        if (password.length() < 6 || Passwords.tooLong(password)) {
            throw ApiException.unprocessable("A senha deve ter de 6 a 128 caracteres");
        }
        if (!store.resetPassword(sha256(token), Passwords.hash(password))) {
            throw ApiException.badRequest("Link inválido ou expirado. Peça um novo.");
        }
    }

    private static String sha256(String text) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public java.util.Optional<User> userFromToken(String token) {
        return jwt.claims(token).flatMap(c -> store.userByUsername(c.subject())
                .filter(u -> u.active() && u.sessionVersion() == c.version()));
    }

    /** Novo token se o atual já passou da metade da validade (o chamador garante que o usuário é válido). */
    public java.util.Optional<String> renewal(String token) {
        return jwt.claims(token).filter(jwt::stale).map(c -> jwt.create(c.subject(), c.version()));
    }

    /** Encerra todas as sessões do usuário (em todos os dispositivos). */
    public void logout(User user) {
        store.revokeSessions(user.id());
    }

    private String dummyHash() {
        String h = dummyHash;
        if (h == null) {
            h = Passwords.hash("dummy-password");
            dummyHash = h;
        }
        return h;
    }
}
