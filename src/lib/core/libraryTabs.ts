/** The order of the library's tabs and which one it opens on. */

export const BUILTIN_TAB_IDS = ["library", "downloaded"];

/** Tabs in the saved order. Folders that were never placed go before Downloaded, so it doesn't end up ahead of them. */
export function orderTabs(pinned: readonly string[], folderIds: readonly string[]): string[] {
  const known = new Set([...BUILTIN_TAB_IDS, ...folderIds]);
  const ordered = [...new Set(pinned.filter(id => known.has(id)))];
  const placed = new Set(ordered);
  if (!placed.has("library")) ordered.unshift("library");
  if (!placed.has("downloaded")) ordered.push("downloaded");
  const at = ordered.indexOf("downloaded");
  ordered.splice(at, 0, ...folderIds.filter(id => !placed.has(id)));
  return ordered;
}

/** The section's chosen tab, else the older single default folder, else whatever is first on screen. */
export function openingTab(
  visible: readonly string[],
  defaults: Record<string, string> | undefined,
  section: string,
  legacy: string | null | undefined,
): string {
  for (const id of [defaults?.[section], legacy]) if (id && visible.includes(id)) return id;
  return visible[0] ?? "library";
}
