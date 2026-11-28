import { Link, useLocation } from "react-router-dom";
import { LuArrowUpRight, LuIdCard } from "react-icons/lu";
import { findItem } from "./navConfig";
import { relatedFor } from "./related";
import type { Workspace } from "../../shared/lib/roles";

/** A row of "next steps" at the top of a page: the features people usually need while doing this job. */
export default function RelatedBar({ workspace }: { workspace: Workspace }) {
  const { pathname } = useLocation();
  const parts = pathname.split("/").filter(Boolean); // [workspace, section, ...]
  const section = parts[1];
  // Pages with their own layout, or with nothing to link to, get no bar.
  if (!section || ["dashboard", "chat", "help", "settings"].includes(section)) return null;
  const isDetail = parts.length > 2 && section !== "leaves";
  const match = findItem(workspace, pathname);
  const key = section === "profile" ? "profile" : match?.item.id;
  if (isDetail && section !== "people") return null; // boards, meeting pages etc. have their own toolbars
  if (section === "people" && parts.length > 2) return null; // a colleague's profile has Message and Email on the card
  const links = relatedFor(key, workspace, match?.item.id);
  if (links.length === 0) return null;
  return (
    <nav className="sh-related" aria-label="Related actions" key={pathname}>
      <span className="sh-related-label">Next</span>
      {links.map((l, i) => { const Icon = l.item.icon ?? LuIdCard; return (
        <Link key={l.id} to={l.to} className="sh-related-chip" style={{ animationDelay: `${i * 45}ms` }}>
          <Icon size={14} aria-hidden="true" /><span>{l.label}</span><LuArrowUpRight size={12} className="go" aria-hidden="true" />
        </Link>
      ); })}
    </nav>
  );
}
