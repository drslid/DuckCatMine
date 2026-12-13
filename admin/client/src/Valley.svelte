<script lang="ts">
  import { command, demo } from './api';
  import Icon from './Icon.svelte';
  let {
    status,
    refresh,
    toast,
  }: {
    status: any;
    refresh: () => Promise<void>;
    toast: (text: string, error?: boolean) => void;
  } = $props();
  let active = $state(''),
    feedback = $state('');
  const times = [
    ['day', 'Jour', 'sun'],
    ['noon', 'Midi', 'sun'],
    ['night', 'Nuit', 'moon'],
    ['midnight', 'Minuit', 'moon'],
  ];
  const weather = [
    ['clear', 'Beau temps'],
    ['rain', 'Pluie'],
    ['thunder', 'Orage'],
  ];
  const rules = [
    ['advance_time', 'Cycle jour et nuit'],
    ['keep_inventory', 'Conserver les objets après la mort'],
    ['spawn_mobs', 'Apparition de créatures'],
    ['mob_griefing', 'Dégâts des créatures sur les blocs'],
  ];
  async function apply(input: string, label: string) {
    if (active || !status.online) return;
    active = input;
    feedback = '';
    try {
      const answer = await command(
        (demo ? '' : 'execute in minecraft:overworld run ') + input,
      );
      if (
        !demo &&
        !/^(?:Set .*? to |Game rule .*? (?:is now set to|has been updated to)|Changed the weather)/i.test(
          answer.result?.trim(),
        )
      )
        throw new Error(answer.result || 'Aucune confirmation du serveur.');
      feedback = label;
      await refresh();
    } catch (e) {
      toast(e.message, true);
    } finally {
      active = '';
    }
  }
</script>

<div class="land-controls">
  <article class="card">
    <h2>Ciel de Val d’Aube</h2>
    <p>Les changements sont immédiats dans le monde de surface.</p>
    <h3>Heure</h3>
    <div class="picks">
      {#each times as [key, title, icon]}
        <button
          class="secondary"
          disabled={!!active || !status.online}
          onclick={() => apply('time set ' + key, 'Heure modifiée · ' + title)}
          ><Icon name={icon} size={17} />{title}</button
        >
      {/each}
    </div>
    <h3>Météo</h3>
    <div class="picks">
      {#each weather as [key, title]}
        <button
          class="secondary"
          disabled={!!active || !status.online}
          onclick={() => apply('weather ' + key, 'Météo modifiée · ' + title)}
          ><Icon
            name={key === 'clear' ? 'sun' : 'cloud'}
            size={17}
          />{title}</button
        >
      {/each}
    </div>
  </article>
  <article class="card">
    <h2>Règles de survie</h2>
    <p>
      Ces règles s’appliquent à la surface. Ground Zero garde ses propres
      réglages.
    </p>
    {#each rules as [key, title]}
      {@const value = status.gamerules?.[key]}
      <div class="line">
        <strong>{title}</strong>
        <button
          class="secondary"
          class:enabled={value === 'true'}
          role="switch"
          aria-label={title}
          aria-checked={value === 'true'}
          disabled={!!active ||
            !status.online ||
            !['true', 'false'].includes(value)}
          onclick={() =>
            apply(
              'gamerule ' + key + ' ' + (value !== 'true'),
              title + ' · ' + (value === 'true' ? 'désactivé' : 'activé'),
            )}
        >
          {value === 'true'
            ? 'Activé'
            : value === 'false'
              ? 'Désactivé'
              : 'Indisponible'}
        </button>
      </div>
    {/each}
  </article>
  <span role="status">{active ? 'Modification en cours…' : feedback}</span>
</div>

<style>
  .land-controls {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(min(345px, 100%), 1fr));
    gap: 18px;
  }
  .land-controls span {
    grid-column: 1/-1;
    color: var(--positive);
  }
  h3 {
    margin: 21px 0 11px;
  }
  p {
    color: var(--muted);
  }
  .line,
  .picks {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
  }
  .line {
    border-top: 1px solid var(--border);
    padding: 11px 0;
    justify-content: space-between;
  }
  .line button {
    font-size: 13px;
    width: 108px;
    padding-inline: 5px;
  }
  .enabled {
    color: var(--positive);
    background: #173737;
  }
  @media (max-width: 510px) {
    .picks {
      display: grid;
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }
    .picks button {
      font-size: 13px;
      padding: 8px 4px;
    }
    .line {
      flex-wrap: nowrap;
    }
    .line button {
      flex-shrink: 0;
      width: 96px;
      font-size: 12px;
    }
  }
</style>
