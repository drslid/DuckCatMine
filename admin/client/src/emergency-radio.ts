export const signals = {
  extraction: { label: 'Extraction', icon: 'extraction', color: '#80e7ce' },
  zombie: { label: 'Zombification', icon: 'skull', color: '#f4a8cc' },
  generator: { label: 'Générateur', icon: 'cpu', color: '#ffcb79' },
  eclipse: { label: 'Éclipse', icon: 'moon', color: '#c4afff' },
  alarm: { label: 'Alarme', icon: 'bell', color: '#ffad77' },
  siege: { label: 'Siège', icon: 'siege', color: '#ff8987' },
  drop: { label: 'Largage', icon: 'box', color: '#83d2ff' },
  broadcast: { label: 'Annonce radio', icon: 'sound', color: '#edf2ff' },
} as const;

export type Signal = keyof typeof signals;
export type RadioEvent = { id: string; at: number; signal: Signal; text: string };
export type Radio = {
  available: boolean;
  stale: boolean;
  enabled: boolean;
  events: RadioEvent[];
};

export function radioBlock(radio?: Radio) {
  if (!radio) return 'Connexion à la fréquence…';
  if (!radio.available) return 'Cette version du plugin ne prend pas en charge les annonces radio.';
  if (radio.stale) return 'Connexion interrompue. Le dernier relevé reste visible.';
  if (!radio.enabled) return 'Ouvre Ground Zero pour diffuser une annonce.';
  return '';
}

export const broadcastLimit = 180;
export function validateBroadcast(text: string) {
  // Minecraft counts Unicode code points. A browser maxlength would count an emoji twice.
  const length = Array.from(text.trim()).length;
  const error = /[§\p{Cc}\p{Cf}\p{Cs}\p{Zl}\p{Zp}]/u.test(text)
    ? 'Retire les codes de couleur et les caractères de contrôle.'
    : length > broadcastLimit
      ? 'Limite le message à 180 caractères.'
      : '';
  return { length, error };
}
