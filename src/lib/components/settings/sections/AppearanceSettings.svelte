<script lang="ts">
  import { Pencil, Trash, Plus } from 'phosphor-svelte'
  import { settingsState, updateSettings } from '#lib/state/settings.svelte.ts'
  import { t, type MessageKey } from '#lib/i18n/index.svelte.ts'
  import { deleteCustomTheme } from '#lib/components/settings/lib/deleteTheme.ts';

  import SettingSelect from '#lib/components/settings/SettingSelect.svelte'
  import SettingToggle from '#lib/components/settings/SettingToggle.svelte'

  interface Props {
    onOpenThemeEditor?: (id?: string | null) => void
  }
  let { onOpenThemeEditor }: Props = $props()

  const THEMES: { id: string; label: MessageKey; description: MessageKey; swatches: string[] }[] = [
    { id: 'sakura',   label: 'settings.appearance.themeSakura',   description: 'settings.appearance.themeSakuraDesc',     swatches: ['#110b14','#1c1321','#ffb7d5','#fff5fa'] },
    { id: 'original', label: 'settings.appearance.themeOriginal', description: 'settings.appearance.themeOriginalDesc',         swatches: ['#101010','#151515','#a8c4a8','#f0efec'] },
    { id: 'dark',     label: 'settings.appearance.themeDark',     description: 'settings.appearance.themeDarkDesc',  swatches: ['#080808','#111111','#bcd8bc','#ffffff'] },
    { id: 'light',    label: 'settings.appearance.themeLight',    description: 'settings.appearance.themeLightDesc',              swatches: ['#f4f2ee','#faf8f4','#2a5a2a','#1a1916'] },
    { id: 'midnight', label: 'settings.appearance.themeMidnight', description: 'settings.appearance.themeMidnightDesc',        swatches: ['#0c1020','#101428','#a8b4e8','#eeeef8'] },
    { id: 'warm',     label: 'settings.appearance.themeWarm',     description: 'settings.appearance.themeWarmDesc',       swatches: ['#16130c','#1c1810','#e0b860','#f5f0e0'] },
    { id: 'ocean', label: 'settings.appearance.themeOcean', description: 'settings.appearance.themeOceanDesc', swatches: ['#07121a','#0e1f2b','#8fe0ee','#eef9fc'] },
    { id: 'forest', label: 'settings.appearance.themeForest', description: 'settings.appearance.themeForestDesc', swatches: ['#0b110b','#141f15','#c0e59c','#f1f7ec'] },
    { id: 'crimson', label: 'settings.appearance.themeCrimson', description: 'settings.appearance.themeCrimsonDesc', swatches: ['#0f0808','#1d0f10','#ffa8ab','#fff3f2'] },
    { id: 'violet', label: 'settings.appearance.themeViolet', description: 'settings.appearance.themeVioletDesc', swatches: ['#0f0e1c','#1b1931','#cbbdff','#f5f3ff'] },
    { id: 'lavender', label: 'settings.appearance.themeLavender', description: 'settings.appearance.themeLavenderDesc', swatches: ['#e5dff0','#f8f5fd','#5e3aa6','#171024'] },
    { id: 'neon', label: 'settings.appearance.themeNeon', description: 'settings.appearance.themeNeonDesc', swatches: ['#0d0620','#1c0e40','#ff8ae8','#ffffff'] },
    { id: 'sunset', label: 'settings.appearance.themeSunset', description: 'settings.appearance.themeSunsetDesc', swatches: ['#1d0b20','#371536','#ffb27a','#fff4ec'] },
    { id: 'aurora', label: 'settings.appearance.themeAurora', description: 'settings.appearance.themeAuroraDesc', swatches: ['#061622','#0e2a3f','#8cffd6','#effffb'] },
    { id: 'sapphire', label: 'settings.appearance.themeSapphire', description: 'settings.appearance.themeSapphireDesc', swatches: ['#071033','#10215c','#a3c8ff','#f4f7ff'] },
    { id: 'grape', label: 'settings.appearance.themeGrape', description: 'settings.appearance.themeGrapeDesc', swatches: ['#1a0729','#30104c','#d9ff70','#fbf4ff'] },
    { id: 'emerald', label: 'settings.appearance.themeEmerald', description: 'settings.appearance.themeEmeraldDesc', swatches: ['#041a13','#0a3325','#7dffc6','#f0fff8'] },
    { id: 'ruby', label: 'settings.appearance.themeRuby', description: 'settings.appearance.themeRubyDesc', swatches: ['#1f0510','#3b0c20','#ff8fb0','#fff2f6'] },
    { id: 'bubblegum', label: 'settings.appearance.themeBubblegum', description: 'settings.appearance.themeBubblegumDesc', swatches: ['#ffdaec','#fff5fa','#a30f62','#2b0a1f'] },
    { id: 'citrus', label: 'settings.appearance.themeCitrus', description: 'settings.appearance.themeCitrusDesc', swatches: ['#ffedc2','#fffbee','#8f4300','#2a1700'] },
    { id: 'sky', label: 'settings.appearance.themeSky', description: 'settings.appearance.themeSkyDesc', swatches: ['#d2edff','#f3fbff','#00589e','#04192e'] },
  ]

  const themeOptions = $derived([
    ...THEMES.map(th => ({ value: th.id, label: t(th.label) })),
    ...(settingsState.settings.customThemes ?? []).map(th => ({ value: th.id, label: th.name })),
  ])

  const themeLabel = (id: string, fallback: MessageKey) => themeOptions.find(o => o.value === id)?.label ?? t(fallback)
</script>

<div class="s-panel">

  <div class="s-section">
    <SettingToggle label={t('settings.appearance.systemSync')} desc={t('settings.appearance.systemSyncDesc')} checked={settingsState.settings.systemThemeSync ?? false} onchange={(v) => updateSettings({ systemThemeSync: v })} />

    {#if settingsState.settings.systemThemeSync}
      <div class="s-sync-pair">
        <div class="s-sync-item">
          <span class="s-sync-label">{t('settings.appearance.syncDark')}</span>
          <SettingSelect value={settingsState.settings.systemThemeDark ?? 'sakura'} options={themeOptions} label={themeLabel(settingsState.settings.systemThemeDark ?? 'sakura', 'settings.appearance.themeSakura')} onchange={(v) => updateSettings({ systemThemeDark: v })} />
        </div>
        <div class="s-sync-item">
          <span class="s-sync-label">{t('settings.appearance.syncLight')}</span>
          <SettingSelect value={settingsState.settings.systemThemeLight ?? 'light'} options={themeOptions} label={themeLabel(settingsState.settings.systemThemeLight ?? 'light', 'settings.appearance.themeLight')} onchange={(v) => updateSettings({ systemThemeLight: v })} />
        </div>
      </div>
    {/if}
  </div>

  <div class="s-section">
    <p class="s-section-title">{t('settings.appearance.themeTitle')}</p>
    <div class="s-theme-grid">
      {#each THEMES as theme}
        {@const active = (settingsState.settings.theme ?? 'sakura') === theme.id}
        <div class="s-theme-card" class:active>
          <button class="s-theme-card" style="border:none;padding:0;width:100%;display:block" onclick={() => updateSettings({ theme: theme.id })} title={t(theme.description)}>
            <div class="s-theme-preview">
              <div class="s-theme-preview-bg" style="background:{theme.swatches[0]}">
                <div class="s-theme-preview-sidebar" style="background:{theme.swatches[1]}"></div>
                <div class="s-theme-preview-content">
                  <div class="s-theme-preview-accent" style="background:{theme.swatches[2]}"></div>
                  <div class="s-theme-preview-text" style="background:{theme.swatches[3]}55"></div>
                  <div class="s-theme-preview-text" style="background:{theme.swatches[3]}33;width:60%"></div>
                </div>
              </div>
            </div>
            <div class="s-theme-info">
              <span class="s-theme-name">{t(theme.label)}</span>
              <span class="s-theme-desc">{t(theme.description)}</span>
            </div>
            {#if active}<span class="s-theme-check">✓</span>{/if}
          </button>
        </div>
      {/each}

      {#each settingsState.settings.customThemes ?? [] as custom}
        {@const active = settingsState.settings.theme === custom.id}
        <div class="s-theme-card" class:active>
          <div class="s-theme-actions">
            <button class="s-theme-action-btn edit" onclick={() => onOpenThemeEditor?.(custom.id)} title={t('settings.appearance.editTheme')}><Pencil size={10} /></button>
            <button class="s-theme-action-btn delete"
              onclick={() => deleteCustomTheme(custom.id, custom.name)}
              title={t('settings.appearance.deleteTheme')}><Trash size={10} /></button>
          </div>
          <button style="border:none;padding:0;width:100%;display:block;background:none;cursor:pointer"
            onclick={() => updateSettings({ theme: custom.id })} title={t('settings.appearance.applyTheme', { name: custom.name })}>
            <div class="s-theme-preview">
              <div class="s-theme-preview-bg" style="background:{custom.tokens['bg-base']}">
                <div class="s-theme-preview-sidebar" style="background:{custom.tokens['bg-surface']}"></div>
                <div class="s-theme-preview-content">
                  <div class="s-theme-preview-accent" style="background:{custom.tokens['accent']}"></div>
                  <div class="s-theme-preview-text" style="background:{custom.tokens['text-primary']}55"></div>
                  <div class="s-theme-preview-text" style="background:{custom.tokens['text-primary']}33;width:60%"></div>
                </div>
              </div>
            </div>
            <div class="s-theme-info">
              <span class="s-theme-name">{custom.name}</span>
              <span class="s-theme-desc" style="color:var(--accent-fg)">{t('settings.appearance.custom')}</span>
            </div>
          </button>
          {#if active}<span class="s-theme-check">✓</span>{/if}
        </div>
      {/each}

      <button class="s-theme-card s-theme-new" onclick={() => onOpenThemeEditor?.(null)} title={t('settings.appearance.createTheme')}>
        <Plus size={18} weight="light" />
        <div class="s-theme-info">
          <span class="s-theme-name">{t('settings.appearance.newTheme')}</span>
          <span class="s-theme-desc">{t('settings.appearance.createCustom')}</span>
        </div>
      </button>
    </div>
  </div>

  <div class="s-section">
    <SettingToggle label={t('settings.appearance.solidChrome')} desc={t('settings.appearance.solidChromeDesc')} checked={settingsState.settings.readerSolidChrome ?? false} aria={t('settings.appearance.solidChromeAria')} onchange={(v) => updateSettings({ readerSolidChrome: v })} />
  </div>

</div>