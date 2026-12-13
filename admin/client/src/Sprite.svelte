<script lang="ts">
  let {
    name,
    size = 28,
    player = '',
  }: { name: string; size?: number; player?: string } = $props();
  const colors = [
    '#d48640',
    '#483636',
    '#99624c',
    '#dd9d46',
    '#63404e',
    '#3f374b',
  ];
  let hair = $derived(
    colors[
      Array.from(player).reduce((a, c) => a + c.charCodeAt(0), 0) %
        colors.length
    ],
  );
</script>

<svg
  width={size}
  height={size}
  viewBox="0 0 16 16"
  aria-hidden="true"
  shape-rendering="crispEdges"
>
  {#if name === 'val'}
    <path fill="#583328" d="M1 4h3V3h3V2h3v1h3v1h2v9h-3v1H9v1H6v-1H3v-1H1Z" />
    <path fill="#aa6235" d="M1 5h4v1h3v8H6v-1H3v-1H1Z" />
    <path fill="#844528" d="M8 7h3V6h4v6h-3v1H9v1H8Z" />
    <path fill="#e5934c" d="M2 9h2v1H2zm3 2h2v2H5zm6-2h1v2h-1z" />
    <path fill="#499d4d" d="M1 4h14v4h-3v2h-2V9H8v2H7V9H4v1H3V8H1Z" />
    <path fill="#6ccc47" d="M1 4h3V3h3V2h3v1h3v1h2v2h-3v1H9v1H6V7H3v1H1Z" />
    <path
      fill="#c6f467"
      d="M1 4h3V3h3V2h3v1H8v1H5v1H1zm5 1h2v1H6zm4-1h2v1h-2z"
    />
  {:else if name === 'zero'}
    <path fill="#892e40" d="M4 2h8v1h2v2h1v6h-3v4H4v-4H1V5h1V3h2Z" />
    <path
      fill="#ff8275"
      d="M4 1h8v1h2v2h1v6h-3v3h-2v-2H9v3H7v-3H6v2H4v-3H1V4h1V2h2Z"
    />
    <path fill="#ffccaa" d="M4 1h7v1H5v1H3v3H1V4h1V2h2Z" />
    <path fill="#2c1a28" d="M3 5h2v1h2v3H3zm10 0h-2v1H9v3h4zm-6 5h2v1H7Z" />
  {:else if name === 'chest'}
    <path fill="#7d4931" d="M1 3h14v11H1z" />
    <path fill="#ee9c3a" d="M1 2h14v5H1zm1 6h12v5H2z" />
    <path fill="#bf6626" d="M2 9h12v2H2zm0-4h12v1H2zM12 3h2v10h-2z" />
    <path fill="#ffe17f" d="M1 2h14v1H1zM2 4h1v2H2zm0 5h1v3H2z" />
    <path fill="#422942" d="M1 6h14v2H1zM6 5h4v6H6zM4 8h1v5H4zm7 0h1v5h-1z" />
    <path fill="#dee9ff" d="M7 6h2v4H7z" /><path
      fill="#7f93a8"
      d="M7 8h2v2H7z"
    />
  {:else if name === 'heart'}
    <path
      fill="#af274a"
      d="M1 4h2V2h4v2h2V2h4v2h2v5h-2v2h-2v2H9v2H7v-2H5v-2H3V9H1Z"
    />
    <path
      fill="#ff6262"
      d="M1 4h2V2h4v2h2V2h4v2h1v3h-2v2h-2v2H8v1H6v-2H4V8H2V7H1Z"
    />
    <path fill="#ffc9a9" d="M3 4h2v2H3z" />
  {:else if name === 'bolt'}
    <path fill="#e18931" d="M8 1h5L9 6h5L5 16l2-7H2Z" />
    <path fill="#ffdc70" d="M7 1h5L8 6h5l-7 7 1-5H2Z" />
    <path fill="#fff4b7" d="M7 1h3L5 7H3Z" />
  {:else if name === 'crystal'}
    <path
      fill="#4160af"
      d="M4 2h8v2h2v2h2v3h-2v2h-2v2h-2v2H6v-2H4v-2H2V9H0V6h2V4h2Z"
    />
    <path
      fill="#30cfc8"
      d="M4 2h8v2h2v2h2v2h-2v2h-2v2h-2v2H6v-2H4v-2H2V8H0V6h2V4h2Z"
    />
    <path fill="#148ba9" d="M0 6h16v2H0zm3 2h3v2H3zm3 2h4v4H6zm4-2h3v2h-3z" />
    <path fill="#8effef" d="M4 2h8v2H8v2H6v4H5V8H2V4h2zM11 5h2v1h-2z" /><path
      fill="white"
      d="M4 3h3v2H4z"
    />
  {:else}
    <path fill="#dda17e" d="M1 1h14v14H1z" />
    <path fill={hair} d="M1 1h14v7h-2V5h-3v1H6V5H3v3H1Z" />
    <path fill="#fff4db" d="M3 8h4v2H3zm6 0h4v2H9z" />
    <path fill="#34415a" d="M5 8h2v2H5zm4 0h2v2H9z" />
    <path fill="#b46b52" d="M7 10h2v2H7zm-2 2h6v1H5z" />
    <path fill="#171c3235" d="M1 13h14v2H1zm12-12h2v12h-2z" />
  {/if}
</svg>
