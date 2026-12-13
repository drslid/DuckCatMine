'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = fs.readFileSync(path.join(__dirname, 'public/sw.js'), 'utf8');

function worker(openPanel = false) {
  const handlers = {}, calls = [];
  const origin = 'https://panel.example';
  const self = {
    location: { origin },
    addEventListener(name, callback) { handlers[name] = callback; },
    registration: {
      async showNotification(title, options) { calls.push({ title, ...options }); },
    },
    navigator: { async setAppBadge(count) { calls.push(count); } },
    clients: {
      async matchAll() {
        const windows = [{ url: 'https://other.example/' }, { url: origin + '/activate' }];
        if (openPanel) windows.push({
          url: origin + '/#players',
          postMessage(data) { calls.push(data.type); },
          async focus() { calls.push('focused'); },
        });
        return windows;
      },
      async openWindow(url) { calls.push(url); },
    },
  };
  vm.runInNewContext(source, { self, URL });
  async function dispatch(name, event) {
    let pending;
    handlers[name]({ ...event, waitUntil(promise) { pending = promise; } });
    assert.ok(pending);
    await pending;
  }
  return {
    calls,
    push(json) { return dispatch('push', { data: { json } }); },
    click(data) {
      return dispatch('notificationclick', { notification: { data, close() { calls.push('closed'); } } });
    },
  };
}

test('radio push keeps its notification ID and opens the radio with or without a panel window', async () => {
  for (const opened of [true, false]) {
    const { calls, push, click } = worker(opened);
    const message = { title: 'Ground Zero', body: 'Votre avant-poste est assiégé.', id: 'siege:123', url: '/#radio' };
    await push(() => message);
    const [notification, badge] = calls;
    assert.equal(badge, 1);
    assert.equal(notification.title, message.title);
    assert.equal(notification.body, message.body);
    assert.equal(notification.tag, message.id);
    assert.equal(notification.data.url, '/#radio');
    await click(notification.data);
    assert.deepEqual(calls.slice(2), opened ? ['closed', 'open-radio', 'focused'] : ['closed', '/#radio']);
  }
});

test('legacy chat notifications still work and the worker only follows the two fixed routes', async () => {
  for (const url of [undefined, '/#chat', 'https://elsewhere.example/', '/#radio-subscribe=1234']) {
    const { calls, push, click } = worker(true);
    await push(() => ({ url, body: 'A'.repeat(250) }));
    assert.equal(calls[0].data.url, '/#chat');
    assert.equal(calls[0].body.length, 180);
    await click(calls[0].data);
    assert.deepEqual(calls.slice(2), ['closed', 'open-chat', 'focused']);
  }
  const { calls, push, click } = worker();
  await push(() => { throw new Error('not JSON'); });
  assert.equal(calls[0].title, 'DuckCatMine');
  await click({ url: 'https://elsewhere.example/' });
  await click();
  assert.deepEqual(calls.slice(2), ['closed', '/#chat', 'closed', '/#chat']);
});
