/**
 * Public page for a single job on the Tenemsa Jobs board; no sign-in needed to read or apply.
 * Shows the company, similar jobs and an apply modal, and adds schema.org JobPosting data so search engines can show it as a job result.
 */
import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { LuBell, LuBuilding2, LuExternalLink, LuLink, LuLinkedin, LuMapPin } from "react-icons/lu";
import { Alert, Badge, Button, EmptyState, ErrorState, SkeletonList, useToast } from "../../../shared/ui";
import PublicLayout from "../components/PublicLayout";
import CompanyMark from "../components/CompanyMark";
import ApplyModal from "../components/ApplyModal";
import CompaniesHiring from "../components/CompaniesHiring";
import JobAlertModal from "../components/JobAlertModal";
import PayBadges from "../components/PayBadges";
import SaveButton from "../components/SaveButton";
import * as svc from "../services/jobsService";
import type { BoardJob } from "../services/jobsService";
import type { CompanyProfile } from "../services/careersService";
import { getCareers } from "../services/careersService";

export default function JobDetailPage() {
  const { id } = useParams();
  const [job, setJob] = useState<BoardJob | null>(null); const [state, setState] = useState<"loading" | "missing" | "error" | "ready">("loading");
  const toast = useToast(); const [co, setCo] = useState<CompanyProfile | null>(null); const [similar, setSimilar] = useState<BoardJob[]>([]); const [alerting, setAlerting] = useState(false);
  const [applying, setApplying] = useState(false); const [done, setDone] = useState<string | null>(null);
  const load = () => {
    setState("loading");
    svc.getJob(Number(id)).then(j => { setJob(j); setState("ready"); document.title = `${j.title} at ${j.company.name} | Tenemsa Jobs`; })
      .catch(x => setState((x as { response?: { status?: number } })?.response?.status === 404 ? "missing" : "error"));
  };
  useEffect(load, [id]);
  useEffect(() => {
    if (!job) return;
    getCareers(job.company.slug).then(p => setCo(p.company)).catch(() => undefined);
    svc.searchJobs({ ...svc.EMPTY_FILTERS, department: (job.department ?? "").toLowerCase(), q: job.department ? "" : job.title.split(" ")[0] ?? "" }, 5)
      .then(r => setSimilar(r.items.filter(x => x.id !== job.id).slice(0, 4))).catch(() => undefined);
  }, [job]);
  // Structured data so Google can show this as a job result.
  useEffect(() => {
    if (!job) return;
    const ld: Record<string, unknown> = {
      "@context": "https://schema.org", "@type": "JobPosting", title: job.title, description: job.description ?? job.snippet, datePosted: job.postedAt.slice(0, 10),
      employmentType: job.employmentType, hiringOrganization: { "@type": "Organization", name: job.company.name, sameAs: job.company.website ?? undefined, logo: job.company.logoUrl || undefined },
      directApply: true,
    };
    if (job.workMode === "REMOTE") ld.jobLocationType = "TELECOMMUTE";
    if (job.location) ld.jobLocation = { "@type": "Place", address: { "@type": "PostalAddress", addressLocality: job.location } };
    if (job.salaryMin && job.salaryMax && job.salaryCurrency && job.salaryPeriod)
      ld.baseSalary = { "@type": "MonetaryAmount", currency: job.salaryCurrency, value: { "@type": "QuantitativeValue", minValue: job.salaryMin, maxValue: job.salaryMax, unitText: job.salaryPeriod } };
    const el = document.createElement("script"); el.type = "application/ld+json"; el.text = JSON.stringify(ld);
    document.head.appendChild(el); return () => { el.remove(); };
  }, [job]);
  const copyLink = () => { void navigator.clipboard?.writeText(window.location.href).then(() => toast.success("Link copied"), () => toast.error("Couldn't copy the link")); };

  return (
    <PublicLayout>
      <section className="mk-page mk-narrow jb">
        <p className="mk-muted"><Link to="/jobs">← All jobs</Link></p>
        {state === "loading" && <SkeletonList rows={3} />}
        {state === "missing" && <EmptyState title="This job is no longer available" text="It may have been filled or closed." action={<Link className="tn-btn tn-btn-primary" to="/jobs">Browse other jobs</Link>} />}
        {state === "error" && <ErrorState message="We couldn't load this job." onRetry={load} />}
        {state === "ready" && job && (
          <>
            {done && <Alert tone="success">{done}</Alert>}
            <header className="jb-head">
              <CompanyMark name={job.company.name} logoUrl={job.company.logoUrl} color={job.company.brandColor} size={56} />
              <div>
                <h1 style={{ margin: 0 }}>{job.title}</h1>
                <div className="mk-muted"><Link to={`/careers/${job.company.slug}`}>{job.company.name}</Link> · posted {svc.ago(job.postedAt)}</div>
              </div>
            </header>
            <div className="jb-tags" style={{ margin: "14px 0" }}>
              <Badge>{svc.TYPE_LABEL[job.employmentType] ?? job.employmentType}</Badge>{job.department && <Badge tone="accent">{job.department}</Badge>}
              <PayBadges job={job} />
              {job.location && <Badge><LuMapPin aria-hidden="true" /> {job.location}</Badge>}
            </div>
            <div className="jb-actions">
              <Button variant="primary" size="lg" onClick={() => { setDone(null); setApplying(true); }}>Apply now</Button>
              <SaveButton jobId={job.id} label />
              <Button variant="ghost" size="sm" onClick={copyLink}><LuLink aria-hidden="true" /> Copy link</Button>
              <Button variant="ghost" size="sm" onClick={() => setAlerting(true)}><LuBell aria-hidden="true" /> Alert me to similar jobs</Button>
            </div>
            <h2 style={{ fontSize: 20, margin: "28px 0 8px" }}>About the role</h2>
            <p style={{ whiteSpace: "pre-wrap", lineHeight: 1.65 }}>{job.description}</p>
            <aside className="jb-company" aria-label="About the company">
              <h2 style={{ fontSize: 18, margin: "0 0 6px" }}><LuBuilding2 aria-hidden="true" /> About {job.company.name}</h2>
              {job.company.tagline && <p style={{ margin: "0 0 6px" }}><strong>{job.company.tagline}</strong></p>}
              {co?.description && <p style={{ margin: "0 0 8px", whiteSpace: "pre-wrap" }}>{co.description}</p>}
              <dl className="jb-facts">
                {job.company.industry && <><dt>Industry</dt><dd>{job.company.industry}</dd></>}
                {job.company.size && <><dt>Company size</dt><dd>{job.company.size} people</dd></>}
                {co?.foundedYear && <><dt>Founded</dt><dd>{co.foundedYear}</dd></>}
                {(job.company.city || co?.country) && <><dt>Based in</dt><dd>{[job.company.city, co?.country].filter(Boolean).join(", ")}</dd></>}
                {co && <><dt>Open roles</dt><dd>{co.openJobs}</dd></>}
              </dl>
              <p className="mk-more"><Link to={`/careers/${job.company.slug}`}>More jobs at {job.company.name}</Link>
                {job.company.website && /^https?:\/\//.test(job.company.website) && <> · <a href={job.company.website} target="_blank" rel="noreferrer noopener">Website <LuExternalLink aria-hidden="true" /></a></>}
                {co?.linkedinUrl && /^https?:\/\//.test(co.linkedinUrl) && <> · <a href={co.linkedinUrl} target="_blank" rel="noreferrer noopener"><LuLinkedin aria-hidden="true" /> LinkedIn</a></>}</p>
            </aside>
            {similar.length > 0 && (
              <section className="jb-similar" aria-label="Similar jobs"><h2>Similar jobs</h2>
                <ul>{similar.map(x => <li key={x.id}><Link to={`/jobs/${x.id}`}><strong>{x.title}</strong><small>{x.company.name}{x.location ? ` · ${x.location}` : ""}</small></Link></li>)}</ul>
              </section>)}
          </>)}
      </section>
      {state === "ready" && job && <section className="mk-page jb"><CompaniesHiring title="Browse other companies' careers pages" exclude={job.company.slug} /></section>}
      {alerting && job && <JobAlertModal filters={{ ...svc.EMPTY_FILTERS, department: job.department ?? "", workMode: job.workMode === "ONSITE" ? "" : job.workMode, q: job.department ? "" : job.title }} onClose={() => setAlerting(false)} />}
      {applying && job && <ApplyModal slug={job.company.slug} company={job.company.name} job={job} onClose={() => setApplying(false)} onDone={m => { setApplying(false); setDone(m); window.scrollTo(0, 0); }} />}
    </PublicLayout>
  );
}
