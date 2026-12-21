<script lang="ts">
  import { platformService } from '#lib/platform-service/index.ts'
  import { tsunagu } from '#lib/server-adapters/tsunagu/index.ts'
  import { autoBackupAppData } from '#lib/core/backup.ts'
  import { historyState } from '#lib/state/history.svelte.ts'
  import { flushSettings } from '#lib/state/settings.svelte.ts'
  import type { AppUpdate } from '#lib/platform-adapters/types.ts'
  import { t } from '#lib/i18n/index.svelte.ts'
  import { dateTime, formatBytes, errorMessage } from '#lib/core/util.ts'

  interface AboutServer { name: string; version: string; buildTime: string }

  let appVersion = $state('…')
  let serverInfo = $state<AboutServer | null>(null)

  type Phase = 'idle' | 'checking' | 'current' | 'available' | 'downloading' | 'ready' | 'error'

  const supportsUpdates = platformService.isSupported('app-updates')

  let phase      = $state<Phase>('idle')
  let update     = $state<AppUpdate | null>(null)
  let updateError = $state('')
  let progress   = $state({ downloaded: 0, total: 0 })

  async function check() {
    phase = 'checking'
    try {
      update = await platformService.checkForAppUpdate()
      phase = update ? 'available' : 'current'
    } catch (e) {
      updateError = errorMessage(e)
      phase = 'error'
    }
  }

  async function install() {
    phase = 'downloading'; progress = { downloaded: 0, total: 0 }
    try {
      await autoBackupAppData()
      await platformService.downloadAppUpdate()
      phase = 'ready'
    } catch (e) {
      updateError = errorMessage(e)
      phase = 'error'
    }
  }

  async function restartNow() {
    await historyState.flush().catch(console.error)
    await flushSettings().catch(console.error)
    await platformService.restartApp()
  }

  $effect(() => {
    if (!supportsUpdates) return
    check()
    const unlisten = platformService.onUpdateProgress(p => progress = p)
    return () => { unlisten.then(fn => fn()) }
  })

  $effect(() => {
    platformService.getVersion().then(v => appVersion = v).catch(() => appVersion = 'unknown')
    tsunagu.about().then(info => serverInfo = info).catch(() => {})
  })

  function fmtBuildTime(iso: string) {
    if (!iso || iso.toLowerCase() === 'unknown') return ''
    const ts = Date.parse(iso)
    if (Number.isNaN(ts)) return iso
    return dateTime(ts)
  }
</script>

<div class="s-panel">

  <div class="s-section">
    <p class="s-section-title">ShioriX</p>
    <div class="s-section-body">
      <div class="s-row" style="flex-direction:column;align-items:flex-start;gap:var(--sp-1)">
        <span class="s-label">{t('settings.about.tagline')}</span>
        <span class="s-desc">{t('settings.about.builtWith')}</span>
      </div>
    </div>
  </div>

  <div class="s-section">
    <p class="s-section-title">{t('settings.about.versionTitle')}</p>
    <div class="s-section-body">
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.about.installed')}</span><span class="s-desc">v{appVersion}</span></div>
        {#if supportsUpdates && phase !== 'downloading' && phase !== 'ready'}
          <button class="s-btn" onclick={check} disabled={phase === 'checking'}>
            {phase === 'checking' ? t('common.loading') : t('settings.about.checkForUpdates')}
          </button>
        {/if}
      </div>
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.about.platform')}</span><span class="s-desc">{platformService.platform}</span></div>
      </div>
      {#if phase === 'current'}
        <div class="s-row"><span class="s-desc" style="color:var(--accent-fg)">✓ {t('settings.about.onLatest')}</span></div>
      {:else if phase === 'available' && update}
        <div class="s-row">
          <div class="s-row-info">
            <span class="s-label">{t('settings.about.updateAvailable', { tag: update.version })}</span>
            {#if update.notes.trim()}<span class="s-desc" style="white-space:pre-wrap">{update.notes.trim()}</span>{/if}
          </div>
          <button class="s-btn s-btn-accent" onclick={install}>{t('common.install')}</button>
        </div>
      {:else if phase === 'downloading'}
        <div class="s-row">
          <span class="s-desc">{t('settings.about.downloadingTag', { tag: update?.version ?? '' })}</span>
          <span class="s-desc">{formatBytes(progress.downloaded)}{progress.total ? ` / ${formatBytes(progress.total)}` : ''}</span>
        </div>
      {:else if phase === 'ready'}
        <div class="s-row">
          <span class="s-desc">{t('settings.about.downloadedRestart', { tag: update?.version ?? '' })}</span>
          <button class="s-btn s-btn-accent" onclick={restartNow}>{t('settings.about.restartNow')}</button>
        </div>
      {:else if phase === 'error'}
        <div class="s-row"><span class="s-desc" style="color:var(--color-error)">{updateError}</span></div>
      {/if}
    </div>
  </div>

  {#if serverInfo}
    <div class="s-section">
      <p class="s-section-title">{t('settings.about.serverTitle')}</p>
      <div class="s-section-body">
        <div class="s-row">
          <div class="s-row-info">
            <span class="s-label">{t('settings.about.version')}</span>
            <span class="s-desc">{serverInfo.version}</span>
          </div>
        </div>
        {#if fmtBuildTime(serverInfo.buildTime)}
          <div class="s-row">
            <div class="s-row-info">
              <span class="s-label">{t('settings.about.built')}</span>
              <span class="s-desc">{fmtBuildTime(serverInfo.buildTime)}</span>
            </div>
          </div>
        {/if}
      </div>
    </div>
  {/if}

</div>
