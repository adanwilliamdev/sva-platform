package sva.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FixesTest {

    @Test
    void salaryFloorUnderstandsCommonFormats() {
        assertEquals(8000, Salary.floor("R$ 8.000 - R$ 12.000"));
        assertEquals(8000, Salary.floor("R$ 8 mil"));
        assertEquals(8000, Salary.floor("8 a 12 mil"));
        assertEquals(10000, Salary.floor("10k"));
        assertEquals(8500, Salary.floor("R$ 8,5 mil"));
        assertEquals(8000, Salary.floor("R$ 8.000,50"));
        assertEquals(5000, Salary.floor("13º salário + R$ 5.000"));
        assertEquals(0, Salary.floor("A combinar"));
        assertEquals(0, Salary.floor(null));
        assertEquals(1_000_000_000_000L, Salary.floor("9".repeat(200)));
    }

    @Test
    void optionalJobFieldsRespectColumnLimit() {
        assertDoesNotThrow(() -> JobService.checkOptionalLengths("a".repeat(255), null));
        assertThrows(ApiException.class, () -> JobService.checkOptionalLengths("a".repeat(256), null));
        assertThrows(ApiException.class, () -> JobService.checkOptionalLengths(null, "a".repeat(256)));
    }

    @Test
    void longFileNamesAreShortenedKeepingExtension() {
        String name = ResumeService.shortName("pasta/" + "a".repeat(400) + ".pdf");
        assertEquals(255, name.length());
        assertTrue(name.endsWith(".pdf"));
    }
}
