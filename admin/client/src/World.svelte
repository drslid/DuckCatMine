<script lang="ts">
  import { onMount } from 'svelte';

  import { api, demo, fold, iconUrl, asset } from './api';

  import { getCatalog } from './catalog';
  import { creatureList } from './creatures';
  import { image as fallbackImage } from './demo-image';

  import Icon from './Icon.svelte';

  import NewGame from './NewGame.svelte';
  import Valley from './Valley.svelte';
  import BuildPreview from './BuildPreview.svelte';

  let {
    initial,
    status,
    refresh,
    openBackups,
    players = [],
    toast,
    start = '',
    policy = 'live',
    openPlayer = (_name: string) => {},
  }: {
    initial: string;
    status: any;
    refresh: () => Promise<void>;
    openBackups: () => void;
    players?: string[];
    toast: any;
    start?: string;
    policy?: string;
    openPlayer?: (name: string) => void;
  } = $props();

  let reset = $state<NewGame>();
  let resetting = $state(false);
  let mode = $state('explore'),
    frame = $state<HTMLIFrameElement>(),
    ready = $state(demo),
    point = $state<any>(null),
    models = $state<any[]>([]),
    model = $state<any>(null),
    mobs = $state<ReturnType<typeof creatureList>>([]),
    catalogLoading = $state(false),
    creature = $state(''),
    count = $state(1),
    search = $state(''),
    busy = $state(false),
    terrain = $state(''),
    checked = $state(false),
    confirmPlacement = $state(false),
    chosenPlayer = $state(''),
    mapError = $state('');

  let toolsOpen = $state(false);

  let sequence = 0,
    checkTimer,
    readyTimer;

  const selectedMob = $derived(mobs.find((m) => m.id === creature));
  const canSpawn = $derived(!!selectedMob && Number.isInteger(count) && count >= 1 && count <= 8);
  let choices = $derived(
    mobs
      .filter((m) => fold(`${m.id} ${m.name}`).includes(fold(search.trim()))),
  );

  async function switchMode(value) {
    mode = value;
    confirmPlacement = false;
    toolsOpen = value === 'build' || value === 'mobs';
    sequence++;
    checked = false;

    if (value === 'build' && !models.length)
      try {
        const result = await api('/api/towers/catalog');
        models = result.towers;
        if (!result.active)
          toast('Le plugin de constructions n’est pas chargé.', true);
      } catch (e) {
        toast(e.message, true);
      }

    if (value === 'mobs' && !mobs.length && !catalogLoading) {
      catalogLoading = true;
      try {
        mobs = creatureList(await getCatalog());
      } catch (e) {
        toast(e.message, true);
      } finally {
        catalogLoading = false;
      }
    }
  }

  function showFallback(img: Element, icon: string) {
    if (img instanceof HTMLImageElement && !img.src.startsWith('data:')) img.src = fallbackImage(icon);
  }

  async function check() {
    const id = ++sequence;
    checked = false;
    terrain = '';

    if (!model || !point || mode !== 'build') return;

    terrain = 'Vérification du terrain…';

    try {
      const result = await api('/api/towers/check', 'POST', {
        id: model.id,
        ...point,
      });
      if (id === sequence) {
        terrain = result.result;
        checked = true;
      }
    } catch (e) {
      if (id === sequence) terrain = e.message;
    }
  }

  function choosePoint(value) {
    point = value;
    confirmPlacement = false;
    clearTimeout(checkTimer);
    checkTimer = setTimeout(check, 200);
  }

  async function place() {
    if (busy || !point || (mode === 'mobs' && !canSpawn)) return;
    busy = true;

    try {
      const result = await api(
        mode === 'build' ? '/api/towers/place' : '/api/mobs/spawn',
        'POST',
        mode === 'build'
          ? { id: model.id, ...point }
          : { mob: creature, ...point, count },
      );
      toast(result.result || `${result.spawned} créature(s) apparue(s).`);
      confirmPlacement = false;
      toolsOpen = false;
      checked = false;
    } catch (e) {
      toast(e.message, true);
    } finally {
      busy = false;
    }
  }

  async function upload(event) {
    const file = event.currentTarget.files?.[0];

    if (!file) return;

    if (!/\.schem$/i.test(file.name) || file.size > 1048576) {
      toast('Choisis un fichier .schem de 1 Mio maximum.', true);
      return;
    }

    busy = true;

    try {
      const bytes = new Uint8Array(await file.arrayBuffer());
      let raw = '';

      for (let i = 0; i < bytes.length; i += 8192)
        raw += String.fromCharCode(...bytes.subarray(i, i + 8192));

      const result = await api('/api/towers/upload', 'POST', {
        filename: file.name,
        data: btoa(raw),
      });

      models = [...models, result.tower];
      model = result.tower;
      toast('Construction importée. Choisis son emplacement.');
      check();
    } catch (e) {
      toast(e.message, true);
    } finally {
      busy = false;
    }
  }

  async function center() {
    if (!chosenPlayer) {
      toast('Choisis un joueur à suivre.');
      return;
    }

    try {
      const { status: s } = await api(
        `/api/players/${chosenPlayer}/details?section=none`,
      );
      if (frame?.contentWindow)
        frame.contentWindow.location.hash = `#${s.world}:${s.x}:${s.y}:${s.z}:280:0:0:0:0:flat`;
    } catch (e) {
      toast(e.message, true);
    }
  }

  onMount(() => {
    if (initial !== 'explore') switchMode(initial);
    const receive = (event) => {
      if (
        event.origin !== location.origin ||
        event.source !== frame?.contentWindow ||
        event.data?.source !== 'duckcatmine-map-picker'
      )
        return;

      if (event.data.type === 'ready') {
        ready = true;
        clearTimeout(readyTimer);
        mapError = '';
      }

      if (event.data.type === 'point') {
        const { world, x, y, z } = event.data;
        if (
          ['world', 'world_the_nether', 'world_the_end'].includes(world) &&
          [x, y, z].every(Number.isInteger)
        )
          choosePoint({ world, x, z });
      }

      if (event.data.type === 'clear') {
        point = null;
        checked = false;
        confirmPlacement = false;
      }
    };

    window.addEventListener('message', receive);

    readyTimer = setTimeout(() => {
      if (!ready)
        mapError =
          'La carte met du temps à répondre. Vérifie que BlueMap est démarré.';
    }, 20000);

    return () => {
      window.removeEventListener('message', receive);
      clearTimeout(checkTimer);
      clearTimeout(readyTimer);
    };
  });
</script>

<header class="val-banner">
  <img src={asset('val.webp')} alt="" />
  <div>
    <h1>Val d’Aube</h1>
    <p>Survie classique</p>
  </div>
  <div class="val-actions">
    <button class="secondary" onclick={openBackups}><Icon name="save" size={17} />Sauvegardes</button>
    <button class="secondary" disabled={resetting || busy || !status?.observedAt} onclick={() => reset?.show()}>
      <Icon name="refresh" size={17} />Nouvelle partie
    </button>
  </div>
</header>
<NewGame mode="val" {status} bind:this={reset} bind:pending={resetting}
  refresh={() => { point = null; checked = false; if (frame) frame.src = frame.src; void refresh(); }} />
<nav class="val-tabs" aria-label="Administration de Val d’Aube">
  {#each [['explore', 'map', 'Explorer'], ['build', 'build', 'Construire'], ['mobs', 'paw', 'Créatures'], ['rules', 'sun', 'Climat et règles']] as [id, icon, label]}
    <button
      class:active={mode === id}
      aria-pressed={mode === id}
      onclick={() => switchMode(id)}
      ><Icon name={icon} size={18} />{label}</button
    >
  {/each}
</nav>
{#if mode === 'rules'}<Valley {status} {toast} {refresh} />{/if}
<div hidden={mode === 'rules'}>
  <div
    class="world-workspace"
    class:with-tools={mode === 'build' || mode === 'mobs'}
  >
    <div class="world-map-panel">
      <div class="map-toolbar">
        <span class="status-dot"></span><strong
          >{demo
            ? 'Un aperçu de votre prochain monde'
            : 'Votre monde en direct'}</strong
        >
        <div class="spacer"></div>
        <select
          aria-label="Joueur à voir sur la carte"
          bind:value={chosenPlayer}
          ><option value="">Voir un joueur…</option>{#each players as p}<option
              >{p}</option
            >{/each}</select
        ><button
          class="icon-button"
          title="Centrer sur le joueur"
          onclick={center}><Icon name="pin" /></button
        >
        {#if chosenPlayer}<button
            class="icon-button"
            title="Ouvrir la fiche du joueur"
            aria-label="Ouvrir la fiche du joueur"
            onclick={() => openPlayer(chosenPlayer)}
            ><Icon name="users" /></button
          >{/if}
      </div>

      <div class="world-map">
        {#if demo}<svg
            class="demo-map"
            viewBox="0 0 800 600"
            preserveAspectRatio="xMidYMid slice"
            role="img"
            aria-label="Capture d’un monde Minecraft réel. Cliquer pour tester un emplacement."
          >
            <image
              href={asset('../screens/world-real.jpg')}
              width="800"
              height="600"
              preserveAspectRatio="xMidYMid slice"
            />
            {#each [[440, 220, 'Alex'], [250, 380, 'Sam']] as [x, y, name]}<g
                transform={`translate(${x} ${y})`}
                ><circle
                  r="12"
                  fill="#c8ee8c"
                  stroke="#162b23"
                  stroke-width="4"
                /><text y="-24" text-anchor="middle" fill="white" font-size="16"
                  >{name}</text
                ></g
              >{/each}{#if point}<g
                transform={`translate(${point.x + 400} ${point.z + 300})`}
                ><circle r="12" fill="#efbd83" /><circle
                  r="22"
                  fill="none"
                  stroke="#efbd83"
                  stroke-width="3"
                /></g
              >{/if}<rect
              width="800"
              height="600"
              fill="transparent"
              role="button"
              tabindex="0"
              aria-label="Choisir un emplacement sur la carte"
              onclick={(e) => {
                const r = e.currentTarget.getBoundingClientRect();
                choosePoint({
                  world: 'world',
                  x: Math.round(((e.clientX - r.left) / r.width) * 800 - 400),
                  z: Math.round(((e.clientY - r.top) / r.height) * 600 - 300),
                });
              }}
              onkeydown={(e) => {
                if (e.key === 'Enter')
                  choosePoint({ world: 'world', x: 0, z: 0 });
              }}
            /></svg
          >
        {:else}<iframe
            bind:this={frame}
            src={`/map-picker-view/${start}`}
            title="Carte unique du serveur et des joueurs en temps réel"
            referrerpolicy="same-origin"
          ></iframe>{#if !ready}<div class="map-status" role="status">
              <Icon name="map" size={30} />
              <p>{mapError || 'Ouverture de la carte…'}</p>
            </div>{/if}{/if}
      </div>
      <div class="mobile-world-actions">
        {#if mode === 'build' || mode === 'mobs'}<button
            class="secondary"
            onclick={() => {
              confirmPlacement = false;
              toolsOpen = true;
            }}
            >{mode === 'build'
              ? model?.name || 'Choisir un modèle'
              : selectedMob?.name || 'Choisir une créature'}</button
          ><button
            class="primary"
            disabled={!ready ||
              !point ||
              busy ||
              (mode === 'build' ? !checked : !canSpawn)}
            onclick={() => {
              confirmPlacement = true;
              toolsOpen = true;
            }}>{mode === 'build' ? 'Poser ici' : 'Faire apparaître ici'}</button
          >{/if}
      </div>
      <div class="map-caption">
        <Icon name="pin" />{point
          ? `Point choisi · X ${point.x} · Z ${point.z}`
          : demo
            ? 'Capture d’un monde joué · joueurs et actions simulés dans la démo.'
            : mode === 'explore'
              ? policy === 'idle'
                ? 'Joueurs en direct. Terrain actualisé hors partie.'
                : 'Les positions des joueurs sont affichées sur cette carte.'
              : 'Touche la carte pour choisir un emplacement.'}
      </div>
    </div>

    {#if mode === 'build' || mode === 'mobs'}<button
        class="tool-backdrop"
        class:open={toolsOpen}
        aria-label="Fermer le choix sur la carte"
        onclick={() => (toolsOpen = false)}
      ></button>
      <aside
        class="world-tools"
        class:tools-open={toolsOpen}
        class:confirming={confirmPlacement}
      >
        <button
          class="icon-button world-tools-close"
          aria-label="Revenir à la carte"
          onclick={() => (toolsOpen = false)}><Icon name="close" /></button
        >
        <h2>
          {confirmPlacement
            ? mode === 'build' ? 'Confirmer la pose' : 'Confirmer l’apparition'
            : mode === 'build'
              ? 'Choisir une construction'
              : 'Choisir une créature'}
        </h2>

        {#if mode === 'build'}<div class="build-grid">
            {#each models as tower}<button
                class="build-tile"
                class:selected={model?.id === tower.id}
                onclick={() => {
                  model = tower;
                  toolsOpen = false;
                  check();
                }}
                ><BuildPreview {tower} /><strong>{tower.name}</strong><small
                  >{tower.width} × {tower.height} × {tower.length}{tower.defensive
                    ? ` · portée ${tower.range}`
                    : ''}</small
                ></button
              >{/each}
          </div>
          <label class="upload-button secondary"
            ><Icon name="build" />Importer un .schem<input
              type="file"
              accept=".schem"
              onchange={upload}
              disabled={busy}
            /></label
          ><small class="muted"
            >1 Mio maximum. L’aperçu du fichier est généré avant la pose.</small
          >
        {:else}<div class="catalog-search">
            <Icon name="search" /><input
              type="search"
              bind:value={search}
              placeholder="Cheval, villageois, zombie…"
              aria-label="Rechercher une créature"
            />
          </div>
          <div class="creature-grid">
            {#each choices as m (m.id)}<button
                aria-pressed={creature === m.id}
                class="item-tile"
                class:selected={creature === m.id}
                onclick={() => {
                  confirmPlacement = false;
                  creature = m.id;
                  toolsOpen = false;
                }}
                ><img src={iconUrl(m.icon)} alt="" loading="lazy"
                  onerror={(e) => showFallback(e.currentTarget, m.icon)} /><span
                  >{m.name}</span
                ></button
              >{:else}
                <p class="empty-mobs muted" role="status">{catalogLoading ? 'Chargement des créatures…' :
                  mobs.length ? 'Aucune créature trouvée.' : 'Catalogue indisponible.'}</p>
              {/each}
          </div>
          <label
            >Nombre de créatures<input
              type="number"
              min="1"
              max="8"
              step="1"
              oninput={() => (confirmPlacement = false)}
              bind:value={count}
            /></label
          >{/if}

        <div class="placement">
          {#if mode === 'mobs'}
            {#if selectedMob}
              {#key selectedMob.icon}
                <div class="chosen-mob">
                  <img src={iconUrl(selectedMob.icon)} alt=""
                    onerror={(e) => showFallback(e.currentTarget, selectedMob.icon)} />
                  <strong>{selectedMob.name}</strong>
                </div>
              {/key}
            {/if}
            <p class="muted">{canSpawn || !selectedMob ? 'Choisis une zone chargée, près d’un joueur en jeu.' : 'Choisis un nombre entier de 1 à 8.'}</p>
          {/if}
          <small>EMPLACEMENT</small><strong
            >{point
              ? `X ${point.x} · Z ${point.z}`
              : 'Choisis un point sur la carte'}</strong
          >{#if terrain}<p class:success={checked}>
              {terrain.replace(/^DCTOWER:/, '')}
            </p>{/if}{#if confirmPlacement}<p>
              Confirmer {mode === 'build'
                ? `la pose de ${model.name}`
                : `l’apparition de ${count} × ${selectedMob?.name}`} ici ?
            </p>
            <div class="inline">
              <button class="primary" disabled={busy} onclick={place}
                >Confirmer</button
              ><button class="quiet" onclick={() => (confirmPlacement = false)}
                >Annuler</button
              >
            </div>{:else}<button
              class="primary full"
              disabled={!ready ||
                !point ||
                busy ||
                (mode === 'build' ? !checked : !canSpawn)}
              onclick={() => (confirmPlacement = true)}
              >{mode === 'build'
                ? 'Construire ici'
                : 'Faire apparaître ici'}</button
            >{/if}
        </div>
      </aside>{/if}
  </div>
</div>

<style>
  .creature-grid .item-tile img,
  .chosen-mob img {
    width: 36px;
    height: 36px;
    image-rendering: pixelated;
  }
  .creature-grid .item-tile span {
    font-size: 11px;
  }
  .empty-mobs {
    grid-column: 1 / -1;
  }
  .chosen-mob {
    display: flex;
    align-items: center;
    gap: 12px;
  }
  .val-banner {
    min-height: 170px;
    flex-wrap: wrap;
    position: relative;
    display: flex;
    align-items: center;
    gap: 16px;
    justify-content: space-between;
    padding: 25px 28px;
    border-radius: 16px;
    isolation: isolate;
    overflow: hidden;
    background: #183847;
    color: #fff;
  }
  .val-actions { display: flex; flex-wrap: wrap; gap: 6px; }
  .val-banner img,
  .val-banner::before {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    object-fit: cover;
    object-position: 55% 40%;
    z-index: -2;
  }
  .val-banner::before {
    content: '';
    z-index: -1;
    background:
      linear-gradient(90deg, #091925de, transparent 71%),
      linear-gradient(0deg, #0d182d80, transparent 50%);
  }
  .val-banner h1 {
    font: 400 clamp(44px, 5vw, 68px)/1 var(--pixel);
    letter-spacing: 0;
    text-shadow: 0 3px #142130;
  }
  .val-banner p {
    margin: 5px 0 0;
    font-weight: 650;
    color: #c7fce0;
  }
  .val-banner button {
    background: #0b1c2dd9;
    border-color: #fff6;
  }
  .val-tabs {
    display: flex;
    gap: 8px;
    border-bottom: 1px solid var(--border);
    margin: 14px 0 18px;
  }
  .val-tabs button {
    border-radius: 0;
    font-weight: 650;
    border-bottom: 3px solid transparent;
    color: var(--muted);
    padding: 12px 14px;
  }
  .val-tabs button.active {
    border-bottom-color: currentColor;
    color: var(--positive);
  }
  @media (max-width: 680px) {
    .val-tabs {
      display: grid;
      grid-template-columns: repeat(4, 1fr);
      gap: 0;
    }
    .val-tabs button {
      padding: 9px 2px;
      flex-direction: column;
      font-size: 11px;
      gap: 5px;
      line-height: 1.15;
      justify-content: start;
    }
    .val-banner {
      min-height: 140px;
      align-content: space-between;
      padding: 15px;
      align-items: end;
      gap: 4px;
    }
    .val-banner button {
      font-size: 11px;
      padding: 6px;
      gap: 4px;
      align-self: start;
    }
    .val-banner h1 {
      font-size: clamp(32px, 9vw, 44px);
    }
    .val-banner p {
      font-size: 12px;
    }
  }
</style>
