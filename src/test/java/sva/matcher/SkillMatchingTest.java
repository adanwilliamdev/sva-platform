package sva.matcher;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class SkillMatchingTest {

    private static boolean same(String a, String b) {
        return AiMatcher.skillsSimilar(a, b) >= AiMatcher.FUZZY_MATCH_THRESHOLD;
    }

    private static List<String> found(String text, String... jobSkills) {
        return AiMatcher.calculateSkillMatch(List.of(), text, List.of(jobSkills)).matched();
    }

    @Test
    void pieceOfAnotherWordDoesNotMatch() {
        String[][] pairs = {{"Java", "JavaScript"}, {"R", "React"}, {"C", "CSS"}, {"SQL", "NoSQL"},
                {"Go", "Django"}, {"SQL", "MySQL"}, {"SQL", "PostgreSQL"}, {"React", "Preact"}, {"C", "C#"}};
        for (String[] p : pairs) {
            assertEquals(false, same(p[0], p[1]), p[0] + " x " + p[1]);
            assertEquals(false, same(p[1], p[0]), p[1] + " x " + p[0]);
            assertEquals(List.of(), found("Experiência com " + p[1] + ".", p[0]), p[0] + " no texto " + p[1]);
        }
    }

    @Test
    void wholeWordsSynonymsAndTyposMatch() {
        String[][] pairs = {{"Spring", "Spring Boot"}, {"JS", "JavaScript"}, {"K8s", "Kubernetes"},
                {"Postgres", "PostgreSQL"}, {"ReactJS", "React"}, {"Golang", "Go"}, {"SpringBoot", "Spring"},
                {"Pyhton", "Python"}, {"Kubernets", "Kubernetes"}};
        for (String[] p : pairs) {
            assertEquals(true, same(p[0], p[1]), p[0] + " x " + p[1]);
        }
    }

    @Test
    void skillsAreFoundInResumeText() {
        String text = "Desenvolvedor com JS, K8s, C++ e Spring\nBoot. APIs em Node.js, .NET e CI/CD.";
        String[] wanted = {"JavaScript", "Kubernetes", "C++", "Spring Boot", "Node.js", ".NET", "CI/CD"};
        assertEquals(List.of(wanted), found(text, wanted));
        assertEquals(List.of(), found("Java, Spring. Boot camp", "Spring Boot"));
    }

    @Test
    void shortNamesNeedContext() {
        assertEquals(List.of(), found("Pretensão: R$ 4.000. João R. Silva, CNH categoria C. Ready to go.", "R", "C", "Go"));
        assertEquals(List.of("R", "C", "Go"), found("Linguagens: R, C e Go.", "R", "C", "Go"));
    }
}
