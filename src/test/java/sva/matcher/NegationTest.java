package sva.matcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;
import sva.matcher.AiMatcher.JobData;
import sva.matcher.AiMatcher.ResumeData;

class NegationTest {
    private static final JobData JOB = new JobData("Backend", "APIs", "[\"Java\",\"Docker\",\"Python\"]", null);

    private static List<String> matched(String text) {
        return AiMatcher.calculateCompatibility(new ResumeData(null, null, null, text), JOB)
                .breakdown().matchedSkillNames();
    }

    @Test
    void negatedSkillsDoNotCount() {
        assertEquals(List.of(), matched("Não tenho experiência com Java, Docker nem Python."));
        assertEquals(List.of(), matched("Nunca usei Java. Sem conhecimento em Docker; desconheço Python"));
        assertEquals(List.of(), matched("Não conheço Java,\nDocker nem\nPython"));
    }

    @Test
    void affirmationsAfterNegationStillCount() {
        assertEquals(List.of("Python"), matched("Não conheço Java, mas domino Python."));
        assertEquals(List.of("Docker", "Python"), matched("Nunca usei Java, tenho experiência com Docker e Python"));
        assertEquals(List.of("Python"), matched("Sem experiência com Java e trabalho com Python"));
        assertEquals(List.of("Java"), matched("Sem conhecimento em Docker\nDesenvolvedor Java"));
    }

    @Test
    void unrelatedNegationsAreKept() {
        assertEquals(List.of("Java"), matched("Não tenho dificuldade com Java"));
    }
}
