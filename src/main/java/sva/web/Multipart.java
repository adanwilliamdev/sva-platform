package sva.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parser de multipart/form-data (RFC 7578) sobre o corpo já lido em memória. */
final class Multipart {
    private static final Pattern BOUNDARY = Pattern.compile("boundary=(?:\"([^\"]+)\"|([^;\\s]+))", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME = Pattern.compile("[; ]name=\"([^\"]*)\"");
    private static final Pattern FILENAME = Pattern.compile("filename=\"([^\"]*)\"");

    record Part(String name, String fileName, String contentType, byte[] data) {}

    private Multipart() {}

    static List<Part> parse(String contentType, byte[] body) throws IOException {
        Matcher bm = BOUNDARY.matcher(contentType);
        if (!bm.find()) {
            throw new IOException("multipart sem boundary");
        }
        byte[] delimiter = ("--" + (bm.group(1) != null ? bm.group(1) : bm.group(2))).getBytes(StandardCharsets.ISO_8859_1);
        List<Part> parts = new ArrayList<>();
        int pos = indexOf(body, delimiter, 0);
        while (pos >= 0) {
            int start = pos + delimiter.length;
            if (start + 1 < body.length && body[start] == '-' && body[start + 1] == '-') {
                break; // delimitador final
            }
            start = skipLineBreak(body, start);
            int next = indexOf(body, delimiter, start);
            if (next < 0) {
                break;
            }
            int end = next;
            if (end >= 2 && body[end - 2] == '\r' && body[end - 1] == '\n') {
                end -= 2;
            } else if (end >= 1 && body[end - 1] == '\n') {
                end -= 1;
            }
            int headerEnd = indexOf(body, "\r\n\r\n".getBytes(StandardCharsets.ISO_8859_1), start);
            if (headerEnd >= 0 && headerEnd <= end) {
                String headers = new String(body, start, headerEnd - start, StandardCharsets.UTF_8);
                byte[] data = java.util.Arrays.copyOfRange(body, headerEnd + 4, end);
                Matcher nm = NAME.matcher(headers);
                if (nm.find()) {
                    Matcher fm = FILENAME.matcher(headers);
                    String ct = null;
                    for (String line : headers.split("\r\n")) {
                        if (line.regionMatches(true, 0, "Content-Type:", 0, 13)) {
                            ct = line.substring(13).strip();
                        }
                    }
                    parts.add(new Part(nm.group(1), fm.find() ? fm.group(1) : null, ct, data));
                }
            }
            pos = next;
        }
        return parts;
    }

    private static int skipLineBreak(byte[] b, int i) {
        if (i < b.length && b[i] == '\r') {
            i++;
        }
        if (i < b.length && b[i] == '\n') {
            i++;
        }
        return i;
    }

    static int indexOf(byte[] data, byte[] pattern, int from) {
        outer:
        for (int i = Math.max(0, from); i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) {
                if (data[i + j] != pattern[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
