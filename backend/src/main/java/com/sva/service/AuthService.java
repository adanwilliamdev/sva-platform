package com.sva.service;

import com.sva.config.SvaProperties;
import com.sva.domain.User;
import com.sva.dto.AuthDtos.Token;
import com.sva.dto.AuthDtos.UserCreate;
import com.sva.repository.UserRepository;
import com.sva.security.JwtService;
import com.sva.web.ApiException;
import java.nio.charset.StandardCharsets;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    static final String DUPLICATE = "Email or username already registered";
    static final String BAD_CREDENTIALS = "Incorrect username or password";
    /** bcrypt só considera os primeiros 72 bytes da senha. */
    static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository users;
    private final BCryptPasswordEncoder encoder;
    private final JwtService jwt;
    private volatile String dummyHash;

    public AuthService(UserRepository users, BCryptPasswordEncoder encoder, JwtService jwt, SvaProperties props) {
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    public User register(UserCreate data) {
        if (data.password().getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw ApiException.unprocessable("password: a senha deve ter no máximo " + MAX_PASSWORD_BYTES + " bytes");
        }
        if (users.existsByEmailOrUsername(data.email(), data.username())) {
            throw ApiException.badRequest(DUPLICATE);
        }
        User user = new User();
        user.setEmail(data.email());
        user.setUsername(data.username());
        user.setFullName(data.fullName());
        user.setUserType(data.userType());
        user.setHashedPassword(encoder.encode(data.password()));
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) { // corrida entre duas requisições com o mesmo e-mail/usuário
            throw ApiException.badRequest(DUPLICATE);
        }
    }

    public Token authenticate(String username, String password) {
        User user = users.findByUsername(username).orElse(null);
        if (user == null) {
            matches(password, dummyHash()); // mesmo tempo de resposta com/sem usuário
            throw ApiException.unauthorized(BAD_CREDENTIALS);
        }
        if (!matches(password, user.getHashedPassword())) {
            throw ApiException.unauthorized(BAD_CREDENTIALS);
        }
        if (!user.isActive()) {
            throw ApiException.unauthorized("Inactive user");
        }
        return Token.bearer(jwt.createAccessToken(user.getUsername()));
    }

    private boolean matches(String raw, String hash) {
        try {
            return encoder.matches(raw, hash);
        } catch (IllegalArgumentException e) { // hash malformado ou senha > 72 bytes
            return false;
        }
    }

    private String dummyHash() {
        String h = dummyHash;
        if (h == null) {
            h = encoder.encode("dummy-password");
            dummyHash = h;
        }
        return h;
    }
}
