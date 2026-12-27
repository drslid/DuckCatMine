(() => {
  if (window.parent === window || !window.bluemap?.events) return;
  const parentOrigin = window.location.origin;
  const requestedMap = new URLSearchParams(window.location.search).get('scenario');
  const scenarioMap = /^[a-z0-9_-]{1,48}$/i.test(requestedMap || '') ? requestedMap : null;
  const markerLabel = new URLSearchParams(window.location.search).has('construction') ? '▦ Construction à poser' : '📍 Point choisi';
  const report = (type, detail = {}) => window.parent.postMessage({ source: 'duckcatmine-map-picker', type, ...detail }, parentOrigin);
  if (scenarioMap && window.document?.head) {
    const style = window.document.createElement('style');
    // BlueMap's HTML renderer is a pointer-transparent overlay by default.
    style.textContent = '.bm-marker-player{pointer-events:auto!important;cursor:pointer;touch-action:manipulation}'
      + '.dc-infected-dot{display:block;width:8px;height:8px;background:#f57f73;border:1.5px solid #17241c;border-radius:50%;box-shadow:0 0 0 1px #f57f7355;pointer-events:auto}'
      // BlueMap 5.31 interprets anchor as pixels. Centre symbols of differing widths in CSS.
      + '.dc-centered{transform:translate(-50%,-50%)}.dc-captioned{transform:translate(-50%,-8px)}'
      + '.dc-infected-elite{background:#f4b65f;width:10px;height:10px}.dc-infected-boss{background:#c49af8;width:12px;height:12px;border-radius:3px}'
      + '.dc-infected-nemesis{background:#ff2a2a;width:16px;height:16px;border-radius:3px;box-shadow:0 0 0 3px #ff2a2a66}'
      + '.dc-drop{display:flex;flex-direction:column;align-items:center;gap:3px;pointer-events:none}'
      + '.dc-drop i{display:block;width:14px;height:14px;background:#91ed77;border:2px solid #17241c;box-shadow:0 0 0 2px #91ed7766}'
      + '.dc-drop.dc-extraction i{background:#ffe294;border-radius:50%;box-shadow:0 0 0 3px #ffe29466}.dc-drop.dc-extraction b{color:#ffe294}'
      + '.dc-live{display:grid;place-items:center;box-sizing:border-box;width:14px;height:14px;pointer-events:auto;color:#141d23;border:2px solid #141d23;box-shadow:0 1px 3px #0009}'
      + '.dc-noise{border-radius:50%;background:#ffbf50;box-shadow:0 0 0 2px #ffbf5077}'
      + '.dc-shot{background:#ff812e;transform:rotate(45deg) scale(.85);box-shadow:0 0 0 2px #ff812e77}'
      + '.dc-siege{background:#ff7868;min-width:18px;width:auto;height:18px;padding:0 3px;border-radius:4px;font:900 11px/1 system-ui}'
      + '.dc-vehicle{width:18px;height:16px;background:#102832;color:#55f2d0;border:1px solid #55f2d0;border-radius:4px}'
      + '.dc-vehicle.occupied{background:#55f2d0;color:#141d23;border-color:#141d23;box-shadow:0 0 0 2px #55f2d077}'
      + '.dc-vehicle.wreck{opacity:.7;border-style:dashed}'
      + '.dc-metro{width:20px;height:20px;font:800 11px/1 system-ui;border-radius:50%}'
      + '.dc-drop b,.dc-site b,.dc-npc b{font:800 11px system-ui;color:#fff;background:#17241ccc;border-radius:6px;padding:2px 6px;white-space:nowrap}'
      + '.dc-npc{display:flex;flex-direction:column;align-items:center;gap:2px;pointer-events:none}.dc-npc i{display:block;width:10px;height:10px;border-radius:50%;background:#ffd54a;border:2px solid #17241c}'
      + '.dc-npc.carrier i{background:#ff9aaf;border-color:#651d33;transform:rotate(45deg);border-radius:1px}.dc-npc.carrier b{background:#651d33}'
      + '.dc-npc.sick i{background:#9ccc3c}.dc-site{display:flex;flex-direction:column;align-items:center;gap:2px;pointer-events:none}'
      + '.dc-site i{display:block;width:16px;height:16px;background:#7d8790;border:2px solid #17241c;border-radius:3px}';
    window.document.head.appendChild(style);
  }
  // BlueMap versions can consume marker clicks before publishing a 3D interaction event.
  // Listen to their native player label as well, only in the dedicated scenario embed.
  if (scenarioMap) window.document?.addEventListener('click', (event) => {
    const marker = event.target?.closest?.('.bm-marker-player');
    const name = marker?.querySelector('.bm-player-name')?.textContent?.trim();
    if (!/^[A-Za-z0-9_]{3,16}$/.test(name || '')) return;
    event.preventDefault();
    event.stopPropagation();
    report('player', { name });
  }, true);
  const markers = new window.BlueMap.MarkerSet('duckcatmine-spawn-point');
  markers.data.toggleable = false;
  window.bluemap.mapViewer.markers.add(markers);
  const discard = (layer, marker) => {
    // MarkerSet.remove disposes the mesh or HTML, but 5.31 leaves its CSS2D wrapper in the DOM.
    layer.remove(marker);
    marker.elementObject?.element?.remove();
  };
  let pin = null;
  const clear = () => {
    if (pin) discard(markers, pin);
    pin = null;
    report('clear');
  };
  let infectedLayer = null;
  const infectedMarkers = new Map();
  const escapeLabel = value => String(value).replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
  const redraw = () => { if (typeof window.bluemap.mapViewer.redraw === 'function') window.bluemap.mapViewer.redraw(); };
  const infectedVisibility = () => {
    if (infectedLayer) infectedLayer.visible = infectedMarkers.size > 0 && window.bluemap.mapViewer.map?.data?.id === scenarioMap;
  };
  const updateInfected = data => {
    if (!scenarioMap || data.world !== scenarioMap) return;
    if (data.visible !== true) {
      const changed = infectedMarkers.size > 0;
      for (const {marker} of infectedMarkers.values()) discard(infectedLayer, marker);
      infectedMarkers.clear(); infectedVisibility();
      if (changed) redraw();
      return;
    }
    const points = Array.isArray(data.points) ? data.points.slice(0,512) : [];
    const active = new Set();
    let changed = false;
    for (const p of points) {
      if (!p || typeof p.id !== 'string' || !/^[a-f0-9-]{36}$/i.test(p.id) || typeof p.type !== 'string'
          || !/^[a-z][a-z0-9_-]{0,47}$/.test(p.type) || ![p.x,p.y,p.z].every(n => typeof n === 'number' && Number.isFinite(n) && Math.abs(n) <= 30000000)) continue;
      active.add(p.id);
      const label = typeof data.labels?.[p.type] === 'string' ? data.labels[p.type].slice(0,80) : p.type;
      let entry = infectedMarkers.get(p.id);
      if (!entry || entry.label !== label || entry.type !== p.type) {
        if (!infectedLayer) {
          infectedLayer = new window.BlueMap.MarkerSet('duckcatmine-infected');
          infectedLayer.data.toggleable = false;
          window.bluemap.mapViewer.markers.add(infectedLayer);
        }
        const marker = entry?.marker || new window.BlueMap.HtmlMarker('dc-infected-' + p.id);
        const kind = p.type === 'nemesis' ? 'dc-infected-nemesis' : ['abomination','smiler'].includes(p.type) ? 'dc-infected-boss' : ['howler','breaker','runner','pursuer'].includes(p.type) ? 'dc-infected-elite' : '';
        marker.updateFromData({position:{x:p.x,y:p.y+1.5,z:p.z},label,listed:false,sorting:-20,anchor:{x:0,y:0},classes:['dc-centered'],
          html:`<span class="dc-infected-dot ${kind}" role="img" aria-label="${escapeLabel(label)}" title="${escapeLabel(label)}"></span>`});
        if (!entry) infectedLayer.add(marker);
        infectedMarkers.set(p.id,{marker,label,type:p.type});
        changed = true;
      } else if (entry.marker.position.x !== p.x || entry.marker.position.y !== p.y+1.5 || entry.marker.position.z !== p.z) {
        entry.marker.position.set(p.x,p.y+1.5,p.z);
        changed = true;
      }
    }
    for (const [id,entry] of infectedMarkers) if (!active.has(id)) {
      discard(infectedLayer, entry.marker); infectedMarkers.delete(id); changed = true;
    }
    infectedVisibility();
    if (changed) redraw();
  };
  // Reconcile by stable id. A position-only update must not rebuild hundreds of HTML elements.
  let overlayLayer = null;
  const overlayMarkers = new Map();
  let dropClock = null;
  const finite = n => typeof n === 'number' && Number.isFinite(n) && Math.abs(n) <= 30000000;
  const isPoint = p => typeof p?.id === 'string' && /^[a-z0-9_:.-]{1,128}$/i.test(p.id) && [p.x,p.y,p.z].every(finite);
  const carIcon = '<svg aria-hidden="true" width="14" height="12" viewBox="0 0 14 12" fill="currentColor"><path fill-rule="evenodd" d="M3 1h8l2 4h1v5h-1v1h-2v-1H3v1H1v-1H0V5h1zm1 2L3 5h8l-1-2zM2 7v1h2V7zm8 0v1h2V7z"/></svg>';
  // Minecraft yaw is relative to +Z. Use compass points rather than screen angles as the camera rotates.
  const directions = ['sud', 'sud-ouest', 'ouest', 'nord-ouest', 'nord', 'nord-est', 'est', 'sud-est'];
  const clockText = s => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
  const overlayVisibility = () => {
    if (overlayLayer) overlayLayer.visible = overlayMarkers.size > 0 && window.bluemap.mapViewer.map?.data?.id === scenarioMap;
  };
  const tickDrops = () => {
    for (const el of window.document.querySelectorAll('.dc-drop[data-ends]')) {
      const left = Math.max(0, Math.round((Number(el.dataset.ends) - Date.now()) / 1000));
      const text = el.querySelector('time');
      if (text) text.textContent = clockText(left);
    }
  };
  const updateOverlay = data => {
    if (!scenarioMap || data.world !== scenarioMap) return;
    // BlueMap also publishes its own POIs. Apply the panel switches when those
    // sets arrive, including after a map reload. Leave unrelated layers alone.
    const native = window.bluemap.mapViewer.markers.markerSets;
    for (const id of ['gz-sites', 'gz-districts', 'gz-metro']) {
      const layer = native?.get(id);
      const visible = id === 'gz-metro' ? data.showMetro : data.showPlaces;
      if (layer && typeof visible === 'boolean' && layer.visible !== visible) {
        layer.visible = visible;
        window.bluemap.mapViewer.redraw();
      }
    }
    if (!overlayLayer) {
      overlayLayer = new window.BlueMap.MarkerSet('duckcatmine-overlay');
      overlayLayer.data.toggleable = false;
      window.bluemap.mapViewer.markers.add(overlayLayer);
    }
    const active = new Set();
    let changed = false, hasDrops = false;
    const put = (id, x, y, z, html, label, placement = 'dc-captioned') => {
      active.add(id);
      const entry = overlayMarkers.get(id);
      if (entry?.html === html) {
        const pos = entry.marker.position;
        if (pos.x === x && pos.y === y && pos.z === z) return;
        pos.set(x, y, z);
      } else {
        const marker = entry?.marker || new window.BlueMap.HtmlMarker(id);
        marker.updateFromData({position:{x,y,z},label,listed:false,sorting:-10,anchor:{x:0,y:0},classes:[placement],html});
        if (!entry) overlayLayer.add(marker);
        overlayMarkers.set(id, {marker, html});
      }
      changed = true;
    };
    const icon = (id, p, lift, kind, label, content = '') => {
      const text = escapeLabel(label);
      put(id, p.x + .5, p.y + lift, p.z + .5,
        `<span class="dc-live dc-${kind}" role="img" aria-label="${text}" title="${text}">${content}</span>`, text, 'dc-centered');
    };
    for (const p of (Array.isArray(data.noiseZones) ? data.noiseZones.slice(0, 64) : [])) {
      if (!isPoint(p) || !['noise', 'shot'].includes(p.kind) || !finite(p.radius) || p.radius <= 0 || p.radius > 1024
          || !Number.isSafeInteger(p.count) || p.count < 1 || !finite(p.remainingMs) || p.remainingMs <= 0 || p.remainingMs > 12000) continue;
      const shot = p.kind === 'shot';
      const label = `${shot ? 'Tir' : 'Bruit'}${p.count > 1 ? ' × ' + p.count : ''} · rayon ${Math.round(p.radius)} blocs`;
      const x = p.x + .5, y = p.y + .5, z = p.z + .5;
      icon('dc-source-' + p.id, p, .5, p.kind, label);
      if (!window.BlueMap.ShapeMarker) continue;

      // The audio footprint belongs in world space. BlueMap handles perspective, rotation and zoom.
      const id = 'dc-radius-' + p.id;
      active.add(id);
      let entry = overlayMarkers.get(id);
      if (!entry || entry.radius !== p.radius || entry.kind !== p.kind) {
        if (entry) overlayLayer.remove(entry.marker);
        const marker = new window.BlueMap.ShapeMarker(id);
        const shape = Array.from({length: 32}, (_, i) => {
          const angle = i * Math.PI / 16;
          return {x:x + p.radius * Math.cos(angle), z:z + p.radius * Math.sin(angle)};
        });
        const rgb = shot ? {r:255,g:129,b:46} : {r:255,g:191,b:80};
        marker.updateFromData({position:{x,y,z}, shapeY:y, shape, holes:[], listed:false, depthTest:false,
          lineWidth:shot ? 2 : 1, lineColor:{...rgb,a:.8}, fillColor:{...rgb,a:.15}});
        // A click anywhere inside a noise zone must still reach a player or the terrain below it.
        marker.onClick = () => false;
        overlayLayer.add(marker);
        entry = {marker, radius:p.radius, kind:p.kind};
        overlayMarkers.set(id, entry);
        changed = true;
      }
      const {marker} = entry;
      if (marker.position.x !== x || marker.position.y !== y || marker.position.z !== z) {
        marker.position.set(x, y, z);
        changed = true;
      }
      // Fade in four steps. Repeated nearby sounds deepen the fill without growing the actual radius.
      const heat = Math.ceil(p.remainingMs / 3000) * (1 + Math.min(p.count - 1, 4) * .22);
      if (heat !== entry.heat) {
        marker.fill.opacity = .025 + .035 * heat;
        marker.border.opacity = Math.min(.95, .25 + .13 * heat);
        entry.heat = heat;
        changed = true;
      }
    }
    for (const p of (Array.isArray(data.activeSieges) ? data.activeSieges.slice(0, 128) : [])) {
      if (!isPoint(p) || !Number.isSafeInteger(p.attackers) || p.attackers <= 0) continue;
      const label = `Siège · ${p.attackers} assaillant${p.attackers > 1 ? 's' : ''}`;
      icon('dc-siege-' + p.id, p, 1, 'siege', label, p.attackers > 99 ? '99+' : p.attackers);
    }
    for (const p of (Array.isArray(data.vehiclePositions) ? data.vehiclePositions.slice(0, 256) : [])) {
      if (!isPoint(p) || typeof p.model !== 'string' || !/^[a-z0-9_-]{1,48}$/.test(p.model)
          || typeof p.label !== 'string' || typeof p.occupied !== 'boolean' || !finite(p.yaw)) continue;
      const wreck = p.model === 'wreck';
      const direction = directions[(Math.round(p.yaw / 45) % 8 + 8) % 8];
      const label = wreck ? 'Épave' : `${p.label.slice(0, 48)} · ${p.occupied ? 'à bord' : 'sans passager'} · cap ${direction}`;
      const kind = wreck ? 'vehicle wreck' : p.occupied ? 'vehicle occupied' : 'vehicle';
      icon('dc-vehicle-' + p.id, p, 1.5, kind, label, carIcon);
    }
    const flight = Array.isArray(data.extractions) && data.extractions[0];
    if (flight && [flight.x, flight.y, flight.z].every(n => finite(n) && Number.isInteger(n))
        && flight.radius === 7 && typeof flight.label === 'string' && flight.label.trim() && flight.label.length <= 64
        && Number.isSafeInteger(flight.passengers) && flight.passengers > 0
        && Number.isInteger(flight.remainingSeconds) && flight.remainingSeconds > 0 && flight.remainingSeconds <= 120) {
      const label = `Extraction · ${flight.remainingSeconds} s · ${flight.passengers} passager${flight.passengers > 1 ? 's' : ''}`;
      const site = escapeLabel(flight.label);
      put('dc-extraction', flight.x + .5, flight.y + 2, flight.z + .5,
        `<span class="dc-drop dc-extraction"><i></i><b>${label}<br>${site}</b></span>`, label + ' · ' + site);
    }
    const now = Date.now();
    for (const d of (Array.isArray(data.drops) ? data.drops.slice(0, 3) : [])) {
      if (!isPoint(d) || !/^[a-f0-9-]{36}$/i.test(d.id) || !finite(d.secondsLeft) || d.secondsLeft < 0) continue;
      hasDrops = true;
      const id = 'dc-drop-' + d.id;
      const previous = overlayMarkers.get(id);
      const state = d.landed ? 'au sol' : 'en vol';
      const html = previous?.secondsLeft === d.secondsLeft && previous.landed === d.landed ? previous.html :
        `<span class="dc-drop" data-ends="${now + d.secondsLeft * 1000}"><i role="img" aria-label="Largage ${state}"></i><b>Largage ${state} · <time>${clockText(d.secondsLeft)}</time></b></span>`;
      put(id, d.x + .5, d.y + 1.5, d.z + .5, html, 'Largage');
      Object.assign(overlayMarkers.get(id), {secondsLeft:d.secondsLeft, landed:d.landed});
    }
    for (const n of (Array.isArray(data.survivors) ? data.survivors.slice(0, 64) : [])) {
      if (!n || typeof n.id !== 'string' || !/^[a-f0-9-]{36}$/i.test(n.id) || ![n.x,n.y,n.z].every(finite)) continue;
      const label = `${escapeLabel(String(n.name || 'Survivant').slice(0, 24))}${n.owner ? '' : ' · appelle à l’aide'}`;
      put('dc-npc-' + n.id, n.x + .5, n.y + 2.2, n.z + .5, `<span class="dc-npc ${n.state === 'infected' ? 'sick' : ''}"><i></i><b>${label}</b></span>`, label);
    }
    for (const [i, s] of (Array.isArray(data.metro) ? data.metro.slice(0, 64) : []).entries()) {
      if (!s || ![s.x,s.z].every(finite) || typeof s.label !== 'string' || typeof s.line !== 'string'
          || !(s.line === 'M1 / M2' || /^M[1-5]$/.test(s.line)) || typeof s.color !== 'string' || !/^#[a-f0-9]{6}$/i.test(s.color)) continue;
      const label = escapeLabel(s.label.slice(0, 48));
      put('dc-metro-' + i, s.x + .5, 90, s.z + .5,
        `<span class="dc-live dc-metro" style="background:${s.color}" role="img" aria-label="${label}" title="${label}">${s.line === 'M1 / M2' ? 'M' : s.line[1]}</span>`, label, 'dc-centered');
    }
    for (const s of (Array.isArray(data.sites) ? data.sites.slice(0, 64) : [])) {
      if (!s || typeof s.id !== 'string' || !/^[a-z0-9-]{1,32}$/.test(s.id) || ![s.x,s.z].every(finite)) continue;
      put('dc-site-' + s.id, s.x + .5, 90, s.z + .5, `<span class="dc-site"><i></i><b>${escapeLabel(String(s.label || s.id).slice(0, 40))}</b></span>`, String(s.label || s.id));
    }
    for (const [index, bag] of (Array.isArray(data.bags) ? data.bags.slice(0, 64) : []).entries()) {
      if (!bag || ![bag.x, bag.z, bag.secondsLeft].every(finite)) continue;
      const guarded = bag.guarded === true;
      const label = (guarded ? 'Revenant · ' : '') + 'Sac de ' + escapeLabel(String(bag.owner || 'survivant').slice(0, 24));
      put('dc-bag-' + index, bag.x + .5, 70, bag.z + .5, `<span class="dc-npc${guarded ? ' carrier' : ''}"><i></i><b>${label} · ${clockText(bag.secondsLeft)}</b></span>`, label);
    }
    for (const [id, entry] of overlayMarkers) if (!active.has(id)) {
      discard(overlayLayer, entry.marker);
      overlayMarkers.delete(id);
      changed = true;
    }
    overlayVisibility();
    if (hasDrops && dropClock === null) dropClock = window.setInterval(tickDrops, 1000);
    if (!hasDrops && dropClock !== null) { window.clearInterval(dropClock); dropClock = null; }
    if (changed) redraw();
  };
  window.addEventListener('pagehide', event => {
    if (event.persisted) return;
    if (dropClock !== null) window.clearInterval(dropClock);
    for (const layer of [markers, infectedLayer, overlayLayer]) if (layer) window.bluemap.mapViewer.markers.remove(layer);
    overlayMarkers.clear();
    infectedMarkers.clear();
  });
  window.addEventListener('message', (event) => {
    if (event.source !== window.parent || event.origin !== parentOrigin || event.data?.source !== 'duckcatmine-map-picker') return;
    const data = event.data;
    if (data.type === 'infected') updateInfected(data);
    if (data.type === 'overlay') updateOverlay(data);
    if (data.type === 'clear') clear();
    if (data.type === 'focus' && /^[a-z0-9_-]{1,48}$/i.test(data.world || '')
        && (!scenarioMap || data.world === scenarioMap)
        && [data.x, data.y, data.z].every(n => typeof n === 'number' && Number.isFinite(n) && Math.abs(n) <= 30000000)) {
      const current = window.location.hash.slice(1).split(':');
      const view = current.length === 10 && current.slice(5, 9).every(v => Number.isFinite(Number(v)))
        ? current.slice(5) : ['0', '0.5', '0', '0', 'perspective'];
      const distance = typeof data.distance === 'number' && Number.isFinite(data.distance) ? Math.min(5000, Math.max(20,data.distance)) : 350;
      window.location.hash = `#${data.world}:${data.x}:${data.y}:${data.z}:${distance}:${view.join(':')}`;
    }
  });
  const ready = () => {
    infectedVisibility();
    overlayVisibility();
    const world = window.bluemap.mapViewer.map?.data?.id;
    if (scenarioMap && world !== scenarioMap) {
      window.bluemap.switchMap(scenarioMap).catch(() => report('error'));
    } else report('ready', { world });
  };
  window.bluemap.events.addEventListener('bluemapMapChanged', () => { clear(); ready(); });
  window.bluemap.events.addEventListener('bluemapMapInteraction', (event) => {
    let object = event.detail?.object;
    while (object) {
      if (object.isPlayerMarker && /^[A-Za-z0-9_]{3,16}$/.test(object.data?.name || '')) {
        report('player', { name: object.data.name });
        return;
      }
      object = object.parent;
    }
    const hit = event.detail?.hiresHit || event.detail?.lowresHits?.find(Boolean);
    const point = hit?.pointOnLine || hit?.point;
    const world = window.bluemap.mapViewer.map?.data?.id;
    // BlueMap's overview only identifies X/Z. Its rendered plane (often Y=0)
    // is useful for positioning the pin, but is not a Minecraft floor.
    const surface = !!scenarioMap && !event.detail?.hiresHit;
    if (!point || !world || ![point.x, point.z].every(Number.isFinite)
        || (!surface && !Number.isFinite(point.y))) return;
    const x = Math.floor(point.x), z = Math.floor(point.z);
    const pinY = Number.isFinite(point.y) ? Math.floor(point.y) : 80;
    if (!pin) {
      pin = new window.BlueMap.HtmlMarker('duckcatmine-selected-point');
      markers.add(pin);
    }
    pin.updateFromData({ position: { x: x + 0.5, y: pinY + 1, z: z + 0.5 },
      label: markerLabel, listed: false, anchor: { x: 0.5, y: 1 }, classes: [],
      html: `<span style="display:block;pointer-events:none;border:2px solid #17251c;border-radius:999px;background:#b8f274;color:#17251c;padding:7px 11px;font:800 12px system-ui;white-space:nowrap;box-shadow:0 7px 22px #000a">${markerLabel}</span>` });
    report('point', { world, x, y: surface ? null : pinY, z });
  });
  ready();
})();
