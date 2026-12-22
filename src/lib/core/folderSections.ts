import type { ContentType } from '#lib/server-adapters/types.ts'

type Typed = { contentTypes?: ContentType[] | null }
type Member = { contentType?: string | null }

// Whether a folder has a tab in one section (manga, novels or anime).
export function folderInSection(folder: Typed, members: Member[], section: ContentType, separate: boolean): boolean {
  const types = folder.contentTypes ?? []
  if (types.length) return types.includes(section)
  // Unassigned: kept apart, it belongs where its titles are; otherwise it shows everywhere.
  return !separate || members.some(m => m.contentType === section)
}

// Whether a title of this type can be put in the folder. An empty unassigned folder takes anything.
export function folderAccepts(folder: Typed, members: Member[], type: string | null | undefined, separate: boolean): boolean {
  if (!separate || !type) return true
  const types = folder.contentTypes ?? []
  if (types.length) return (types as string[]).includes(type)
  return !members.length || members.some(m => m.contentType === type)
}
