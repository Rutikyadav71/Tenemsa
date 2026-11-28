import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import CompanyMark from "./CompanyMark";
import Reveal from "./Reveal";
import * as svc from "../services/jobsService";
import type { BoardJob } from "../services/jobsService";

/** Home-page strip with the newest open roles. It renders nothing when there are none or the request fails. */
export default function LatestJobs() {
  const [jobs, setJobs] = useState<BoardJob[]>([]); const [total, setTotal] = useState(0);
  useEffect(() => { svc.searchJobs(svc.EMPTY_FILTERS, 3).then(r => { setJobs(r.items); setTotal(r.total); }).catch(() => undefined); }, []);
  if (jobs.length === 0) return null;
  return (
    <section className="mk-section" aria-labelledby="latest-jobs">
      <Reveal>
        <h2 id="latest-jobs">Latest jobs</h2>
        <p className="mk-lead">Companies on Tenemsa are hiring. Browse {total} open role{total === 1 ? "" : "s"} and apply without an account.</p>
        <ul className="jb-list">
          {jobs.map(j => (
            <li key={j.id} className="jb-card">
              <CompanyMark name={j.company.name} logoUrl={j.company.logoUrl} color={j.company.brandColor} />
              <div className="jb-main"><h3 style={{ margin: 0, fontSize: 17 }}><Link to={`/jobs/${j.id}`}>{j.title}</Link></h3>
                <div className="mk-muted">{j.company.name}{j.location ? ` · ${j.location}` : ""} · {svc.TYPE_LABEL[j.employmentType] ?? j.employmentType}</div></div>
              <Link className="tn-btn tn-btn-secondary tn-btn-sm" to={`/jobs/${j.id}`}>View</Link>
            </li>))}
        </ul>
        <p className="mk-more"><Link to="/jobs">Browse all jobs →</Link></p>
      </Reveal>
    </section>
  );
}
