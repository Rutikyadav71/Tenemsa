import { Link } from "react-router-dom";
import type { Workspace } from "../../../shared/lib/roles";
import { actionPath, visibleActions } from "../../../layouts/shell/quickActions";

/** Tiles for the pages people open most. Which ones appear depends on the person's role, so a manager and an intern see different sets. */
export default function Shortcuts({ workspace }: { workspace: Workspace }) {
  // Skip what the hero buttons already offer.
  const skip = new Set(["apply-leave", "attendance", "ask-ai", "message"]);
  const list = visibleActions(workspace).filter(a => !skip.has(a.id)).slice(0, 8);
  if (list.length === 0) return null;
  return (
    <section aria-labelledby="db-shortcuts" className="db-shortcuts">
      <div className="db-section-title" id="db-shortcuts">Shortcuts</div>
      <div className="db-tiles">
        {list.map((a, i) => { const Icon = a.icon; return (
          <Link key={a.id} to={actionPath(workspace, a)} className="db-tile" style={{ animationDelay: `${i * 45}ms` }}>
            <span className="ic" aria-hidden="true"><Icon size={19} /></span>
            <span><b>{a.label}</b><small>{a.hint}</small></span>
          </Link>
        ); })}
      </div>
    </section>
  );
}
