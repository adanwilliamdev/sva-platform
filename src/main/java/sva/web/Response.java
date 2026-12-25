package sva.web;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class Response {
    public final int status;
    public final byte[] body;
    public final Map<String, List<String>> headers = new LinkedHashMap<>();

    private Response(int status, String contentType, byte[] body) {
        this.status = status;
        this.body = body;
        if (contentType != null) {
            header("Content-Type", contentType);
        }
    }

    public static Response html(int status, String html) {
        return new Response(status, "text/html; charset=UTF-8", html.getBytes(StandardCharsets.UTF_8));
    }

    public static Response html(String html) { return html(200, html); }

    public static Response text(int status, String text) {
        return new Response(status, "text/plain; charset=UTF-8", text.getBytes(StandardCharsets.UTF_8));
    }

    public static Response bytes(String contentType, byte[] body) {
        return new Response(200, contentType, body);
    }

    public static Response json(int status, String body) {
        return new Response(status, "application/json", body.getBytes(StandardCharsets.UTF_8));
    }

    public static Response redirect(String location) {
        Response r = new Response(303, null, new byte[0]);
        r.header("Location", location);
        return r;
    }

    public Response header(String name, String value) {
        headers.computeIfAbsent(name, k -> new ArrayList<>()).add(value);
        return this;
    }

    public Response cookie(String name, String value, int maxAgeSeconds, boolean secure) {
        header("Set-Cookie", name + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8)
                + "; Path=/; Max-Age=" + maxAgeSeconds + "; HttpOnly; SameSite=Lax" + (secure ? "; Secure" : ""));
        return this;
    }

    public Response clearCookie(String name) {
        header("Set-Cookie", name + "=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax");
        return this;
    }
}
