/** Decides what the Auto layout shows: one page at a time for manga, a long strip for manhwa, manhua and webtoons. */

const STRIP_TAGS = /manhwa|manhua|webtoon|web ?comic|long[ -]?strip/i;
const STRIP_SOURCES = /webtoon|manhwa|manhua|toons?\b/i;

/** Width over height below this is a strip slice, not a printed page (manga pages sit around 0.7). */
const TALL_ASPECT = 0.45;

export interface SeriesHints {
  genre?:      string[] | null;
  genres?:     string[] | null;
  tags?:       string[] | null;
  sourceName?: string | null;
  source?:     { name?: string; displayName?: string } | null;
}

export const LAYOUT_CHOICES = ["auto", "single", "double", "strip"] as const;
export type LayoutChoice = typeof LAYOUT_CHOICES[number];

export function layoutChoice(pageStyle: string | undefined, doublePage: boolean | undefined): LayoutChoice {
  if (pageStyle === "paged") return doublePage ? "double" : "single";
  return pageStyle === "strip" ? "strip" : "auto";
}

export function layoutPatch(choice: LayoutChoice): { pageStyle: "auto" | "paged" | "strip"; doublePage?: boolean } {
  if (choice === "single") return { pageStyle: "paged", doublePage: false };
  if (choice === "double") return { pageStyle: "paged", doublePage: true };
  return { pageStyle: choice };
}

export function medianAspect(aspects: number[]): number | undefined {
  if (!aspects.length) return undefined;
  const sorted = [...aspects].sort((a, b) => a - b);
  return sorted[Math.floor(sorted.length / 2)];
}

export function prefersLongStrip(series: SeriesHints | null | undefined, pageAspect?: number): boolean {
  const labels = [...(series?.genre ?? []), ...(series?.genres ?? []), ...(series?.tags ?? [])];
  if (labels.some(label => STRIP_TAGS.test(label))) return true;
  // Sources often label nothing, or call everything "Manga", so the page shape outranks that word.
  if (pageAspect !== undefined && pageAspect < TALL_ASPECT) return true;
  if (labels.some(label => label.trim().toLowerCase() === "manga")) return false;
  const source = [series?.sourceName, series?.source?.name, series?.source?.displayName].join(" ");
  return STRIP_SOURCES.test(source);
}
