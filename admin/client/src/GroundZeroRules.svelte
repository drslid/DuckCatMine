<script lang="ts">
  import { tick } from 'svelte';
  import Icon from './Icon.svelte';
  import { asset, fold } from './api';
  import GroundZeroField from './GroundZeroField.svelte';
  import { activeWave, increase, milestones, rewards, threatLevel, threatLimit, wavePreview } from './threat';
  import {
    differences,
    type Preset,
    type Setting,
    type Values,
  } from './ground-zero-settings';
  let { status, busy, act, ask }: any = $props();
  const weapons=[
    {id:'pistol',name:'Pistolet',note:'Précis, maniable, un tir au clic droit. Une balle par tir, F pour recharger.',shots:120},
    {id:'shotgun',name:'Fusil à pompe',note:'Une gerbe de huit plombs pour le combat rapproché, une balle par tir.',shots:96},
    {id:'smg',name:'Mitraillette',note:'Maintiens le clic droit pour tirer en rafale. Mêmes balles que le pistolet.',shots:360},
    {id:'rocket_launcher',name:'Lance-roquettes',note:'Les dégâts de siège touchent les façades et les barricades. Trouvé chargé de 5 à 20 roquettes, F pour recharger.',shots:60},
  ];
  const disabled = $derived(!!busy || status.stale);
  const fields = $derived(
    (status.settingsCatalog || []).filter(
      (s: Setting) => s.group !== 'Bestiaire',
    ) as Setting[],
  );
  const groups = $derived([...new Set(fields.map((s) => s.group))]);
  const presets = $derived(
    Object.entries(status.presets || {}) as [string, Preset][],
  );
  let profile = $state('');
  const matching = $derived(
    presets.find(
      ([, p]) => differences(p, status.settings || {}, fields).length === 0,
    ),
  );
  const selected = $derived(
    presets.find(([id]) => id === profile) ||
      matching ||
      presets.find(([id]) => id === 'normal') ||
      presets[0],
  );
  const changes = $derived(
    selected ? differences(selected[1], status.settings || {}, fields) : [],
  );

  let query = $state('');
  let group = $state('');
  let draft = $state<Values>({});
  let draftsOnly = $state(false);
  const pending = $derived(Object.keys(draft));
  const active = $derived(groups.includes(group) ? group : groups[0]);
  const search = $derived(fold(query.trim()));
  const visible = $derived(
    fields.filter((s) =>
      draftsOnly && pending.length
        ? Object.hasOwn(draft, s.key)
        : search
          ? fold([s.label, s.group, s.key].join(' ')).includes(search)
          : s.group === active,
    ),
  );
  const pendingPreset = $derived(
    selected && pending.some((key) => Object.hasOwn(selected[1].values, key)),
  );
  const liveThreat = $derived(threatLevel(status.threat?.level));
  const maxThreat = $derived(threatLimit(status.threat));
  const currentWave = $derived(activeWave(status.threat));
  let threatInput: HTMLInputElement;
  export function showThreat() {
    threatInput?.scrollIntoView({ block: 'center' });
    threatInput?.focus({ preventScroll: true });
  }
  let level = $state<number | undefined | null>(null);
  const threat = $derived(level === null ? liveThreat : level);
  const hasLevel = $derived(level !== null && (threat !== liveThreat || currentWave?.wave === 0));
  const validLevel = $derived(
    threat >= 1 && threat <= maxThreat && Number.isInteger(threat * 10),
  );
  const preview = $derived(currentWave && hasLevel && validLevel ? wavePreview(threat) : null);
  const view = $derived(preview ?? currentWave);
  async function setThreat() {
    if (!disabled && hasLevel && validLevel && (await act('threat', threat)))
      level = null;
  }
  function selectGroup(name: string) {
    group = name;
    query = '';
    draftsOnly = false;
  }
  export async function showWeatherSettings(key: 'atmosphere' | 'cold-front') {
    selectGroup('Survie');
    await tick();
    const field = document.getElementById('gz-' + key);
    field?.scrollIntoView({ block: 'center' });
    field?.focus({ preventScroll: true });
  }
  $effect(() => {
    for (const key of pending)
      if (draft[key] === status.settings?.[key]) delete draft[key];
    if (!pending.length) draftsOnly = false;
    if (level === liveThreat && currentWave?.wave !== 0) level = null;
  });
</script>

<div class="rules-layout">
  <article class="card difficulty">
    <div class="card-heading">
      <h2>Difficulté</h2>
      <span class="active-profile"
        >En jeu · {matching ? matching[1].label : 'Personnalisée'}</span
      >
    </div>
    {#if selected}
      <p class="muted">
        Choisis un profil pour comparer ses réglages avec la partie en cours.
      </p>
      <div class="presets">
        {#each presets as [id, p] (id)}
          <button
            type="button"
            class="preset"
            aria-pressed={selected[0] === id}
            onclick={() => (profile = id)}
          >
            <Icon
              name={id === 'relaxed'
                ? 'sun'
                : id === 'nightmare'
                  ? 'skull'
                  : 'shield'}
              size={19}
            />
            {p.label}
          </button>
        {/each}
      </div>
      {#if changes.length}
        <div class="comparison">
          <div class="line heading">
            <span
              >{changes.length} modification{changes.length > 1
                ? 's'
                : ''}</span
            >
            <span>En jeu</span>
            <span>{selected[1].label}</span>
          </div>
          <!-- svelte-ignore a11y_no_noninteractive_tabindex (Scrollable comparisons must be keyboard accessible.) -->
          <div
            class="diff"
            role="region"
            aria-label="Modifications du profil"
            tabindex="0"
          >
            {#each changes as change (change.key)}
              <div class="line">
                <span>{change.label}</span>
                <span>{change.current}</span>
                <strong>{change.next}</strong>
              </div>
            {/each}
          </div>
        </div>
        {#if pendingPreset}<p class="warning">
            Certains brouillons concernent ce profil. Ils resteront à vérifier
            après son application.
          </p>{/if}
        <button
          class="primary"
          {disabled}
          onclick={() =>
            ask({
              action: 'preset',
              value: selected[0],
              title: 'Appliquer le profil ' + selected[1].label + ' ?',
              description:
                (changes.length === 1
                  ? 'Le réglage affiché sera modifié'
                  : 'Les ' +
                    changes.length +
                    ' réglages affichés seront modifiés') +
                ' immédiatement. Les autres paramètres restent inchangés.',
            })}
        >
          <Icon name="check" size={16} />Appliquer le profil {selected[1].label}
        </button>
      {:else}
        <p class="matched">
          <Icon name="check" size={18} />Les réglages correspondent déjà à ce
          profil.
        </p>
      {/if}
      <p class="footnote">
        Les infections et sacs en cours conservent leur échéance.
      </p>
    {:else}
      <p class="muted">Aucun profil publié par le serveur.</p>
    {/if}
  </article>
  <article class="card pressure">
    <div class="card-heading">
      <h2>Menace</h2>
      <span class="threat-value"
        >{#if preview}<small>En jeu&nbsp;</small>{/if}{liveThreat.toLocaleString('fr', { minimumFractionDigits: 1 })}
        <small>/ {maxThreat}</small></span
      >
    </div>
    {#if view}
      <p class="muted">Chaque vague renforce les infectés. Toutes les 20 vagues, les survivants gagnent 2 PV et infligent 10 % de dégâts supplémentaires aux infectés.</p>
    {:else}
      <p class="muted">Augmente le niveau pour intensifier la pression des infectés.</p>
    {/if}
    <form
      onsubmit={(e) => {
        e.preventDefault();
        setThreat();
      }}
    >
      <div class="level-controls">
        <input
          type="range"
          min="1"
          max={maxThreat}
          step="0.1"
          aria-label="Ajuster la menace"
          {disabled}
          value={threat ?? liveThreat}
          oninput={(e) => (level = e.currentTarget.valueAsNumber)}
        />
        <input
          type="number"
          min="1"
          max={maxThreat}
          step="0.1"
          aria-label="Niveau de menace"
          bind:this={threatInput}
          required
          value={threat}
          inputmode="decimal"
          {disabled}
          oninput={(e) =>
            (level =
              e.currentTarget.value === ''
                ? undefined
                : e.currentTarget.valueAsNumber)}
        />
      </div>
      {#if view}
        {@const bonuses = rewards(view.wave)}
        <div class="milestones" role="group" aria-label="Paliers des bottes de rapidité">
          {#each milestones as point}
            <button type="button" aria-label={'Voir la vague ' + point} {disabled}
              aria-pressed={view.wave === point} onclick={() => level = point}>{point}</button>
          {/each}
        </div>
        <section class="balance" class:preview={!!preview} aria-label="Équilibre de la vague">
          <strong>
            <Icon name="skull" size={16} />
            {view.wave ? 'Vague ' + view.wave : 'Avant la première vague'}
            <small>{preview ? 'Aperçu' : status.stale ? 'Dernier relevé' : 'En jeu'}</small>
          </strong>
          <dl>
            <div>
              <dt>Infectés</dt>
              <dd>PV {increase(view.healthMultiplier)} · Dégâts {increase(view.damageMultiplier)}</dd>
            </div>
            <div>
              <dt>Survivants</dt>
              <dd>+{bonuses.hp} PV · Dégâts +{bonuses.damagePercent} %</dd>
            </div>
            {#if Number.isFinite(view.rewardMultiplier)}
              <div>
                <dt>Points par infecté éliminé</dt>
                <dd>{increase(view.rewardMultiplier)}</dd>
              </div>
            {/if}
            <div>
              <dt>Bottes de rapidité {bonuses.bootRank}</dt>
              <dd>Vitesse +{bonuses.speedPercent} %</dd>
            </div>
          </dl>
        </section>
        <small class="muted">
          {#if preview}
            La vague et le décompte de Némésis changeront dès la validation.
          {:else}
            Les bottes se trouvent dans le butin. Les bonus indiqués excluent les compétences personnelles.
          {/if}
        </small>
      {/if}
      <div class="level-actions">
        {#if hasLevel}
          <span class="warning"
            >{validLevel ? 'Non enregistré' : 'De 1 à ' + maxThreat + ' par pas de 0,1'}</span
          >
          <button
            type="button"
            class="icon-button"
            disabled={!!busy}
            onclick={() => (level = null)}
            aria-label="Annuler le nouveau niveau"
            ><Icon name="close" size={18} /></button
          >
        {/if}
        <button
          class="secondary"
          disabled={disabled || !hasLevel || !validLevel}>Appliquer</button
        >
      </div>
    </form>
    {#each [{ key: 'pvp', label: 'Combat entre joueurs', icon: 'users', note: status.refuge ? 'Toujours interdit au refuge et entre coéquipiers.' : 'Les coéquipiers ne peuvent pas se blesser.' }, { key: 'destruction', label: 'Destruction par les infectés', icon: 'build', note: 'Les infectés peuvent enfoncer portes, vitres et murs construits.' }] as rule}
      <div class="rule">
        <div>
          <strong><Icon name={rule.icon} size={16} />{rule.label}</strong>
          <small class="muted">{rule.note}</small>
        </div>
        <button
          class="toggle"
          role="switch"
          aria-checked={!!status.rules?.[rule.key]}
          aria-label={rule.label}
          {disabled}
          onclick={() =>
            ask({
              action: rule.key,
              value: !status.rules?.[rule.key],
              title: rule.label,
              description:
                (status.rules?.[rule.key] ? 'Désactiver' : 'Activer') +
                ' cette règle immédiatement ? Les survivants seront informés.',
            })}
        >
          <i></i>
        </button>
      </div>
    {/each}
  </article>

  {#if status.weaponModels}
    <details class="card bestiary"><summary><Icon name="shield" size={18}/><strong>L’arsenal de survie</strong><span>4 armes</span></summary>
      <div class="bestiary-grid arsenal">{#each weapons as weapon}<article><img src={asset(`weapons/${weapon.id}.svg`)} alt={weapon.name} width="84" height="84" loading="lazy"/><div><strong>{weapon.name}</strong><p>{weapon.note}</p><p>{status.items?.find((i:any)=>i.id===weapon.id)?.maxShots || weapon.shots} tirs · atelier mécanique</p></div></article>{/each}</div>
      <p class="muted">Les tirs font monter la visée, surtout au fusil à pompe et au lance-roquettes. S’accroupir réduit le recul. Les modèles nécessitent le pack proposé à la connexion, sans mod. Les armes déjà possédées changent d’apparence en conservant leur usure. Les règles de PvP restent applicables.</p>
    </details>
  {/if}
  <article class="card detailed">
    <div class="card-heading">
      <h2>Réglages de la partie</h2>
      {#if fields.length}
        <div class="filter">
          <Icon name="search" size={18} />
          <input
            type="search"
            placeholder="Rechercher un réglage"
            aria-label="Rechercher un réglage"
            bind:value={query}
            oninput={() => (draftsOnly = false)}
          />
        </div>
      {/if}
    </div>
    {#if fields.length}
      <nav class="categories" aria-label="Groupes de réglages">
        {#each groups as name}
          {@const count = fields.filter(
            (f) => f.group === name && Object.hasOwn(draft, f.key),
          ).length}
          <button
            aria-pressed={!search && !draftsOnly && name === active}
            onclick={() => selectGroup(name)}
          >
            {name}
            {#if count}<span aria-label={count + ' non enregistrés'}
                >{count}</span
              >{/if}
          </button>
        {/each}
      </nav>
      {#if pending.length}
        <div class="unsaved">
          <span role="status"
            >{pending.length} réglage{pending.length > 1
              ? 's non enregistrés'
              : ' non enregistré'}</span
          >
          <button
            aria-pressed={draftsOnly}
            onclick={() => {
              draftsOnly = !draftsOnly;
              query = '';
            }}>{draftsOnly ? 'Retour au groupe' : 'Voir les brouillons'}</button
          >
          <button disabled={!!busy} onclick={() => (draft = {})}
            >Tout annuler</button
          >
        </div>
      {/if}
      {#if search}<p class="muted" role="status">
          {visible.length} résultat{visible.length > 1 ? 's' : ''} dans tous les groupes
        </p>{/if}
      {#if !visible.length}
        <button class="secondary" onclick={() => selectGroup(active)}
          >Effacer la recherche</button
        >
      {/if}
      {#each visible as field (field.key)}
        <GroundZeroField
          {field}
          current={status.settings?.[field.key]}
          bind:draft
          {disabled}
          {act}
        />
      {/each}
    {:else}
      <p class="muted">
        Le serveur n’a pas encore envoyé le catalogue de réglages.
      </p>
    {/if}
  </article>
</div>

<style>
  .bestiary { grid-column:1/-1; }
  .bestiary > summary { display:flex;align-items:center;gap:9px;cursor:pointer;min-height:32px; }
  .bestiary > summary span { color:var(--muted);font-size:11px;margin-left:auto; }
  .bestiary-grid { display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,280px),1fr));gap:10px;margin:12px 0; }
  .arsenal { grid-template-columns:repeat(auto-fit,minmax(min(100%,360px),1fr)); }
  .bestiary-grid article { display:flex;align-items:center;gap:10px;min-width:0;background:var(--surface2);border-radius:10px;padding:8px; }
  .bestiary-grid img { flex:none;image-rendering:pixelated; }
  .bestiary-grid strong { font-size:12px; }
  .bestiary-grid p { font-size:11px;line-height:1.5;color:var(--muted);margin:5px 0 0; }
  .rules-layout {
    display: grid;
    grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
    gap: 16px;
  }
  .detailed {
    grid-column: 1/-1;
  }
  .card.difficulty {
    display: flex;
    flex-direction: column;
    align-items: stretch;
  }
  .difficulty .primary {
    align-self: flex-start;
  }
  .difficulty .footnote {
    margin-top: auto;
    padding-top: 12px;
  }
  .card-heading {
    margin-bottom: 9px;
    flex-wrap: wrap;
    gap: 10px;
  }
  .active-profile {
    color: var(--accent);
    font-weight: 600;
    font-size: 13px;
  }
  p {
    font-size: 13px;
    line-height: 1.55;
  }
  .presets {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 6px;
    margin: 16px 0;
  }
  .preset {
    background: var(--input);
    color: var(--soft);
    border: 1px solid var(--border);
    padding: 12px 4px;
    font-size: 13px;
    font-weight: 600;
  }
  .preset[aria-pressed='true'] {
    color: var(--accent);
    background: color-mix(in srgb, var(--accent) 10%, var(--surface));
    border-color: var(--accent);
  }
  .difficulty,
  .pressure {
    container-type: inline-size;
  }
  .comparison {
    margin: 0 0 16px;
  }
  .diff {
    max-height: 210px;
    overflow: auto;
    scrollbar-width: thin;
  }
  .line {
    display: grid;
    grid-template-columns: minmax(0, 1fr) 56px 83px;
    gap: 8px;
    align-items: center;
    padding: 9px 5px 9px 0;
    border-top: 1px solid var(--border);
    font-size: 12px;
    color: var(--soft);
  }
  .line > :not(:first-child) {
    text-align: right;
    font-variant-numeric: tabular-nums;
  }
  .line strong {
    color: var(--accent);
  }
  .heading {
    font-weight: 600;
    color: var(--muted);
    border: 0;
  }
  .footnote {
    font-size: 12px;
    color: var(--muted);
    margin: 12px 0 0;
  }
  .matched {
    padding: 10px 0;
    display: flex;
    align-items: center;
    gap: 8px;
    color: var(--accent);
  }
  .primary {
    font-size: 13px;
  }
  .threat-value {
    font-size: 20px;
    font-weight: 650;
    color: var(--amber, #ffbe70);
    font-variant-numeric: tabular-nums;
  }
  .threat-value small {
    color: var(--muted);
    font-size: 13px;
  }
  form {
    gap: 8px;
    margin-bottom: 15px;
  }
  .level-controls {
    display: grid;
    grid-template-columns: minmax(0, 1fr) 90px;
    gap: 16px;
    align-items: center;
  }
  .milestones {
    display: grid;
    grid-template-columns: repeat(5, 1fr);
    gap: 5px;
  }
  .milestones button {
    font-variant-numeric: tabular-nums;
    padding: 8px 0;
    border: 1px solid var(--border);
    color: var(--soft);
    background: var(--input);
  }
  .milestones button[aria-pressed='true'],
  .milestones button:hover {
    color: var(--amber, #ffbe70);
    border-color: currentColor;
  }
  .balance {
    padding: 10px 12px;
    background: var(--input);
    border-left: 3px solid var(--accent);
    font-size: 13px;
    font-variant-numeric: tabular-nums;
  }
  .balance strong,
  .balance dl > div {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 3px 8px;
  }
  .balance small {
    color: var(--accent);
    margin-left: auto;
  }
  .balance.preview,
  .balance.preview small {
    border-color: var(--amber, #ffbe70);
    color: var(--amber, #ffbe70);
  }
  .balance dl {
    margin: 8px 0 0;
    color: var(--muted);
  }
  .balance dl > div + div {
    margin-top: 6px;
  }
  .balance dd {
    margin: 0 0 0 auto;
    color: var(--text);
  }
  .level-actions {
    display: flex;
    align-items: center;
    justify-content: flex-end;
    gap: 8px;
  }
  input[type='range'] {
    accent-color: var(--amber, #ffbe70);
    padding: 0;
    cursor: pointer;
  }
  input[type='number'] {
    text-align: center;
    font-size: 16px;
  }
  .warning,
  .unsaved {
    color: var(--amber, #ffbe70);
    font-size: 12px;
  }
  .rule {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding: 16px 0;
    border-top: 1px solid var(--border);
  }
  .rule:last-child {
    padding-bottom: 0;
  }
  .rule strong {
    display: flex;
    gap: 8px;
    align-items: center;
    font-size: 13px;
  }
  .rule small {
    display: block;
    font-size: 12px;
    margin-top: 4px;
  }
  .toggle {
    flex: none;
    padding: 0;
    width: 45px;
    min-height: 42px;
  }
  .toggle i {
    display: flex;
    align-items: center;
    padding: 3px;
    border-radius: 15px;
    width: 43px;
    height: 24px;
    background: var(--surface3);
  }
  .toggle i::before {
    content: '';
    width: 18px;
    height: 18px;
    border-radius: 50%;
    background: var(--soft);
  }
  .toggle[aria-checked='true'] i {
    background: var(--accent);
  }
  .toggle[aria-checked='true'] i::before {
    margin-left: auto;
    background: #0e2029;
  }
  .categories,
  .unsaved {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 3px;
    padding: 6px 0;
  }
  .categories button,
  .unsaved button {
    font-size: 13px;
    padding: 8px 11px;
    color: var(--soft);
  }
  .categories button[aria-pressed='true'] {
    background: var(--surface2);
    color: var(--accent);
    border-color: var(--border);
    font-weight: 600;
  }
  .categories span {
    color: var(--amber, #ffbe70);
  }
  .unsaved span {
    margin-right: auto;
  }
  .unsaved {
    border-top: 1px solid var(--border);
  }
  .filter {
    display: flex;
    align-items: center;
    position: relative;
    min-width: 0;
  }
  .filter :global(svg) {
    position: absolute;
    left: 12px;
    color: var(--muted);
    pointer-events: none;
  }
  .filter input {
    padding-left: 38px;
  }
  @media (max-width: 940px) {
    .rules-layout {
      grid-template-columns: minmax(0, 1fr);
    }
  }
  @media (max-width: 600px) {
    .rules-layout {
      gap: 12px;
    }
    .card {
      padding: 16px;
    }
    .filter {
      width: 100%;
    }
    .categories button {
      font-size: 12px;
      padding: 7px;
    }
    .categories {
      gap: 1px;
    }
  }
  @container (max-width:400px) {
    .preset {
      flex-direction: column;
      gap: 5px;
      font-size: 12px;
    }
    .line {
      font-size: 11px;
      grid-template-columns: minmax(0, 1fr) 46px 68px;
      gap: 5px;
    }
  }
</style>
