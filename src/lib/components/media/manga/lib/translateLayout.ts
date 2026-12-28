// Turns the text boxes found on a page into translation areas. Pure functions, so they can be tested without a browser.

export interface OcrLine { x: number; y: number; w: number; h: number; text: string }
export interface Box { x: number; y: number; w: number; h: number }

/**
 * Groups boxes that sit close together, so one speech bubble's columns or lines form one cluster.
 * A box joins another when the other is within about one character height of it.
 */
export function clusterLines(lines: OcrLine[]): OcrLine[][] {
  const parent = lines.map((_, i) => i);
  const find = (i: number): number => {
    while (parent[i] !== i) {
      parent[i] = parent[parent[i]];
      i = parent[i];
    }
    return i;
  };
  for (let i = 0; i < lines.length; i++) {
    for (let j = i + 1; j < lines.length; j++) {
      const a = lines[i], b = lines[j];
      const reach = (Math.min(a.w, a.h) + Math.min(b.w, b.h)) / 2;
      const touches =
        a.x - reach <= b.x + b.w && b.x <= a.x + a.w + reach &&
        a.y - reach <= b.y + b.h && b.y <= a.y + a.h + reach;
      if (touches) parent[find(i)] = find(j);
    }
  }
  const groups = new Map<number, OcrLine[]>();
  lines.forEach((line, i) => {
    const root = find(i);
    groups.set(root, [...(groups.get(root) ?? []), line]);
  });
  return [...groups.values()];
}

/** Vertical text reads right to left, column by column; horizontal text reads top to bottom. */
export function readingOrder(cluster: OcrLine[]): string {
  const vertical = cluster.filter((l) => l.h > l.w).length * 2 > cluster.length;
  const ordered = [...cluster].sort((a, b) =>
    vertical
      ? (b.x + b.w / 2) - (a.x + a.w / 2) || a.y - b.y
      : a.y - b.y || a.x - b.x,
  );
  return ordered.map((l) => l.text).join(" ");
}

/**
 * The area a translation is drawn in. Tall, narrow columns are widened so the translation
 * runs horizontally, word by word, instead of one letter per line.
 */
export function bubbleBox(cluster: OcrLine[], pageWidth: number): Box {
  const left = Math.min(...cluster.map((l) => l.x));
  const top = Math.min(...cluster.map((l) => l.y));
  const right = Math.max(...cluster.map((l) => l.x + l.w));
  const bottom = Math.max(...cluster.map((l) => l.y + l.h));
  const union: Box = { x: left, y: top, w: right - left, h: bottom - top };
  if (union.h <= 1.6 * union.w) return union;
  const wanted = Math.min(pageWidth, Math.max(union.w * 2, Math.min(union.h * 0.8, pageWidth * 0.6)));
  const x = Math.min(Math.max(0, union.x + union.w / 2 - wanted / 2), Math.max(0, pageWidth - wanted));
  return { x, y: union.y, w: wanted, h: union.h };
}

/** Splits text into lines that fit `maxW`, breaking between words and inside a word only when it is too long. */
export function wrapText(text: string, maxW: number, width: (s: string) => number): string[] {
  const out: string[] = [];
  let current = "";
  for (const word of text.split(/\s+/).filter(Boolean)) {
    if (width(word) > maxW) {
      if (current) { out.push(current); current = ""; }
      let buf = "";
      for (const ch of [...word]) {
        if (buf && width(buf + ch) > maxW) { out.push(buf); buf = ch; } else buf += ch;
      }
      current = buf;
      continue;
    }
    const candidate = current ? `${current} ${word}` : word;
    if (width(candidate) <= maxW) current = candidate;
    else { out.push(current); current = word; }
  }
  if (current) out.push(current);
  return out;
}

/**
 * The largest font size, in pixels, at which the wrapped text fits the box.
 * `measure(line, px)` returns the width of `line` at `px`.
 */
export function fitText(
  text: string,
  maxW: number,
  maxH: number,
  measure: (line: string, px: number) => number,
  maxPx = 40,
  minPx = 9,
): { px: number; lines: string[] } {
  for (let px = maxPx; px >= minPx; px--) {
    const lines = wrapText(text, maxW, (s) => measure(s, px));
    if (lines.length * px * 1.2 <= maxH) return { px, lines };
  }
  return { px: minPx, lines: wrapText(text, maxW, (s) => measure(s, minPx)) };
}

/**
 * Tells real text from OCR noise, with the same rules as the Android app. Drops text that is mostly symbols or digits,
 * one character repeated, or Latin letters with no word containing a vowel. Loose on purpose: only clear noise is dropped.
 */
export function looksLikeText(text: string): boolean {
  const chars = [...text.replace(/\s+/g, "")];
  if (chars.length < 2) return false;
  const isLetter = (c: string) => /\p{L}/u.test(c);
  if (chars.filter(isLetter).length < chars.length * 0.6) return false;
  const counts = new Map<string, number>();
  for (const c of chars) counts.set(c, (counts.get(c) ?? 0) + 1);
  if (chars.length >= 4 && Math.max(...counts.values()) >= chars.length * 0.75) return false;
  if (chars.every((c) => (c.codePointAt(0) ?? 0) < 0x250)) {
    const hasWord = text.split(/\s+/).filter(Boolean).some((w) => {
      const letters = [...w];
      return letters.filter(isLetter).length >= 2 && letters.some((c) => "aeiouy".includes(c.toLowerCase()));
    });
    if (!hasWord) return false;
  }
  return true;
}
