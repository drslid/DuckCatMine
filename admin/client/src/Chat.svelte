<script lang="ts">
  import { tick, onMount } from 'svelte';
  import { api } from './api';
  import Icon from './Icon.svelte';
  import EmergencyRadio from './EmergencyRadio.svelte';
  import type { Radio, Signal } from './emergency-radio';
  let {
    messages = [],
    user = '',
    toast,
    compact = false,
    apocalypseInstalled = false,
    radioOpen = $bindable(false),
    radio,
    unread = 0,
  }: {
    messages?: any[];
    user?: string;
    toast: any;
    compact?: boolean;
    apocalypseInstalled?: boolean;
    radioOpen?: boolean;
    radio?: Radio;
    unread?: number;
  } = $props();
  const channels = $derived(!compact && (apocalypseInstalled || radioOpen));
  const listening = $derived(channels && radioOpen);
  let category = $state<Signal | ''>('');
  const announcement = $derived(
    radio?.enabled && !radio.stale
      ? radio.events?.find((event) => event.signal === 'broadcast')
      : undefined,
  );
  let text = $state(''),
    busy = $state(false),
    feed: HTMLDivElement,
    following = $state(true);
  onMount(() => {
    const observer = new ResizeObserver(() => {
      if (following && feed && !listening) feed.scrollTop = feed.scrollHeight;
    });
    observer.observe(feed);
    return () => observer.disconnect();
  });
  $effect(() => {
    messages.at(-1)?.id;
    if (following && !listening)
      tick().then(() => {
        if (feed) feed.scrollTop = feed.scrollHeight;
      });
  });
  async function send(e) {
    e.preventDefault();
    if (listening || !text.trim() || busy) return;
    busy = true;
    try {
      await api('/api/chat/send', 'POST', { message: text.trim() });
      text = '';
      following = true;
    } catch (e) {
      toast(e.message, true);
    } finally {
      busy = false;
    }
  }
</script>

<div class="chat-thread" class:compact class:channels>
  {#if channels}
    <div class="frequencies" role="group" aria-label="Canaux de discussion">
      <button aria-pressed={!listening} onclick={() => (radioOpen = false)}>
        <Icon name="chat" size={17} /> Discussion
        {#if unread}<b>{unread}</b>{/if}
      </button>
      <button aria-pressed={listening} aria-label="Fréquence radio d’urgence" onclick={() => (radioOpen = true)}>
        <Icon name="sound" size={17} />
        <span><span class="long">Fréquence&nbsp;</span>radio d’urgence</span>
      </button>
    </div>
    {#if !listening && announcement}
      <button class="announcement" onclick={() => {
        category = 'broadcast';
        radioOpen = true;
      }}>
        <Icon name="sound" size={16} /><strong>Dernière annonce</strong>
        <span>{announcement.text}</span><Icon name="chevron" size={15} />
      </button>
    {/if}
    <EmergencyRadio {radio} {toast} active={listening} bind:category />
  {/if}
  <div
    class="chat-feed"
    hidden={listening}
    bind:this={feed}
    role="log"
    aria-label="Messages de la partie"
    aria-live="polite"
    onscroll={() =>
      (following = feed.scrollHeight - feed.scrollTop - feed.clientHeight < 60)}
  >
    {#each messages as message (message.id)}<div
        class="message"
        class:own={message.author === user}
      >
        <div class="message-meta">
          <strong>{message.author}</strong>{#if message.source === 'web'}<span
              class="source-tag">Web</span
            >{/if}<time>{message.at}</time>
        </div>
        <p>{message.message}</p>
      </div>{/each}
    {#if !messages.length}<div class="empty">
        <Icon name="chat" size={30} />
        <p>La conversation commence ici.</p>
      </div>{/if}
  </div>
  {#if !following && !listening}<button
      class="new-messages"
      onclick={() => {
        following = true;
        feed.scrollTop = feed.scrollHeight;
      }}>Voir les derniers messages ↓</button
    >{/if}
  <form hidden={listening} class="chat-compose" onsubmit={send}>
    <input
      aria-label="Message pour les joueurs"
      bind:value={text}
      required
      maxlength="180"
      placeholder={`Écrire en tant que ${user}…`}
      autocomplete="off"
      enterkeyhint="send"
    /><button
      class="primary icon-button"
      aria-label="Envoyer le message"
      disabled={busy || !text.trim()}><Icon name="arrow" /></button
    >
  </form>
</div>

<style>
  [hidden] { display: none; }
  .channels {
    container-type: inline-size;
    min-width: 0;
  }
  @media (min-width: 851px) {
    .channels { height: clamp(450px, calc(100dvh - 275px), 900px); }
    .channels .chat-feed { flex: 1; min-height: 0; height: auto; }
  }
  .frequencies {
    display: flex;
    border-bottom: 1px solid var(--border);
    padding: 0 12px;
    flex-shrink: 0;
  }
  .frequencies button {
    border: none;
    border-radius: 0;
    min-height: 48px;
    font-weight: 700;
    font-size: 13px;
    color: var(--muted);
  }
  .frequencies button[aria-pressed='true'] {
    color: var(--accent);
    box-shadow: inset 0 -3px;
  }
  .frequencies button:last-child[aria-pressed='true'] { color: #ff9a89; }
  .frequencies b {
    color: var(--bg);
    background: var(--accent);
    border-radius: 10px;
    padding: 0 6px;
  }
  .frequencies button:focus-visible, .announcement:focus-visible { outline-offset: -3px; }
  .announcement {
    background: #ff887b0c;
    color: #ffad9d;
    font-size: 12px;
    padding: 9px 16px;
    border-radius: 0;
    border-bottom: 1px solid var(--border);
    flex-shrink: 0;
  }
  .announcement span {
    flex: 1;
    color: var(--soft);
    text-align: left;
    overflow: hidden;
    white-space: nowrap;
    text-overflow: ellipsis;
  }
  @container (max-width: 460px) {
    .frequencies { padding: 0; }
    .frequencies button { flex: 1; gap: 5px; font-size: 12px; padding: 4px; min-height: 44px; }
    .frequencies button:last-child { flex: 1.15; }
    .frequencies button > span::first-letter { text-transform: uppercase; }
    .long, .announcement strong { display: none; }
  }
  :global([data-chat-keyboard='true']) .announcement { display: none; }
</style>
