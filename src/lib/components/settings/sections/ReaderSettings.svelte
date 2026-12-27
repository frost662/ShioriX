<script lang="ts">
  import { settingsState, updateSettings } from '#lib/state/settings.svelte.ts'
  import type { Settings, FitMode } from '#lib/types/settings.ts'
  import { t, type MessageKey } from '#lib/i18n/index.svelte.ts'
  import { TAP_ZONE_LAYOUT_OPTIONS } from '#lib/components/media/manga/lib/tapZones.ts'
  import { layoutChoice, layoutPatch, type LayoutChoice } from '#lib/components/media/manga/lib/autoLayout.ts'
  import SettingSelect, { translatedOptions } from '#lib/components/settings/SettingSelect.svelte'
  import SettingToggle from '#lib/components/settings/SettingToggle.svelte'

  const PAGE_STYLE_OPTIONS: [LayoutChoice, MessageKey][] = [['auto','settings.reader.pageAuto'],['single','settings.reader.pageSingle'],['double','settings.reader.pageDouble'],['strip','settings.reader.pageStrip']]
  const TRANSITION_OPTIONS: [Settings['transition'], MessageKey][] = [['none','common.none'],['fade','settings.reader.transitionFade'],['slide','settings.reader.transitionSlide'],['flip','settings.reader.transitionTurn']]
  const READING_DIR_OPTIONS: [Settings['readingDirection'], MessageKey][] = [['ltr','settings.reader.dirLtr'],['rtl','settings.reader.dirRtl']]
  const BAR_POS_OPTIONS: [NonNullable<Settings['barPosition']>, MessageKey][] = [['top','settings.reader.barTop'],['left','settings.reader.barLeft'],['right','settings.reader.barRight']]
  const TRANSLATE_SOURCE_OPTIONS: [NonNullable<Settings['translateSource']>, MessageKey][] = [['ja','settings.reader.langJa'],['zh','settings.reader.langZh'],['ko','settings.reader.langKo'],['en','settings.reader.langLatin']]
  const TRANSLATE_TARGET_OPTIONS: { value: string; label: string }[] = [
    { value: 'en', label: 'English' }, { value: 'zh-CN', label: '简体中文' }, { value: 'es', label: 'Español' }, { value: 'fr', label: 'Français' },
    { value: 'de', label: 'Deutsch' }, { value: 'pt', label: 'Português' }, { value: 'ru', label: 'Русский' }, { value: 'vi', label: 'Tiếng Việt' },
    { value: 'id', label: 'Bahasa Indonesia' },
  ]
  const TRANSLATE_SERVICE_OPTIONS: { value: NonNullable<Settings['translateService']>; label: string }[] = [{ value: 'bergamot', label: 'Bergamot (offline)' }, { value: 'gtx', label: 'Google (no key)' }, { value: 'index', label: 'Index-Translate' }, { value: 'lingva', label: 'Lingva' }, { value: 'google', label: 'Google (key)' }]
  const FIT_MODE_OPTIONS: [FitMode, MessageKey][] = [['width','settings.reader.fitWidth'],['height','settings.reader.fitHeight'],['screen','settings.reader.fitScreen'],['original','settings.reader.fitOriginal']]
</script>

<div class="s-panel">

  <div class="s-section">
    <p class="s-section-title">{t('settings.reader.pageLayoutTitle')}</p>
    <div class="s-section-body">
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.defaultLayout')}</span><span class="s-desc">{t('settings.reader.defaultLayoutDesc')}</span></div>
        <SettingSelect value={layoutChoice(settingsState.settings.pageStyle, settingsState.settings.doublePage)} options={translatedOptions(PAGE_STYLE_OPTIONS)} onchange={(v) => updateSettings(layoutPatch(v))} />
      </div>
      {#if settingsState.settings.pageStyle === 'paged' && settingsState.settings.doublePage}
        <SettingToggle label={t('settings.reader.singleCoverPage')} desc={t('settings.reader.singleCoverPageDesc')} checked={settingsState.settings.offsetDoubleSpreads} onchange={(v) => updateSettings({ offsetDoubleSpreads: v })} />
      {/if}
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.transition')}</span><span class="s-desc">{t('settings.reader.transitionDesc')}</span></div>
        <SettingSelect value={settingsState.settings.transition ?? 'none'} options={translatedOptions(TRANSITION_OPTIONS)} onchange={(v) => updateSettings({ transition: v })} />
      </div>
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.readingDir')}</span><span class="s-desc">{t('settings.reader.readingDirDesc')}</span></div>
        <SettingSelect value={settingsState.settings.readingDirection} options={translatedOptions(READING_DIR_OPTIONS)} onchange={(v) => updateSettings({ readingDirection: v })} />
      </div>
      <SettingToggle label={t('settings.reader.pageGap')} desc={t('settings.reader.pageGapDesc')} checked={settingsState.settings.pageGap} onchange={(v) => updateSettings({ pageGap: v })} />
    </div>
  </div>

  <div class="s-section">
    <p class="s-section-title">{t('settings.reader.barsTitle')}</p>
    <div class="s-section-body">
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.barPos')}</span><span class="s-desc">{t('settings.reader.barPosDesc')}</span></div>
        <SettingSelect value={settingsState.settings.barPosition ?? 'top'} options={translatedOptions(BAR_POS_OPTIONS)} onchange={(v) => updateSettings({ barPosition: v })} />
      </div>
      <SettingToggle label={t('settings.reader.tapToggle')} desc={t('settings.reader.tapToggleDesc')} checked={settingsState.settings.tapToToggleBar ?? false} onchange={(v) => updateSettings({ tapToToggleBar: v })} />
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.tapZones')}</span><span class="s-desc">{t('settings.reader.tapZonesDesc')}</span></div>
        <SettingSelect value={settingsState.settings.tapZoneLayout ?? 'default'} options={translatedOptions(TAP_ZONE_LAYOUT_OPTIONS)} onchange={(v) => updateSettings({ tapZoneLayout: v })} />
      </div>
      <SettingToggle label={t('settings.reader.containerized')} desc={t('settings.reader.containerizedDesc')} checked={settingsState.settings.readerContainerized ?? false} aria={t('settings.reader.containerizedAria')} onchange={(v) => updateSettings({ readerContainerized: v })} />
    </div>
  </div>

  <div class="s-section">
    <p class="s-section-title">{t('settings.reader.fitTitle')}</p>
    <div class="s-section-body">
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.fitMode')}</span><span class="s-desc">{t('settings.reader.fitModeDesc')}</span></div>
        <SettingSelect value={settingsState.settings.fitMode ?? 'width'} options={translatedOptions(FIT_MODE_OPTIONS)} onchange={(v) => updateSettings({ fitMode: v })} />
      </div>
      <SettingToggle label={t('settings.reader.contrast')} desc={t('settings.reader.contrastDesc')} checked={settingsState.settings.optimizeContrast} onchange={(v) => updateSettings({ optimizeContrast: v })} />
    </div>
  </div>

  <div class="s-section">
    <p class="s-section-title">{t('settings.reader.translateTitle')}</p>
    <div class="s-section-body">
      <SettingToggle label={t('settings.reader.translateToggle')} desc={t('settings.reader.translateToggleDesc')} checked={settingsState.settings.translateEnabled ?? false} onchange={(v) => updateSettings({ translateEnabled: v })} />
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.translateSource')}</span><span class="s-desc">{t('settings.reader.translateSourceDesc')}</span></div>
        <SettingSelect value={settingsState.settings.translateSource ?? 'ja'} options={translatedOptions(TRANSLATE_SOURCE_OPTIONS)} onchange={(v) => updateSettings({ translateSource: v })} />
      </div>
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.translateTarget')}</span><span class="s-desc">{t('settings.reader.translateTargetDesc')}</span></div>
        <SettingSelect value={settingsState.settings.translateTarget ?? 'en'} options={TRANSLATE_TARGET_OPTIONS} onchange={(v) => updateSettings({ translateTarget: v })} />
      </div>
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.translateServiceLabel')}</span><span class="s-desc">{t('settings.reader.translateServiceDesc')}</span></div>
        <SettingSelect value={settingsState.settings.translateService ?? 'lingva'} options={TRANSLATE_SERVICE_OPTIONS} onchange={(v) => updateSettings({ translateService: v })} />
      </div>
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.translateGoogleKey')}</span><span class="s-desc">{t('settings.reader.translateGoogleKeyDesc')}</span></div>
        <input class="s-input mono" type="password" autocomplete="off" spellcheck="false" value={settingsState.settings.translateGoogleKey ?? ''}
          onchange={(e) => updateSettings({ translateGoogleKey: e.currentTarget.value.trim() })} />
      </div>
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.translateLingvaUrl')}</span><span class="s-desc">{t('settings.reader.translateLingvaUrlDesc')}</span></div>
        <input class="s-input mono" type="url" spellcheck="false" placeholder="https://lingva.ml" value={settingsState.settings.translateLingvaUrl ?? ''}
          onchange={(e) => updateSettings({ translateLingvaUrl: e.currentTarget.value.trim() })} />
      </div>
      <p class="s-desc">{t('settings.reader.translateNote')}</p>
    </div>
  </div>

  <div class="s-section">
    <p class="s-section-title">{t('settings.reader.behaviourTitle')}</p>
    <div class="s-section-body">
      <SettingToggle label={t('settings.reader.autoMarkRead')} desc={t('settings.reader.autoMarkReadDesc')} checked={settingsState.settings.autoMarkRead} aria={t('settings.reader.autoMarkReadAria')} onchange={(v) => updateSettings({ autoMarkRead: v })} />
      <SettingToggle label={t('settings.reader.autoNext')} desc={t('settings.reader.autoNextDesc')} checked={settingsState.settings.autoNextChapter ?? false} onchange={(v) => updateSettings({ autoNextChapter: v })} />
      {#if !(settingsState.settings.autoNextChapter ?? false)}
        <SettingToggle label={t('settings.reader.markOnSkip')} desc={t('settings.reader.markOnSkipDesc')} checked={settingsState.settings.markReadOnNext ?? true} onchange={(v) => updateSettings({ markReadOnNext: v })} />
      {/if}
      <div class="s-row">
        <div class="s-row-info"><span class="s-label">{t('settings.reader.preload')}</span><span class="s-desc">{t('settings.reader.preloadDesc')}</span></div>
        <div class="s-stepper">
          <button class="s-step-btn" onclick={() => updateSettings({ preloadPages: Math.max(0, settingsState.settings.preloadPages - 1) })} disabled={settingsState.settings.preloadPages <= 0}>−</button>
          <span class="s-step-val">{settingsState.settings.preloadPages}</span>
          <button class="s-step-btn" onclick={() => updateSettings({ preloadPages: Math.min(10, settingsState.settings.preloadPages + 1) })} disabled={settingsState.settings.preloadPages >= 10}>+</button>
        </div>
      </div>
    </div>
  </div>

</div>