/** Metindeki bir kelimenin başlangıç ve bitiş konumu. */
export type WordRange = { start: number; end: number };

/**
 * Sesin verilen anında (0-1) okunan kelime. Kelime zamanlaması olmadığı için web'deki gibi kelime
 * uzunluğu ve noktalamadaki duraklamaya göre tahmin edilir.
 */
export function wordAt(text: string, ratio: number): WordRange | null {
  const words: (WordRange & { until: number })[] = [];
  let total = 0;
  for (const match of text.matchAll(/\S+/g)) {
    const word = match[0];
    const pause = /[.!?…]["”']?$/.test(word) ? 6 : /[,;:]$/.test(word) ? 3 : 0;
    total += word.length + 1 + pause;
    words.push({
      start: match.index,
      end: match.index + word.length,
      until: total,
    });
  }
  const now = words.find(w => w.until > ratio * total);
  return now ? { start: now.start, end: now.end } : null;
}
