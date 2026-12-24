import { settingsState, updateSettings } from "#lib/state/settings.svelte.ts";

/** Makes a tab the one the current section opens on, or clears it if it already is. */
export function toggleDefaultLibraryTab(id: string): void {
  const { contentTypeFilter, libraryDefaultTabs, defaultLibraryCategoryId } = settingsState.settings;
  const section = contentTypeFilter || "all";
  const next = { ...libraryDefaultTabs };
  const current = next[section] ?? defaultLibraryCategoryId;
  if (current === id) delete next[section];
  else next[section] = id;
  // The older single default would keep coming back after being switched off.
  updateSettings(current === id && defaultLibraryCategoryId === id
    ? { libraryDefaultTabs: next, defaultLibraryCategoryId: null }
    : { libraryDefaultTabs: next });
}
