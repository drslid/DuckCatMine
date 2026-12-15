<script lang="ts">
  import { onMount } from 'svelte';
  import { api, demo } from './api';
  import { modal } from './modal';
  import { rebuildIssue } from './metro';
  import Icon from './Icon.svelte';

  let { mode, status, pending = $bindable(false), refresh }: {
    mode: 'val' | 'zero';
    status: any;
    pending: boolean;
    refresh: () => void;
  } = $props();

  const val = $derived(mode === 'val');
  const title = $derived(val ? 'Val d’Aube' : 'Ground Zero');
  const required = $derived(val ? 'EFFACER VAL' : 'EFFACER ZERO');
  const storageKey = $derived('duckcatmine.new-game.' + mode);
  const target = $derived(val ? { identity: status?.valIdentity } : { world: status?.world, epoch: status?.epoch });
  let confirmed = $state<typeof target | null>(null);
  let keyword = $state('');
  let error = $state('');
  let report = $state('');
  let failed = $state(false);
  let disposed = false;

  const issue = $derived.by(() => {
    if (JSON.stringify(confirmed) !== JSON.stringify(target)) return 'La partie a changé. Ferme cette fenêtre et vérifie la carte.';
    if (val) return !status?.online || !status.valIdentity ? 'Attends que le serveur confirme les trois dimensions du Val.' : '';
    return rebuildIssue(status, true, demo);
  });

  export function show() {
    if (pending) return;
    keyword = error = '';
    confirmed = { ...target };
  }
  function close() {
    if (!pending) confirmed = null;
  }

  async function submit(form: HTMLFormElement) {
    if (pending || !confirmed || issue || keyword !== required) return;
    pending = true;
    failed = false;
    report = error = '';
    try {
      const { id } = await api('/api/jobs', 'POST', {
        type: mode + '-reset', ...confirmed, confirm: keyword,
        password: new FormData(form).get('password'),
      });
      confirmed = null;
      void track(id);
    } catch (e) {
      error = e.message;
      pending = false;
    }
  }

  async function track(id: string) {
    pending = true;
    try { if (!demo) sessionStorage.setItem(storageKey, id); } catch {}
    report = 'Demande enregistrée. Vérification du serveur et de la sauvegarde…';
    while (!disposed) {
      try {
        const job = await api('/api/jobs/' + id, 'GET', undefined, AbortSignal.timeout(8000));
        if (disposed) return;
        if (job.status === 'done') {
          failed = !job.ok;
          report = job.message || job.error;
          break;
        }
        if (job.status === 'running') report = 'Sauvegarde et reconstruction de ' + title + ' en cours. Minecraft va redémarrer.';
      } catch (e) {
        if (e.message === 'Opération introuvable.') {
          report = 'Suivi indisponible. Vérifie la partie et les sauvegardes avant de réessayer.';
          failed = true;
          break;
        }
        report = 'Suivi interrompu. Nouvelle vérification en cours…';
      }
      await new Promise(resolve => setTimeout(resolve, 3000));
    }
    if (disposed) return;
    pending = false;
    try { sessionStorage.removeItem(storageKey); } catch {}
    refresh();
  }
  onMount(() => {
    try {
      const job = !demo && sessionStorage.getItem(storageKey);
      if (job && /^[a-f0-9]{32}$/.test(job)) void track(job);
    } catch {}
    return () => { disposed = true; };
  });
</script>

{#if report}
  <div class="notice reset-report" class:error={failed} role="status">
    {report}
    {#if !pending}<button class="quiet" onclick={() => (report = '')}>Fermer</button>{/if}
  </div>
{/if}
{#if confirmed}
  <div class="modal-backdrop" role="presentation">
    <div class="modal" use:modal={{ close }} role="dialog" aria-modal="true"
      aria-labelledby="new-game-title" aria-describedby="new-game-effect" tabindex="-1">
      <div class="modal-heading">
        <h2 id="new-game-title">Nouvelle partie · {title}</h2>
        <button class="icon-button" disabled={pending} aria-label="Fermer" onclick={close}><Icon name="close"/></button>
      </div>
      <div id="new-game-effect">
        {#if val}
          <strong>Le Val, le Nether et l’End seront recréés.</strong>
          <p>Les constructions, les inventaires, les coffres de l’Ender, les maisons, les points de voyage et la progression du Val seront effacés pour tous. Ground Zero sera conservé.</p>
        {:else}
          <strong>La ville sera reconstruite avec les lignes M1 et M2 du métro.</strong>
          <p>Bases, véhicules, inventaires de survie, sacs, vies, équipes, scores et menace seront effacés. Ground Zero rouvrira à la vague 0. Le Val d’Aube sera conservé.</p>
        {/if}
        <p>Déconnecte tous les joueurs des deux modes. Une sauvegarde complète sera vérifiée avant le redémarrage de Minecraft. Restaurer cette sauvegarde ramènera les deux mondes à cet instant.</p>
      </div>
      {#if issue}<p role="alert">{issue}</p>
      {:else}
        <form id="new-game-form" onsubmit={e => { e.preventDefault(); void submit(e.currentTarget); }}>
          <label>{demo ? 'Code de démonstration (demo)' : 'Mot de passe du panneau'}
            <input name="password" type="password" autocomplete="current-password" required />
          </label>
          <label>Tape <strong>{required}</strong> pour confirmer
            <input bind:value={keyword} autocomplete="off" autocapitalize="off" spellcheck="false" required />
          </label>
          {#if error}<p role="alert">{error}</p>{/if}
        </form>
      {/if}
      <div class="actions">
        <button class="secondary" disabled={pending} onclick={close}>{issue ? 'Fermer' : 'Annuler'}</button>
        {#if !issue}
          <button class="danger" form="new-game-form" disabled={pending || keyword !== required}>
            {pending ? 'Vérification…' : 'Effacer et reconstruire'}
          </button>
        {/if}
      </div>
    </div>
  </div>
{/if}

<style>
  .reset-report { overflow-wrap: anywhere; margin: 12px 0; }
  .modal { width: 495px; }
  .modal p { font-size: 14px; line-height: 1.5; }
  .modal [role="alert"] { color: var(--negative, #ff938b); }
  .actions { display: flex; gap: 8px; justify-content: flex-end; flex-wrap: wrap; margin-top: 20px; }
  label { display: block; margin-top: 14px; }
  input { display: block; width: 100%; margin-top: 6px; }
  @media (max-width: 500px) {
    .modal-backdrop { padding: 10px; }
    .modal { padding: 16px; max-height: 94dvh; }
    .actions button { flex-grow: 1; }
  }
</style>
