package sva.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import sva.Config;
import sva.db.Db;
import sva.db.Store;
import sva.security.Jwt;
import sva.service.*;

class WebTest {

    @Test
    void routerMatchesVariablesAndMethods() {
        Router r = new Router().get("/a/{id}/b", q -> null).post("/a/{id}/b", q -> null);
        assertEquals("42", r.find("GET", "/a/42/b").params().get("id"));
        assertNull(r.find("PUT", "/a/42/b").handler());
        assertTrue(r.find("PUT", "/a/42/b").pathExists());
        assertNull(r.find("GET", "/zzz").handler());
    }

    @Test
    void multipartParsesFieldsAndFiles() throws Exception {
        String b = "XyZ";
        String body = "--XyZ\r\nContent-Disposition: form-data; name=\"title\"\r\n\r\nOlá mundo\r\n"
                + "--XyZ\r\nContent-Disposition: form-data; name=\"file\"; filename=\"cv.pdf\"\r\nContent-Type: application/pdf\r\n\r\n"
                + "%PDF-1.4\r\nbin\r\n--XyZ--\r\n";
        List<Multipart.Part> parts = Multipart.parse("multipart/form-data; boundary=" + b, body.getBytes(StandardCharsets.UTF_8));
        assertEquals(2, parts.size());
        assertEquals("Olá mundo", new String(parts.get(0).data(), StandardCharsets.UTF_8));
        assertEquals("cv.pdf", parts.get(1).fileName());
        assertEquals("%PDF-1.4\r\nbin", new String(parts.get(1).data(), StandardCharsets.ISO_8859_1));
    }

    @Test
    void rateLimiterBlocksAfterLimit() {
        RateLimiter rl = new RateLimiter();
        Config.Rate rate = new Config.Rate(2, 60);
        assertEquals(0, rl.check("s", "1.1.1.1", rate));
        assertEquals(0, rl.check("s", "1.1.1.1", rate));
        assertTrue(rl.check("s", "1.1.1.1", rate) > 0);
        assertEquals(0, rl.check("s", "2.2.2.2", rate));
    }

    /** Sobe o servidor real (sem banco: só páginas que não consultam dados). */
    @Test
    void httpSmoke() throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0)) {
            port = s.getLocalPort();
        }
        Config cfg = new Config("test", "0123456789abcdef0123456789abcdef", 30, port, "jdbc:postgresql://127.0.0.1:1/x",
                "u", "p", 1, Path.of("target/uploads"), 5, List.of(".pdf", ".docx"), new Config.Rate(100, 60),
                new Config.Rate(1000, 60), false, "America/Sao_Paulo",
                new Config.Smtp("", 587, "", "", "x@y"), false,
                new Config.Security(java.util.Set.of(), new Config.Rate(100, 60), new Config.Rate(100, 60), 10));
        Db db = new Db(cfg.dbUrl(), cfg.dbUser(), cfg.dbPassword(), 1);
        Store store = new Store(db);
        AuthService auth = new AuthService(store, new Jwt(cfg.secretKey(), 30));
        App app = new App(cfg, store, auth, new JobService(store), new ResumeService(store, new FileProcessor(cfg), 10),
                new ApplicationService(store, new Notifier(cfg)), new InterviewService(store, new Notifier(cfg)),
                new ChatService(store), new AnalyticsService(store), new MatchService(store),
                new sva.service.AccountService(store, new FileProcessor(cfg)), new Notifier(cfg));
        Server server = new Server(cfg, auth, app.routes());
        server.start();
        try {
            HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
            String base = "http://127.0.0.1:" + port;

            HttpResponse<String> home = get(http, base + "/");
            assertEquals(200, home.statusCode());
            assertTrue(home.body().contains("Sua Vaga Aqui"));
            assertNotNull(home.headers().firstValue("Content-Security-Policy").orElse(null));

            HttpResponse<String> login = get(http, base + "/login");
            assertEquals(200, login.statusCode());
            assertTrue(login.body().contains("action=\"/login\""));

            assertEquals(404, get(http, base + "/nao-existe").statusCode());
            assertEquals(405, post(http, base + "/", "", null).statusCode());
            assertEquals(200, get(http, base + "/static/style.css").statusCode());
            assertEquals(404, get(http, base + "/static/..%2Fschema.sql").statusCode());
            assertEquals(503, get(http, base + "/health").statusCode());
            assertTrue(get(http, base + "/health").body().contains("\"down\""));

            // rotas protegidas sem sessão → redireciona ao login
            HttpResponse<String> dash = get(http, base + "/dashboard");
            assertEquals(303, dash.statusCode());
            assertEquals("/login", dash.headers().firstValue("Location").orElse(""));

            // CSRF por token: o GET entrega cookie + campo, o POST sem eles é recusado
            assertTrue(login.headers().allValues("Set-Cookie").stream().anyMatch(c -> c.startsWith("sva_csrf=")));
            String token = login.headers().allValues("Set-Cookie").stream().filter(c -> c.startsWith("sva_csrf="))
                    .findFirst().orElseThrow().split(";")[0].substring("sva_csrf=".length());
            assertTrue(login.body().contains("name=\"_csrf\" value=\"" + token + "\""), "form deve carregar o token");

            HttpResponse<String> noToken = postWith(http, base + "/logout", "", "sva_csrf=" + token);
            assertTrue(noToken.headers().allValues("Set-Cookie").stream().anyMatch(c -> c.startsWith("sva_flash=error")),
                    "POST sem _csrf deve falhar");
            HttpResponse<String> wrong = postWith(http, base + "/logout", "_csrf=errado", "sva_csrf=" + token);
            assertTrue(wrong.headers().allValues("Set-Cookie").stream().anyMatch(c -> c.startsWith("sva_flash=error")));
            HttpResponse<String> good = postWith(http, base + "/logout", "_csrf=" + token, "sva_csrf=" + token);
            assertEquals("/", good.headers().firstValue("Location").orElse(""));
            assertTrue(good.headers().allValues("Set-Cookie").stream().noneMatch(c -> c.startsWith("sva_flash=error")));

            // CSRF: origem diferente é recusada
            HttpResponse<String> csrf = post(http, base + "/logout", "", "http://evil.example");
            assertEquals(303, csrf.statusCode()); // erro vira flash + redirect
            assertTrue(csrf.headers().allValues("Set-Cookie").stream().anyMatch(c -> c.startsWith("sva_flash=error")));

            // cookie de token forjado não autentica
            HttpResponse<String> forged = http.send(HttpRequest.newBuilder(URI.create(base + "/dashboard"))
                    .header("Cookie", "sva_token=abc.def.ghi").build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(303, forged.statusCode());
        } finally {
            server.stop();
        }
    }

    private static HttpResponse<String> postWith(HttpClient c, String url, String body, String cookie) throws Exception {
        return c.send(HttpRequest.newBuilder(URI.create(url)).POST(HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/x-www-form-urlencoded").header("Cookie", cookie).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(HttpClient c, String url) throws Exception {
        return c.send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient c, String url, String body, String origin) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).POST(HttpRequest.BodyPublishers.ofString(body))
                .header("Content-Type", "application/x-www-form-urlencoded");
        if (origin != null) {
            b.header("Origin", origin);
        }
        return c.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }
}
