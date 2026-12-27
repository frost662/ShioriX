import type { MessageKey } from "#lib/i18n/index.svelte.ts";
import type { Settings } from "#lib/types/settings.ts";

export type TranslateServiceId = NonNullable<Settings["translateService"]>;

/** Services in the order they are shown. `needsKey` and `needsUrl` pick which extra field the settings show. */
export const TRANSLATE_SERVICES: { value: TranslateServiceId; label: string; desc: MessageKey; needsKey?: boolean; needsUrl?: boolean }[] = [
  { value: "bergamot", label: "Bergamot", desc: "reader.translate.svcBergamotDesc" },
  { value: "gtx", label: "Google", desc: "reader.translate.svcGtxDesc" },
  { value: "index", label: "Index-Translate", desc: "reader.translate.svcIndexDesc" },
  { value: "lingva", label: "Lingva", desc: "reader.translate.svcLingvaDesc", needsUrl: true },
  { value: "google", label: "Google Cloud", desc: "reader.translate.svcGoogleDesc", needsKey: true },
];

/** Languages offered as the translation target. Bergamot and the others use these codes as-is, except zh-CN which Bergamot reads as zh. */
export const TRANSLATE_TARGETS: { value: string; label: string }[] = [
  { value: "en", label: "English" },
  { value: "zh-CN", label: "简体中文" },
  { value: "es", label: "Español" },
  { value: "fr", label: "Français" },
  { value: "de", label: "Deutsch" },
  { value: "pt", label: "Português" },
  { value: "ru", label: "Русский" },
  { value: "vi", label: "Tiếng Việt" },
  { value: "id", label: "Bahasa Indonesia" },
];

export const TRANSLATE_SOURCES: { value: NonNullable<Settings["translateSource"]>; label: MessageKey }[] = [
  { value: "ja", label: "settings.reader.langJa" },
  { value: "zh", label: "settings.reader.langZh" },
  { value: "ko", label: "settings.reader.langKo" },
  { value: "en", label: "settings.reader.langLatin" },
];
