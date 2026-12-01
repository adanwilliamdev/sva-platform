package sva.db;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Regressão: o SQL da listagem de vagas saía como "from jobswhere" (erro 500 em /jobs). */
class StoreSqlTest {

    @Test
    void jobSearchSqlHasSpaceBeforeWhere() {
        assertFalse(Store.searchSql().contains("jobswhere"));
        assertTrue(Store.searchSql().contains("from jobs where is_active"));
    }

    @Test
    void jobCountSqlHasSpaceBeforeWhere() {
        assertFalse(Store.countSql().contains("jobswhere"));
        assertTrue(Store.countSql().contains("from jobs where is_active"));
    }

    @Test
    void jobSqlPlaceholdersMatchBoundParameters() {
        // q, 4x LIKE, location, LIKE do local = 7; a busca ainda recebe limit e offset.
        assertTrue(count(Store.countSql()) == 7);
        assertTrue(count(Store.searchSql()) == 9);
    }

    private static int count(String sql) {
        int n = 0;
        for (char c : sql.toCharArray()) {
            if (c == '?') {
                n++;
            }
        }
        return n;
    }
}
