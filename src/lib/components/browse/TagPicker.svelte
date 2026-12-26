<script lang="ts">
  import Modal from "#lib/components/shared/ui/Modal.svelte";
  import { t } from "#lib/i18n/index.svelte.ts";

  interface Props {
    tags:     string[];
    selected: string[];
    onApply:  (tags: string[]) => void;
    onClose:  () => void;
  }
  let { tags, selected, onApply, onClose }: Props = $props();

  // Ticks stay here until Apply, so closing the window without applying changes nothing.
  // svelte-ignore state_referenced_locally
  let draft: string[] = $state([...selected]);
  let filter = $state("");

  const shown = $derived.by(() => {
    const q = filter.trim().toLowerCase();
    return q ? tags.filter((x) => x.toLowerCase().includes(q)) : tags;
  });

  function toggle(tag: string) {
    draft = draft.includes(tag) ? draft.filter((x) => x !== tag) : [...draft, tag];
  }
</script>

<Modal onClose={onClose}>
  <div class="card" role="dialog" aria-modal="true" aria-label={t("browse.source.tagTitle")} tabindex="-1">
    <header class="head">
      <span class="title">{t("browse.source.tagTitle")}</span>
      <span class="count">{t("browse.source.tagsSelected", { count: draft.length })}</span>
    </header>

    <div class="searchBar">
      <input class="searchInput" bind:value={filter} placeholder={t("browse.source.findTag")} {@attach (el) => el.focus()} />
    </div>

    <div class="list">
      {#if shown.length === 0}
        <p class="empty">{t("browse.source.noTagMatch", { query: filter.trim() })}</p>
      {:else}
        {#each shown as tag (tag)}
          <label class="row" class:on={draft.includes(tag)}>
            <input type="checkbox" checked={draft.includes(tag)} onchange={() => toggle(tag)} />
            <span>{tag}</span>
          </label>
        {/each}
      {/if}
    </div>

    <footer class="actions">
      <button class="btn ghost" disabled={draft.length === 0} onclick={() => (draft = [])}>{t("browse.source.clearTags")}</button>
      <button class="btn primary" onclick={() => onApply(draft)}>
        {draft.length === 0 ? t("browse.source.showAllTitles") : t("browse.source.applyTags", { count: draft.length })}
      </button>
    </footer>
  </div>
</Modal>

<style>
  .card {
    width: 420px; max-width: 92vw; max-height: 80vh; display: flex; flex-direction: column; overflow: hidden;
    background: var(--bg-surface); border: 1px solid var(--border-base); border-radius: var(--radius-lg);
    box-shadow: 0 8px 32px rgba(0, 0, 0, 0.5);
  }
  .head { display: flex; align-items: baseline; justify-content: space-between; gap: var(--sp-2); padding: var(--sp-4) var(--sp-4) var(--sp-2); }
  .title { font-size: var(--text-sm); font-weight: var(--weight-medium); color: var(--text-primary); }
  .count { font-family: var(--font-ui); font-size: var(--text-2xs); color: var(--text-faint); letter-spacing: var(--tracking-wider); text-transform: uppercase; }
  .searchBar { padding: var(--sp-2) var(--sp-4); border-bottom: 1px solid var(--border-dim); }
  .searchInput {
    width: 100%; box-sizing: border-box; padding: 7px 10px; outline: none;
    background: var(--bg-raised); border: 1px solid var(--border-dim); border-radius: var(--radius-md);
    color: var(--text-primary); font-size: var(--text-sm); transition: border-color var(--t-base);
  }
  .searchInput:focus { border-color: var(--border-strong); }
  .searchInput::placeholder { color: var(--text-faint); }
  .list { flex: 1; min-height: 120px; overflow-y: auto; padding: var(--sp-1) var(--sp-2); }
  .row {
    display: flex; align-items: center; gap: var(--sp-2); padding: 6px var(--sp-2); border-radius: var(--radius-sm);
    font-size: var(--text-sm); color: var(--text-muted); cursor: pointer; transition: background var(--t-base), color var(--t-base);
  }
  .row:hover { background: var(--bg-raised); color: var(--text-secondary); }
  .row.on { color: var(--accent-fg); }
  .row input { accent-color: var(--accent); cursor: pointer; margin: 0; }
  .empty { font-family: var(--font-ui); font-size: var(--text-xs); color: var(--text-faint); padding: var(--sp-4) var(--sp-2); margin: 0; }
  .actions {
    display: flex; justify-content: space-between; align-items: center; gap: var(--sp-2);
    padding: var(--sp-3) var(--sp-4); border-top: 1px solid var(--border-dim); background: var(--bg-raised);
  }
  .btn {
    font-family: var(--font-ui); font-size: var(--text-xs); letter-spacing: var(--tracking-wide);
    padding: 5px 12px; border-radius: var(--radius-sm); cursor: pointer;
    transition: background var(--t-base), color var(--t-base), border-color var(--t-base), opacity var(--t-base);
  }
  .btn:disabled { opacity: 0.4; cursor: default; }
  .ghost { border: 1px solid var(--border-dim); background: none; color: var(--text-muted); }
  .ghost:hover:not(:disabled) { color: var(--text-primary); border-color: var(--border-strong); }
  .primary { border: 1px solid var(--accent); background: var(--accent); color: var(--accent-contrast, #fff); }
  .primary:hover { opacity: 0.88; }
</style>
