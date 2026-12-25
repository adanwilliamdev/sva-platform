package sva.service;

import java.util.regex.Pattern;
import sva.db.Db;
import sva.db.Model;
import sva.db.Model.User;
import sva.db.Store;
import sva.security.Jwt;
import sva.security.Passwords;

public final class AuthService {
    static final String DUPLICATE = "Email or username already registered";
    static final String BAD_CREDENTIALS = "Incorrect username or password";
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final Store store;
    private final Jwt jwt;
    private volatile String dummyHash;

    public AuthService(Store store, Jwt jwt) {
        this.store = store;
        this.jwt = jwt;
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
            throw ApiException.unauthorized("Inactive user");
        }
        return jwt.create(user.username(), user.sessionVersion());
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
