package sva.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;
import sva.db.Model;
import sva.db.Model.Page;
import sva.db.Store;
import sva.matcher.AiMatcher;
import sva.matcher.AiMatcher.JobData;
import sva.matcher.AiMatcher.MatchResult;
import sva.matcher.AiMatcher.ResumeData;

class RulesTest {

    @Test
    void statusTransitionsAreOneWay() {
        assertTrue(ApplicationService.canTransition(Model.PENDING, Model.REVIEWED));
        assertTrue(ApplicationService.canTransition(Model.PENDING, Model.REJECTED));
        assertTrue(ApplicationService.canTransition(Model.REVIEWED, Model.ACCEPTED));
        assertTrue(ApplicationService.canTransition(Model.REVIEWED, Model.REJECTED));
        assertFalse(ApplicationService.canTransition(Model.PENDING, Model.ACCEPTED), "não pode pular a análise");
        assertFalse(ApplicationService.canTransition(Model.ACCEPTED, Model.REJECTED), "aprovado é final");
        assertFalse(ApplicationService.canTransition(Model.REJECTED, Model.REVIEWED), "recusado é final");
        assertFalse(ApplicationService.canTransition(Model.REVIEWED, Model.PENDING));
    }

    @Test
    void missingSkillsAreReportedIgnoringCase() {
        MatchResult r = AiMatcher.calculateCompatibility(
                new ResumeData("[\"java\",\"Docker\"]", null, null, "java docker"),
                new JobData("Dev", "Vaga", "[\"Java\",\"SQL\",\"Kubernetes\"]", null));
        List<String> missing = MatchService.missingSkills(r);
        assertEquals(List.of("SQL", "Kubernetes"), missing);
        assertTrue(r.breakdown().matchedSkills() >= 1);
    }

    @Test
    void likePatternEscapesWildcards() {
        assertEquals("%100\\%%", Store.likePattern("100%"));
        assertEquals("%a\\_b%", Store.likePattern("a_b"));
        assertEquals("%a\\\\b%", Store.likePattern("a\\b"));
        assertEquals("%%", Store.likePattern(""));
    }

    @Test
    void pageMath() {
        assertEquals(3, new Page<String>(List.of(), 25, 1, 10, "", "").pages());
        assertEquals(1, new Page<String>(List.of(), 0, 1, 10, "", "").pages());
        Page<String> p = new Page<>(List.of(), 25, 2, 10, "", "");
        assertTrue(p.hasPrev());
        assertTrue(p.hasNext());
        assertFalse(new Page<String>(List.of(), 25, 3, 10, "", "").hasNext());
    }
}
