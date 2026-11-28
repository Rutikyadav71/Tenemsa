import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { LuPlus } from "react-icons/lu";
import type { Workspace } from "../../shared/lib/roles";
import { actionPath, visibleActions } from "./quickActions";

/** The "New" button in the top bar: the things you start most often, from wherever you are. */
export default function QuickCreate({ workspace }: { workspace: Workspace }) {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const actions = visibleActions(workspace, "do");

  useEffect(() => {
    if (!open) return;
    const down = (e: MouseEvent) => { if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false); };
    const esc = (e: KeyboardEvent) => { if (e.key === "Escape") setOpen(false); };
    document.addEventListener("mousedown", down); document.addEventListener("keydown", esc);
    return () => { document.removeEventListener("mousedown", down); document.removeEventListener("keydown", esc); };
  }, [open]);

  if (actions.length === 0) return null;
  return (
    <div className="sh-pop-anchor" ref={ref}>
      <button type="button" className={`tn-btn tn-btn-primary tn-btn-sm sh-new${open ? " open" : ""}`} aria-label="Quick actions: create or start something" aria-haspopup="menu" aria-expanded={open} onClick={() => setOpen(v => !v)}>
        <LuPlus size={16} aria-hidden="true" /><span>New</span>
      </button>
      {open && (
        <div className="sh-pop sh-quick" role="menu" aria-label="Quick actions">
          <div className="sh-pop-label">Quick actions</div>
          {actions.map((a, i) => { const Icon = a.icon; return (
            <Link key={a.id} role="menuitem" to={actionPath(workspace, a)} onClick={() => setOpen(false)} className="sh-quick-item" style={{ animationDelay: `${i * 22}ms` }}>
              <span className="ic" aria-hidden="true"><Icon size={16} /></span>
              <span><b>{a.label}</b><small>{a.hint}</small></span>
            </Link>
          ); })}
        </div>
      )}
    </div>
  );
}
