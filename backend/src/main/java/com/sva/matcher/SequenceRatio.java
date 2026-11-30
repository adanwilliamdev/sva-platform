package com.sva.matcher;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Porte de {@code difflib.SequenceMatcher(None, a, b, autojunk=False).ratio()}.
 *
 * <p>Trabalha em code points (como o Python trabalha em caracteres Unicode). Sem heurística de
 * "junk", o resultado depende apenas da soma dos tamanhos dos blocos coincidentes.
 */
final class SequenceRatio {

    private SequenceRatio() {
    }

    static double ratio(String a, String b) {
        int[] x = a.codePoints().toArray();
        int[] y = b.codePoints().toArray();
        int total = x.length + y.length;
        if (total == 0) {
            return 1.0;
        }
        return 2.0 * matches(x, y) / total;
    }

    private static int matches(int[] a, int[] b) {
        Map<Integer, List<Integer>> b2j = new HashMap<>();
        for (int j = 0; j < b.length; j++) {
            b2j.computeIfAbsent(b[j], k -> new ArrayList<>()).add(j);
        }

        int matched = 0;
        Deque<int[]> queue = new ArrayDeque<>();
        queue.push(new int[] {0, a.length, 0, b.length});
        while (!queue.isEmpty()) {
            int[] r = queue.pop();
            int alo = r[0];
            int ahi = r[1];
            int blo = r[2];
            int bhi = r[3];
            int[] best = longestMatch(a, b2j, alo, ahi, blo, bhi);
            int i = best[0];
            int j = best[1];
            int k = best[2];
            if (k > 0) {
                matched += k;
                if (alo < i && blo < j) {
                    queue.push(new int[] {alo, i, blo, j});
                }
                if (i + k < ahi && j + k < bhi) {
                    queue.push(new int[] {i + k, ahi, j + k, bhi});
                }
            }
        }
        return matched;
    }

    /** Maior bloco comum em a[alo:ahi] x b[blo:bhi]; em empate vence o que começa antes em a, depois em b. */
    private static int[] longestMatch(int[] a, Map<Integer, List<Integer>> b2j, int alo, int ahi, int blo, int bhi) {
        int besti = alo;
        int bestj = blo;
        int bestsize = 0;
        Map<Integer, Integer> j2len = new HashMap<>();
        for (int i = alo; i < ahi; i++) {
            Map<Integer, Integer> newj2len = new HashMap<>();
            List<Integer> positions = b2j.get(a[i]);
            if (positions != null) {
                for (int j : positions) {
                    if (j < blo) {
                        continue;
                    }
                    if (j >= bhi) {
                        break;
                    }
                    int k = j2len.getOrDefault(j - 1, 0) + 1;
                    newj2len.put(j, k);
                    if (k > bestsize) {
                        besti = i - k + 1;
                        bestj = j - k + 1;
                        bestsize = k;
                    }
                }
            }
            j2len = newj2len;
        }
        return new int[] {besti, bestj, bestsize};
    }
}
