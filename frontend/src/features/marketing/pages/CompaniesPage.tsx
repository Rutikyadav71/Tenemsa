import { useEffect, useState, type FormEvent } from "react";
import { Link } from "react-router-dom";
import { LuMapPin, LuSearch } from "react-icons/lu";
import { Button, EmptyState, ErrorState, SkeletonList } from "../../../shared/ui";
import PublicLayout from "../components/PublicLayout";
import CompanyMark from "../components/CompanyMark";
import * as svc from "../services/jobsService";
import type { Directory } from "../services/jobsService";

/** Every company that is hiring through Tenemsa, with a short public profile. No sign-in. */
export default function CompaniesPage() {
  const [q, setQ] = useState(""); const [term, setTerm] = useState(""); const [page, setPage] = useState(0);
  const [data, setData] = useState<Directory | null>(null); const [failed, setFailed] = useState(false);
  useEffect(() => { document.title = "Companies hiring | Tenemsa"; }, []);
  const load = () => { setFailed(false); setData(null); svc.getCompanies(term, page, 12).then(setData).catch(() => setFailed(true)); };
  useEffect(load, [term, page]);
  const submit = (e: FormEvent) => { e.preventDefault(); setPage(0); setTerm(q.trim()); };
  return (
    <PublicLayout>
      <section className="mk-page jb">
        <h1>Companies hiring</h1>
        <p className="mk-lead">Learn a little about a company before you apply, then open its careers page to see every role.</p>
        <form className="jb-search" role="search" onSubmit={submit}>
          <label className="jb-field"><LuSearch aria-hidden="true" /><span className="sr-only">Company name or industry</span>
            <input type="search" placeholder="Company name, industry or city" value={q} maxLength={80} onChange={e => setQ(e.target.value)} /></label>
          <Button type="submit" variant="primary">Search</Button>
        </form>
        {failed && <ErrorState message="We couldn't load companies right now." onRetry={load} />}
        {!failed && !data && <SkeletonList rows={4} />}
        {data && data.items.length === 0 && <EmptyState title="No companies found" text={term ? "Try a different name." : "No company is listing jobs yet. Please check back soon."} />}
        <ul className="jb-dir">
          {data?.items.map(c => (
            <li key={c.slug} className="jb-card">
              <CompanyMark name={c.name} logoUrl={c.logoUrl} color={c.brandColor} size={52} />
              <div className="jb-main">
                <h2><Link to={`/careers/${c.slug}`}>{c.name}</Link></h2>
                {c.tagline && <p style={{ marginTop: 2 }}>{c.tagline}</p>}
                <div className="mk-muted" style={{ marginTop: 6 }}>{[c.industry, c.size && `${c.size} people`].filter(Boolean).join(" · ")}{c.city && <> · <LuMapPin aria-hidden="true" /> {c.city}</>}</div>
              </div>
              <div className="jb-side"><strong>{c.openJobs} open role{c.openJobs === 1 ? "" : "s"}</strong>
                <Link className="tn-btn tn-btn-secondary tn-btn-sm" to={`/careers/${c.slug}`}>Careers page</Link></div>
            </li>))}
        </ul>
        {data && data.pages > 1 && (
          <nav className="jb-pager" aria-label="Pages">
            <Button variant="secondary" disabled={page === 0} onClick={() => { setPage(page - 1); window.scrollTo(0, 0); }}>Previous</Button>
            <span className="mk-muted">Page {data.page + 1} of {data.pages}</span>
            <Button variant="secondary" disabled={page + 1 >= data.pages} onClick={() => { setPage(page + 1); window.scrollTo(0, 0); }}>Next</Button>
          </nav>)}
      </section>
    </PublicLayout>
  );
}
