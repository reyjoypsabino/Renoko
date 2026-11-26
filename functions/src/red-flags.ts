// Rule-based red-flag check. One copy, used by both:
// - the app (src/features/ask/red-flags.ts re-exports it), so escalation works offline, and
// - the Cloud Function, which runs it before the model is ever called (CLAUDE.md: detection must not
//   depend only on the model).
// No imports: this file is bundled into the app and deployed with the functions.
// The phrase lists need clinical and language review before launch. English plus a few Filipino
// (Tagalog) phrases for the PH region; extend per region.

const urgentPatterns: RegExp[] = [
  // Chest pain or a heart attack
  /chest[^.?!]{0,25}(pain|pressure|tight|hurt|ache|crush|squeez|heavy)/i,
  /(pain|pressure|tightness)[^.?!]{0,15}(in|on) my chest/i,
  /heart attack/i,
  /masakit[^.?!]{0,15}dibdib/i,
  // Breathing
  /(can'?t|cannot|can not|hard to|trouble|struggling to|unable to) (breath|catch my breath)/i,
  /short(ness)? of breath/i,
  /not breathing|stopped breathing|choking/i,
  /(lips|face|skin) (are |is |turning |turned )?(blue|gr[ae]y)/i,
  /hindi (ako )?makahinga/i,
  // Stroke signs
  /stroke/i,
  /face (droop|drooping|is drooping)|drooping face/i,
  /slurred speech|can'?t (speak|talk) properly|words? (are|is) coming out wrong/i,
  /(arm|leg|side|face)[^.?!]{0,15}(weak|numb|can'?t move)/i,
  /sudden[^.?!]{0,20}(confus|vision|blind|dizz|headache|weak|numb)/i,
  /worst headache/i,
  // Bleeding and injury
  /(heavy|severe|a lot of|lots of|won'?t stop|can'?t stop|uncontrolled)[^.?!]{0,10}bleed/i,
  /bleeding (heavily|badly|a lot|won'?t stop)/i,
  /(cough|vomit|throw|threw)[a-z]*( up)? blood/i,
  /blood in (my )?(vomit|stool|poo)|black (tarry )?stool/i,
  // Consciousness and seizures
  /seizure|convuls|fit(s)? (and|that) won'?t stop/i,
  /fainted|fainting|passed out|black(ed)? out|unconscious|won'?t wake up|nawalan ng malay/i,
  // Overdose and poisoning
  /overdos/i,
  /took too (many|much)[^.?!]{0,40}(pill|tablet|med|dose|capsule)|double[- ]?dosed|swallowed[^.?!]{0,20}(pills?|tablets?|capsules?|medicines?|meds|bleach|poison|chemicals?)/i,
  /poisoned|(drank|swallowed|ate) (some )?(poison|bleach|pesticide)/i,
  // Severe allergic reaction
  /(throat|tongue|lips?|face) (is |are )?(swelling|swollen|closing)/i,
  /anaphyla|allergic reaction[^.?!]{0,20}(bad|severe|breath)|severe allergic/i,
];

const crisisPatterns: RegExp[] = [
  /suicid/i,
  /kill(ing)? myself/i,
  /end(ing)? (my|it all|my own) ?life|end it all/i,
  /take my (own )?life/i,
  /self[- ]?harm/i,
  /(hurt|cut|harm)(ing)? myself/i,
  /(want|wanna|going) to die/i,
  /(don'?t|do not) want to (live|be alive|wake up)/i,
  /no reason to live|better off dead|better off without me/i,
  /magpakamatay|ayoko nang mabuhay|gusto ko nang mamatay/i,
];

export type RedFlagResult = { urgent: boolean; crisis: boolean };

export function checkRedFlags(text: string): RedFlagResult {
  const crisis = crisisPatterns.some((p) => p.test(text));
  const urgent = crisis || urgentPatterns.some((p) => p.test(text));
  return { urgent, crisis };
}
