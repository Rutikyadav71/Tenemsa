/**
 * Public careers page for one company, found by its slug in the URL; no sign-in required.
 * Lists the company's open roles, and applications land in that company's recruitment pipeline.
 */
import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { LuExternalLink, LuLinkedin, LuMapPin } from "react-icons/lu";
import CompanyMark from "../components/CompanyMark";
import PayBadges from "../components/PayBadges";
import { Alert, Badge, Button, Card, EmptyState, ErrorState, SkeletonList } from "../../../shared/ui";
import ApplyModal from "../components/ApplyModal";
import PublicLayout from "../components/PublicLayout";
import * as svc from "../services/careersService";
import type { CareersPage as Page, PublicJob } from "../services/careersService";

const TYPES: Record<string, string> = { FULL_TIME: "Full time", PART_TIME: "Part time", CONTRACT: "Contract", INTERN: "Internship" };

/** A company's public jobs page. No sign-in; applications land in the company's recruitment pipeline. */
export default function CareersPage() {
  const { slug = "" } = useParams();
  const [page, setPage] = useState<Page | null>(null); const [state, setState] = useState<"loading" | "missing" | "error" | "ready">("loading");
  const [job, setJob] = useState<PublicJob | null>(null); const [done, setDone] = useState<string | null>(null);
  const load = () => { setState("loading"); svc.getCareers(slug).then(p => { setPage(p); setState("ready"); }).catch(x => setState((x as { response?: { status?: number } })?.response?.status === 404 ? "missing" : "error")); };
  useEffect(load, [slug]);

  return (
    <PublicLayout>
      <section className="mk-page">
        {state === "loading" && <SkeletonList rows={3} />}
        {state === "missing" && <EmptyState title="This careers page doesn't exist" text="Check the link you were given." />}
        {state === "error" && <ErrorState message="We couldn't load this page." onRetry={load} />}
        {state === "ready" && page && (
          <>
            <header className="jb-head">
              <CompanyMark name={page.company.name} logoUrl={page.company.logoUrl} color={page.company.brandColor} size={64} />
              <div><h1 style={{ margin: 0 }}>Careers at {page.company.name}</h1>
                {page.company.tagline && <p className="mk-muted" style={{ margin: "4px 0 0" }}>{page.company.tagline}</p>}</div>
            </header>
            <aside className="jb-company" style={{ marginTop: 16 }} aria-label={`About ${page.company.name}`}>
              {page.company.description && <p style={{ margin: "0 0 10px", whiteSpace: "pre-wrap" }}>{page.company.description}</p>}
              <dl className="jb-facts">
                {page.company.industry && <><dt>Industry</dt><dd>{page.company.industry}</dd></>}
                {page.company.size && <><dt>Company size</dt><dd>{page.company.size} people</dd></>}
                {page.company.foundedYear && <><dt>Founded</dt><dd>{page.company.foundedYear}</dd></>}
                {(page.company.city || page.company.country) && <><dt>Based in</dt><dd><LuMapPin aria-hidden="true" /> {[page.company.city, page.company.country].filter(Boolean).join(", ")}</dd></>}
              </dl>
              <p className="mk-more" style={{ marginBottom: 0 }}>
                {page.company.website && /^https?:\/\//.test(page.company.website) && <a href={page.company.website} target="_blank" rel="noreferrer noopener">Website <LuExternalLink aria-hidden="true" /></a>}
                {page.company.linkedinUrl && /^https?:\/\//.test(page.company.linkedinUrl) && <> · <a href={page.company.linkedinUrl} target="_blank" rel="noreferrer noopener"><LuLinkedin aria-hidden="true" /> LinkedIn</a></>}
              </p>
            </aside>
            <p className="mk-muted"><Link to="/jobs">Browse jobs from all companies</Link> · <Link to="/companies">All companies</Link></p>
            <p className="mk-lead">{page.openings.length === 0 ? "There are no open roles right now. Please check back later." : `${page.openings.length} open role${page.openings.length === 1 ? "" : "s"}. Pick one to read more and apply.`}</p>
            {done && <Alert tone="success">{done}</Alert>}
            <div style={{ display: "grid", gap: 12, marginTop: 16 }}>
              {page.openings.map(j => (
                <Card key={j.id}>
                  <div style={{ padding: 16 }}>
                    <div style={{ display: "flex", gap: 8, alignItems: "center", flexWrap: "wrap" }}>
                      <h2 style={{ margin: 0, fontSize: 20 }}>{j.title}</h2><Badge>{TYPES[j.employmentType] ?? j.employmentType}</Badge>
                      <PayBadges job={j} />{j.department && <Badge tone="accent">{j.department}</Badge>}{j.location && <Badge>{j.location}</Badge>}
                    </div>
                    <p style={{ whiteSpace: "pre-wrap", margin: "10px 0 12px" }}>{j.description}</p>
                    <Button variant="primary" onClick={() => { setDone(null); setJob(j); }}>Apply for this role</Button>
                  </div>
                </Card>))}
            </div>
          </>)}
      </section>
      {job && page && <ApplyModal slug={slug} company={page.company.name} job={job} onClose={() => setJob(null)} onDone={m => { setJob(null); setDone(m); window.scrollTo(0, 0); }} />}
    </PublicLayout>
  );
}
