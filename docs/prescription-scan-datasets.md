# Prescription scan: datasets and model choice

Last checked: 2026-11-26 (Hugging Face search for "prescription", "medical prescription", "handwritten prescription", "drug label", "pharmacy").

## How the scanner works today

1. **On-device OCR** (`@infinitered/react-native-mlkit-text-recognition`: Google ML Kit text recognition on Android and iOS). This is a pre-trained machine-learning model that runs on the phone. The model is bundled in the app, so scanning works offline and on first use. The photo is never uploaded, so no server, AI provider or BAA is involved.
2. **Rule-based parser** (`src/features/scan/prescription-parser.ts`) turns the text into medicine suggestions: name, strength, form, amount, how often, food, duration and quantity. It does not read names, addresses or licence numbers.
3. **The user checks every field** before anything is saved (`scan-flow.tsx`).

We do **not** train our own model yet. The public datasets are small, synthetic, and mostly have no license (see below). The pre-trained OCR already reads printed text well. A custom model only makes sense for handwriting, and only with a properly licensed dataset and a clinical review.

## Datasets found

| Dataset | What it is | Size | License | Use for Renoko |
|---|---|---|---|---|
| [chinmays18/medical-prescription-dataset](https://huggingface.co/datasets/chinmays18/medical-prescription-dataset) | Synthetic handwritten-style prescriptions (image + text label, Donut format) | 1,000 (800/100/100) | **None stated** | **Used for evaluation only**, downloaded locally (`npm run eval:scan`), never committed or shipped |
| [Technoculture/medical-prescriptions](https://huggingface.co/datasets/Technoculture/medical-prescriptions) | Synthetic printed prescriptions from Synthea patients (image + FHIR JSON) | 600 | None stated | Possible eval of printed layouts; ask the author for a license first |
| [Rfy23/synth_fake_prescriptions](https://huggingface.co/datasets/Rfy23/synth_fake_prescriptions) | Synthetic Korean prescriptions (image + JSON) | 1,300 | None stated | Not relevant (Korean layout) |
| [avi-kai/Medical_Prescription_Handwritten_Words](https://huggingface.co/datasets/avi-kai/Medical_Prescription_Handwritten_Words) | Single handwritten words cut from prescriptions | ~45 images | MIT | Too small to train; could test handwriting |
| [wahdan2003/medical_prescriptions_single_line_text](https://huggingface.co/datasets/wahdan2003/medical_prescriptions_single_line_text) | Single text lines, already preprocessed for a TrOCR model | 2,715 | None stated | Possible handwriting fine-tune later, after a license |
| [sohaibdevv/medical-prescription-ner-2026](https://huggingface.co/datasets/sohaibdevv/medical-prescription-ner-2026) | Instruction sentences with DRUG/DOSAGE tags | <1,000 | Apache-2.0 | Could train or test a text tagger to replace the rules |
| [AmareshHebbar/pharmacy-ner-sft](https://huggingface.co/datasets/AmareshHebbar/pharmacy-ner-sft) | Drug entity extraction, instruction format | 1K–10K | Apache-2.0 | Same as above |
| [twinkle-ai/tw-drug-labels-vision](https://huggingface.co/datasets/twinkle-ai/tw-drug-labels-vision) | 44,663 Taiwan FDA drug leaflets and boxes (images + structured fields) | Large | CC-BY-4.0 | Medicine box/label reading (Traditional Chinese) |

Many other "medical-prescription-dataset" entries are copies of the chinmays18 set.

Rules for any dataset (CLAUDE.md, HIPAA):
- Use only synthetic or properly de-identified data, with a license that allows our use.
- Never put real prescriptions in development, tests or screenshots.
- Before any training: record the dataset version and license here, and keep a held-out test split.

## Current results

`npm run eval:scan` runs the parser on the label text of the 100 test prescriptions in chinmays18 (244 medicines). On 2026-11-26 it found 100% of medicines, and name, strength, food rule and times were all right, with no false medicines.

This measures the **parser on clean text**, not OCR on photos. Real photos (blur, glare, handwriting) will do worse. That is why every field is reviewed by the user.

On the Android emulator (2026-11-26):
- A synthetic **printed** prescription (3 medicines) was read fully right: names, strengths, amounts, times, food rule, the 7-day course and quantities.
- A **handwritten-style** image from chinmays18 gave no medicines. Renoko said so and offered to retake or type them. On-device OCR is weak on handwriting; this is the main gap.
- A shopping-app screenshot first gave a false "Canned Goods 155 g". The parser now keeps a line only when something shows it is a medicine (a drug unit like mg, a dose form, how much, how often, and so on).

## Possible next steps (planned, not built)

- An OCR-from-images eval on the phone, using the dataset images and synthetic photos.
- A medicine-name check against a licensed drug list (for example, the Philippine FDA registered drugs or RxNorm), to flag names OCR misread.
- A handwriting model (for example, fine-tuning TrOCR on a licensed dataset), served by a Cloud Function after the BAA. Only if on-device OCR proves too weak on real handwriting.
