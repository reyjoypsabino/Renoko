import { currentIdToken } from './auth';
import { functionsUrl } from './firebase';

// Account deletion runs in the deleteAccount Cloud Function (functions/src/index.ts): the app cannot delete
// its own records (the security rules forbid it) so that everything goes together, server side.

export type DeleteResult = 'deleted' | 'offline' | 'failed';

/** Never throws. After 'deleted', sign out on the phone to clear the offline cache. */
export async function deleteMyAccount(): Promise<DeleteResult> {
  try {
    const token = await currentIdToken();
    if (!token) return 'failed';
    const res = await fetch(functionsUrl('deleteAccount'), {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
      body: JSON.stringify({ data: { confirm: 'DELETE' } }),
    });
    const body = (await res.json().catch(() => undefined)) as { result?: { deleted?: boolean } } | undefined;
    return res.ok && body?.result?.deleted === true ? 'deleted' : 'failed';
  } catch {
    return 'offline';
  }
}
