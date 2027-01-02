package sva.web;

import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import sva.Config;
import sva.db.Model.User;
import sva.db.Store;
import sva.service.ApiException;
import sva.service.AuthService;
import sva.service.Notifier;

/** Login por formulário com sessão no servidor, CSRF, cabeçalhos e rotas protegidas. */
@Configuration
public class SecurityConfig {

    /** Senha correta, mas e-mail ainda não confirmado. */
    private static final class Unverified extends AuthenticationException {
        private static final long serialVersionUID = 1L;
        private final transient User user;

        Unverified(AuthService.UnverifiedEmail cause) {
            super(cause.getMessage());
            this.user = cause.user();
        }
    }

    @Bean
    AuthenticationProvider authenticationProvider(AuthService auth, AccountGuard guard) {
        return new AuthenticationProvider() {
            @Override
            public Authentication authenticate(Authentication request) {
                String username = request.getName();
                long wait = guard.attempt(username);
                if (wait > 0) {
                    throw new BadCredentialsException("Muitas tentativas nesta conta. Tente novamente em " + wait + "s.");
                }
                try {
                    User user = auth.authenticate(username, String.valueOf(request.getCredentials()));
                    guard.succeeded(username);
                    return UsernamePasswordAuthenticationToken.authenticated(
                            new SessionPrincipal(user.id(), user.sessionVersion()), null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + user.userType().toUpperCase())));
                } catch (AuthService.UnverifiedEmail e) {
                    throw new Unverified(e);
                } catch (ApiException e) {
                    throw new BadCredentialsException(e.getMessage());
                }
            }

            @Override
            public boolean supports(Class<?> type) {
                return UsernamePasswordAuthenticationToken.class.isAssignableFrom(type);
            }
        };
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, Config cfg, Store store, AuthService auth,
                                    Notifier notifier) throws Exception {
        http.authorizeHttpRequests(a -> a
                        .requestMatchers("/dashboard", "/profile/**", "/resume/**", "/resumes/**", "/applications/**",
                                "/interviews/**", "/chat/**", "/admin/**", "/post-job", "/jobs/*/*").authenticated()
                        .anyRequest().permitAll())
                .addFilterAfter(new SessionUserFilter(store), SecurityContextHolderFilter.class)
                .formLogin(f -> f
                        .loginPage("/login")
                        .successHandler((req, res, authentication) -> {
                            if (Web.wantsJson(req)) {
                                res.setStatus(HttpServletResponse.SC_NO_CONTENT);
                                return;
                            }
                            Web.flash(req, "ok", "Login realizado com sucesso! 🎉");
                            res.sendRedirect("/dashboard");
                        })
                        .failureHandler((req, res, e) -> {
                            if (e instanceof Unverified unverified) {
                                auth.sendVerification(unverified.user, AccountController.baseUrl(cfg), notifier);
                            }
                            if (Web.wantsJson(req)) {
                                Web.writeJson(res, 401, e.getMessage());
                                return;
                            }
                            Web.flash(req, "error", e.getMessage());
                            res.sendRedirect("/login");
                        }))
                .logout(l -> l
                        .addLogoutHandler((req, res, authentication) -> {
                            if (authentication != null && authentication.getPrincipal() instanceof SessionPrincipal p) {
                                store.revokeSessions(p.id()); // encerra em todos os dispositivos
                            }
                        })
                        .logoutSuccessHandler((req, res, authentication) -> {
                            if (Web.wantsJson(req)) {
                                res.setStatus(HttpServletResponse.SC_NO_CONTENT);
                            } else {
                                res.sendRedirect("/");
                            }
                        }))
                .exceptionHandling(x -> x
                        .authenticationEntryPoint((req, res, e) -> {
                            if (Web.wantsJson(req)) {
                                Web.writeJson(res, 401, "Faça login para continuar");
                                return;
                            }
                            Web.flash(req, "error", "Faça login para continuar");
                            res.sendRedirect("/login");
                        })
                        .accessDeniedHandler((req, res, e) -> {
                            if (Web.wantsJson(req)) {
                                Web.writeJson(res, 403, "A sessão expirou. Tente novamente.");
                                return;
                            }
                            Web.flash(req, "error",
                                    "A sessão do formulário expirou. Recarregue a página e tente novamente.");
                            res.setStatus(HttpServletResponse.SC_SEE_OTHER);
                            res.setHeader("Location", Web.back(req, "/"));
                        }))
                .headers(h -> h
                        .contentSecurityPolicy(c -> c.policyDirectives("default-src 'self'; style-src 'self' "
                                + "'unsafe-inline'; img-src 'self' data:; frame-ancestors 'self'; form-action 'self'"))
                        .frameOptions(o -> o.sameOrigin())
                        .referrerPolicy(r -> r.policy(ReferrerPolicy.SAME_ORIGIN))
                        .httpStrictTransportSecurity(s -> s.includeSubDomains(false).maxAgeInSeconds(31536000)));
        return http.build();
    }
}
