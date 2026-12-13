<script lang="ts">
  import { nemesisLabel } from './bestiary';
  import { bagLabel, infectionLabel } from './ground-zero-live';
  import Icon from './Icon.svelte';
  let {
    status,
    choose,
    point,
    journal,
    remaining,
  }: {
    status: any;
    choose: (s: string) => void;
    point: (p: any) => void;
    journal: () => void;
    remaining: (seconds: number, paused?: boolean) => string;
  } = $props();
  let crew = $derived(
    [...(status.survivors || [])].sort(
      (a, b) =>
        (a.infectionSeconds ?? Infinity) - (b.infectionSeconds ?? Infinity) ||
        a.health - b.health,
    ),
  );
  let bags = $derived(
    [...(status.bags || [])].sort((a, b) => a.secondsLeft - b.secondsLeft),
  );
  let resources = $derived([
    ...(status.supplyDrops || []).map((p: any) => ({
      ...p,
      icon: 'box',
      name: p.landed ? 'Caisse au sol' : 'Caisse en vol',
    })),
    ...bags.map((p) => ({ ...p, bagId: p.id, icon: p.guarded ? 'skull' : 'bag', name: bagLabel(p) })),
    ...(status.survivorNpcs || [])
      .filter((n: any) => !n.owner || n.state === 'infected')
      .map((p: any) => ({
        ...p,
        icon: 'users',
        name: p.name + (p.state === 'infected' ? ' · mordu' : ' · en détresse'),
      })),
  ]);
</script>

<div class="watch">
  <div class="line">
    <h2>Survivants <span>{crew.length}</span></h2>
    <button class="quiet" onclick={journal}
      >Journal <Icon name="chevron" size={14} /></button
    >
  </div>
  {#each crew as s (s.name)}
    <button
      class="crew"
      class:injured={s.infectionSeconds != null}
      onclick={() => choose(s.name)}
      aria-label={'Gérer ' + s.name}
      aria-describedby={'gz-vitals-' + s.name + (s.cold ? ' gz-exposure-' + s.name : '')}
    >
      <span class="portrait">{s.name.slice(0, 2)}</span>
      <span class="name"
        ><strong>{s.name}</strong><small
          >{s.inRefuge ? 'Au refuge' : s.sector || 'En exploration'}</small
        >
        {#if s.cold}
          <small id={'gz-exposure-' + s.name} class="cold" class:frozen={s.cold.exposure >= 100}>Froid {s.cold.exposure} %</small>
        {/if}
      </span>
      <span class="vital" id={'gz-vitals-' + s.name}
        >{#if s.infectionSeconds != null}<strong>{infectionLabel(s)}</strong>
          <small>{remaining(s.infectionSeconds)}</small>
        {:else}<span><Icon name="heart" size={14} />{s.health ?? '—'}</span>
          {#if s.water != null}<small>Eau {s.water} %</small>{/if}
        {/if}</span
      >
      <Icon name="chevron" size={16} />
    </button>
  {:else}
    <p>
      {status.stale
        ? 'Les positions sont indisponibles.'
        : status.enabled
          ? 'Personne en ville. Entre dans le scénario depuis le jeu.'
          : 'La partie est en pause.'}
    </p>
    {#if status.enabled && !status.stale}
      <code>/apocalypse join ground_zero</code>
    {/if}
  {/each}
  {#if !status.stale}
    <div class="divider">
      <h2>Signaux radio</h2>
      <Icon name="bell" size={16} />
    </div>
    {#if status.nemesis?.alive}
      <button
        class="signal"
        onclick={() => point({ ...status.nemesis, label: 'Némésis' })}
      >
        <Icon name="skull" /><span
          ><strong>Némésis en chasse</strong><small
            >{nemesisLabel(status.nemesis)}</small
          ></span
        ><Icon name="pin" size={16} />
      </button>
    {/if}
    {#each resources as signal}
      <button
        class="signal"
        class:guarded={signal.guarded}
        onclick={() => point({ ...signal, label: signal.name })}
      >
        <Icon name={signal.icon} size={19} />
        <span
          ><strong>{signal.name}</strong><small
            >X {signal.x} · Z {signal.z}{signal.guarded ? ' · Éliminer le porteur' : ''}</small
          ></span
        >
        {#if signal.secondsLeft != null}<time
            >{remaining(signal.secondsLeft, status.liveMapFresh && signal.icon === "box")}</time
          >{/if}
        <Icon name="pin" size={16} />
      </button>
    {:else}
      <p>
        {status.nextSupplyDropSeconds >= 0 && status.settings?.['supply-drops']
          ? 'Prochain largage dans ' +
            remaining(status.nextSupplyDropSeconds) +
            ' de jeu.'
          : 'Aucun appel de détresse ni colis à récupérer.'}
      </p>
    {/each}
    {#if status.grid && status.settings?.economy}
      <div class="divider">
        <h2>Réseau électrique</h2>
        <Icon name="cpu" size={16} />
      </div>
      <strong class:incident={status.grid.outages > 0} class="power"
        >{status.grid.outages
          ? status.grid.outages +
            (status.grid.outages === 1
              ? ' quartier en panne'
              : ' quartiers en panne')
          : 'Aucune panne signalée'}</strong
      >
      <p>
        En zone chargée · {status.grid.vending} distributeurs, {status.grid
          .pumps} pompes et {status.grid.generators} groupes.
      </p>
    {/if}
    {#if !crew.length && status.events?.length}
      <div class="divider">
        <h2>Dernière activité</h2>
        <Icon name="chat" size={16} />
      </div>
      <p>{status.events[0].text}</p>
    {/if}
  {/if}
</div>

<style>
  .line,
  .divider,
  .crew,
  .signal,
  .vital span {
    display: flex;
    align-items: center;
    gap: 10px;
  }
  .line,
  .divider {
    justify-content: space-between;
  }
  .line {
    margin-bottom: 10px;
  }
  .divider {
    padding-top: 18px;
    border-top: 1px solid var(--border);
    margin: 18px 0 10px;
    color: var(--muted);
  }
  h2 {
    color: var(--text);
    font-size: 16px;
    display: flex;
    gap: 9px;
    align-items: center;
  }
  h2 span {
    color: var(--accent);
    font-size: 13px;
    font-weight: 600;
  }
  .quiet {
    color: var(--accent);
    font-size: 12px;
    padding: 4px;
    gap: 2px;
  }
  .crew,
  .signal {
    text-align: left;
    width: 100%;
    padding: 11px 6px;
    min-height: 58px;
    justify-content: start;
    color: var(--muted);
    font-size: 13px;
    overflow-wrap: anywhere;
  }
  .crew + .crew,
  .signal + .signal {
    border-top: 1px solid #ffffff0e;
  }
  .crew:hover,
  .signal:hover {
    background: var(--hover);
  }
  .crew strong,
  .signal strong {
    color: var(--text);
    display: block;
    font-weight: 650;
  }
  .crew small,
  .signal small {
    display: block;
    color: var(--muted);
    font-size: 11px;
    margin-top: 3px;
    font-weight: 450;
  }
  .portrait {
    display: grid;
    place-items: center;
    flex: none;
    width: 38px;
    height: 38px;
    border-radius: 11px;
    background: #224b53;
    color: #81f1dc;
    font-size: 12px;
    text-transform: uppercase;
    font-weight: 750;
  }
  .name,
  .signal span {
    flex: 1;
  }
  .vital {
    text-align: right;
    font-size: 12px;
    font-variant-numeric: tabular-nums;
  }
  .vital span {
    justify-content: end;
    gap: 4px;
    color: #8ee4c5;
  }
  .crew.injured {
    background: #ff71610d;
    border: 1px solid #ef837d59;
    padding: 10px 6px;
  }
  .crew .cold {
    color: #a4e4ff;
    font-weight: 600;
    font-variant-numeric: tabular-nums;
  }
  .crew .cold.frozen {
    color: #ffbe70;
  }
  .injured .portrait {
    background: #663f42;
    color: #ffc1b8;
  }
  .injured .vital strong,
  .injured .vital small,
  .signal.guarded strong {
    color: #ff978b;
  }
  .injured .vital { max-width: 46%; }
  .power,
  .signal :global(svg:first-child) {
    color: var(--accent);
  }
  .incident,
  time {
    color: #ffbe70;
  }
  time {
    font-size: 12px;
    font-variant-numeric: tabular-nums;
  }
  .power {
    font-size: 13px;
  }
  .watch p,
  code {
    font-size: 12px;
    line-height: 1.55;
    display: block;
    margin: 6px 0;
    color: var(--muted);
    overflow-wrap: anywhere;
  }
  code {
    background: var(--input);
    color: var(--accent);
    padding: 10px;
    border-radius: 8px;
  }
</style>
