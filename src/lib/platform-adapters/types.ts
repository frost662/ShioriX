export type PlatformFeature =
  | 'biometric-auth'
  | 'native-window'
  | 'filesystem'
  | 'app-updates'

export type Platform = 'tauri' | 'web'

export interface StorageInfo {
  manga_bytes: number
  total_bytes: number
  free_bytes:  number
  path:        string
}

export interface AppUpdate {
  version: string
  notes:   string
  url:     string
}

export interface UpdateProgress {
  downloaded: number
  total:      number
}

export interface PlatformAdapter {
  readonly platform: Platform

  init():    Promise<void>
  destroy(): Promise<void>
  isSupported(feature: PlatformFeature): boolean

  loadStore(key: string):                  Promise<unknown>
  saveStore(key: string, value: unknown):  Promise<void>

  storeCredential(key: string, value: string): Promise<void>
  getCredential(key: string):                  Promise<string | null>
  authenticateBiometric():                     Promise<boolean>

  readFile(path: string):                  Promise<Uint8Array>
  writeFile(path: string, data: Uint8Array): Promise<void>
  pickFolder():                            Promise<string | null>
  pickFile(extensions?: string[]):         Promise<string | null>
  importMihonBackupFile():                 Promise<Uint8Array | null>
  pickExtensionFile():                     Promise<{ name: string; bytes: Uint8Array } | null>
  saveAppBackup(name: string, bytes: Uint8Array): Promise<boolean>
  saveImage(name: string, bytes: Uint8Array):     Promise<boolean>
  autoBackup(bytes: Uint8Array):           Promise<void>
  openAppBackup():                         Promise<Uint8Array | null>
  pickImportPaths(directory: boolean):     Promise<string[]>
  checkPathExists(path: string):           Promise<boolean>
  createDirectory(path: string):           Promise<void>
  openPath(path: string):                  Promise<void>
  getDefaultDownloadsPath():               Promise<string>
  getStorageInfo(downloadsPath: string):   Promise<StorageInfo>
  getAutoBackupDir():                      Promise<string>
  listSystemFonts():                       Promise<string[]>

  fetchImage(url: string, headers: Record<string, string>): Promise<Blob>

  setTitle(title: string): Promise<void>
  minimize():              Promise<void>
  maximize():              Promise<void>
  close():                 Promise<void>
  toggleFullscreen():      Promise<void>
  // Called with the current state at once, then on every change.
  onFullscreenChange(cb: (fullscreen: boolean) => void): Promise<() => void>


  getVersion():                  Promise<string>
  openExternal(url: string):     Promise<void>
  restartApp():                  Promise<void>
  exitApp():                     Promise<void>

  clearAppCache(): Promise<void>
  removeUnusedCovers(mediaDir: string, keepIds: number[]): Promise<{ files: number; bytes: number }>

  // Null when this is already the newest release.
  checkForAppUpdate():                               Promise<AppUpdate | null>
  downloadAppUpdate():                               Promise<void>
  onUpdateProgress(cb: (p: UpdateProgress) => void): Promise<() => void>

}
