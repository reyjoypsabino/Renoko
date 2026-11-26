import { recognizeText } from '@infinitered/react-native-mlkit-text-recognition';
import { Directory, File, Paths } from 'expo-file-system';
import { Platform } from 'react-native';

import { parsePrescription, type ScanResult } from './prescription-parser';

// On-device text recognition with Google ML Kit (Android and iOS). The recognition model is bundled
// in the app, so it works offline and on first use. The photo and its text never leave the phone,
// so no upload, AI service or BAA is involved. Never log the recognized text: it is PHI.

export type ReadOutcome = { ok: true; result: ScanResult } | { ok: false; reason: 'unsupported' | 'failed' };

export async function readPrescription(photoUri: string): Promise<ReadOutcome> {
  if (Platform.OS === 'web') return { ok: false, reason: 'unsupported' };
  try {
    const { blocks } = await recognizeText(photoUri);
    return { ok: true, result: parsePrescription(blocks.map((b) => b.text)) };
  } catch (e) {
    // Development only: the error text is about the image or model, never what the photo says.
    if (__DEV__) console.warn(`[scan] read failed: ${e instanceof Error ? e.message.slice(0, 200) : 'unknown'}`);
    return { ok: false, reason: 'failed' };
  }
}

/**
 * Deletes Renoko's copy of the photo. Camera shots and picked photos are both copied into the app's
 * cache, so only files there are deleted; the user's own gallery is never touched.
 */
export function deletePhotoCopy(photoUri: string | undefined) {
  if (!photoUri || !photoUri.startsWith(Paths.cache.uri)) return false;
  try {
    const file = new File(photoUri);
    if (file.exists) file.delete();
    return true;
  } catch {
    return false;
  }
}

/** Cache folders where the photo picker and the camera put their copies. Only the scanner uses them. */
const PHOTO_FOLDERS = ['ImagePicker', 'Camera'];

/**
 * Deletes photo copies left by an earlier scan that never finished (for example, the app was closed
 * mid-scan). Called when a new scan starts, so a prescription photo does not stay on the phone.
 */
export function clearLeftoverPhotoCopies() {
  for (const name of PHOTO_FOLDERS) {
    try {
      const dir = new Directory(Paths.cache, name);
      if (dir.exists) dir.delete();
    } catch {
      // Nothing to clear, or the folder is in use; the next scan tries again.
    }
  }
}
