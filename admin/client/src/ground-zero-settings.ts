export type Value = number | boolean | undefined;
export type Values = Record<string, Value>;
export type Setting = {
  key: string;
  label: string;
  kind: 'decimal' | 'integer' | 'boolean';
  min: number;
  max: number;
  group: string;
};
export type Preset = { label: string; values: Values };

const decimal = new Intl.NumberFormat('fr', { maximumFractionDigits: 3 });
export function isRate(key: string) {
  return key.endsWith('-chance') || key === 'fauna-share';
}
export function displayValue(key: string, value: Value) {
  if (typeof value === 'boolean') return value ? 'Activé' : 'Désactivé';
  if (value === undefined || !Number.isFinite(value)) return '—';
  return isRate(key)
    ? decimal.format(value * 100) + ' %'
    : decimal.format(value);
}
export function stepSize(field: Setting) {
  if (field.kind === 'integer') return 1;
  if (isRate(field.key) || field.key.endsWith('-speed')) return 0.01;
  return field.max <= 10 ? 0.1 : 1;
}
export function adjust(field: Setting, base: number, direction: number) {
  const value = Math.round((base + direction * stepSize(field)) * 1000) / 1000;
  return Math.min(field.max, Math.max(field.min, value));
}
export function valid(field: Setting, value: Value) {
  if (field.kind === 'boolean') return typeof value === 'boolean';
  if (
    typeof value !== 'number' ||
    value < field.min ||
    value > field.max ||
    !Number.isFinite(value)
  )
    return false;
  return field.kind === 'integer'
    ? Number.isInteger(value)
    : Math.abs(Math.round(value * 1000) - value * 1000) < 1e-8;
}

// Only edits belong here. Polling can refresh every other value without losing a cleared input.
export function edit(draft: Values, key: string, value: Value, current: Value) {
  if (value === current) delete draft[key];
  else draft[key] = value;
}

export function differences(
  preset: Preset,
  current: Values,
  catalog: Setting[],
) {
  return Object.entries(preset.values)
    .filter(([key, next]) => current[key] !== next)
    .map(([key, next]) => ({
      key,
      label: catalog.find((field) => field.key === key)?.label ?? key,
      current: displayValue(key, current[key]),
      next: displayValue(key, next),
    }));
}
