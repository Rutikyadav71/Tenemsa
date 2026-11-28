import { useEffect, useState } from "react";
import { LuX } from "react-icons/lu";
import { Avatar, Input } from "../../../shared/ui";
import { profileService } from "../services/profileService";
import type { PersonCard } from "../types";

export interface Picked { userId: number; name: string }

/** Pick a colleague by typing part of their name. Used to set who someone reports to. */
export default function PersonPicker({ value, onChange, excludeUserId }: { value: Picked | null; onChange: (p: Picked | null) => void; excludeUserId?: number }) {
  const [q, setQ] = useState("");
  const [results, setResults] = useState<PersonCard[]>([]);

  useEffect(() => {
    if (q.trim().length < 2) { setResults([]); return; }
    let live = true;
    const t = window.setTimeout(() => {
      profileService.directory({ q: q.trim(), size: 6 }).then(d => { if (live) setResults(d.items.filter(p => p.userId !== excludeUserId)); }).catch(() => { if (live) setResults([]); });
    }, 250);
    return () => { live = false; window.clearTimeout(t); };
  }, [q, excludeUserId]);

  if (value) {
    return (
      <div className="pr-picked">
        <span>{value.name}</span>
        <button type="button" aria-label="Clear manager" onClick={() => onChange(null)}><LuX size={14} aria-hidden="true" /></button>
      </div>
    );
  }
  return (
    <div className="pr-picker">
      <Input type="search" value={q} onChange={e => setQ(e.target.value)} placeholder="Search by name" autoComplete="off" />
      {results.length > 0 && (
        <ul className="pr-picker-list" aria-label="Matching people">
          {results.map(p => (
            <li key={p.userId}>
              <button type="button" onClick={() => { onChange({ userId: p.userId, name: p.name }); setQ(""); setResults([]); }}>
                <Avatar name={p.name} src={p.profileImageUrl} size={28} />
                <span><b>{p.name}</b><small>{p.jobTitle || p.department || p.role}</small></span>
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
