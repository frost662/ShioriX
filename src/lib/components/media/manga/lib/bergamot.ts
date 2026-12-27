// Mozilla's Bergamot (MPL-2.0): offline neural translation that runs in a web worker inside the app.
// The package lives in static/bergamot (copied by scripts/copy-bergamot.mjs) and is loaded at runtime, so Vite
// never bundles it. Model files are downloaded through the Rust side (bergamot_fetch) to avoid the webview's
// cross-site limits, then checked against their SHA-256 and cached on disk.
import { invoke } from "@tauri-apps/api/core";

const REGISTRY_URL = "https://bergamot.s3.amazonaws.com/models/index.json";

interface BergamotTranslator {
  translate(request: { from: string; to: string; text: string; html: boolean }): Promise<{ target: { text: string } }>;
}

interface BergamotBackingBase {
  fetch(url: string, checksum?: string): Promise<ArrayBuffer>;
  loadModelRegistery(): Promise<unknown>;
}

interface BergamotModule {
  LatencyOptimisedTranslator: new (options: Record<string, unknown>, backing: BergamotBackingBase) => BergamotTranslator;
  TranslatorBacking: new (options: Record<string, unknown>) => BergamotBackingBase;
}

let translatorPromise: Promise<BergamotTranslator> | null = null;

function base64ToBuffer(base64: string): ArrayBuffer {
  const binary = atob(base64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes.buffer;
}

async function downloadText(url: string): Promise<string> {
  const base64 = await invoke<string>("bergamot_fetch", { url, sha256: null });
  return new TextDecoder().decode(base64ToBuffer(base64));
}

function createTranslator(): Promise<BergamotTranslator> {
  translatorPromise ??= (async () => {
    // A variable keeps Vite and the type checker from resolving this path: it is served as a plain static file.
    const path = "/bergamot/translator.js";
    const mod = (await import(/* @vite-ignore */ path)) as BergamotModule;

    class TauriBacking extends mod.TranslatorBacking {
      // Every model file arrives through Rust, which verifies the checksum before handing it over.
      async fetch(url: string, checksum?: string): Promise<ArrayBuffer> {
        const base64 = await invoke<string>("bergamot_fetch", { url, sha256: checksum ?? null });
        return base64ToBuffer(base64);
      }

      // The package's own registry loader uses the webview's fetch, so it's replaced with the same mapping.
      async loadModelRegistery(): Promise<unknown> {
        const registry = JSON.parse(await downloadText(REGISTRY_URL)) as Record<string, Record<string, unknown>>;
        return Object.entries(registry).map(([key, files]) => ({ from: key.slice(0, 2), to: key.slice(2, 4), files }));
      }
    }

    return new mod.LatencyOptimisedTranslator({ registryUrl: REGISTRY_URL }, new TauriBacking({ registryUrl: REGISTRY_URL }));
  })();
  translatorPromise.catch(() => { translatorPromise = null; });
  return translatorPromise;
}

/** Bergamot uses two-letter codes; "zh-CN" becomes "zh". */
function toBergamotLanguage(code: string): string {
  return code.split("-")[0].toLowerCase();
}

/** Translates each text, in order. Works offline once a language pair's model has been downloaded once. */
export async function translateWithBergamot(texts: string[], source: string, target: string): Promise<string[]> {
  const translator = await createTranslator();
  const from = toBergamotLanguage(source);
  const to = toBergamotLanguage(target);
  const out: string[] = [];
  for (const text of texts) {
    try {
      const response = await translator.translate({ from, to, text, html: false });
      out.push(response.target.text);
    } catch (e) {
      const message = e instanceof Error ? e.message : String(e);
      throw new Error(`Bergamot couldn't translate ${from} to ${to}: ${message}`);
    }
  }
  return out;
}
