// Reads manga pages aloud on Windows. A page is read (Windows OCR), noise is dropped, the text is translated when
// translation is on, and the system's voices speak each bubble in reading order.

import { invoke } from "@tauri-apps/api/core";
import { getBlobUrl } from "#lib/core/cache/imageCache.ts";
import type { Settings } from "#lib/types/settings.ts";
import { clusterLines, readingOrder, looksLikeText, type OcrLine } from "./translateLayout.ts";
import { translateBubbles, toBase64 } from "./translatePage.svelte.ts";

export const READ_ALOUD_SPEEDS = [0.75, 1, 1.25, 1.5, 2];

const OCR_LANGUAGE: Record<NonNullable<Settings["translateSource"]>, string> = {
  ja: "ja", zh: "zh-Hans-CN", ko: "ko", en: "en-US",
};
const SPEECH_LOCALE: Record<string, string> = {
  ja: "ja-JP", zh: "zh-CN", "zh-CN": "zh-CN", ko: "ko-KR", en: "en-US", es: "es-ES", fr: "fr-FR",
  de: "de-DE", pt: "pt-BR", ru: "ru-RU", vi: "vi-VN", id: "id-ID",
};
const CACHE_LIMIT = 60;

interface OcrPage { width: number; height: number; lines: OcrLine[] }

/** Generation counter: starting a new read, or stopping, makes the one running stop after its current bubble. */
let generation = 0;
const textCache = new Map<string, Promise<string[]>>();

/** The language being read: the translation's when translation is on, else English. */
export function readingCode(s: Settings): string {
  return s.translateEnabled ? (s.translateTarget ?? "en") : "en";
}

function primary(code: string): string {
  return code.split("-")[0].toLowerCase();
}

function localeFor(code: string): string {
  return SPEECH_LOCALE[code] ?? code;
}

/** The bubble texts of a page, in reading order, translated when translation is on. Cached per page and settings. */
export function pageTexts(url: string, s: Settings): Promise<string[]> {
  const key = [url, s.translateEnabled ? "t" : "o", s.translateService, s.translateSource, s.translateTarget, s.translateLingvaUrl, s.translateGoogleKey].join("|");
  const hit = textCache.get(key);
  if (hit) return hit;
  const pending = readPageTexts(url, s).catch((e) => {
    textCache.delete(key);
    throw e;
  });
  textCache.set(key, pending);
  if (textCache.size > CACHE_LIMIT) {
    const oldest = textCache.keys().next().value;
    if (oldest !== undefined) textCache.delete(oldest);
  }
  return pending;
}

async function readPageTexts(url: string, s: Settings): Promise<string[]> {
  const src = await getBlobUrl(url, 0);
  const blob = await (await fetch(src)).blob();
  // Without translation the page is read as English. With translation, the page language is the translation's source.
  const source = s.translateEnabled ? (s.translateSource ?? "ja") : "en";
  const page = await invoke<OcrPage>("ocr_page", { dataB64: await toBase64(blob), lang: OCR_LANGUAGE[source] });
  const texts = clusterLines(page.lines).map((c) => readingOrder(c)).filter(looksLikeText);
  if (texts.length === 0 || !s.translateEnabled) return texts;
  return translateBubbles(texts, s);
}

/** The voices installed for a language (matched on its first part, so "ja" finds "ja-JP"). Waits briefly for the list to load. */
export async function voicesFor(code: string): Promise<SpeechSynthesisVoice[]> {
  if (!("speechSynthesis" in window)) return [];
  const all = await loadVoices();
  const want = primary(localeFor(code));
  return all.filter((v) => primary(v.lang) === want).sort((a, b) => a.name.localeCompare(b.name));
}

function loadVoices(): Promise<SpeechSynthesisVoice[]> {
  const now = speechSynthesis.getVoices();
  if (now.length) return Promise.resolve(now);
  return new Promise((resolve) => {
    const done = () => {
      speechSynthesis.removeEventListener("voiceschanged", done);
      resolve(speechSynthesis.getVoices());
    };
    speechSynthesis.addEventListener("voiceschanged", done);
    setTimeout(done, 2000);
  });
}

export type SpeakResult = "done" | "stopped" | "no-voice" | "unsupported";

/**
 * Speaks each text in turn with the chosen voice and speed. Resolves when all are said, or as soon as stopSpeech() or
 * a newer call takes over. "no-voice" means the system has no voice for the language.
 */
export async function speakBubbles(texts: string[], s: Settings): Promise<SpeakResult> {
  if (!("speechSynthesis" in window)) return "unsupported";
  const mine = ++generation;
  const code = readingCode(s);
  const voices = await voicesFor(code);
  if (voices.length === 0) return "no-voice";
  const saved = s.readAloudVoices?.[primary(code)];
  const voice = voices.find((v) => v.name === saved);

  for (const text of texts) {
    if (mine !== generation) return "stopped";
    await new Promise<void>((resolve) => {
      const u = new SpeechSynthesisUtterance(text);
      u.lang = localeFor(code);
      u.rate = s.readAloudRate ?? 1;
      if (voice) u.voice = voice;
      u.onend = () => resolve();
      u.onerror = () => resolve();
      // Some engines never report the end. Don't let one bubble hold up the page forever.
      setTimeout(() => resolve(), 30_000 + text.length * 300);
      speechSynthesis.speak(u);
    });
  }
  return mine === generation ? "done" : "stopped";
}

/** Stops speech straight away. A read that is waiting to continue will see it and end. */
export function stopSpeech() {
  generation++;
  if ("speechSynthesis" in window) speechSynthesis.cancel();
}

/** A short sample in the chosen language, so the reader can hear a voice before using it. */
export function previewVoice(s: Settings): Promise<SpeakResult> {
  const sample = primary(readingCode(s)) === "ja"
    ? "こんにちは。この声で読み上げます。"
    : "Hello. This is how this voice reads the page.";
  return speakBubbles([sample], s);
}
