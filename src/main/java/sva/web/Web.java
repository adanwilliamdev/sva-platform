package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import sva.db.Model.User;

/** Ponte entre o Servlet e os controllers. */
final class Web {
    static final String USER_ATTRIBUTE = "sva.user";

    private Web() {}

    static Request request(HttpServletRequest http) {
        return new Request((User) http.getAttribute(USER_ATTRIBUTE));
    }

    /** Para filtros, que respondem antes de chegar a um controller. */
    static void writeJson(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        String escaped = message.replace("\\", "\\\\").replace("\"", "\\\"");
        response.getOutputStream().write(("{\"message\":\"" + escaped + "\"}").getBytes(StandardCharsets.UTF_8));
    }
}
