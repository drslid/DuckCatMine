<script lang="ts">
  import { api, asset, iconUrl } from './api';
  import { alertLevel, radioError, remaining, teammates, thresholds,
    type HeldItem, type Monitor, type Survivor } from './biometrics';
  import { validPercent } from './ground-zero-live';
  import Icon from './Icon.svelte';
  import SkinFigure from './SkinFigure.svelte';
  import Sprite from './Sprite.svelte';

  let { player, status, age, toast, refresh }: {
    player: Survivor; status: Monitor; age: number;
    toast: (message: string, error?: boolean) => void; refresh: () => Promise<void>;
  } = $props();

  let busy = $state(''), message = $state(''), chosen = $state(''), back = $state(false);
  let acknowledged = $state(0), skinReady = $state(false);
  let pending = $state('');
  const onSkin = (ready: boolean) => { skinReady = ready; };
  const updated = $derived(status.capabilities?.includes('biometrics'));
  const waiting = $derived(acknowledged > 0 && status.generatedAt <= acknowledged &&
    (pending !== 'cure' || player.infectionSeconds != null));
  const disabled = $derived(!updated || !player.canAssist || !!busy || waiting);
  const mates = $derived(teammates(status.survivors, player));
  const destination = $derived(mates.includes(chosen) ? chosen : mates.length === 1 ? mates[0] : '');
  const jet = $derived(player.jetpack);
  const cover = $derived(remaining(player.camouflageSeconds, age));
  const infected = $derived(player.infectionSeconds != null);
  const timeLeft = $derived(remaining(player.infectionSeconds, age));
  const percent = $derived(!infected ? 0 : validPercent(player.infectionPercent) ? player.infectionPercent : null);
  const severity = $derived(alertLevel(percent));
  const stage = $derived(player.infectionStage || thresholds[severity - 1]?.name || 'Incubation');
  const thirsty = $derived(status.settings?.thirst !== false);
  const number = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 2 });
  const problem = $derived(radioError(message));
  const colors = ['#9ec2ce', '#ffcf73', '#ffa566', '#ff706c'];
  const hands = $derived([
    { title: 'Main principale', item: player.mainHand },
    { title: 'Main secondaire', item: player.offHand },
  ]);
  function image(item: HeldItem) {
    return ['pistol', 'shotgun', 'smg', 'rocket_launcher'].includes(item.id)
      ? asset('weapons/' + item.id + '.svg') : iconUrl(item.icon);
  }

  async function assist(action: 'radio' | 'cure' | 'rally') {
    if (disabled || (action === 'radio' && (!message.trim() || problem))
      || (action === 'cure' && !timeLeft) || (action === 'rally' && !destination)) return;
    busy = action;
    try {
      const result = await api('/api/apocalypse/action', 'POST', {
        action, player: player.name,
        ...(action === 'radio' ? { message: message.trim() } : action === 'rally' ? { beside: destination } : {}),
      });
      if (action === 'radio') message = '';
      else {
        acknowledged = result.acknowledgedAt || 0;
        pending = action;
      }
      toast(result.result || 'Intervention confirmée pour ' + player.name + '.');
    } catch (e) {
      toast(e.message, true);
    } finally {
      busy = '';
      void refresh();
    }
  }
</script>

{#snippet gauge(label: string, color: string, value: number | null, max: number, text: string, description = '')}
  <div class="gauge" style:--tone={color}>
    <div class="reading">
      {#if label === 'Vie'}<Sprite name="heart" size={20}/>
      {:else if label === 'Infection'}<Sprite name="zero" size={20}/>
      {:else}
        <svg width="20" height="20" viewBox="0 0 16 16" aria-hidden="true" fill={color} shape-rendering="crispEdges">
          {#if label === 'Soif'}
            <path d="M7 1h2v3h2v2h2v3h1v3h-2v2h-2v1H6v-1H4v-2H2V9h1V6h2V4h2Z"/>
            <path fill="#dcf8ff" d="M5 8h2v3h2v2H6v-1H5z"/>
          {:else}
            <path d="M1 6h2V4h2V3h6v1h2v2h2v4h-2v2h-2v1H5v-1H3v-2H1zm2 1v2h2v2h6V9h2V7h-2V5H5v2zm3-1h4v4H6z" fill-rule="evenodd"/>
            {#if cover > 0}<path d="M1 13h2v-2h2V9h2V7h2V5h2V3h2V1h2v3h-2v2h-2v2H9v2H7v2H5v2H3v1H1Z"/>{/if}
          {/if}
        </svg>
      {/if}
      <strong>{label}</strong>
      {#if description}<span>{description}</span>{/if}
      <b>{text}</b>
    </div>
    {#if value != null && max > 0}
      <div class="track" role="meter" aria-label={label} aria-valuenow={value} aria-valuemin={0} aria-valuemax={max}
        aria-valuetext={description + ' ' + text}>
        <i style:width={Math.min(100, 100 * value / max) + '%'}></i>
        {#if label === 'Infection'}
          {#each thresholds as t}<em style:left={t.at + '%'} title={t.name + ' · ' + t.at + ' %'}></em>{/each}
        {/if}
      </div>
    {/if}
  </div>
{/snippet}

<section aria-label="Moniteur de survie" class="monitor">
  <header>
    <h3><Sprite name="zero" size={23}/> Ground Zero</h3>
    <span>{player.team || 'Sans équipe'}</span>
    <small>Relevé {age === 0 ? 'à l’instant' : 'il y a ' + age + ' s'}</small>
  </header>
  <div class="display">
    <div class="gear">
      <img class="city" src={asset('zero.webp')} alt="" />
      <button class="figure" type="button" aria-label={back ? 'Voir le skin de face' : 'Voir le skin de dos'} onclick={() => back = !back}>
        {#if !skinReady}<span class="initials">{player.name.slice(0, 2)}</span>{/if}
        <SkinFigure onready={onSkin} src={'/api/skins/player-image/' + player.name} label={'Skin de ' + player.name} {back} variant={player.name.charCodeAt(0)} />
        <span><Icon name="refresh" size={13} />{back ? 'Face' : 'Dos'}</span>
      </button>
      <dl>
        {#each hands as hand}
          <div>
            <dt>{hand.title}</dt>
            <dd>
              <span class="slot">{#if hand.item}<img src={image(hand.item)} alt="" />{:else}—{/if}</span>
              {hand.item?.name || (updated ? 'Vide' : 'Inconnue')}{hand.item?.amount > 1 ? ' × ' + hand.item.amount : ''}
            </dd>
          </div>
        {/each}
        <div>
          <dt>Jetpack</dt>
          <dd><span class="slot"><img src={iconUrl('minecraft:elytra')} alt="" /></span>
            {#if !jet}Inconnu{:else if !jet.equipped}Non équipé{:else if jet.fuelLitres <= 0}À sec
            {:else}{jet.active ? 'En vol' : 'Équipé'} · {number.format(jet.fuelLitres)} L{/if}
          </dd>
        </div>
      </dl>
    </div>
    <div class="vitals">
      {@render gauge('Vie', '#ff8185', player.health, player.maxHealth,
        number.format(player.health) + (player.maxHealth ? ' / ' + number.format(player.maxHealth) : '') + ' PV')}
      {@render gauge('Soif', '#76ccff', thirsty ? player.water : null, 100,
        !thirsty ? 'Désactivée' : player.water == null ? 'Inconnue' : player.water + ' %', thirsty && player.water != null ? 'Eau restante' : '')}
      <div>
        {@render gauge('Infection', colors[severity], percent, 100, percent == null ? '—' : percent + ' %', infected ? stage : 'Aucune')}
        <div class="marks" aria-hidden="true">
          {#each thresholds as t}<span class:reached={percent >= t.at} style:left={t.at + '%'}>{t.at} %</span>{/each}
        </div>
      </div>
      {@render gauge('Camouflage', '#6de6bd', cover, 60, cover == null ? 'Inconnu' : cover ? cover + ' s' : 'Inactif')}
    </div>
  </div>
  {#if infected}
    <div role="status" class="alert" style:--tone={colors[severity]}>
      <Icon name="bell" size={17} />
      <strong>{percent === 100 ? 'Zombification' : severity > 0 ? 'Stade ' + severity + ' · ' + stage : stage}</strong>
      <span aria-live="off">{timeLeft > 0 ? timeLeft + ' s pour intervenir' : 'Délai de soin écoulé'}</span>
    </div>
  {/if}
  {#if !updated}
    <p class="notice">Mets à jour Ground Zero pour activer les interventions et lire l’équipement.</p>
  {:else}
    <div class="actions">
      <button class="treat" disabled={disabled || !timeLeft} onclick={() => assist('cure')}>
        <Icon name="heart" size={17}/>{busy === 'cure' ? 'Soin en cours…' : 'Soigner l’infection'}
      </button>
      <div class="rally">
        {#if mates.length > 1}
          <select aria-label="Coéquipier de destination" bind:value={chosen} disabled={disabled}>
            <option value="">Coéquipier…</option>
            {#each mates as name}<option value={name}>{name}</option>{/each}
          </select>
        {/if}
        <button class="secondary" disabled={disabled || !destination} onclick={() => assist('rally')}>
          <Icon name="pin" size={17}/>{busy === 'rally' ? 'Téléportation…' : mates.length === 1
            ? 'Téléporter vers ' + destination : mates.length ? 'Téléporter' : 'Aucun coéquipier disponible'}
        </button>
      </div>
    </div>
    <form onsubmit={(e) => { e.preventDefault(); assist('radio'); }}>
      <label for="private-radio"><Icon name="sound" size={17}/> Radio privée</label>
      <input id="private-radio" maxlength="160" placeholder={'Message pour ' + player.name + ' uniquement'} bind:value={message}
        autocomplete="off" disabled={!!busy || !player.canAssist} aria-invalid={!!problem}/>
      <button type="submit" class="secondary" disabled={disabled || !message.trim() || !!problem}>
        {busy === 'radio' ? 'Envoi…' : 'Envoyer'} <Icon name="arrow" size={16}/>
      </button>
    </form>
    {#if problem}<p class="notice" role="alert">{problem}</p>{/if}
    {#if waiting || !player.canAssist}
      <p class="muted" role="status">{waiting ? 'Intervention confirmée. Actualisation des jauges…' : 'Interventions suspendues pour ce joueur.'}</p>
    {/if}
  {/if}
</section>

<style>
  .monitor {
    container-type: inline-size;
    font-variant-numeric: tabular-nums;
    --well: #0e1926;
    --edge: #314359;
  }
  header, h3, .reading, .alert, label, .rally, form { display: flex; align-items: center; gap: 9px; }
  header { gap: 14px; margin-bottom: 12px; }
  h3 { margin: 0; font: 28px/1 var(--pixel); }
  header span { color: var(--soft); font-weight: 600; font-size: 13px; overflow-wrap: anywhere; }
  header small { margin-left: auto; color: var(--muted); }
  .display { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1.17fr); border-radius: 12px; overflow: hidden; background: var(--well); border: 1px solid var(--edge); }
  .gear { position: relative; isolation: isolate; display: grid; grid-template-columns: 39% 61%; align-items: center; }
  .city, .gear::before { position: absolute; inset: 0; width: 100%; height: 100%; }
  .city { object-fit: cover; object-position: 54% 60%; z-index: -2; }
  .gear::before { content: ''; background: linear-gradient(90deg, #190e1754 20%, #120f19df 53%, var(--well)), linear-gradient(0deg,#080e1b 1%, transparent 35%); z-index: -1; }
  .figure { position: relative; flex-direction: column; border-radius: 6px; justify-self: center; padding: 5px 8px; }
  .figure:hover { background: #070a122f; }
  .figure :global(canvas) { width: 80px; height: 160px; image-rendering: pixelated; filter: drop-shadow(0 5px 0 #0707179c) drop-shadow(0 1px 5px #090e16aa); }
  .figure .initials { position: absolute; top: 30%; font: 32px var(--pixel); }
  .figure span { display: flex; align-items: center; gap: 6px; font-size: 12px; }
  dl { margin: 0; display: grid; gap: 13px; padding: 12px 6px 12px 0; }
  dl div { position: relative; padding-left: 52px; min-height: 44px; display: grid; align-content: center; }
  dt { color: #c3ccdb; font-size: 12px; }
  dd { margin: 0; font-size: 14px; line-height: 1.3; font-weight: 700; overflow-wrap: anywhere; }
  .slot { position: absolute; inset: 50% auto auto 0; transform: translateY(-50%); display: grid; place-items: center; width: 42px; height: 42px; border: 1px solid #596071; box-shadow: inset 0 0 0 2px #121a2a; border-radius: 5px; background: #243146; color: var(--muted); }
  .slot img { width: 32px; height: 32px; image-rendering: pixelated; object-fit: contain; }
  .vitals { display: grid; gap: 14px; padding: 19px 22px 22px 14px; align-content: center; }
  .reading { margin-bottom: 6px; line-height: 1.2; }
  .reading span { color: var(--muted); font-size: 12px; }
  .reading b { margin-left: auto; color: var(--tone); text-align: right; white-space: nowrap; }
  .track { height: 10px; background: #2a394d; position: relative; }
  .track i { display: block; height: 100%; background: var(--tone); box-shadow: inset 0 -3px #0002; transition: width 550ms ease-out, background-color 400ms; animation: reveal .6s ease-out; }
  .track::after { content: ''; position: absolute; inset: 0; background: linear-gradient(90deg, transparent calc(100% - 2px), var(--well) 0) 0 0/5% 100%; }
  .track em { position: absolute; top: -1px; bottom: -3px; width: 2px; margin-left: -2px; background: #dfecff; z-index: 1; }
  .marks { position: relative; height: 16px; }
  .marks span { position: absolute; transform: translateX(-50%); font-size: 11px; top: 4px; color: var(--muted); white-space: nowrap; }
  .marks .reached { color: #ffd298; font-weight: 700; }
  .alert { margin-top: 10px; border-left: 3px solid var(--tone); color: var(--tone); background: color-mix(in srgb,var(--tone) 9%,transparent); padding: 8px 12px; font-size: 13px; }
  .alert span { margin-left: auto; color: var(--text); text-align: right; }
  .actions { margin: 16px 0 12px; display: flex; gap: 12px; }
  .treat { background: var(--positive); color: #0c2e2a; font-weight: 750; flex: 1; }
  .treat:hover:not(:disabled) { background: #99f5d6; }
  .treat:disabled { color: var(--muted); background: var(--input); opacity: 1; }
  .rally { flex: 1.25; }
  .rally button { flex: auto; white-space: nowrap; }
  .rally select { flex: 1; min-width: 130px; }
  form label { flex-direction: row; font-size: 13px; font-weight: 700; color: var(--soft); white-space: nowrap; }
  form input { flex: 1; }
  .actions button, form button { min-height: 42px; }
  @keyframes reveal { from { clip-path: inset(0 100% 0 0); } to { clip-path: inset(0); } }
  @media (prefers-reduced-motion: reduce) {
    .track i { animation: none; transition: none; }
  }
  @container (max-width: 665px) {
    .display { grid-template-columns: 1fr; }
    .gear { grid-template-columns: 36% 64%; }
    .gear::before { background: linear-gradient(90deg, #190e173d 15%, #0e1420e0 65%), linear-gradient(0deg,var(--well), transparent 30%); }
    .figure :global(canvas) { width: 56px; height: 112px; }
    .figure { gap: 4px; }
    dl { gap: 6px; padding-block: 10px; }
    dl div { min-height: 38px; padding-left: 44px; }
    .slot { height: 36px; width: 36px; }
    .slot img { height: 28px; width: 28px; }
    dd { font-size: 13px; }
    dt { font-size: 11px; }
    .vitals { gap: 12px; padding: 6px 15px 15px; }
    .reading { font-size: 13px; }
    .reading span { font-size: 11px; }
    .track { height: 8px; }
    .actions { flex-direction: column; gap: 8px; }
    .rally { flex-wrap: wrap; }
    form { flex-wrap: wrap; }
    form label { width: 100%; }
  }
  @container (max-width: 385px) {
    header { gap: 6px; flex-wrap: wrap; }
    header h3 { font-size: 24px; }
    header small { font-size: 10px; }
    header span { font-size: 11px; }
    .alert { font-size: 12px; gap: 6px; padding: 8px; }
    .alert strong { overflow-wrap: anywhere; }
    .rally button { white-space: normal; overflow-wrap: anywhere; }
    form { display: grid; grid-template-columns: minmax(0, 1fr); gap: 7px; }
    .reading { flex-wrap: wrap; gap: 4px 7px; }
    .reading span { flex: 1; text-align: right; }
    .reading b { margin-left: auto; }
  }
</style>
