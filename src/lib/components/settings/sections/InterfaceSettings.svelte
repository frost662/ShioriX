<script lang="ts">
  import { settingsState, updateSettings } from '#lib/state/settings.svelte.ts'
  import { platformService } from '#lib/platform-service/index.ts'
  import { t } from '#lib/i18n/index.svelte.ts'
  import SettingSelect from '#lib/components/settings/SettingSelect.svelte'

  const TEXT_SIZES = [85, 90, 100, 110, 120, 135, 150]
  const CORNERS = [
    { value: 0,   label: 'settings.interface.cornersSquare'  },
    { value: 1,   label: 'settings.interface.cornersDefault' },
    { value: 2,   label: 'settings.interface.cornersRound'   },
  ] as const
  const ACCENT_PRESETS = ['#d9679f', '#9b6fd9', '#5b8def', '#3fb0a5', '#6b8f6b', '#d99a3f', '#d9605b']

  let fonts = $state<string[]>([])
  $effect(() => { platformService.listSystemFonts().then(f => fonts = f).catch(() => {}) })

  const textPercent = $derived(Math.round((settingsState.settings.textScale ?? 1) * 100))
  const accent      = $derived(settingsState.settings.accentColor ?? '')
  const font        = $derived(settingsState.settings.uiFont ?? '')
  const fontOptions = $derived([
    { value: '', label: t('settings.interface.fontDefault') },
    ...fonts.map(f => ({ value: f, label: f })),
  ])
</script>

<div class="s-panel">

  <div class="s-section">
    <p class="s-section-title">{t('settings.interface.textTitle')}</p>
    <div class="s-section-body">
      <p class="s-desc" style="padding:var(--sp-2) var(--sp-4) 0">{t('settings.interface.textDesc')}</p>
      <div class="s-slider-row">
        <input type="range" min={80} max={160} step={5} value={textPercent} class="s-slider"
          aria-label={t('settings.interface.textTitle')}
          oninput={(e) => updateSettings({ textScale: Number(e.currentTarget.value) / 100 })} />
        <span class="s-slider-unit">{textPercent}%</span>
        <button class="s-btn-icon" title={t('settings.interface.reset')} disabled={textPercent === 100}
          onclick={() => updateSettings({ textScale: 1 })}>↺</button>
      </div>
      <div class="s-presets">
        {#each TEXT_SIZES as v}
          <button class="s-preset" class:active={textPercent === v} onclick={() => updateSettings({ textScale: v / 100 })}>{v}%</button>
        {/each}
      </div>
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.interface.font')}</span><span class="s-desc">{t('settings.interface.fontDesc')}</span></div>
        <SettingSelect value={font} options={fontOptions} label={font || t('settings.interface.fontDefault')} onchange={(v) => updateSettings({ uiFont: v })} />
      </div>
    </div>
  </div>

  <div class="s-section">
    <p class="s-section-title">{t('settings.general.scaleTitle')}</p>
    <div class="s-section-body">
      <p class="s-desc" style="padding:var(--sp-2) var(--sp-4) 0">{t('settings.general.scaleDesc')}</p>
      <div class="s-slider-row">
        <input type="range" min={50} max={200} step={5}
          value={Math.round((settingsState.settings.uiZoom ?? 1.0) * 100)}
          oninput={(e) => updateSettings({ uiZoom: Number(e.currentTarget.value) / 100 })}
          class="s-slider" />
        <input type="number" min={50} max={200} step={1} class="s-slider-val"
          value={Math.round((settingsState.settings.uiZoom ?? 1.0) * 100)}
          oninput={(e) => { const n = parseInt(e.currentTarget.value, 10); if (!isNaN(n) && n >= 50 && n <= 200) updateSettings({ uiZoom: n / 100 }) }}
          onblur={(e) => { const n = parseInt(e.currentTarget.value, 10); if (isNaN(n) || n < 50) { updateSettings({ uiZoom: 0.5 }); e.currentTarget.value = '50' } else if (n > 200) { updateSettings({ uiZoom: 2.0 }); e.currentTarget.value = '200' } }}
        />
        <span class="s-slider-unit">%</span>
        <button class="s-btn-icon" onclick={() => updateSettings({ uiZoom: 1.0 })} disabled={(settingsState.settings.uiZoom ?? 1.0) === 1.0} title={t('settings.general.scaleReset')}>↺</button>
      </div>
      <div class="s-presets">
        {#each [50,60,70,80,90,100,110,125,150,175,200] as v}
          <button class="s-preset" class:active={Math.round((settingsState.settings.uiZoom ?? 1.0) * 100) === v} onclick={() => updateSettings({ uiZoom: v / 100 })}>{v}%</button>
        {/each}
      </div>
    </div>
  </div>

  <div class="s-section">
    <p class="s-section-title">{t('settings.interface.styleTitle')}</p>
    <div class="s-section-body">
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.interface.corners')}</span></div>
        <div class="s-presets">
          {#each CORNERS as c}
            <button class="s-preset" class:active={(settingsState.settings.cornerScale ?? 1) === c.value} onclick={() => updateSettings({ cornerScale: c.value })}>{t(c.label)}</button>
          {/each}
        </div>
      </div>
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.interface.accent')}</span><span class="s-desc">{t('settings.interface.accentDesc')}</span></div>
        <div class="if-swatches">
          <button class="s-preset" class:active={!accent} onclick={() => updateSettings({ accentColor: '' })}>{t('settings.interface.accentTheme')}</button>
          {#each ACCENT_PRESETS as c}
            <button class="if-swatch" class:active={accent === c} style="background:{c}" aria-label={c} onclick={() => updateSettings({ accentColor: c })}></button>
          {/each}
          <input type="color" class="if-picker" value={accent || '#d9679f'} aria-label={t('settings.interface.accentCustom')} title={t('settings.interface.accentCustom')}
            onchange={(e) => updateSettings({ accentColor: e.currentTarget.value })} />
        </div>
      </div>
    </div>
  </div>

</div>

<style>
  .if-swatches { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; justify-content: flex-end; }
  .if-swatch { width: 20px; height: 20px; border-radius: 50%; border: 2px solid transparent; cursor: pointer; }
  .if-swatch.active { border-color: var(--text-primary); }
  .if-picker { width: 28px; height: 24px; padding: 0; border: none; background: none; cursor: pointer; }
</style>
