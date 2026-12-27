'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');

function bridge(scenario = true) {
  const listeners = {}, events = {}, messages = [], dom = {}, sets = [], intervals = new Set();
  let redraws = 0;
  const parent = {postMessage(message,origin) {messages.push({message,origin});}};
  class MarkerSet {constructor(id) {this.id=id;this.data={};this.children=new Set();sets.push(this);} add(marker) {this.children.add(marker);} remove(marker) {this.children.delete(marker);}}
  class HtmlMarker {constructor(id){this.id=id;this.position={x:0,y:0,z:0,set(x,y,z){Object.assign(this,{x,y,z});}};} updateFromData(data) {this.data=data;this.position.set(data.position.x,data.position.y,data.position.z);}}
  class ShapeMarker extends HtmlMarker {fill={};border={};}
  const window = {parent,location:{origin:'https://panel.example',search:scenario ? '?scenario=ground_zero' : '',hash:'#ground_zero:0:80:0:900:0:0.5:0:0:perspective'},
    BlueMap:{MarkerSet,HtmlMarker,ShapeMarker},addEventListener(type,listener){listeners[type]=listener;},document:{head:{appendChild(style){this.style=style;}},createElement(){return {};},addEventListener(type,listener){dom[type]=listener;}},
    setInterval(fn){intervals.add(fn);return fn;},clearInterval(fn){intervals.delete(fn);},
    bluemap:{events:{addEventListener(type,listener){events[type]=listener;}},mapViewer:{map:{data:{id:scenario ? 'ground_zero' : 'world'}},markers:{add(){},remove(layer){sets.splice(sets.indexOf(layer),1);}},redraw(){redraws++;}},
      switchMap(id){this.mapViewer.map.data.id=id;events.bluemapMapChanged();return Promise.resolve();}}};
  vm.runInNewContext(fs.readFileSync(require.resolve('./public/map-picker.js'),'utf8'),{window,URLSearchParams});
  return {window,events,messages,dom,sets,intervals,listeners,get redraws(){return redraws;},send(data,extra={}){listeners.message({source:parent,origin:window.location.origin,data:{source:'duckcatmine-map-picker',...data},...extra});}};
}

test('camera focus keeps orientation and bounds distance without reloading the map',()=>{
  const b=bridge();
  b.send({type:'focus',world:'ground_zero',x:12,y:68,z:-9,distance:240});
  assert.equal(b.window.location.hash,'#ground_zero:12:68:-9:240:0:0.5:0:0:perspective');
  b.send({type:'focus',world:'ground_zero',x:12,y:68,z:-9,distance:99999});
  assert.match(b.window.location.hash,/:5000:/);
});

test('only the same-origin parent can focus the scenario, using finite coordinates',()=>{
  const b=bridge(), before=b.window.location.hash;
  const focus={type:'focus',world:'ground_zero',x:12,y:68,z:9};
  b.send(focus,{origin:'https://foreign.example'});
  b.send(focus,{source:{}});
  b.send({...focus,world:'world'});
  b.send({...focus,x:'12:stop'});
  b.send({...focus,z:Infinity});
  b.send({...focus,y:30000001});
  assert.equal(b.window.location.hash,before);
});

test('native BlueMap player markers select the survivor instead of placing a point',()=>{
  const b=bridge();
  b.events.bluemapMapInteraction({detail:{object:{parent:{isPlayerMarker:true,data:{name:'Alex'}}}}});
  assert.equal(b.messages.at(-1).message.type,'player');
  assert.equal(b.messages.at(-1).message.name,'Alex');
  assert.equal(b.messages.at(-1).origin,'https://panel.example');
});

test('native HTML player labels work even when BlueMap consumes its 3D marker event',()=>{
  const b=bridge();let intercepted=0;
  const event={target:{closest(){return {querySelector(){return {textContent:' DrSLiD '};}};}},preventDefault(){intercepted++;},stopPropagation(){intercepted++;}};
  b.dom.click(event);
  assert.equal(b.messages.at(-1).message.name,'DrSLiD');
  assert.equal(intercepted,2);
  assert.match(b.window.document.head.style.textContent,/pointer-events:auto/);
  assert.equal(bridge(false).dom.click,undefined,'World retains its native player popup');
});

test('changing maps returns a Ground Zero embed to its scenario',()=>{
  const b=bridge();
  b.window.bluemap.mapViewer.map.data.id='world';
  b.events.bluemapMapChanged();
  assert.equal(b.window.bluemap.mapViewer.map.data.id,'ground_zero');
  assert.equal(b.messages.at(-1).message.world,'ground_zero');
});

test('Ground Zero low resolution clicks use the surface, even when BlueMap returns a flat Y=0 plane',()=>{
  const b=bridge();
  for (const y of [0,80,undefined]) {
    b.events.bluemapMapInteraction({detail:{lowresHits:[null,{point:{x:-320.4,y,z:-322.8}}]}});
    const p=b.messages.at(-1).message;
    assert.deepEqual([p.type,p.world,p.x,p.y,p.z],['point','ground_zero',-321,null,-323]);
  }
});

test('precise hits take priority and preserve real floors at zero or below sea level',()=>{
  const b=bridge();
  for (const y of [0,-15,64]) {
    b.events.bluemapMapInteraction({detail:{
      hiresHit:{point:{x:-1.6,y:y+.2,z:5}},lowresHits:[{point:{x:1,y:0,z:2}}],
    }});
    const p=b.messages.at(-1).message;
    assert.deepEqual([p.x,p.y,p.z],[-2,y,5]);
  }
  const classic=bridge(false);
  classic.events.bluemapMapInteraction({detail:{lowresHits:[{point:{x:2,y:0,z:3}}]}});
  assert.equal(classic.messages.at(-1).message.y,0);
});

test('the original World picker retains point selection and clear messages',()=>{
  const b=bridge(false);
  b.events.bluemapMapInteraction({detail:{hiresHit:{point:{x:3.9,y:65.4,z:-2.2}}}});
  const point=b.messages.at(-1).message;
  assert.equal(point.type,'point');assert.equal(point.world,'world');
  assert.equal(point.x,3);assert.equal(point.y,65);assert.equal(point.z,-3);
  b.send({type:'clear'});
  assert.equal(b.messages.at(-1).message.type,'clear');
});

const infected=(index=1,x=4)=>({id:`00000000-0000-4000-8000-${String(index).padStart(12,'0')}`,type:'walker',x,y:65,z:-8});
const layer=b=>b.sets.find(s=>s.id==='duckcatmine-infected');
test('infected updates reuse markers and remove dead or hidden creatures',()=>{
  const b=bridge(),send=points=>b.send({type:'infected',world:'ground_zero',visible:true,points,labels:{walker:'Errant'}});
  send([infected(1),infected(2)]);
  const first=[...layer(b).children][0];
  assert.equal(layer(b).children.size,2);assert.equal(layer(b).visible,true);
  send([infected(1,12)]);
  assert.equal(layer(b).children.size,1);assert.equal([...layer(b).children][0],first);assert.equal(first.position.x,12);
  b.send({type:'infected',world:'ground_zero',visible:false,points:[infected(1)]});
  assert.equal(layer(b).children.size,0);assert.equal(layer(b).visible,false);
});

test('infected snapshots are bounded, escape labels and reject foreign or invalid data',()=>{
  const b=bridge();
  const data={type:'infected',world:'ground_zero',visible:true,points:Array.from({length:600},(_,i)=>infected(i)),labels:{walker:'<img onerror="bad">'}};
  b.send(data,{origin:'https://foreign.example'});assert.equal(layer(b),undefined);
  b.send({...data,world:'world'});assert.equal(layer(b),undefined);
  b.send(data);assert.equal(layer(b).children.size,512);
  const html=[...layer(b).children][0].data.html;assert(!html.includes('<img'));assert(html.includes('&lt;img'));
  b.send({...data,points:[{...infected(1),x:Infinity},{...infected(2),id:'<script>'}]});
  assert.equal(layer(b).children.size,0);
  const ordinary=bridge(false);ordinary.send(data);assert.equal(layer(ordinary),undefined);
});

const overlay = b => b.sets.find(s => s.id === 'duckcatmine-overlay');
const marker = (b, id) => [...overlay(b).children].find(m => m.id === id);
const snapshot = {type:'overlay', world:'ground_zero'};
const shot = {id:'a', x:-5, y:64, z:8, kind:'shot', radius:72, count:2, remainingMs:12000};
const siege = {id:'-2:65:9', x:-2, y:65, z:9, attackers:2};
const car = {id:'c', x:30, y:64, z:7, model:'van', label:'Camionnette', occupied:false, yaw:-90};

test('metro pins keep their own bound and cannot mask a public site or inject styles', () => {
  const b = bridge();
  const pin = { x: 360, z: 152, line: 'M5', label: 'M5 · <Orangerie>', color: '#ff82b5' };
  const site = { id: 'lab', x: -98, z: 20, label: 'Labo' };
  b.send({...snapshot, metro: Array(65).fill(pin), sites: [site]});
  assert.equal(overlay(b).children.size, 65);
  assert.ok(marker(b, 'dc-site-lab'));
  const metro = marker(b, 'dc-metro-0');
  assert.match(metro.data.html, /#ff82b5/);
  assert.match(metro.data.html, /M5 · &lt;Orangerie&gt;/);
  assert.doesNotMatch(metro.data.html, /<Orangerie>/);
  b.send({...snapshot, metro: [null, {...pin, color: 'red;display:none'}, {...pin, line: 'M6'}, {...pin, x: Infinity}]});
  assert.equal(overlay(b).children.size, 0);
});

test('one extraction marker counts down, escapes the site and disappears at the end of the flight', () => {
  const b = bridge();
  const flight = {x:-14, y:78, z:54, label:'Toit <est>', radius:7, passengers:2, remainingSeconds:120};
  const send = (...extractions) => b.send({...snapshot, extractions});
  send(flight, {...flight, x:49});
  const icon = marker(b, 'dc-extraction');
  assert.equal(overlay(b).children.size, 1);
  assert.equal(icon.position.x, -13.5);
  assert.match(icon.data.html, /Extraction · 120 s · 2 passagers/);
  assert.match(icon.data.html, /Toit &lt;est&gt;/);
  send({...flight, remainingSeconds:1, passengers:1});
  assert.equal(marker(b, 'dc-extraction'), icon);
  assert.match(icon.data.html, /1 s · 1 passager<br>/);
  send();
  assert.equal(overlay(b).children.size, 0);
  for (const bad of [{remainingSeconds:0}, {passengers:-1}, {label:42}, {x:Infinity}, {radius:9}]) {
    send({...flight, ...bad});
    assert.equal(overlay(b).children.size, 0);
  }
});

test('real noise radii stay in world space, fade and leave terrain selection and camera intact', () => {
  const b = bridge(), hash = b.window.location.hash;
  const sound = p => b.send({...snapshot, noiseZones:[p]});
  sound(shot);
  const area = marker(b, 'dc-radius-a'), opacity = area.fill.opacity;
  assert.equal(area.data.shapeY, 64.5);
  assert.equal(area.data.listed, false);
  assert.equal(area.onClick(), false);
  assert.ok(area.data.shape.length >= 16);
  for (const point of area.data.shape)
    assert.ok(Math.abs(Math.hypot(point.x + 4.5, point.z - 8.5) - 72) < 1e-6);
  assert.match(marker(b, 'dc-source-a').data.html, /Tir × 2/);
  b.events.bluemapMapInteraction({detail:{hiresHit:{point:{x:-4.3,y:63,z:8.1}}}});
  const pin = b.sets[0].children.values().next().value;
  sound({...shot,remainingMs:800});
  assert.equal(marker(b, 'dc-radius-a'), area);
  assert.ok(area.fill.opacity < opacity);
  sound({...shot,kind:'noise',radius:8});
  assert.equal(overlay(b).children.size, 2);
  assert.match(marker(b, 'dc-source-a').data.html, /Bruit/);
  assert.equal(marker(b, 'dc-radius-a').data.shape[0].x, 3.5);
  sound({...shot,remainingMs:0});
  assert.equal(overlay(b).children.size, 0);
  assert.equal(overlay(b).visible, false);
  assert.equal(b.window.location.hash, hash);
  assert.ok(b.sets[0].children.has(pin));
  assert.equal(b.intervals.size, 0);
});

test('live siege and fleet updates reuse unchanged HTML and move only the relevant marker', () => {
  const b = bridge();
  const frame = {...snapshot, activeSieges:[siege], vehiclePositions:[car], noiseZones:[shot]};
  b.send(frame);
  const vehicle = marker(b, 'dc-vehicle-c'), html = vehicle.data, redraws = b.redraws;
  assert.match(html.html, /cap est/);
  assert.match(marker(b, 'dc-siege--2:65:9').data.html, /2 assaillants/);
  b.send(frame);
  assert.equal(b.redraws, redraws);
  b.send({...snapshot, vehiclePositions:[{...car, x:75}]});
  assert.equal(overlay(b).children.size, 1);
  assert.equal(vehicle.position.x, 75.5);
  assert.equal(vehicle.data, html);
  b.send({...snapshot, vehiclePositions:[{...car, occupied:true, label:'<img onerror="bad">'}]});
  assert.equal(marker(b, 'dc-vehicle-c'), vehicle);
  assert.match(vehicle.data.html, /occupied/);
  assert.match(vehicle.data.html, /&lt;img/);
  assert.ok(!vehicle.data.html.includes('<img'));
  let removed = 0;
  vehicle.elementObject = {element:{remove(){removed++;}}};
  b.send(snapshot);
  assert.equal(overlay(b).children.size, 0);
  assert.equal(removed, 1, 'release the CSS2D wrapper as well as the marker');
});

test('live overlays ignore unrelated maps, untrusted messages, malformed data and excessive counts', () => {
  const b = bridge(), ordinary = bridge(false);
  const frame = {...snapshot, noiseZones:[shot], activeSieges:[siege], vehiclePositions:[car]};
  ordinary.send(frame);
  b.send(frame, {origin:'https://foreign.example'});
  b.send(frame, {source:{}});
  b.send({...frame,world:'world'});
  assert.equal(overlay(b), undefined);
  assert.equal(overlay(ordinary), undefined);
  b.send({...snapshot,
    noiseZones:[{...shot, id:'<script>'}, {...shot, remainingMs:12001}, {...shot, radius:1025}, {...shot, x:NaN}, {...shot, count:0}],
    activeSieges:[{...siege, attackers:0}, {...siege, attackers:1.5}],
    vehiclePositions:[{...car, yaw:Infinity}, {...car, occupied:'false'}, {...car, id:'x'.repeat(129)}]});
  assert.equal(overlay(b).children.size, 0);
  const many = p => Array.from({length:300}, (_,i) => ({...p, id:String(i)}));
  b.send({...snapshot, noiseZones:many(shot), activeSieges:many(siege), vehiclePositions:many(car)});
  assert.equal(overlay(b).children.size, 2 * 64 + 128 + 256);
  delete b.window.BlueMap.ShapeMarker;
  b.send(frame);
  assert.equal(overlay(b).children.size, 3, 'HTML fallback still shows the source');
});

test('a carrier can move and release a bag without exposing HTML or leaving a second marker', () => {
  const b = bridge();
  const bag = {owner:'<Sam>', x:10, z:42, secondsLeft:94, guarded:true};
  b.send({...snapshot, bags:[bag]});
  const pin = marker(b, 'dc-bag-0');
  assert.match(pin.data.html, /dc-npc carrier/);
  assert.match(pin.data.html, /Revenant · Sac de &lt;Sam&gt;/);
  assert.ok(!pin.data.html.includes('<Sam>'));
  b.send({...snapshot, bags:[{...bag, x:18}]});
  assert.equal(pin.position.x, 18.5);
  b.send({...snapshot, bags:[{...bag, guarded:false}]});
  assert.equal(overlay(b).children.size, 1);
  assert.doesNotMatch(pin.data.html, /Revenant|carrier/);
  b.send(snapshot);
  assert.equal(overlay(b).children.size, 0);
});

test('rescue countdown runs only for visible drops, alongside sites and new layers', () => {
  const b = bridge();
  const drop = {...infected(), secondsLeft:125, landed:true};
  const frame = {...snapshot, drops:[drop], survivors:[infected()], bags:[drop], sites:[{...siege,id:'west'}], noiseZones:[shot]};
  b.send(frame);
  b.send(frame);
  assert.equal(overlay(b).children.size, 6);
  assert.equal(b.intervals.size, 1);
  assert.match(marker(b, 'dc-drop-' + drop.id).data.html, /2:05/);
  b.send({...frame, drops:[]});
  assert.equal(b.intervals.size, 0);
  assert.equal(overlay(b).children.size, 5);
  b.send(frame);
  b.listeners.pagehide({persisted:false});
  assert.equal(b.intervals.size, 0);
  assert.equal(b.sets.length, 0);
});

test('scenario controls also toggle native BlueMap POIs after late loading', () => {
  const b = bridge();
  const layers = b.window.bluemap.mapViewer.markers.markerSets = new Map();
  const overlay = {type:'overlay',world:'ground_zero',showPlaces:false,showMetro:false};
  b.send(overlay);
  for (const key of ['gz-sites','gz-districts','gz-metro','players']) layers.set(key,{visible:true});
  const visibility = () => [...layers.values()].map(layer => layer.visible);
  b.send(overlay);
  assert.deepEqual(visibility(), [false,false,false,true]);
  b.send({...overlay,showMetro:true});
  assert.deepEqual(visibility(), [false,false,true,true]);
  b.send({...overlay,showPlaces:true});
  assert.deepEqual(visibility(), [true,true,false,true]);
});
