package sva.web;

/** Mensagens de uma só exibição, guardadas em cookie curto ("ok|texto" ou "error|texto"). */
public final class Flash {
    private Flash() {}

    public static Response ok(String location, String message) {
        return set(Response.redirect(location), "ok", message);
    }

    public static Response error(String location, String message) {
        return set(Response.redirect(location), "error", message);
    }

    public static Response set(Response response, String type, String message) {
        return response.cookie(Server.FLASH_COOKIE, type + "|" + message, 60, false);
    }
}
