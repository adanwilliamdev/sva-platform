import { describe, expect, it } from 'vitest';

import { linesToJsonList, parseList, scoreTone, toJsonList } from '@/lib/format';

describe('parseList', () => {
  it('lê lista JSON', () => expect(parseList('["Python","SQL"]')).toEqual(['Python', 'SQL']));
  it('cai para CSV quando não é JSON', () => expect(parseList('Python, SQL , ')).toEqual(['Python', 'SQL']));
  it('aceita string JSON simples', () => expect(parseList('"Python"')).toEqual(['Python']));
  it('vazio/nulo → lista vazia', () => {
    expect(parseList(null)).toEqual([]);
    expect(parseList('')).toEqual([]);
    expect(parseList('42')).toEqual([]);
  });
});

describe('conversões para o formato da API', () => {
  it('toJsonList: CSV → JSON', () => expect(toJsonList('Python, React ,')).toBe('["Python","React"]'));
  it('toJsonList: vazio → undefined', () => expect(toJsonList('  ,  ')).toBeUndefined());
  it('linesToJsonList: uma linha por item', () => expect(linesToJsonList('a\n\n b \n')).toBe('["a","b"]'));
  it('linesToJsonList: vazio → undefined', () => expect(linesToJsonList('\n \n')).toBeUndefined());
});

describe('scoreTone', () => {
  it.each([
    [100, 'success'],
    [70, 'success'],
    [69.9, 'warning'],
    [40, 'warning'],
    [39.9, 'danger'],
    [0, 'danger'],
    [null, 'danger'],
  ] as const)('%s → %s', (score, tone) => expect(scoreTone(score)).toBe(tone));
});
