// Client-side red-flag check. This is a backstop only: the Cloud Function must run its own check
// before any model reply is shown (see CLAUDE.md "AI assistant guardrails").
// Phrases need clinical review before launch.
const urgentPatterns = [
  /chest (pain|pressure|tight)/i,
  /(can'?t|cannot|hard to|trouble) breath/i,
  /short(ness)? of breath/i,
  /face (droop|drooping)/i,
  /slurred speech/i,
  /(arm|leg) (weak|numb)/i,
  /(heavy|severe|won'?t stop) bleed/i,
  /seizure/i,
  /faint(ed|ing)?/i,
  /sudden confusion/i,
  /overdose/i,
  /(throat|tongue|lips?) (swelling|swollen)/i,
];

const crisisPatterns = [/suicid/i, /kill (myself|me)/i, /end(ing)? my life/i, /self[- ]harm/i, /want to die/i];

export type RedFlagResult = { urgent: boolean; crisis: boolean };

export function checkRedFlags(text: string): RedFlagResult {
  const crisis = crisisPatterns.some((p) => p.test(text));
  const urgent = crisis || urgentPatterns.some((p) => p.test(text));
  return { urgent, crisis };
}
