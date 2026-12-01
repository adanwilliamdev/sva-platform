package sva.service;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import sva.Config;

/** Cliente SMTP mínimo (EHLO, STARTTLS/SSL, AUTH LOGIN, texto UTF-8) usando apenas o JDK. */
final class Smtp {
    private static final int TIMEOUT_MS = 15_000;
    private final Config.Smtp cfg;

    Smtp(Config.Smtp cfg) {
        this.cfg = cfg;
    }

    void send(String to, String subject, String body) throws IOException {
        boolean implicitTls = cfg.port() == 465;
        Socket socket = connect(implicitTls);
        try {
            Session s = new Session(socket);
            s.expect(220);
            s.cmd("EHLO sva", 250);
            if (!implicitTls) {
                s.cmd("STARTTLS", 220);
                SSLSocket tls = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                        .createSocket(socket, cfg.host(), cfg.port(), true);
                tls.startHandshake();
                socket = tls;
                s = new Session(socket);
                s.cmd("EHLO sva", 250);
            }
            if (cfg.user() != null && !cfg.user().isBlank()) {
                s.cmd("AUTH LOGIN", 334);
                s.cmd(b64(cfg.user()), 334);
                s.cmd(b64(cfg.password()), 235);
            }
            s.cmd("MAIL FROM:<" + clean(cfg.from()) + ">", 250);
            s.cmd("RCPT TO:<" + clean(to) + ">", 250, 251);
            s.cmd("DATA", 354);
            String message = "From: " + clean(cfg.from()) + "\r\n"
                    + "To: " + clean(to) + "\r\n"
                    + "Subject: =?UTF-8?B?" + b64(subject) + "?=\r\n"
                    + "MIME-Version: 1.0\r\n"
                    + "Content-Type: text/plain; charset=UTF-8\r\n"
                    + "Content-Transfer-Encoding: base64\r\n\r\n"
                    + Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.US_ASCII))
                            .encodeToString(body.getBytes(StandardCharsets.UTF_8)) + "\r\n.";
            s.cmd(message, 250);
            s.cmd("QUIT", 221);
        } finally {
            socket.close();
        }
    }

    private Socket connect(boolean tls) throws IOException {
        Socket plain = new Socket();
        plain.connect(new InetSocketAddress(cfg.host(), cfg.port()), TIMEOUT_MS);
        plain.setSoTimeout(TIMEOUT_MS);
        if (!tls) {
            return plain;
        }
        SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                .createSocket(plain, cfg.host(), cfg.port(), true);
        ssl.startHandshake();
        return ssl;
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    /** Remove quebras de linha (evita injeção de cabeçalhos). */
    private static String clean(String s) {
        return s.replaceAll("[\\r\\n<>]", "");
    }

    private static final class Session {
        private final BufferedReader in;
        private final BufferedWriter out;

        Session(Socket socket) throws IOException {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        }

        void cmd(String line, int... ok) throws IOException {
            out.write(line + "\r\n");
            out.flush();
            expect(ok);
        }

        void expect(int... ok) throws IOException {
            String line;
            do {
                line = in.readLine();
                if (line == null) {
                    throw new IOException("Conexão SMTP encerrada");
                }
            } while (line.length() > 3 && line.charAt(3) == '-');
            int code = Integer.parseInt(line.substring(0, 3));
            for (int expected : ok) {
                if (code == expected) {
                    return;
                }
            }
            throw new IOException("SMTP inesperado: " + line);
        }
    }
}
