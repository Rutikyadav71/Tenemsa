import type { ReactNode } from "react";
import { Link } from "react-router-dom";
import { LuCheck } from "react-icons/lu";

export interface AttentionItem { id: string; icon: ReactNode; text: string; hint?: string; to: string; action: string; tone: "warn" | "bad" | "info" }

/** "Needs you": the few things that are waiting for this person right now, each with the button that deals with it. */
export default function AttentionPanel({ items, loading }: { items: AttentionItem[]; loading: boolean }) {
  return (
    <section className="db-attn" aria-labelledby="db-attn-t">
      <div className="db-attn-head">
        <h2 id="db-attn-t">Needs your attention</h2>
        {!loading && items.length > 0 && <span className="count">{items.length}</span>}
      </div>
      {loading ? <div className="db-attn-empty"><span className="s">Checking what is waiting for you…</span></div>
        : items.length === 0 ? (
          <div className="db-attn-empty ok">
            <span className="tick" aria-hidden="true"><LuCheck size={22} /></span>
            <div><b>You're all caught up</b><span className="s">Nothing is waiting for you right now.</span></div>
          </div>
        ) : (
          <ul>
            {items.map((a, i) => (
              <li key={a.id} className={a.tone} style={{ animationDelay: `${i * 70}ms` }}>
                <span className="ic" aria-hidden="true">{a.icon}</span>
                <div className="tx"><b>{a.text}</b>{a.hint && <small>{a.hint}</small>}</div>
                <Link to={a.to} className="tn-btn tn-btn-secondary tn-btn-sm">{a.action}</Link>
              </li>
            ))}
          </ul>
        )}
    </section>
  );
}
