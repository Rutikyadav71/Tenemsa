import { useCallback, useEffect, useState } from "react";

const KEY = "tenemsa.savedJobs", EVENT = "tenemsa-saved-jobs";

function read(): number[] {
  try { const v = JSON.parse(localStorage.getItem(KEY) ?? "[]"); return Array.isArray(v) ? v.filter((x): x is number => typeof x === "number").slice(0, 100) : []; } catch { return []; }
}
function write(ids: number[]) {
  try { localStorage.setItem(KEY, JSON.stringify(ids.slice(0, 100))); } catch { /* private window: saving just does not stick */ }
  window.dispatchEvent(new Event(EVENT));
}

/** Saved jobs live only in this browser (no account needed). */
export function useSavedJobs() {
  const [ids, setIds] = useState<number[]>(read);
  useEffect(() => {
    const sync = () => setIds(read());
    window.addEventListener(EVENT, sync); window.addEventListener("storage", sync);
    return () => { window.removeEventListener(EVENT, sync); window.removeEventListener("storage", sync); };
  }, []);
  const toggle = useCallback((id: number) => { const cur = read(); write(cur.includes(id) ? cur.filter(x => x !== id) : [id, ...cur]); }, []);
  return { ids, has: (id: number) => ids.includes(id), toggle };
}
