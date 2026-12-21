<script lang="ts">
  import { platformService } from '#lib/platform-service/index.ts'
  import { tsunagu } from '#lib/server-adapters/tsunagu/index.ts'
  import { t } from '#lib/i18n/index.svelte.ts'
  import { dateTime } from '#lib/core/util.ts'

  interface AboutServer { name: string; version: string; buildTime: string }

  let appVersion = $state('…')
  let serverInfo = $state<AboutServer | null>(null)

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
        <span class="s-desc">{t('settings.about.basedOn')}</span>
      </div>
    </div>
  </div>

  <div class="s-section">
    <p class="s-section-title">{t('settings.about.versionTitle')}</p>
    <div class="s-section-body">
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.about.installed')}</span><span class="s-desc">v{appVersion}</span></div>
      </div>
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.about.platform')}</span><span class="s-desc">{platformService.platform}</span></div>
      </div>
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
