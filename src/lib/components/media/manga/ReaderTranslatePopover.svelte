<script lang="ts">
  import { X } from "phosphor-svelte";
  import { settingsState, updateSettings } from "#lib/state/settings.svelte.ts";
  import { translateState } from "#lib/components/media/manga/lib/translatePage.svelte.ts";
  import { TRANSLATE_SERVICES, TRANSLATE_SOURCES, TRANSLATE_TARGETS } from "#lib/components/media/manga/lib/translateServices.ts";
  import { t } from "#lib/i18n/index.svelte.ts";

  interface Props { onClose: () => void }
  let { onClose }: Props = $props();

  const s = $derived(settingsState.settings);
  const enabled = $derived(!!s.translateEnabled);
  const service = $derived(s.translateService ?? "lingva");
  const current = $derived(TRANSLATE_SERVICES.find(o => o.value === service));
</script>

<div class="tp" role="dialog" aria-label={t("reader.translate.title")} tabindex="-1" onclick={(e) => e.stopPropagation()} onkeydown={(e) => { if (e.key === "Escape") onClose(); }}>
  <header class="tp-head">
    <span class="tp-title">{t("reader.translate.title")}</span>
    <button class="tp-close" onclick={onClose} aria-label={t("common.close")}><X size={12} /></button>
  </header>

  <div class="tp-toggle">
    <div>
      <p class="tp-label">{t("reader.translate.enable")}</p>
      <p class="tp-hint">{t("reader.translate.enableHint")}</p>
    </div>
    <button class="tp-switch" class:on={enabled} role="switch" aria-checked={enabled} aria-label={t("reader.translate.enable")}
      onclick={() => updateSettings({ translateEnabled: !enabled })}><span></span></button>
  </div>

  <p class="tp-section">{t("reader.translate.service")}</p>
  <div class="tp-services" role="radiogroup" aria-label={t("reader.translate.service")}>
    {#each TRANSLATE_SERVICES as o}
      <button class="tp-service" class:on={service === o.value} role="radio" aria-checked={service === o.value}
        onclick={() => updateSettings({ translateService: o.value })}>
        <span class="tp-dot"></span>
        <span class="tp-svc-text"><strong>{o.label}</strong><small>{t(o.desc)}</small></span>
      </button>
    {/each}
  </div>

  <div class="tp-grid">
    <label class="tp-field">
      <span class="tp-label">{t("reader.translate.reading")}</span>
      <select class="tp-select" value={s.translateSource ?? "ja"} onchange={(e) => updateSettings({ translateSource: e.currentTarget.value as NonNullable<typeof s.translateSource> })}>
        {#each TRANSLATE_SOURCES as o}<option value={o.value}>{t(o.label)}</option>{/each}
      </select>
    </label>
    <label class="tp-field">
      <span class="tp-label">{t("reader.translate.translateTo")}</span>
      <select class="tp-select" value={s.translateTarget ?? "en"} onchange={(e) => updateSettings({ translateTarget: e.currentTarget.value })}>
        {#each TRANSLATE_TARGETS as o}<option value={o.value}>{o.label}</option>{/each}
      </select>
    </label>
  </div>

  {#if current?.needsKey}
    <label class="tp-field">
      <span class="tp-label">{t("reader.translate.googleKey")}</span>
      <input class="tp-input" type="password" autocomplete="off" spellcheck="false" value={s.translateGoogleKey ?? ""}
        onchange={(e) => updateSettings({ translateGoogleKey: e.currentTarget.value.trim() })} />
    </label>
  {/if}
  {#if current?.needsUrl}
    <label class="tp-field">
      <span class="tp-label">{t("reader.translate.lingvaUrl")}</span>
      <input class="tp-input" type="url" spellcheck="false" placeholder="https://lingva.ml" value={s.translateLingvaUrl ?? ""}
        onchange={(e) => updateSettings({ translateLingvaUrl: e.currentTarget.value.trim() })} />
    </label>
  {/if}

  {#if translateState.error}
    <p class="tp-error" role="alert">{translateState.error}</p>
  {/if}
</div>

<style>
  .tp {
    position: absolute; top: calc(100% + 8px); right: 0; z-index: 30;
    width: min(340px, calc(100vw - 32px)); padding: 14px;
    display: flex; flex-direction: column; gap: 12px;
    background: var(--bg-surface); color: var(--text-primary);
    border: 1px solid var(--border-subtle); border-radius: 12px;
    box-shadow: 0 12px 32px rgb(0 0 0 / 0.35);
    font-size: 13px;
  }
  .tp-head { display: flex; align-items: center; justify-content: space-between; }
  .tp-title { font-weight: 600; font-size: 14px; }
  .tp-close { background: none; border: 0; color: var(--text-muted); cursor: pointer; padding: 4px; border-radius: 6px; }
  .tp-close:hover { color: var(--text-primary); background: var(--bg-overlay); }
  .tp-toggle { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 12px; border-radius: 10px; background: var(--bg-overlay); }
  .tp-label { margin: 0; font-weight: 500; }
  .tp-hint { margin: 2px 0 0; color: var(--text-muted); font-size: 12px; }
  .tp-section { margin: 4px 0 -4px; color: var(--text-muted); font-size: 11px; text-transform: uppercase; letter-spacing: 0.06em; }
  .tp-switch { position: relative; width: 38px; height: 22px; border-radius: 999px; border: 0; background: var(--bg-raised, #444); cursor: pointer; flex-shrink: 0; transition: background 0.15s; }
  .tp-switch span { position: absolute; top: 3px; left: 3px; width: 16px; height: 16px; border-radius: 50%; background: #fff; transition: transform 0.15s; }
  .tp-switch.on { background: var(--accent); }
  .tp-switch.on span { transform: translateX(16px); }
  .tp-services { display: flex; flex-direction: column; gap: 6px; }
  .tp-service { display: flex; align-items: center; gap: 10px; text-align: left; padding: 9px 10px; border-radius: 10px; border: 1px solid var(--border-subtle); background: transparent; color: inherit; cursor: pointer; }
  .tp-service:hover { background: var(--bg-overlay); }
  .tp-service.on { border-color: var(--accent); background: var(--bg-overlay); }
  .tp-dot { width: 12px; height: 12px; border-radius: 50%; border: 2px solid var(--text-muted); flex-shrink: 0; }
  .tp-service.on .tp-dot { border-color: var(--accent); background: var(--accent); box-shadow: inset 0 0 0 2px var(--bg-surface); }
  .tp-svc-text { display: flex; flex-direction: column; min-width: 0; }
  .tp-svc-text small { color: var(--text-muted); font-size: 11.5px; line-height: 1.35; }
  .tp-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
  .tp-field { display: flex; flex-direction: column; gap: 5px; min-width: 0; }
  .tp-select, .tp-input { width: 100%; box-sizing: border-box; padding: 7px 9px; border-radius: 8px; border: 1px solid var(--border-subtle); background: var(--bg-overlay); color: inherit; font: inherit; }
  .tp-error { margin: 0; padding: 8px 10px; border-radius: 8px; background: color-mix(in srgb, #e5484d 18%, transparent); color: #ff8e8e; font-size: 12px; line-height: 1.4; }
</style>
