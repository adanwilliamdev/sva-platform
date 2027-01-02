package sva.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import sva.Config;
import sva.Main;
import sva.db.Db;

/** Sobe a aplicação real sem banco: cobre rotas públicas, segurança e tratamento de erros. */
class WebTest {
    private static ConfigurableApplicationContext context;
    private static String base;

    @BeforeAll
    static void start() {
        Config cfg = new Config("test", 30, 0, "jdbc:postgresql://127.0.0.1:1/x", "u", "p", 1,
                Path.of("target/uploads"), 5, List.of(".pdf", ".docx"), new Config.Rate(100, 60),
                new Config.Rate(1000, 60), false, "America/Sao_Paulo",
                new Config.Smtp("", 587, "", "", "x@y"), false,
                new Config.Security(java.util.Set.of(), new Config.Rate(100, 60), new Config.Rate(100, 60), 10));
        context = Main.application(cfg, new Db(cfg.dbUrl(), cfg.dbUser(), cfg.dbPassword(), 1)).run();
        base = "http://127.0.0.1:" + context.getEnvironment().getProperty("local.server.port");
    }

    @AfterAll
    static void stop() {
        if (context != null) {
            context.close();
        }
    }

    @Test
    void rateLimiterBlocksAfterLimit() {
        RateLimiter limiter = new RateLimiter();
        Config.Rate rate = new Config.Rate(2, 60);
        assertEquals(0, limiter.check("s", "1.1.1.1", rate));
        assertEquals(0, limiter.check("s", "1.1.1.1", rate));
        assertTrue(limiter.check("s", "1.1.1.1", rate) > 0);
        assertEquals(0, limiter.check("s", "2.2.2.2", rate));
    }

    @Test
    void publicAndProtectedRoutes() throws Exception {
        HttpClient http = client();
        HttpResponse<String> session = get(http, "/api/session");
        assertEquals(200, session.statusCode());
        assertTrue(session.body().contains("\"user\":null"));
        assertTrue(session.headers().firstValue("Content-Security-Policy").isPresent());
        assertEquals(200, get(http, "/static/style.css").statusCode());
        assertEquals(503, get(http, "/health").statusCode());
        assertEquals(401, get(http, "/api/dashboard").statusCode());
    }

    @Test
    void postsRequireCsrfToken() throws Exception {
        HttpClient http = client();
        Matcher token = Pattern.compile("\"csrfToken\":\"([^\"]+)\"").matcher(get(http, "/api/session").body());
        assertTrue(token.find());
        assertEquals(403, post(http, "/api/logout", "errado").statusCode());
        assertEquals(204, post(http, "/api/logout", token.group(1)).statusCode());
    }

    private static HttpClient client() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    private static HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(base + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient client, String path, String csrf) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(base + path)).header("X-CSRF-TOKEN", csrf)
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
    }
}
