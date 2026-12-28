import { getBlobUrl } from "#lib/core/cache/imageCache.ts";
// Translated copies of manga pages. A page is read (Windows OCR), translated, and its text is drawn over the
// original on a canvas. The copy is then used as the page's image, so zoom, page turns and layouts work unchanged.

import { invoke } from "@tauri-apps/api/core";
import { settingsState } from "#lib/state/settings.svelte.ts";
import type { Settings } from "#lib/types/settings.ts";
import { resolveUrl } from "#lib/core/cache/pageCache.ts";
import { translateWithBergamot } from "./bergamot.ts";
import { clusterLines, readingOrder, bubbleBox, fitText, looksLikeText, type Box, type OcrLine } from "./translateLayout.ts";

/** The last translation problem, shown in the reader panel. Empty when the last page worked. */
export const translateState = $state({ error: "" });

interface OcrPage { width: number; height: number; lines: OcrLine[] }

const OCR_LANGUAGE: Record<NonNullable<Settings["translateSource"]>, string> = {
  ja: "ja", zh: "zh-Hans-CN", ko: "ko", en: "en-US",
};
const DEFAULT_LINGVA = "https://lingva.ml";
const CACHE_LIMIT = 60;

const cache = new Map<string, Promise<string>>();

/** Like resolveUrl, but returns the translated copy when translation is on. Any failure falls back to the original page. */
export async function resolvePageUrl(url: string, useBlob: boolean, priority = 0): Promise<string> {
  const s = settingsState.settings;
  if (!s.translateEnabled) return resolveUrl(url, useBlob, priority);
  try {
    // Read the page through the app's own image loader. A plain fetch of the page address is blocked by the webview ("Failed to fetch").
    const source = await getBlobUrl(url, priority);
    const translated = await translatedPage(source, s);
    translateState.error = "";
    return translated;
  } catch (e) {
    translateState.error = typeof e === "string" ? e : e instanceof Error ? e.message : "Translation failed";
    console.warn("[translate]", e);
    return resolveUrl(url, useBlob, priority);
  }
}

function settingsKey(s: Settings): string {
  return [s.translateService ?? "lingva", s.translateSource ?? "ja", s.translateTarget ?? "en", s.translateLingvaUrl ?? "", s.translateGoogleKey ?? ""].join("|");
}

function translatedPage(src: string, s: Settings): Promise<string> {
  const key = `${src}|${settingsKey(s)}`;
  const hit = cache.get(key);
  if (hit) return hit;
  const pending = translatePage(src, s).catch((e) => {
    cache.delete(key);
    throw e;
  });
  cache.set(key, pending);
  if (cache.size > CACHE_LIMIT) {
    const [oldKey, oldPromise] = cache.entries().next().value as [string, Promise<string>];
    cache.delete(oldKey);
    oldPromise.then((u) => { if (u.startsWith("blob:")) URL.revokeObjectURL(u); }, () => {});
  }
  return pending;
}

async function translatePage(src: string, s: Settings): Promise<string> {
  const blob = await (await fetch(src)).blob();

  const source = s.translateSource ?? "ja";
  const page = await invoke<OcrPage>("ocr_page", { dataB64: await toBase64(blob), lang: OCR_LANGUAGE[source] });

  // OCR noise is dropped here, so it is neither translated nor drawn.
  const clusters = clusterLines(page.lines).filter((c) => looksLikeText(readingOrder(c)));
  if (clusters.length === 0) return src;
  const texts = clusters.map(readingOrder);
  const translated = await translateBubbles(texts, s);

  const image = await createImageBitmap(blob);
  const canvas = document.createElement("canvas");
  canvas.width = image.width;
  canvas.height = image.height;
  const ctx = canvas.getContext("2d");
  if (!ctx) throw new Error("The page couldn't be drawn");
  ctx.drawImage(image, 0, 0);
  clusters.forEach((cluster, i) => {
    const text = translated[i];
    if (!text || text === texts[i]) return;
    drawTranslation(ctx, bubbleBox(cluster, image.width), text);
  });
  image.close();

  const out = await new Promise<Blob>((resolve, reject) =>
    canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("The page couldn't be saved"))), "image/jpeg", 0.92),
  );
  return URL.createObjectURL(out);
}

/** Translates bubble texts with the service chosen in settings. Returns one translation per text, in order. */
export async function translateBubbles(texts: string[], s: Settings): Promise<string[]> {
  const source = s.translateSource ?? "ja";
  const target = s.translateTarget ?? "en";
  if (s.translateService === "bergamot") return translateWithBergamot(texts, source, target);
  return invoke<string[]>("translate_texts", {
    req: {
      service: s.translateService ?? "lingva",
      texts,
      source,
      target,
      googleKey: s.translateGoogleKey ?? "",
      lingvaUrl: s.translateLingvaUrl?.trim() || DEFAULT_LINGVA,
    },
  });
}

function drawTranslation(ctx: CanvasRenderingContext2D, box: Box, text: string) {
  const pad = 4;
  const font = (px: number) => `${px}px "Segoe UI", sans-serif`;
  ctx.fillStyle = "rgba(255, 255, 255, 0.92)";
  ctx.fillRect(box.x, box.y, box.w, box.h);

  const { px, lines } = fitText(text, box.w - 2 * pad, box.h - 2 * pad, (line, size) => {
    ctx.font = font(size);
    return ctx.measureText(line).width;
  });
  ctx.font = font(px);
  ctx.fillStyle = "#111";
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  const lineHeight = px * 1.2;
  const first = box.y + box.h / 2 - (lines.length * lineHeight) / 2 + lineHeight / 2;
  lines.forEach((line, n) => ctx.fillText(line, box.x + box.w / 2, first + n * lineHeight));
}

export async function toBase64(blob: Blob): Promise<string> {
  const bytes = new Uint8Array(await blob.arrayBuffer());
  let binary = "";
  for (let i = 0; i < bytes.length; i += 0x8000) {
    binary += String.fromCharCode(...bytes.subarray(i, i + 0x8000));
  }
  return btoa(binary);
}
