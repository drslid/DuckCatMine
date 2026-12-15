<script lang="ts">
  import Icon from './Icon.svelte';
  import {
    adjust,
    displayValue,
    edit,
    isRate,
    valid,
    type Setting,
    type Value,
    type Values,
  } from './ground-zero-settings';

  let {
    field,
    current,
    draft = $bindable(),
    disabled,
    act,
  }: {
    field: Setting;
    current: Value;
    draft: Values;
    disabled: boolean;
    act: (
      action: string,
      value: { key: string; value: Value },
    ) => Promise<boolean>;
  } = $props();

  const key = $derived(field.key);
  const id = $derived('gz-' + key);
  const changed = $derived(Object.hasOwn(draft, key));
  const value = $derived(changed ? draft[key] : current);
  const legal = $derived(valid(field, value));
  const percent = $derived(isRate(key));
  const scale = $derived(percent ? 100 : 1);
  const shown = $derived(
    typeof value === 'number' ? Number((value * scale).toFixed(6)) : undefined,
  );

  function change(next: Value) {
    edit(draft, key, next, current);
  }
  function nudge(direction: number) {
    const start = value ?? current ?? field.min;
    change(adjust(field, Number(start), direction));
  }
  async function save() {
    if (disabled || !changed || !legal) return;
    const sent = { key, value };
    if ((await act('set', sent)) && draft[sent.key] === sent.value)
      delete draft[sent.key];
  }
</script>

<form
  class:changed
  onsubmit={(e) => {
    e.preventDefault();
    save();
  }}
>
  <div class="field">
    <div class="description">
      <label for={id}>{field.label}</label>
      <small id={id + '-hint'} class:invalid={!legal && changed}>
        {#if key === 'tool-chance'}
          Chaque nouvelle vie commence les mains vides ou avec un seul objet tiré au sort parmi la pelle, la pioche, la hache et le couteau.
          <br />
        {/if}
        {#if !legal && changed}Valeur attendue {field.kind === 'integer'
            ? '(entier)'
            : percent
              ? '(1 décimale max.)'
              : '(3 décimales max.)'} ·
        {/if}
        {#if field.kind !== 'boolean'}{displayValue(key, field.min)} à {displayValue(
            key,
            field.max,
          )}{/if}
        {#if changed}<span
            >{field.kind !== 'boolean' ? ' · ' : ''}En jeu {displayValue(
              key,
              current,
            )}</span
          >{/if}
      </small>
    </div>
    <div class="controls">
      {#if field.kind === 'boolean'}
        <button
          type="button"
          class="switch"
          {id}
          role="switch"
          aria-checked={!!value}
          {disabled}
          onclick={() => change(!value)}
        >
          <i></i>{value ? 'Activé' : 'Désactivé'}
        </button>
      {:else}
        <div class="stepper">
          <button
            type="button"
            aria-label={'Diminuer ' + field.label}
            disabled={disabled || Number(value) <= field.min}
            onclick={() => nudge(-1)}>−</button
          >
          <input
            {id}
            type="number"
            step={field.kind === 'integer' ? 1 : percent ? 0.1 : 0.001}
            min={field.min * scale}
            max={field.max * scale}
            inputmode={field.kind === 'integer' ? 'numeric' : 'decimal'}
            value={shown}
            {disabled}
            required
            aria-invalid={changed && !legal}
            aria-describedby={id + '-hint'}
            oninput={(event) => {
              const n = event.currentTarget.valueAsNumber;
              change(Number.isFinite(n) ? n / scale : undefined);
            }}
          />
          {#if percent}<span>%</span>{/if}
          <button
            type="button"
            aria-label={'Augmenter ' + field.label}
            disabled={disabled || Number(value) >= field.max}
            onclick={() => nudge(1)}>+</button
          >
        </div>
      {/if}
      <button
        class="undo"
        type="button"
        disabled={!changed || disabled}
        title="Annuler la modification"
        aria-label={'Annuler ' + field.label}
        onclick={() => change(current)}><Icon name="close" size={18} /></button
      >
      <button
        class="apply"
        type="submit"
        disabled={!changed || !legal || disabled}
        title="Enregistrer"
        aria-label={'Enregistrer ' + field.label}
        ><Icon name="check" size={19} /></button
      >
    </div>
  </div>
</form>

<style>
  form {
    container-type: inline-size;
    min-width: 0;
    border-top: 1px solid var(--border);
  }
  .field {
    display: grid;
    grid-template-columns: minmax(0, 1fr) 260px;
    gap: 16px;
    align-items: center;
    padding: 15px 0;
  }
  .description {
    min-width: 0;
  }
  label {
    display: block;
    font-size: 13px;
    font-weight: 550;
    color: var(--text);
    overflow-wrap: anywhere;
  }
  small {
    display: block;
    margin-top: 3px;
    color: var(--muted);
    font-size: 12px;
  }
  small:empty {
    display: none;
  }
  small span,
  .changed label {
    color: var(--amber, #ffbe70);
  }
  small.invalid {
    color: var(--coral, #ff8078);
  }
  .controls {
    display: grid;
    grid-template-columns: minmax(0, 1fr) 40px 40px;
    align-items: center;
    gap: 6px;
  }
  .stepper,
  .switch {
    background: var(--input);
    border: 1px solid var(--border);
    border-radius: 10px;
    height: 42px;
    display: flex;
    align-items: center;
  }
  .stepper:focus-within {
    outline: 2px solid var(--accent);
    outline-offset: 1px;
  }
  input[type='number'] {
    text-align: center;
    font-variant-numeric: tabular-nums;
    min-height: 38px;
    max-width: none;
    font-size: 16px;
    background: transparent;
    padding: 2px 0;
    border: 0;
    appearance: textfield;
    -moz-appearance: textfield;
  }
  input::-webkit-outer-spin-button,
  input::-webkit-inner-spin-button {
    -webkit-appearance: none;
    margin: 0;
  }
  input:focus {
    outline: none;
  }
  .stepper span {
    color: var(--muted);
    margin-right: 4px;
    font-size: 12px;
  }
  button {
    padding: 0;
    min-height: 40px;
  }
  .stepper button {
    width: 38px;
    flex: none;
    color: var(--accent);
    font-size: 19px;
  }
  .switch {
    font-size: 13px;
    color: var(--soft);
  }
  .switch i {
    display: flex;
    align-items: center;
    border-radius: 14px;
    height: 21px;
    width: 36px;
    padding: 3px;
    background: var(--surface3);
  }
  .switch i::before {
    content: '';
    width: 15px;
    height: 15px;
    border-radius: 50%;
    background: var(--soft);
  }
  .switch[aria-checked='true'] i {
    background: var(--accent);
  }
  .switch[aria-checked='true'] i::before {
    margin-left: auto;
    background: #0e2029;
  }
  .undo {
    color: var(--muted);
  }
  .undo:enabled {
    color: var(--text);
    border-color: var(--border);
  }
  .apply {
    border-color: var(--border);
    color: var(--muted);
    background: var(--surface2);
  }
  .apply:enabled {
    color: #0e2029;
    background: var(--accent);
  }
  .apply:enabled:hover {
    filter: brightness(1.09);
  }
  @container (max-width:515px) {
    .field {
      grid-template-columns: minmax(0, 1fr);
      gap: 9px;
    }
  }
  @container (max-width:253px) {
    .stepper button {
      width: 28px;
    }
    .controls {
      grid-template-columns: minmax(0, 1fr) 34px 34px;
      gap: 3px;
    }
  }
</style>
