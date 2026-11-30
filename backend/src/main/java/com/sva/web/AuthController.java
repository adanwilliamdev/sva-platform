package com.sva.web;

import com.sva.dto.AuthDtos.LoginRequest;
import com.sva.dto.AuthDtos.Token;
import com.sva.dto.AuthDtos.UserCreate;
import com.sva.dto.AuthDtos.UserOut;
import com.sva.domain.User;
import com.sva.security.CurrentUser;
import com.sva.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService auth;

    public AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/register")
    public UserOut register(@Valid @RequestBody UserCreate data) {
        return UserOut.from(auth.register(data));
    }

    /** Login com JSON: {@code {"username": "...", "password": "..."}}. */
    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Token login(@Valid @RequestBody LoginRequest data) {
        return auth.authenticate(data.username(), data.password());
    }

    /** Login no formato OAuth2 (form-urlencoded): é o usado pelo botão <em>Authorize</em> do Swagger. */
    @PostMapping(value = "/token", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public Token loginForm(@RequestParam String username, @RequestParam String password) {
        return auth.authenticate(username, password);
    }

    @GetMapping("/me")
    public UserOut me(@CurrentUser User user) {
        return UserOut.from(user);
    }
}
