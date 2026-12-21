import type { Platform } from '#lib/platform-adapters/types.ts'
import { settingsState, updateSettings } from '#lib/state/settings.svelte.ts'

export type AppStatus = 'booting' | 'not-configured' | 'locked' | 'auth-required' | 'ready' | 'error'

class AppStore {
	settingsOpen: boolean = $state(false)
	settingsTab: string = $state('general')
	scrollPositions: Map<string, number> = $state(new Map())

	setSettingsOpen(next: boolean, tab?: string) {
		if (tab) this.settingsTab = tab
		this.settingsOpen = next
	}

	saveScroll(key: string, top: number) {
		const m = new Map(this.scrollPositions)
		m.set(key, top)
		this.scrollPositions = m
	}

	getScroll(key: string): number {
		return this.scrollPositions.get(key) ?? 0
	}
}

export const app = new AppStore()

export const appState = $state({
	status: 'booting' as AppStatus,
	error: null as string | null,
	serverUrl: '',
	platform: 'web' as Platform,
	version: '',
	idleSplash: false,
	devSplash: false,
})

export function setSettingsOpen(next: boolean, tab?: string) {
	app.setSettingsOpen(next, tab)
}
export function saveScroll(key: string, top: number) {
	app.saveScroll(key, top)
}
export function getScroll(key: string): number {
	return app.getScroll(key)
}
