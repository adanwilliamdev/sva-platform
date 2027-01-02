package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import sva.service.ApiException;
import sva.view.Layout;

/** Converte erros em flash + redirecionamento (formulários) ou em página de erro. */
@ControllerAdvice
public class ErrorAdvice {
    private static final Logger LOG = Logger.getLogger(ErrorAdvice.class.getName());

    @ExceptionHandler(ApiException.class)
    ResponseEntity<String> api(ApiException e, HttpServletRequest http) {
        if (Web.wantsJson(http)) {
            return page(http, e.status(), e.getMessage());
        }
        if (e.status() == 401) {
            return Web.error(http, "/login", e.getMessage());
        }
        if ("POST".equals(http.getMethod()) && e.status() != 405 && e.status() != 413) {
            return Web.error(http, Web.back(http, "/"), e.getMessage());
        }
        return page(http, e.status(), e.getMessage());
    }

    /** Inclui os erros do próprio Spring MVC (rota inexistente, método errado, envio grande demais). */
    @ExceptionHandler(Exception.class)
    ResponseEntity<String> unexpected(Exception e, HttpServletRequest http) {
        if (e instanceof ErrorResponse response) {
            int status = response.getStatusCode().value();
            return page(http, status, switch (status) {
                case 404 -> "Página não encontrada";
                case 405 -> "Método não permitido";
                case 413 -> "Arquivo muito grande.";
                default -> "Requisição inválida.";
            });
        }
        LOG.log(Level.SEVERE, "Erro não tratado em " + http.getMethod() + " " + http.getRequestURI(), e);
        return page(http, 500, "Erro interno do servidor.");
    }

    private static ResponseEntity<String> page(HttpServletRequest http, int status, String message) {
        if (Web.wantsJson(http)) {
            return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                    .body("{\"message\":\"" + message.replace("\"", "'") + "\"}");
        }
        return Web.html(status, Layout.error(Web.request(http), status, message));
    }
}
