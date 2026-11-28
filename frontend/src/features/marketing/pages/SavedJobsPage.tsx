import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { Badge, EmptyState, ErrorState, SkeletonList } from "../../../shared/ui";
import PublicLayout from "../components/PublicLayout";
import CompanyMark from "../components/CompanyMark";
import PayBadges from "../components/PayBadges";
import SaveButton from "../components/SaveButton";
import { useSavedJobs } from "../services/savedJobs";
import * as svc from "../services/jobsService";
import type { BoardJob } from "../services/jobsService";

/** Jobs the visitor bookmarked on this device. Closed jobs simply drop out of the list. */
export default function SavedJobsPage() {
  const { ids } = useSavedJobs();
  const key = ids.join(",");
  const [jobs, setJobs] = useState<BoardJob[] | null>(null); const [failed, setFailed] = useState(false);
  useEffect(() => { document.title = "Saved jobs | Tenemsa"; }, []);
  const load = () => { setFailed(false); svc.getBatch(ids.slice(0, 30)).then(setJobs).catch(() => setFailed(true)); };
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(load, [key]);
  const shown = (jobs ?? []).filter(j => ids.includes(j.id));
  return (
    <PublicLayout>
      <section className="mk-page mk-narrow jb">
        <p className="mk-muted"><Link to="/jobs">← All jobs</Link></p>
        <h1>Saved jobs</h1>
        <p className="mk-lead">Saved on this device only. No account needed.</p>
        {failed && <ErrorState message="We couldn't load your saved jobs." onRetry={load} />}
        {!failed && jobs === null && ids.length > 0 && <SkeletonList rows={3} />}
        {(ids.length === 0 || (jobs && shown.length === 0)) && <EmptyState title="Nothing saved yet" text="Tap the bookmark on any job to keep it here." action={<Link className="tn-btn tn-btn-primary" to="/jobs">Browse jobs</Link>} />}
        <ul className="jb-list">
          {shown.map(j => (
            <li key={j.id} className="jb-card">
              <CompanyMark name={j.company.name} logoUrl={j.company.logoUrl} color={j.company.brandColor} />
              <div className="jb-main">
                <h2><Link to={`/jobs/${j.id}`}>{j.title}</Link></h2>
                <div className="mk-muted"><Link to={`/careers/${j.company.slug}`}>{j.company.name}</Link>{j.location ? ` · ${j.location}` : ""}</div>
                <div className="jb-tags"><Badge>{svc.TYPE_LABEL[j.employmentType] ?? j.employmentType}</Badge><PayBadges job={j} /></div>
              </div>
              <div className="jb-side"><SaveButton jobId={j.id} /><Link className="tn-btn tn-btn-secondary tn-btn-sm" to={`/jobs/${j.id}`}>View job</Link></div>
            </li>))}
        </ul>
      </section>
    </PublicLayout>
  );
}
