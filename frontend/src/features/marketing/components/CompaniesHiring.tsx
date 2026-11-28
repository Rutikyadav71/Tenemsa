import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import CompanyMark from "./CompanyMark";
import * as svc from "../services/jobsService";
import type { DirectoryCompany } from "../services/jobsService";

/** A row of companies that are hiring, each linking to its own careers page. Quietly renders nothing when there are none. */
export default function CompaniesHiring({ title = "Companies hiring now", exclude }: { title?: string; exclude?: string }) {
  const [items, setItems] = useState<DirectoryCompany[]>([]);
  useEffect(() => { svc.getCompanies("", 0, 9).then(d => setItems(d.items.filter(c => c.slug !== exclude).slice(0, 8))).catch(() => undefined); }, [exclude]);
  if (items.length === 0) return null;
  return (
    <section className="jb-hiring" aria-label={title}>
      <div className="jb-hiring-head"><h2>{title}</h2><Link to="/companies">See all companies →</Link></div>
      <ul className="jb-co-grid">
        {items.map(c => (
          <li key={c.slug}>
            <Link className="jb-co" to={`/careers/${c.slug}`}>
              <CompanyMark name={c.name} logoUrl={c.logoUrl} color={c.brandColor} size={40} />
              <span className="jb-co-t"><strong>{c.name}</strong><small>{[c.industry, c.city].filter(Boolean).join(" · ") || "View careers page"}</small></span>
              <em>{c.openJobs} open</em>
            </Link>
          </li>))}
      </ul>
    </section>
  );
}
