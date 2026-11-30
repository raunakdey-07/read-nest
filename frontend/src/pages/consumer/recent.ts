/** "Recently viewed" libraries, remembered in this browser only. */
const KEY = 'rn_recent';

export function readRecent(): number[] {
  try {
    return JSON.parse(localStorage.getItem(KEY) ?? '[]');
  } catch {
    return [];
  }
}

export function pushRecent(id: number) {
  try {
    const list = [id, ...readRecent().filter((x) => x !== id)].slice(0, 10);
    localStorage.setItem(KEY, JSON.stringify(list));
  } catch {
    /* private mode: ignore */
  }
}
