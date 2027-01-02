package sva.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import sva.Config;

class FileProcessorTest {
    private static final Config CFG = new Config("test", "0123456789abcdef0123456789abcdef", 30, 0, "", "", "", 1,
            Path.of("target/uploads"), 5, List.of(".pdf", ".docx"), new Config.Rate(1, 1), new Config.Rate(1, 1),
            false, "UTC", new Config.Smtp("", 587, "", "", ""), false,
            new Config.Security(java.util.Set.of(), new Config.Rate(100, 60), new Config.Rate(100, 60), 10));

    @Test
    void extractsDocxTextWithoutExternalLibs() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/curriculo.docx")) {
            String text = new FileProcessor(CFG).extractText("curriculo.docx", in.readAllBytes());
            assertTrue(text.length() > 20, "texto extraído: " + text);
        }
    }

    @Test
    void validatesUploads() {
        FileProcessor fp = new FileProcessor(CFG);
        fp.validate("a.pdf", 10);
        for (Object[] bad : new Object[][] {{"a.exe", 10L}, {"a.pdf", 0L}, {"a.pdf", 6L * 1024 * 1024}}) {
            try {
                fp.validate((String) bad[0], (Long) bad[1]);
                throw new AssertionError("deveria recusar " + bad[0]);
            } catch (ApiException e) {
                assertEquals(400, e.status());
            }
        }
    }

    @Test
    void listsRoundTrip() {
        assertEquals(List.of("Java", "SQL"), Lists.parse(Lists.csvToJson("Java, SQL, ")));
        assertEquals(List.of("a", "b"), Lists.parse("a, b"));
        assertEquals("[\"x\\\"y\"]", Lists.toJson(List.of("x\"y")));
    }
}
