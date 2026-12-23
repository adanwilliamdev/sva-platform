package sva.matcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import sva.matcher.AiMatcher.JobData;
import sva.matcher.AiMatcher.MatchResult;
import sva.matcher.AiMatcher.ResumeData;

/**
 * Valores de referência. A similaridade textual segue a versão original (scikit-learn); o casamento de
 * habilidades diverge dela de propósito: compara palavras inteiras, ver {@link SkillTerms}.
 */
class MatcherGoldenTest {

    @SuppressWarnings("unchecked")
    private static Map<String, Object> golden() throws Exception {
        try (InputStream in = MatcherGoldenTest.class.getResourceAsStream("/matcher-golden.json")) {
            return (Map<String, Object>) MiniJson.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8)).orElseThrow();
        }
    }

    private static String text(Map<String, Object> m, String key) {
        Object v = m.get(key);
        return v instanceof String s ? s : null;
    }

    @Test
    @SuppressWarnings("unchecked")
    void scoreMatchesReference() throws Exception {
        for (Object o : (List<Object>) golden().get("cases")) {
            Map<String, Object> c = (Map<String, Object>) o;
            Map<String, Object> r = (Map<String, Object>) c.get("resume");
            Map<String, Object> j = (Map<String, Object>) c.get("job");
            MatchResult result = AiMatcher.calculateCompatibility(
                    new ResumeData(text(r, "skills"), text(r, "experience"), text(r, "education"), text(r, "raw_text")),
                    new JobData(text(j, "title"), text(j, "description"), text(j, "skills_required"), text(j, "requirements")));
            Map<String, Object> b = (Map<String, Object>) c.get("breakdown");
            String name = String.valueOf(c.get("name"));
            assertEquals(((Number) c.get("score")).doubleValue(), result.score(), 0.0, name);
            assertEquals(((Number) b.get("skill_match")).doubleValue(), result.breakdown().skillMatch(), 0.0, name);
            assertEquals(((Number) b.get("text_similarity")).doubleValue(), result.breakdown().textSimilarity(), 0.0, name);
            assertEquals(((Number) b.get("matched_skills")).intValue(), result.breakdown().matchedSkills(), name);
            List<String> names = new ArrayList<>();
            ((List<Object>) b.get("matched_skill_names")).forEach(n -> names.add(String.valueOf(n)));
            assertEquals(names, result.breakdown().matchedSkillNames(), name);
            assertEquals(c.get("feedback"), result.feedback(), name);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void fuzzyRatioMatchesDifflib() throws Exception {
        for (Object o : (List<Object>) golden().get("fuzzy")) {
            Map<String, Object> c = (Map<String, Object>) o;
            assertEquals(((Number) c.get("ratio")).doubleValue(),
                    AiMatcher.skillsSimilar((String) c.get("a"), (String) c.get("b")), 1e-10);
        }
    }
}
