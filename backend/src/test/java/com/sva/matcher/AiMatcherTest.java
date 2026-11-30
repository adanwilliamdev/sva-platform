package com.sva.matcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sva.matcher.AiMatcher.JobData;
import com.sva.matcher.AiMatcher.MatchResult;
import com.sva.matcher.AiMatcher.ResumeData;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Paridade com a versão original (Python + scikit-learn + difflib) e casos de borda. */
class AiMatcherTest {

    private static JsonNode golden() throws Exception {
        try (InputStream in = AiMatcherTest.class.getResourceAsStream("/matcher-golden.json")) {
            return new ObjectMapper().readTree(in);
        }
    }

    private static String text(JsonNode n, String field) {
        return n.get(field).isNull() ? null : n.get(field).asText();
    }

    @Test
    void scoreIdenticalToSklearnReference() throws Exception {
        for (JsonNode c : golden().get("cases")) {
            JsonNode r = c.get("resume");
            JsonNode j = c.get("job");
            MatchResult result = AiMatcher.calculateCompatibility(
                    new ResumeData(text(r, "skills"), text(r, "experience"), text(r, "education"), text(r, "raw_text")),
                    new JobData(text(j, "title"), text(j, "description"), text(j, "skills_required"), text(j, "requirements")));
            JsonNode b = c.get("breakdown");
            String name = c.get("name").asText();
            assertEquals(c.get("score").asDouble(), result.score(), 0.0, name);
            assertEquals(b.get("skill_match").asDouble(), result.breakdown().skillMatch(), 0.0, name);
            assertEquals(b.get("text_similarity").asDouble(), result.breakdown().textSimilarity(), 0.0, name);
            assertEquals(b.get("matched_skills").asInt(), result.breakdown().matchedSkills(), name);
            assertEquals(b.get("total_skills").asInt(), result.breakdown().totalSkills(), name);
            List<String> names = new ArrayList<>();
            b.get("matched_skill_names").forEach(n -> names.add(n.asText()));
            assertEquals(names, result.breakdown().matchedSkillNames(), name);
            assertEquals(c.get("feedback").asText(), result.feedback(), name);
        }
    }

    @Test
    void fuzzyRatioIdenticalToDifflibReference() throws Exception {
        for (JsonNode c : golden().get("fuzzy")) {
            assertEquals(c.get("ratio").asDouble(),
                    AiMatcher.skillsSimilar(c.get("a").asText(), c.get("b").asText()), 1e-10);
        }
    }

    @Test
    void parseJsonField() {
        assertEquals(List.of("Python", "Django"), AiMatcher.parseJsonField("[\"Python\", \"Django\"]"));
        assertEquals(List.of("Python", "Django", "SQL"), AiMatcher.parseJsonField("Python, Django, SQL")); // cai para CSV
        assertEquals(List.of(), AiMatcher.parseJsonField(null));
        assertEquals(List.of(), AiMatcher.parseJsonField(""));
        assertEquals(List.of("Python"), AiMatcher.parseJsonField("\"Python\""));
        assertEquals(List.of(), AiMatcher.parseJsonField("42"));
    }

    @Test
    void round2RoundsHalfUpLikeJs() {
        assertEquals(0.13, AiMatcher.round2(0.125));
        assertEquals(2.68, AiMatcher.round2(2.675));
        assertEquals(79.05, AiMatcher.round2(79.049));
    }

    @Test
    void skillMatch() {
        assertEquals(100.0, AiMatcher.calculateSkillMatch(List.of("Spring", "Java"), List.of("Spring Boot", "Java")).percent());
        assertEquals(0.0, AiMatcher.calculateSkillMatch(List.of("Marketing"), List.of("Python")).percent());
        assertEquals(0.0, AiMatcher.calculateSkillMatch(List.of("Python"), List.of()).percent());
    }

    @Test
    void textSimilarityEdgeCases() {
        assertEquals(0.0, AiMatcher.calculateTextSimilarity("", "algo"));
        assertEquals(0.0, AiMatcher.calculateTextSimilarity(null, "algo"));
        String t = "Desenvolvedor Python com experiência em Django e APIs REST";
        assertTrue(AiMatcher.calculateTextSimilarity(t, t) > 90);
    }

    @Test
    void textFromSkills() {
        assertEquals("a b", AiMatcher.textFromSkills("[\"a\",\"b\"]"));
        assertEquals("a, b", AiMatcher.textFromSkills("a, b"));
    }
}
