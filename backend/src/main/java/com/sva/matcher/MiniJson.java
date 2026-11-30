package com.sva.matcher;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Parser JSON mínimo e sem dependências, usado pelo matcher.
 *
 * <p>Existe para reproduzir o comportamento de {@code json.loads} da versão original: o matcher
 * precisa distinguir "JSON válido" de "texto livre/CSV" e tratar listas, strings e demais tipos de
 * formas diferentes. Strings viram {@link String}, arrays {@link List}, objetos {@link Map}, números
 * {@link Number}, booleanos {@link Boolean} e {@code null} vira {@link JsonNull#INSTANCE}.
 */
public final class MiniJson {

    /** Marcador para o literal {@code null} (para diferenciá-lo de "JSON inválido"). */
    public enum JsonNull { INSTANCE }

    private final String src;
    private int pos;

    private MiniJson(String src) {
        this.src = src;
    }

    /** Faz o parse de um documento JSON completo; vazio se for inválido. */
    public static Optional<Object> parse(String text) {
        if (text == null) {
            return Optional.empty();
        }
        try {
            MiniJson parser = new MiniJson(text);
            parser.skipWs();
            Object value = parser.readValue(0);
            parser.skipWs();
            if (parser.pos != parser.src.length()) {
                return Optional.empty();
            }
            return Optional.of(value);
        } catch (IllegalArgumentException | StackOverflowError e) {
            return Optional.empty();
        }
    }

    private Object readValue(int depth) {
        if (depth > 200) {
            throw new IllegalArgumentException("profundidade excessiva");
        }
        if (pos >= src.length()) {
            throw new IllegalArgumentException("fim inesperado");
        }
        char c = src.charAt(pos);
        return switch (c) {
            case '[' -> readArray(depth);
            case '{' -> readObject(depth);
            case '"' -> readString();
            case 't' -> literal("true", Boolean.TRUE);
            case 'f' -> literal("false", Boolean.FALSE);
            case 'n' -> literal("null", JsonNull.INSTANCE);
            default -> readNumber();
        };
    }

    private Object literal(String word, Object value) {
        if (!src.startsWith(word, pos)) {
            throw new IllegalArgumentException("literal inválido");
        }
        pos += word.length();
        return value;
    }

    private List<Object> readArray(int depth) {
        pos++; // [
        List<Object> items = new ArrayList<>();
        skipWs();
        if (peek() == ']') {
            pos++;
            return items;
        }
        while (true) {
            skipWs();
            items.add(readValue(depth + 1));
            skipWs();
            char c = next();
            if (c == ']') {
                return items;
            }
            if (c != ',') {
                throw new IllegalArgumentException("esperava , ou ]");
            }
        }
    }

    private Map<String, Object> readObject(int depth) {
        pos++; // {
        Map<String, Object> map = new LinkedHashMap<>();
        skipWs();
        if (peek() == '}') {
            pos++;
            return map;
        }
        while (true) {
            skipWs();
            if (peek() != '"') {
                throw new IllegalArgumentException("chave inválida");
            }
            String key = readString();
            skipWs();
            if (next() != ':') {
                throw new IllegalArgumentException("esperava :");
            }
            skipWs();
            map.put(key, readValue(depth + 1));
            skipWs();
            char c = next();
            if (c == '}') {
                return map;
            }
            if (c != ',') {
                throw new IllegalArgumentException("esperava , ou }");
            }
        }
    }

    private String readString() {
        pos++; // "
        StringBuilder sb = new StringBuilder();
        while (true) {
            if (pos >= src.length()) {
                throw new IllegalArgumentException("string não terminada");
            }
            char c = src.charAt(pos++);
            if (c == '"') {
                return sb.toString();
            }
            if (c < 0x20) {
                throw new IllegalArgumentException("caractere de controle em string");
            }
            if (c != '\\') {
                sb.append(c);
                continue;
            }
            if (pos >= src.length()) {
                throw new IllegalArgumentException("escape incompleto");
            }
            char e = src.charAt(pos++);
            switch (e) {
                case '"' -> sb.append('"');
                case '\\' -> sb.append('\\');
                case '/' -> sb.append('/');
                case 'b' -> sb.append('\b');
                case 'f' -> sb.append('\f');
                case 'n' -> sb.append('\n');
                case 'r' -> sb.append('\r');
                case 't' -> sb.append('\t');
                case 'u' -> {
                    if (pos + 4 > src.length()) {
                        throw new IllegalArgumentException("escape unicode incompleto");
                    }
                    try {
                        sb.append((char) Integer.parseInt(src.substring(pos, pos + 4), 16));
                    } catch (NumberFormatException ex) {
                        throw new IllegalArgumentException("escape unicode inválido", ex);
                    }
                    pos += 4;
                }
                default -> throw new IllegalArgumentException("escape inválido");
            }
        }
    }

    private Number readNumber() {
        int start = pos;
        if (peek() == '-') {
            pos++;
        }
        int digitsStart = pos;
        if (peek() == '0') {
            pos++;
        } else {
            while (isDigit(peek())) {
                pos++;
            }
        }
        if (pos == digitsStart) {
            throw new IllegalArgumentException("número inválido");
        }
        boolean isFloat = false;
        if (peek() == '.') {
            isFloat = true;
            pos++;
            int fracStart = pos;
            while (isDigit(peek())) {
                pos++;
            }
            if (pos == fracStart) {
                throw new IllegalArgumentException("fração inválida");
            }
        }
        if (peek() == 'e' || peek() == 'E') {
            isFloat = true;
            pos++;
            if (peek() == '+' || peek() == '-') {
                pos++;
            }
            int expStart = pos;
            while (isDigit(peek())) {
                pos++;
            }
            if (pos == expStart) {
                throw new IllegalArgumentException("expoente inválido");
            }
        }
        String raw = src.substring(start, pos);
        return isFloat ? (Number) Double.valueOf(raw) : new java.math.BigInteger(raw);
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private char peek() {
        return pos < src.length() ? src.charAt(pos) : '\0';
    }

    private char next() {
        if (pos >= src.length()) {
            throw new IllegalArgumentException("fim inesperado");
        }
        return src.charAt(pos++);
    }

    private void skipWs() {
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                pos++;
            } else {
                break;
            }
        }
    }
}
