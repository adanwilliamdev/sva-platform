package sva.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.http.ResponseEntity;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import sva.service.ApiException;
import sva.web.Dtos.Msg;

/** Converte erros em JSON com a mensagem para o usuário. */
@RestControllerAdvice
public class ErrorAdvice {
    private static final Logger LOG = Logger.getLogger(ErrorAdvice.class.getName());

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Msg> api(ApiException e) {
        return ResponseEntity.status(e.status()).body(new Msg(e.getMessage()));
    }

    /** Inclui os erros do próprio Spring MVC (rota inexistente, método errado, envio grande demais). */
    @ExceptionHandler(Exception.class)
    ResponseEntity<Msg> unexpected(Exception e, HttpServletRequest http) {
        if (e instanceof ErrorResponse response) {
            int status = response.getStatusCode().value();
            return ResponseEntity.status(status).body(new Msg(switch (status) {
                case 404 -> "Página não encontrada";
                case 405 -> "Método não permitido";
                case 413 -> "Arquivo muito grande.";
                default -> "Requisição inválida.";
            }));
        }
        if (e instanceof org.springframework.http.converter.HttpMessageNotReadableException) {
            return ResponseEntity.status(400).body(new Msg("Requisição inválida."));
        }
        LOG.log(Level.SEVERE, "Erro não tratado em " + http.getMethod() + " " + http.getRequestURI(), e);
        return ResponseEntity.status(500).body(new Msg("Erro interno do servidor."));
    }
}
