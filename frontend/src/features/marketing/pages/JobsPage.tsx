/**
 * Public Tenemsa Jobs board: open roles from every company that lists its jobs, with search, filters and sorting.
 * Filters are kept in the address bar so a search can be shared; no account is needed to browse or apply.
 */
import { useEffect, useMemo, useState, type FormEvent } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { LuBell, LuBookmark, LuMapPin, LuSearch } from "react-icons/lu";
import { Badge, Button, EmptyState, ErrorState, Select, SkeletonList } from "../../../shared/ui";
import PublicLayout from "../components/PublicLayout";
import CompanyMark from "../components/CompanyMark";
import CompaniesHiring from "../components/CompaniesHiring";
import JobAlertModal from "../components/JobAlertModal";
import PayBadges from "../components/PayBadges";
import SaveButton from "../components/SaveButton";
import { useSavedJobs } from "../services/savedJobs";
import * as svc from "../services/jobsService";
import type { BoardPage, Facets, Filters } from "../services/jobsService";

const KEYS = ["q", "location", "type", "workMode", "department", "company", "posted", "sort"] as const;
const FILTER_KEYS = KEYS.filter(k => k !== "sort");

/** Tenemsa Jobs: every open role from every company that lists its jobs. Filters live in the address bar so results can be shared. */
export default function JobsPage() {
  const [params, setParams] = useSearchParams();
  const filters: Filters = useMemo(() => ({
    ...svc.EMPTY_FILTERS, ...Object.fromEntries(KEYS.map(k => [k, params.get(k) ?? ""])), page: Math.max(0, Number(params.get("page") ?? 0) || 0),
  }), [params]);
  const saved = useSavedJobs(); const [alerting, setAlerting] = useState(false);
  const [q, setQ] = useState(filters.q); const [location, setLocation] = useState(filters.location);
  const [data, setData] = useState<BoardPage | null>(null); const [facets, setFacets] = useState<Facets | null>(null); const [failed, setFailed] = useState(false);

  useEffect(() => { document.title = "Jobs | Tenemsa"; svc.getFacets().then(setFacets).catch(() => undefined); }, []);
  useEffect(() => { setQ(filters.q); setLocation(filters.location); }, [filters.q, filters.location]);
  const load = () => { setFailed(false); setData(null); svc.searchJobs(filters).then(setData).catch(() => setFailed(true)); };
  useEffect(load, [filters]);

  const apply = (patch: Partial<Filters>) => {
    const next = { ...filters, page: 0, ...patch }; const sp = new URLSearchParams();
    KEYS.forEach(k => { if (next[k]) sp.set(k, next[k]); }); if (next.page) sp.set("page", String(next.page));
    setParams(sp);
  };
  const submit = (e: FormEvent) => { e.preventDefault(); apply({ q: q.trim(), location: location.trim() }); };
  const active = FILTER_KEYS.some(k => filters[k]);
  const from = data && data.total ? data.page * data.size + 1 : 0; const to = data ? Math.min(data.total, (data.page + 1) * data.size) : 0;

  return (
    <PublicLayout>
      <section className="mk-page jb">
        <h1>Find your next job</h1>
        <p className="mk-lead">Open roles from companies that hire through Tenemsa. Search, filter and apply without creating an account.</p>
        <form className="jb-search" role="search" onSubmit={submit}>
          <label className="jb-field"><LuSearch aria-hidden="true" /><span className="sr-only">Job title, skill or company</span>
            <input type="search" placeholder="Job title, skill or company" value={q} maxLength={80} onChange={e => setQ(e.target.value)} /></label>
          <label className="jb-field"><LuMapPin aria-hidden="true" /><span className="sr-only">Location</span>
            <input type="search" placeholder="City or remote" value={location} maxLength={80} onChange={e => setLocation(e.target.value)} /></label>
          <Button type="submit" variant="primary">Search</Button>
        </form>

        <div className="jb-filters" aria-label="Filters">
          <Select aria-label="Job type" value={filters.type} onChange={e => apply({ type: e.target.value })}>
            <option value="">All types</option>
            {Object.keys(svc.TYPE_LABEL).map(t => <option key={t} value={t}>{svc.TYPE_LABEL[t]}{facets?.types[t] ? ` (${facets.types[t]})` : ""}</option>)}
          </Select>
          <Select aria-label="Work mode" value={filters.workMode} onChange={e => apply({ workMode: e.target.value })}>
            <option value="">Remote / hybrid / on-site</option>
            {Object.keys(svc.MODE_LABEL).map(m => <option key={m} value={m}>{svc.MODE_LABEL[m]}{facets?.workModes?.[m] ? ` (${facets.workModes[m]})` : ""}</option>)}
          </Select>
          <Select aria-label="Department" value={filters.department} onChange={e => apply({ department: e.target.value })}>
            <option value="">All departments</option>{facets?.departments.map(d => <option key={d} value={d.toLowerCase()}>{d}</option>)}
          </Select>
          <Select aria-label="Company" value={filters.company} onChange={e => apply({ company: e.target.value })}>
            <option value="">All companies</option>{facets?.companies.map(c => <option key={c.slug} value={c.slug}>{c.name} ({c.jobs})</option>)}
          </Select>
          <Select aria-label="Date posted" value={filters.posted} onChange={e => apply({ posted: e.target.value })}>
            <option value="">Any time</option><option value="1">Last 24 hours</option><option value="7">Last 7 days</option><option value="30">Last 30 days</option>
          </Select>
          {active && <Button variant="ghost" onClick={() => { setParams(new URLSearchParams()); }}>Clear filters</Button>}
        </div>
        <div className="jb-tools">
          <label className="mk-muted">Sort by <Select aria-label="Sort by" value={filters.sort} onChange={e => apply({ sort: e.target.value })}><option value="">Best match</option><option value="new">Newest</option></Select></label>
          <span className="jb-tools-gap" />
          <Link className="tn-btn tn-btn-ghost tn-btn-sm" to="/jobs/saved"><LuBookmark aria-hidden="true" /> Saved jobs{saved.ids.length ? ` (${saved.ids.length})` : ""}</Link>
          <Button variant="secondary" size="sm" onClick={() => setAlerting(true)}><LuBell aria-hidden="true" /> Email me new jobs</Button>
        </div>

        <div aria-live="polite" className="mk-muted jb-count">{data ? (data.total === 0 ? "No jobs found" : `Showing ${from}–${to} of ${data.total} job${data.total === 1 ? "" : "s"}`) : " "}</div>
        {failed && <ErrorState message="We couldn't load jobs right now." onRetry={load} />}
        {!failed && !data && <SkeletonList rows={4} />}
        {data && data.items.length === 0 && (
          <EmptyState title={active ? "No jobs match your search" : "No open jobs right now"} text={active ? "Try fewer filters or different words." : "Companies post new roles all the time. Please check back soon."}
            action={active ? <Button onClick={() => setParams(new URLSearchParams())}>Clear filters</Button> : undefined} />)}
        <ul className="jb-list">
          {data?.items.map(j => (
            <li key={j.id} className="jb-card">
              <CompanyMark name={j.company.name} logoUrl={j.company.logoUrl} color={j.company.brandColor} />
              <div className="jb-main">
                <h2><Link to={`/jobs/${j.id}`}>{j.title}</Link></h2>
                <div className="mk-muted"><Link to={`/careers/${j.company.slug}`}>{j.company.name}</Link>{j.location ? ` · ${j.location}` : ""} · posted {svc.ago(j.postedAt)}</div>
                <div className="jb-tags"><Badge>{svc.TYPE_LABEL[j.employmentType] ?? j.employmentType}</Badge><PayBadges job={j} />{j.department && <Badge tone="accent">{j.department}</Badge>}</div>
                <p>{j.snippet}</p>
              </div>
              <div className="jb-side"><SaveButton jobId={j.id} /><Link className="tn-btn tn-btn-secondary tn-btn-sm" to={`/jobs/${j.id}`}>View job</Link></div>
            </li>))}
        </ul>
        {data && data.pages > 1 && (
          <nav className="jb-pager" aria-label="Pages">
            <Button variant="secondary" disabled={data.page === 0} onClick={() => { apply({ page: data.page - 1 }); window.scrollTo(0, 0); }}>Previous</Button>
            <span className="mk-muted">Page {data.page + 1} of {data.pages}</span>
            <Button variant="secondary" disabled={data.page + 1 >= data.pages} onClick={() => { apply({ page: data.page + 1 }); window.scrollTo(0, 0); }}>Next</Button>
          </nav>)}
        <CompaniesHiring />
        <p className="mk-more">Hiring? <Link to="/register">Create a workspace</Link> and publish your open roles here from the Recruitment page.</p>
      </section>
      {alerting && <JobAlertModal filters={filters} onClose={() => setAlerting(false)} />}
    </PublicLayout>
  );
}
