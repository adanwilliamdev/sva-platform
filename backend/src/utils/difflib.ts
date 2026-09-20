/**
 * Port fiel de `difflib.SequenceMatcher(None, a, b).ratio()` do Python (sem "junk" e
 * sem autojunk, suficiente para nomes curtos de habilidades). Mantém a mesma regra de
 * desempate do original (bloco mais longo; em empate, o mais à esquerda em `a`, depois em `b`),
 * para o matching difuso dar exatamente os mesmos scores da versão Python.
 */

interface Match {
  a: number;
  b: number;
  size: number;
}

function findLongestMatch(
  a: string[],
  b2j: Map<string, number[]>,
  alo: number,
  ahi: number,
  blo: number,
  bhi: number,
): Match {
  let besti = alo;
  let bestj = blo;
  let bestsize = 0;
  let j2len = new Map<number, number>();

  for (let i = alo; i < ahi; i++) {
    const newj2len = new Map<number, number>();
    for (const j of b2j.get(a[i]!) ?? []) {
      if (j < blo) continue;
      if (j >= bhi) break;
      const k = (j2len.get(j - 1) ?? 0) + 1;
      newj2len.set(j, k);
      if (k > bestsize) {
        besti = i - k + 1;
        bestj = j - k + 1;
        bestsize = k;
      }
    }
    j2len = newj2len;
  }
  return { a: besti, b: bestj, size: bestsize };
}

function matchingBlocks(a: string[], b: string[]): Match[] {
  const b2j = new Map<string, number[]>();
  b.forEach((ch, j) => {
    const list = b2j.get(ch);
    if (list) list.push(j);
    else b2j.set(ch, [j]);
  });

  const blocks: Match[] = [];
  const queue: Array<[number, number, number, number]> = [[0, a.length, 0, b.length]];
  while (queue.length > 0) {
    const [alo, ahi, blo, bhi] = queue.pop()!;
    const m = findLongestMatch(a, b2j, alo, ahi, blo, bhi);
    if (m.size > 0) {
      blocks.push(m);
      if (alo < m.a && blo < m.b) queue.push([alo, m.a, blo, m.b]);
      if (m.a + m.size < ahi && m.b + m.size < bhi) queue.push([m.a + m.size, ahi, m.b + m.size, bhi]);
    }
  }
  return blocks;
}

/** 2 * M / T, onde M = caracteres casados e T = total de caracteres das duas strings. */
export function ratio(a: string, b: string): number {
  // Itera por code points, como o Python itera por caracteres.
  const aa = Array.from(a);
  const bb = Array.from(b);
  const total = aa.length + bb.length;
  if (total === 0) return 1;
  const matches = matchingBlocks(aa, bb).reduce((sum, m) => sum + m.size, 0);
  return (2 * matches) / total;
}
