package com.sva.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.sva.domain.User;
import com.sva.domain.UserType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

/** Contratos de autenticação e usuário. */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record UserCreate(
            @NotBlank(message = "Field required") @Email(message = "o e-mail é inválido") String email,
            @NotBlank(message = "Field required") @Size(max = 64, message = "no máximo 64 caracteres") String username,
            @NotBlank(message = "Field required") @Size(max = 200, message = "no máximo 200 caracteres") String fullName,
            @NotNull(message = "Field required") @Size(min = 6, message = "a senha deve ter pelo menos 6 caracteres") String password,
            @NotNull(message = "Field required") UserType userType) {

        public UserCreate {
            email = email == null ? null : email.strip().toLowerCase();
            username = username == null ? null : username.strip();
            fullName = fullName == null ? null : fullName.strip();
        }
    }

    public record LoginRequest(
            @NotBlank(message = "Field required") String username,
            @NotBlank(message = "Field required") String password) {
    }

    public record Token(String accessToken, String tokenType) {
        public static Token bearer(String accessToken) {
            return new Token(accessToken, "bearer");
        }
    }

    public record UserOut(Integer id, String email, String username, String fullName, UserType userType,
                          @JsonProperty("is_active") boolean isActive, Instant createdAt) {
        public static UserOut from(User u) {
            return new UserOut(u.getId(), u.getEmail(), u.getUsername(), u.getFullName(), u.getUserType(),
                    u.isActive(), u.getCreatedAt());
        }
    }
}
