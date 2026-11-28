/**
 * People directory visible to everyone in the workspace: searchable, filterable by department, paged, with a "Coming up" strip of birthdays
 * and work anniversaries over the next 14 days. A message shortcut appears only when the viewer may use chat.
 */
import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { LuArrowRight, LuCake, LuMapPin, LuMessageSquare, LuPartyPopper, LuSearch, LuUsers } from "react-icons/lu";
import { Avatar, Badge, Card, EmptyState, ErrorState, Input, PageHeader, Pagination, Select, SkeletonList } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import type { Workspace } from "../../../shared/lib/roles";
import { profileService } from "../services/profileService";
import { ROLE_LABEL, WORK_MODES, labelOf, sameText } from "../lib/format";
import { canMessage, chatLink, myUserId } from "../lib/chat";
import type { Celebration, Directory } from "../types";
import "./profile.css";

const SIZE = 24;
const when = (iso: string) => {
  const [y, m, d] = iso.split("-").map(Number);
  const t = new Date(y, m - 1, d), now = new Date(), start = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const days = Math.round((t.getTime() - start.getTime()) / 86400000);
  if (days === 0) return "Today";
  if (days === 1) return "Tomorrow";
  return t.toLocaleDateString("en-GB", { weekday: "short", day: "numeric", month: "short" });
};

/** The people directory: find a colleague by name, department, job title or skill, then open their profile. */
export default function PeoplePage({ workspace }: { workspace: Workspace }) {
  const [q, setQ] = useState("");
  const [term, setTerm] = useState("");
  const [department, setDepartment] = useState("");
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Directory | null>(null);
  const [error, setError] = useState("");
  const [celebrations, setCelebrations] = useState<Celebration[]>([]);
  const [retry, setRetry] = useState(0);
  const canChat = canMessage(), me = myUserId();

  useEffect(() => { const t = window.setTimeout(() => { setTerm(q); setPage(0); }, 300); return () => window.clearTimeout(t); }, [q]);
  useEffect(() => { profileService.celebrations(14).then(setCelebrations).catch(() => setCelebrations([])); }, []);
  useEffect(() => {
    let live = true;
    setError("");
    profileService.directory({ q: term || undefined, department: department || undefined, page, size: SIZE })
      .then(d => { if (live) setData(d); })
      .catch(e => { if (live) setError(errorMessage(e, "We couldn't load the people directory.")); });
    return () => { live = false; };
  }, [term, department, page, retry]);

  return (
    <div className="pp-page">
      <PageHeader title="People" subtitle="Find a colleague, see what they do and how to reach them." />

      {celebrations.length > 0 && (
        <Card className="pp-celebrate">
          <h2><LuPartyPopper size={17} aria-hidden="true" /> Coming up</h2>
          <ul>
            {celebrations.slice(0, 6).map(c => (
              <li key={`${c.userId}-${c.type}`}>
                <Link to={`/${workspace}/people/${c.userId}`}>
                  <Avatar name={c.name} src={c.profileImageUrl} size={34} />
                  <span><b>{c.name}</b><small>{c.type === "BIRTHDAY" ? <><LuCake size={12} aria-hidden="true" /> Birthday</> : `${c.years} year${c.years === 1 ? "" : "s"} at the company`} · {when(c.date)}</small></span>
                </Link>
              </li>
            ))}
          </ul>
        </Card>
      )}

      <div className="pp-filters">
        <div className="pr-search">
          <LuSearch size={16} aria-hidden="true" />
          <Input type="search" aria-label="Search people" placeholder="Search by name, department, job title or skill" value={q} onChange={e => setQ(e.target.value)} />
        </div>
        <Select aria-label="Department" value={department} onChange={e => { setDepartment(e.target.value); setPage(0); }}>
          <option value="">All departments</option>
          {(data?.departments ?? []).map(d => <option key={d} value={d}>{d}</option>)}
        </Select>
      </div>

      {error ? <ErrorState message={error} onRetry={() => setRetry(n => n + 1)} />
        : !data ? <SkeletonList rows={5} />
        : data.items.length === 0 ? <EmptyState icon={<LuUsers size={22} />} title="Nobody matches" text="Try a shorter search, or choose all departments." />
        : <>
            <ul className="pp-grid">
              {data.items.map(p => (
                <li key={p.userId} className="pp-card">
                  <Link to={`/${workspace}/people/${p.userId}`} className="pp-card-main" aria-label={`Open ${p.name}'s profile`}>
                    <Avatar name={p.name} src={p.profileImageUrl} size={58} />
                    <b>{p.name}</b>
                    <span className="pp-title">{p.jobTitle || p.headline || ROLE_LABEL[p.role] || p.role}</span>
                    <span className="pp-meta">
                      {p.department && !sameText(p.department, p.jobTitle) && <Badge>{p.department}</Badge>}
                      {p.workMode && <Badge tone="info">{labelOf(WORK_MODES, p.workMode)}</Badge>}
                    </span>
                    {p.city && <small className="pp-city"><LuMapPin size={12} aria-hidden="true" /> {p.city}</small>}
                  </Link>
                  <div className="pp-actions">
                    <Link to={`/${workspace}/people/${p.userId}`} className="tn-btn tn-btn-ghost tn-btn-sm">Profile <LuArrowRight size={14} aria-hidden="true" /></Link>
                    {canChat && p.userId !== me && <Link to={chatLink(workspace, p.userId)} className="tn-btn tn-btn-primary tn-btn-sm"><LuMessageSquare size={14} aria-hidden="true" /> Message</Link>}
                  </div>
                </li>
              ))}
            </ul>
            <Pagination page={data.page} pageCount={Math.max(1, Math.ceil(data.total / SIZE))} total={data.total} onPage={setPage} label="people" />
          </>}
    </div>
  );
}
