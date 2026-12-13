<script lang="ts">
  import { asset, demo } from './api';
  import { modal } from './modal';
  import Icon from './Icon.svelte';

  type Scope = 'server' | 'val' | 'zero';
  type Archive = {
    name: string;
    at: string;
    size: number;
    scope?: Scope;
    canDelete: boolean;
  };
  type Intent = {
    type: 'restore' | 'backup-delete';
    archive: Archive;
    scope: Scope;
  };
  let {
    status,
    initialScope,
    selectScope,
    apocalypseInstalled,
    standalone,
    busy,
    jobScope,
    jobText,
    jobError,
    startJob,
  }: {
    status: {
      backups?: Archive[];
      backupWarning?: string;
      backupLimit?: number;
      online?: boolean;
      players?: string;
    };
    initialScope: string;
    selectScope?: (scope: Scope) => void;
    apocalypseInstalled: boolean;
    standalone: boolean;
    busy: boolean;
    jobScope: string;
    jobText: string;
    jobError: boolean;
    startJob: (type: string, data: Record<string, string>) => Promise<string>;
  } = $props();

  const scopes: Scope[] = $derived(
    apocalypseInstalled || archives('zero').length || initialScope === 'zero'
      ? ['server', 'val', 'zero']
      : ['server', 'val'],
  );
  const titles = { server: 'Serveur', val: 'Val d’Aube', zero: 'Ground Zero' };
  const contents = {
    server:
      'Tous les mondes, les données des joueurs, les inventaires, les extensions et les réglages de Minecraft. Les comptes du panneau restent à part.',
    val: 'Terrain du monde principal, du Nether et de l’End. Les blocs, les coffres, les entités et les points d’intérêt sont inclus.',
    zero: 'Terrain de la ville uniquement. Les blocs, les coffres, les entités et les points d’intérêt sont inclus.',
  };
  const preserved =
    'Les positions, les inventaires des joueurs, les profils, les bases de données et les autres mondes restent inchangés.';
  const date = new Intl.DateTimeFormat('fr-FR', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  });
  const time = new Intl.DateTimeFormat('fr-FR', {
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
  });
  const unit = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 });
  function size(bytes: number) {
    if (bytes < 1024) return bytes + ' o';
    if (bytes < 1024 ** 2) return unit.format(bytes / 1024) + ' Kio';
    if (bytes < 1024 ** 3) return unit.format(bytes / 1024 ** 2) + ' Mio';
    return unit.format(bytes / 1024 ** 3) + ' Gio';
  }
  function stamp(archive: Archive) {
    const d = new Date(archive.at);
    return date.format(d) + ' à ' + time.format(d);
  }

  let scope: Scope = $derived(
    initialScope === 'val' || initialScope === 'zero' ? initialScope : 'server',
  );
  const inventory = $derived(
    (status.backups || [])
      .slice()
      .sort(
        (a, b) =>
          Date.parse(b.at) - Date.parse(a.at) || b.name.localeCompare(a.name),
      ),
  );
  function archives(key: Scope) {
    return inventory.filter((b) => (b.scope ?? 'server') === key);
  }
  const visible = $derived(archives(scope));
  const groups = $derived.by(() => {
    const days = new Map<string, Archive[]>();
    for (const entry of visible) {
      const day = date.format(new Date(entry.at));
      if (!days.has(day)) days.set(day, []);
      days.get(day).push(entry);
    }
    return [...days];
  });
  const retained = $derived(status.backupLimit ?? 5);
  const playerCount = $derived(
    status.players?.match(/\b(\d+) of a max of \d+ players online\b/i)?.[1],
  );
  const blocked = $derived(!demo && (!status.online || playerCount !== '0'));
  const playerNotice = $derived(
    !status.online || playerCount === undefined
      ? 'Impossible de vérifier les présences. Attends que Minecraft réponde avant de restaurer.'
      : playerCount === '1'
        ? 'Une personne est encore connectée. Attends sa déconnexion pour restaurer.'
        : playerCount +
          ' personnes sont encore connectées. Attends que tout le serveur soit vide pour restaurer.',
  );

  let intent = $state<Intent | null>(null);
  let cancel = $state<HTMLButtonElement>();
  let confirmation = $state('');
  let password = $state('');
  let failure = $state('');
  let sending = $state(false);
  const restore = $derived(intent?.type === 'restore');
  const keyword = $derived(restore ? 'RESTAURER' : 'SUPPRIMER');
  const obsolete = $derived.by(() => {
    if (!intent) return false;
    const target = intent.archive;
    const entries = archives(intent.scope);
    const current = entries.find((b) => b.name === target.name);
    return (
      !current ||
      current.at !== target.at ||
      current.size !== target.size ||
      (!restore && (!current.canDelete || current === entries[0]))
    );
  });
  const canSubmit = $derived(
    intent &&
      !busy &&
      !sending &&
      !obsolete &&
      !(restore && blocked) &&
      confirmation === keyword &&
      (demo ? password === 'demo' : !!password),
  );

  $effect(() => {
    // If the server replaces the file or a player joins, invalidate the whole confirmation.
    if (intent && (obsolete || (restore && blocked))) {
      password = '';
      confirmation = '';
      cancel?.focus();
    }
  });

  function close() {
    intent = null;
    password = '';
    confirmation = '';
    failure = '';
  }
  function review(type: Intent['type'], archive: Archive) {
    close();
    intent = { type, archive, scope };
  }
  async function create() {
    if (busy || sending) return;
    sending = true;
    failure = await startJob('backup', { scope });
    sending = false;
  }
  async function submit(event: SubmitEvent) {
    event.preventDefault();
    if (!canSubmit) return;
    sending = true;
    failure = await startJob(intent.type, {
      backup: intent.archive.name,
      scope: intent.scope,
      password,
      confirm: confirmation,
    });
    sending = false;
    password = '';
    if (!failure) close();
  }
</script>

<section class="archives" data-scope={scope} aria-label="Sauvegardes">
  <header>
    <div>
      {#if standalone}<h1>Sauvegardes</h1>{/if}
      <p>Choisis ce que tu veux sauvegarder ou restaurer.</p>
    </div>
    <span class="space">
      <Icon name="box" size={18} />{size(
        inventory.reduce((sum, b) => sum + b.size, 0),
      )} au total
    </span>
  </header>

  <div class="scope-picker" role="group" aria-label="Contenu des sauvegardes">
    {#each scopes as key}
      {@const count = archives(key).length}
      <button
        class="scope"
        data-mode={key}
        disabled={sending}
        aria-pressed={scope === key}
        onclick={() => {
          if (selectScope) selectScope(key);
          else scope = key;
          failure = '';
        }}
      >
        {#if key === 'server'}
          <span class="server-mark"><Icon name="save" size={45} /></span>
        {:else}
          <img alt="" src={asset(key + '.webp')} />
        {/if}
        <span class="name">
          <strong>{titles[key]}</strong>
          <small
            >{key === 'server'
              ? 'Tous les mondes'
              : key === 'val'
                ? 'Trois dimensions'
                : 'La ville'}</small
          >
        </span>
        <span class="quantity" aria-label={count + ' archives'}>{count}</span>
        {#if key === scope}<span class="tick"
            ><Icon name="check" size={15} /></span
          >{/if}
      </button>
    {/each}
  </div>

  <article class="card overview">
    <div>
      <h2>
        {scope === 'server'
          ? 'Serveur Minecraft'
          : 'Terrain de ' + titles[scope]}
      </h2>
      <p>{contents[scope]}</p>
      {#if scope !== 'server'}<p>{preserved}</p>{/if}
      {#if scope === 'zero' && !apocalypseInstalled}
        <p class="requirements">
          Ground Zero est indisponible. Les anciennes archives restent
          téléchargeables.
        </p>
      {:else if scope === 'zero'}
        <p class="requirements">
          Récupère les sacs de mort ou attends leur expiration. Termine les
          rénovations et les opérations sur les profils avant toute copie ou
          restauration. Si les profils consignés ou les données associées à la ville
          ont changé, utilise une sauvegarde complète du serveur.
        </p>
      {/if}
    </div>
    <button
      class="primary"
      disabled={busy || sending || status.online === false ||
        (scope === 'zero' && !apocalypseInstalled)}
      onclick={create}
    >
      <Icon name="save" size={18} />Sauvegarder {scope === 'server'
        ? 'le serveur'
        : titles[scope]}
    </button>
  </article>
  {#if jobText && (busy || jobScope === scope)}
    <p
      class="feedback"
      class:problem={jobError}
      role={jobError ? 'alert' : 'status'}
    >
      {jobScope ? titles[jobScope] + ' · ' : ''}{jobText}
    </p>
  {/if}
  {#if !intent && failure}<p class="feedback problem" role="alert">
      {failure}
    </p>{/if}
  {#if status.backupWarning}
    <p class="feedback problem" role="alert">
      <strong>Archives du serveur</strong> · {status.backupWarning}
    </p>
  {/if}
  {#if status.online === false}
    <p class="feedback" role="status">
      Minecraft est hors ligne. Les archives restent consultables et
      téléchargeables.
    </p>
  {/if}
  <article class="card history">
    <div class="summary">
      <div>
        <h2>Historique</h2>
        <p>
          Les {retained} dernières archives de chaque catégorie sont conservées. La
          plus récente est protégée contre la suppression.
        </p>
      </div>
      <span
        >{visible.length} archive{visible.length > 1 ? 's' : ''} · {size(
          visible.reduce((sum, b) => sum + b.size, 0),
        )}</span
      >
    </div>
    {#if demo}<p class="demo-note">
        Démonstration · Les opérations sont simulées, sans fichier à
        télécharger.
      </p>{/if}
    {#each groups as [day, entries] (day)}
      <section class="day">
        <h3>{day}</h3>
        <ul>
          {#each entries as entry (entry.name)}
            {@const protectedCopy = entry === visible[0] || !entry.canDelete}
            <li>
              <div class="identity">
                <div class="facts">
                  <time datetime={entry.at}
                    >{time.format(new Date(entry.at))}</time
                  >
                  <span>{size(entry.size)}</span>
                  {#if protectedCopy}<span class="protected"
                      ><Icon name="shield" size={14} />Protégée</span
                    >{/if}
                </div>
                {#if entry.name.startsWith('pre-restore-')}
                  <span class="safety">Copie avant restauration</span>
                {/if}
                <small>{entry.name}</small>
              </div>
              <div class="actions">
                {#if !demo}
                  <a
                    download={entry.name}
                    href={'/api/backups/' + encodeURIComponent(entry.name)}
                    aria-label={'Télécharger la sauvegarde du ' + stamp(entry)}
                  >
                    <span class="download"
                      ><Icon name="upload" size={16} /></span
                    >Télécharger
                  </a>
                {/if}
                <button
                  class="secondary"
                  disabled={busy || sending || (scope === 'zero' && !apocalypseInstalled)}
                  onclick={() => review('restore', entry)}
                  aria-label={'Restaurer la sauvegarde du ' + stamp(entry)}
                >
                  <Icon name="refresh" size={15} />Restaurer
                </button>
                <button
                  class="remove"
                  disabled={busy || sending || protectedCopy}
                  title={protectedCopy
                    ? 'La copie la plus récente est protégée'
                    : 'Supprimer cette archive'}
                  aria-label={'Supprimer la sauvegarde du ' + stamp(entry)}
                  onclick={() => review('backup-delete', entry)}
                >
                  <Icon name="trash" size={16} /><span>Supprimer</span>
                </button>
              </div>
            </li>
          {/each}
        </ul>
      </section>
    {:else}
      <div class="vacant">
        <Icon name="box" size={28} />
        <strong>Aucune archive pour {titles[scope]}</strong>
        <p>La première sauvegarde apparaîtra ici avec sa date et sa taille.</p>
      </div>
    {/each}
  </article>
</section>

{#if intent}
  <div class="modal-backdrop" role="presentation">
    <div
      class="modal review"
      use:modal={{
        close: () => {
          if (!sending) close();
        },
      }}
      role="dialog"
      aria-modal="true"
      aria-labelledby="archive-title"
      aria-describedby="archive-details"
      tabindex="-1"
    >
      <div class="modal-heading">
        <h2 id="archive-title">
          {restore
            ? 'Restaurer ' +
              (intent.scope === 'server'
                ? 'le serveur'
                : 'le terrain de ' + titles[intent.scope]) +
              ' ?'
            : 'Supprimer cette archive ?'}
        </h2>
        <button
          bind:this={cancel}
          class="icon-button"
          disabled={sending}
          aria-label="Fermer"
          onclick={close}><Icon name="close" /></button
        >
      </div>
      <div class="selected-copy">
        <strong>{titles[intent.scope]} · {size(intent.archive.size)}</strong>
        <time datetime={intent.archive.at}>{stamp(intent.archive)}</time>
        <small>{intent.archive.name}</small>
      </div>
      <div id="archive-details">
        {#if restore}
          <p>
            Une copie de sécurité sera créée avant le remplacement. Minecraft
            s’arrêtera temporairement pour tout le serveur.
          </p>
          {#if intent.scope === 'server'}
            <p class="problem">
              Tous les mondes, les inventaires, la progression des joueurs, les
              extensions et les réglages de Minecraft reviendront à la date
              choisie.
            </p>
          {:else}
            <p>
              <strong
                >{intent.scope === 'val'
                  ? 'Le monde principal, le Nether et l’End seront remplacés.'
                  : 'Seul le terrain de la ville sera remplacé.'}</strong
              >
              {preserved}
            </p>
            {#if intent.scope === 'zero'}
              <p>Le serveur refusera la restauration si la ville, les profils
                enregistrés ou les vies associées ne correspondent plus à la copie.</p>
            {/if}
            <p class="problem">
              Le contenu des coffres reviendra à cette date. Des objets peuvent
              disparaître ou se retrouver en double. À la reconnexion, des
              joueurs risquent de se retrouver dans un bloc.
            </p>
          {/if}
        {:else}
          <p>
            La suppression est définitive. Les mondes en jeu, les joueurs
            connectés et les autres archives ne seront pas affectés.
          </p>
        {/if}
      </div>
      {#if obsolete}
        <p class="feedback problem" role="alert">
          Cette archive a changé ou n’est plus disponible pour cette opération.
          Ferme cette fenêtre et vérifie l’historique.
        </p>
      {:else if restore && blocked}
        <p class="feedback problem" role="status">{playerNotice}</p>
      {:else}
        <form onsubmit={submit}>
          {#if demo}<p class="demo-note">
              Simulation uniquement. Utilise le code fictif « demo ».
            </p>{/if}
          <label
            >Tape {keyword} pour confirmer
            <input
              autocomplete="off"
              spellcheck="false"
              autocapitalize="characters"
              pattern={keyword}
              bind:value={confirmation}
              required
              disabled={sending}
            />
          </label>
          {#if demo}
            <label
              >Code de démonstration
              <input
                autocomplete="off"
                bind:value={password}
                pattern="demo"
                required
                disabled={sending}
              />
            </label>
          {:else}
            <label
              >Mot de passe du panneau
              <input
                type="password"
                autocomplete="current-password"
                bind:value={password}
                required
                disabled={sending}
              />
            </label>
          {/if}
          {#if failure}<p class="feedback problem" role="alert">
              {failure}
            </p>{/if}
          <button class="destructive" disabled={!canSubmit}
            >{sending
              ? 'Envoi en cours…'
              : restore
                ? 'Restaurer et redémarrer'
                : 'Supprimer définitivement'}</button
          >
        </form>
      {/if}
      <button class="quiet full" disabled={sending} onclick={close}
        >Annuler</button
      >
    </div>
  </div>
{/if}

<style>
  .archives {
    --tone: var(--accent);
    --warn: #ff948b;
    container-type: inline-size;
  }
  [data-scope='val'],
  [data-mode='val'] {
    --tone: #88e4b7;
  }
  [data-scope='zero'],
  [data-mode='zero'] {
    --tone: #ff9588;
  }
  header,
  .overview,
  .summary,
  li {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 20px;
  }
  header {
    margin-bottom: 20px;
  }
  p {
    color: var(--muted);
    font-size: 13px;
    line-height: 1.55;
    margin: 5px 0 0;
  }
  .space,
  .summary > span {
    display: flex;
    align-items: center;
    gap: 7px;
    flex-shrink: 0;
    color: var(--soft);
    font-size: 13px;
    font-variant-numeric: tabular-nums;
  }
  .scope-picker {
    display: grid;
    grid-auto-flow: column;
    grid-auto-columns: minmax(0, 1fr);
    gap: 13px;
  }
  .scope {
    position: relative;
    isolation: isolate;
    overflow: hidden;
    background: var(--surface);
    min-height: 130px;
    border-radius: 15px;
    justify-content: space-between;
    align-items: flex-end;
    text-align: left;
    padding: 17px;
    border-color: var(--border);
    color: #fff;
  }
  .scope img,
  .scope::before,
  .server-mark {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    object-fit: cover;
    z-index: -2;
  }
  .server-mark {
    display: flex;
    align-items: flex-start;
    padding: 21px;
    background-color: #273647;
    background-image:
      linear-gradient(115deg, #10182344, transparent),
      repeating-linear-gradient(45deg, transparent 0 21px, #f9cd7d0f 21px 22px),
      repeating-linear-gradient(-45deg, transparent 0 21px, #f9cd7d0f 21px 22px);
    color: var(--accent);
  }
  .scope::before {
    content: '';
    z-index: -1;
    background: linear-gradient(0deg, #07101af7, #07101ac7 34%, #07101a22 76%);
  }
  .scope[aria-pressed='true'],
  .scope:hover {
    border-color: var(--tone);
  }
  .scope[aria-pressed='true'] {
    box-shadow: inset 0 0 0 1px var(--tone);
  }
  .name {
    display: grid;
    gap: 2px;
  }
  .name strong {
    font-size: 18px;
    font-weight: 700;
    letter-spacing: -0.3px;
  }
  .name small {
    color: #ebf1f8;
    font-size: 12px;
  }
  .quantity {
    border-radius: 8px;
    display: grid;
    place-items: center;
    min-width: 28px;
    height: 28px;
    background: #172534d6;
    border: 1px solid #ffffff3d;
    font-size: 13px;
  }
  .tick {
    position: absolute;
    top: 12px;
    right: 13px;
    background: var(--tone);
    color: #0e1925;
    display: grid;
    place-items: center;
    width: 24px;
    height: 24px;
    border-radius: 50%;
  }
  .overview,
  .history {
    margin-top: 16px;
  }
  .overview {
    border-left: 3px solid var(--tone);
  }
  .overview h2 {
    color: var(--tone);
  }
  .overview p {
    max-width: 76ch;
  }
  .overview .requirements {
    color: var(--soft);
    margin-top: 10px;
  }
  .overview .primary {
    background: var(--tone);
    border-color: var(--tone);
    color: #111a23;
    font-size: 13px;
    min-height: 44px;
    flex: none;
  }
  .overview .primary:hover:not(:disabled) {
    filter: brightness(1.09);
  }
  .summary {
    align-items: baseline;
  }
  .summary p {
    max-width: 78ch;
  }
  .feedback,
  .demo-note {
    color: var(--soft);
    background: var(--surface2);
    padding: 11px 15px;
    border-radius: 10px;
    margin: 12px 0 0;
    overflow-wrap: anywhere;
  }
  .feedback {
    border-left: 3px solid var(--accent);
  }
  .problem {
    color: #ffaaa0;
    border-color: var(--warn);
  }
  .day {
    position: relative;
    margin-left: 5px;
    padding: 24px 0 0 24px;
  }
  .day::before {
    content: '';
    position: absolute;
    top: 0;
    bottom: 0;
    left: 0;
    width: 1px;
    background: var(--border);
  }
  .day:first-of-type::before {
    top: 34px;
  }
  .day:last-of-type::before {
    bottom: 25px;
  }
  h3 {
    position: relative;
    font-size: 14px;
    line-height: 20px;
  }
  h3::first-letter {
    text-transform: uppercase;
  }
  h3::before,
  li::before {
    position: absolute;
    content: '';
    width: 9px;
    height: 9px;
    top: 6px;
    left: -28px;
    background: var(--tone);
    border-radius: 50%;
    box-shadow: 0 0 0 4px var(--surface);
  }
  ul {
    list-style: none;
    padding: 0;
    margin: 3px 0 0;
  }
  li {
    position: relative;
    padding: 14px 0;
    gap: 12px;
  }
  li + li {
    border-top: 1px solid var(--border);
  }
  li::before {
    width: 5px;
    height: 5px;
    left: -26px;
    top: 23px;
    background: var(--muted);
  }
  .identity {
    min-width: 0;
  }
  .facts,
  .protected,
  .actions,
  .actions a {
    display: flex;
    align-items: center;
    gap: 10px;
    flex-wrap: wrap;
  }
  time {
    font-variant-numeric: tabular-nums;
    font-weight: 600;
  }
  .facts > span,
  .identity small,
  .safety,
  .selected-copy small {
    color: var(--muted);
    font-size: 12px;
  }
  .identity small,
  .safety,
  .selected-copy small {
    display: block;
    overflow-wrap: anywhere;
    margin-top: 3px;
  }
  .facts .protected {
    color: var(--tone);
    gap: 4px;
  }
  .safety {
    color: var(--soft);
  }
  .actions {
    flex-shrink: 0;
    gap: 6px;
  }
  .actions a,
  .actions button {
    min-height: 40px;
    padding: 8px 11px;
    font-size: 13px;
    gap: 7px;
  }
  .actions a {
    color: var(--soft);
    border-radius: 9px;
  }
  .actions a:hover {
    background: var(--hover);
    text-decoration: none;
  }
  .download {
    transform: rotate(180deg);
    display: grid;
  }
  .remove:not(:disabled) {
    color: var(--warn);
  }
  .remove:disabled {
    color: var(--muted);
  }
  .vacant {
    display: grid;
    justify-items: center;
    text-align: center;
    padding: 35px 0 18px;
    gap: 8px;
    color: var(--soft);
  }
  .vacant p {
    margin: 0;
  }
  .review {
    --warn: #ff948b;
    width: 515px;
    border-color: var(--border);
  }
  .review p {
    color: var(--soft);
    font-size: 13px;
    margin: 12px 0;
  }
  .review p.problem {
    color: #ffaaa0;
  }
  .review .modal-heading {
    margin-bottom: 14px;
  }
  .selected-copy {
    background: var(--input);
    border: 1px solid var(--border);
    padding: 12px 14px;
    border-radius: 10px;
    display: grid;
    gap: 3px;
  }
  .selected-copy time {
    font-size: 13px;
    font-weight: 400;
  }
  .review form {
    gap: 12px;
    margin: 16px 0 4px;
  }
  .review form p {
    margin: 0;
  }
  .review label {
    font-size: 13px;
  }
  .destructive {
    color: #271311;
    background: var(--warn);
    font-weight: 700;
    min-height: 44px;
  }
  .destructive:hover:not(:disabled) {
    background: #ffb5a9;
  }
  @container (max-width:850px) {
    li {
      flex-direction: column;
      align-items: stretch;
      gap: 8px;
    }
    .day:last-of-type::before {
      bottom: 70px;
    }
    .overview {
      flex-direction: column;
      align-items: flex-start;
      gap: 14px;
    }
    .scope {
      min-height: 125px;
      padding: 13px;
    }
    .name strong {
      font-size: 16px;
    }
    .actions a {
      padding-left: 0;
    }
  }
  @container (max-width:640px) {
    header,
    .summary {
      flex-direction: column;
      align-items: flex-start;
      gap: 8px;
    }
    .scope-picker {
      gap: 7px;
    }
    .scope {
      min-height: 100px;
      padding: 10px 4px;
      justify-content: center;
      text-align: center;
      border-radius: 12px;
    }
    .scope::before {
      background: linear-gradient(
        0deg,
        #08131ef5,
        #08131ebd 36%,
        #08131e11 90%
      );
    }
    .server-mark {
      justify-content: center;
      padding: 17px 0;
    }
    .server-mark :global(svg) {
      width: 33px;
      height: 33px;
    }
    .name strong {
      font-size: 13px;
      letter-spacing: -0.25px;
    }
    .name small,
    .quantity {
      display: none;
    }
    .tick {
      top: 6px;
      right: 6px;
      width: 20px;
      height: 20px;
    }

    .overview,
    .history {
      padding: 16px;
      margin-top: 12px;
    }
    .overview .primary {
      width: 100%;
    }
    .day {
      padding-left: 17px;
    }
    h3::before {
      left: -21px;
    }
    li::before {
      left: -19px;
    }
    .facts {
      gap: 6px 10px;
    }
    .actions {
      gap: 3px;
    }
    .actions a,
    .actions button {
      min-height: 44px;
      padding: 7px;
      font-size: 12px;
      gap: 5px;
    }
    .actions .remove {
      width: 40px;
    }
    .remove span {
      display: none;
    }
  }
  @container (max-width:350px) {
    .name strong {
      font-size: 12px;
    }
    .actions a {
      padding: 5px 3px;
    }
    .actions a .download,
    .actions .secondary :global(svg) {
      display: none;
    }
    .actions button {
      padding: 5px;
    }
  }
</style>
