/**
 * Recruitment page for admins and HR: job openings and a candidate pipeline from applied to hired, with notes, CVs and interview scheduling.
 * Also controls whether the company's openings appear on the global Tenemsa Jobs board; candidates apply through the public careers page.
 */
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { useNavigate } from "react-router-dom";
import { Alert, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, Modal, PageHeader, Select, SkeletonList, Textarea, useConfirm, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import * as svc from "../services/recruitmentService";
import { label, rDate, STAGES, type Candidate, type CandidateDetail, type Opening, type Stage } from "../services/recruitmentService";

import ScheduleModal from "../../interviews/components/ScheduleModal";
import AgentPanel from "../../agent/components/AgentPanel";
import ReportModal from "../../interviews/components/ReportModal";
import * as ivc from "../../interviews/services/interviewService";

import "./recruitment.css";

const TONE = { DRAFT: "neutral", OPEN: "success", CLOSED: "warning" } as const;
const TYPES = ["FULL_TIME", "PART_TIME", "CONTRACT", "INTERN"];

/** Job openings and a candidate pipeline from applied to hired. Admins and HR only. */
export default function RecruitmentPage() {
  const [sum, setSum] = useState<svc.RecSummary | null>(null); const [openings, setOpenings] = useState<Opening[]>([]); const [sel, setSel] = useState<number | null>(null);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false); const [editing, setEditing] = useState<Opening | "new" | null>(null);
  const load = useCallback(async () => {
    setFailed(false);
    try { const [s, o] = await Promise.all([svc.getSummary(), svc.listOpenings()]); setSum(s); setOpenings(o); setSel(cur => cur ?? o.find(x => x.status === "OPEN")?.id ?? o[0]?.id ?? null); } catch { setFailed(true); } finally { setLoading(false); }
  }, []);
  useEffect(() => { void load(); }, [load]);
  const opening = openings.find(o => o.id === sel) ?? null;

  return (
    <div className="rc-page">
      <PublicListing />
      <PageHeader title="Recruitment" subtitle="Open a job, track candidates through the pipeline and keep interview feedback in one place." actions={<Button variant="primary" onClick={() => setEditing("new")}>New opening</Button>} />
      {sum && <div className="rc-stats"><div className="rc-stat"><b>{sum.openOpenings}</b><span>Open jobs</span></div><div className="rc-stat"><b>{sum.activeCandidates}</b><span>Active candidates</span></div><div className="rc-stat"><b>{sum.interviewing}</b><span>Interviewing</span></div><div className="rc-stat"><b>{sum.offers}</b><span>Offers out</span></div><div className="rc-stat"><b>{sum.hiredLast90Days}</b><span>Hired, 90 days</span></div></div>}
      {loading ? <SkeletonList rows={4} /> : failed ? <ErrorState message="Recruitment couldn't be loaded." onRetry={() => void load()} /> : (
        <div className="rc-layout">
          <Card pad={false}>
            <CardHeader title="Openings" />
            {openings.length === 0 ? <EmptyState title="No openings yet" text="Create one to start collecting candidates." />
              : openings.map(o => <button key={o.id} className="rc-open" aria-current={o.id === sel} onClick={() => setSel(o.id)}><b>{o.title}</b><small>{label(o.employmentType)}{o.department ? ` · ${o.department}` : ""} · {o.candidates} candidate{o.candidates === 1 ? "" : "s"}</small> <Badge tone={TONE[o.status]}>{label(o.status)}</Badge></button>)}
          </Card>
          {opening ? <Pipeline key={opening.id} opening={opening} onEdit={() => setEditing(opening)} onChanged={() => void load()} /> : <Card><EmptyState title="Choose an opening" text="Its candidates will appear here." /></Card>}
        </div>
      )}
      {editing && <OpeningForm opening={editing === "new" ? null : editing} onClose={() => setEditing(null)} onDone={() => { setEditing(null); void load(); }} onDeleted={() => { setEditing(null); setSel(null); void load(); }} />}
    </div>
  );
}

/** Where candidates find this company's jobs, and whether they also appear on the global Tenemsa Jobs board. */
function PublicListing() {
  const toast = useToast();
  const [info, setInfo] = useState<{ listed: boolean; slug: string } | null>(null); const [busy, setBusy] = useState(false);
  useEffect(() => { svc.getListing().then(setInfo).catch(() => undefined); }, []);
  if (!info) return null;
  const url = `${window.location.origin}/careers/${info.slug}`;
  const flip = async (listed: boolean) => {
    setBusy(true);
    try { setInfo(await svc.setListing(listed)); toast.success(listed ? "Your open jobs are on the Tenemsa Jobs board." : "Your jobs are off the Tenemsa Jobs board."); }
    catch (x) { toast.error(errorMessage(x, "We couldn't save that.")); } finally { setBusy(false); }
  };
  return (
    <Alert tone="info">
      Your public careers page: <a href={url} target="_blank" rel="noreferrer">{url}</a>. Only jobs with the status Open are shown.
      <label style={{ display: "flex", gap: 8, alignItems: "center", marginTop: 6 }}>
        <input type="checkbox" checked={info.listed} disabled={busy} onChange={e => void flip(e.target.checked)} />
        <span>Also list our open jobs on the <a href="/jobs" target="_blank" rel="noreferrer">Tenemsa Jobs board</a> so more people find them</span>
      </label>
    </Alert>
  );
}

function OpeningForm({ opening, onClose, onDone, onDeleted }: { opening: Opening | null; onClose: () => void; onDone: () => void; onDeleted: () => void }) {
  const toast = useToast(); const confirm = useConfirm();
  const [f, setF] = useState({ title: opening?.title ?? "", department: opening?.department ?? "", location: opening?.location ?? "", employmentType: opening?.employmentType ?? "FULL_TIME", description: opening?.description ?? "", status: opening?.status ?? "OPEN",
    workMode: (opening?.workMode ?? "ONSITE") as string, salaryMin: opening?.salaryMin ? String(opening.salaryMin) : "", salaryMax: opening?.salaryMax ? String(opening.salaryMax) : "", salaryCurrency: opening?.salaryCurrency ?? "INR", salaryPeriod: (opening?.salaryPeriod ?? "YEAR") as string });
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  const save = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (f.title.trim().length < 3) return setErr("Give the job a title.");
    if (f.description.trim().length < 10) return setErr("Describe the role in at least 10 characters.");
    const min = f.salaryMin.trim() === "" ? null : Number(f.salaryMin), max = f.salaryMax.trim() === "" ? null : Number(f.salaryMax);
    if ((min === null) !== (max === null)) return setErr("Enter both the lowest and highest pay, or leave both empty.");
    if (min !== null && max !== null && (!(min > 0) || !(max >= min))) return setErr("The highest pay must be at least the lowest, and both must be above zero.");
    setSaving(true);
    try { const body = { ...f, title: f.title.trim(), description: f.description.trim(), salaryMin: min, salaryMax: max }; if (opening) await svc.updateOpening(opening.id, body); else await svc.createOpening(body); toast.success("Saved."); onDone(); }
    catch (x) { setErr(errorMessage(x, "We couldn't save that opening.")); } finally { setSaving(false); }
  };
  const remove = async () => {
    if (!opening || !(await confirm({ title: "Delete this opening?", message: "Its candidates and their notes are deleted too. Close the opening instead if you want to keep them.", confirmLabel: "Delete", tone: "danger" }))) return;
    try { await svc.deleteOpening(opening.id); toast.success("Deleted."); onDeleted(); } catch (x) { toast.error(errorMessage(x, "We couldn't delete that.")); }
  };
  return (
    <Modal open title={opening ? "Edit opening" : "New opening"} size="lg" onClose={onClose} dismissible={!saving}
      footer={<>{opening && <Button variant="danger" onClick={() => void remove()} disabled={saving}>Delete</Button>}<Button variant="ghost" onClick={onClose} disabled={saving}>Cancel</Button><Button variant="primary" loading={saving} onClick={e => void save(e as unknown as FormEvent)}>Save</Button></>}>
      <form className="rc-form" onSubmit={save} noValidate>
        {err && <Alert tone="error">{err}</Alert>}
        <Field label="Job title" required><Input maxLength={120} value={f.title} onChange={e => setF({ ...f, title: e.target.value })} placeholder="Backend Engineer" /></Field>
        <div className="rc-grid2">
          <Field label="Department"><Input maxLength={80} value={f.department} onChange={e => setF({ ...f, department: e.target.value })} /></Field>
          <Field label="Location"><Input maxLength={80} value={f.location} onChange={e => setF({ ...f, location: e.target.value })} placeholder="Pune or Remote" /></Field>
          <Field label="Type"><Select value={f.employmentType} onChange={e => setF({ ...f, employmentType: e.target.value })}>{TYPES.map(t => <option key={t} value={t}>{label(t)}</option>)}</Select></Field>
          <Field label="Status"><Select value={f.status} onChange={e => setF({ ...f, status: e.target.value as Opening["status"] })}><option value="DRAFT">Draft</option><option value="OPEN">Open</option><option value="CLOSED">Closed</option></Select></Field>
          <Field label="Work mode"><Select value={f.workMode} onChange={e => setF({ ...f, workMode: e.target.value })}><option value="ONSITE">On-site</option><option value="HYBRID">Hybrid</option><option value="REMOTE">Remote</option></Select></Field>
        </div>
        <fieldset className="rc-pay"><legend>Pay (optional, shown to applicants)</legend>
          <div className="rc-grid2">
            <Field label="Lowest"><Input inputMode="numeric" value={f.salaryMin} onChange={e => setF({ ...f, salaryMin: e.target.value.replace(/[^\d]/g, "") })} placeholder="800000" /></Field>
            <Field label="Highest"><Input inputMode="numeric" value={f.salaryMax} onChange={e => setF({ ...f, salaryMax: e.target.value.replace(/[^\d]/g, "") })} placeholder="1200000" /></Field>
            <Field label="Currency"><Select value={f.salaryCurrency} onChange={e => setF({ ...f, salaryCurrency: e.target.value })}>{["INR", "USD", "EUR", "GBP", "AED", "SGD", "AUD", "CAD"].map(c => <option key={c}>{c}</option>)}</Select></Field>
            <Field label="Per"><Select value={f.salaryPeriod} onChange={e => setF({ ...f, salaryPeriod: e.target.value })}><option value="YEAR">Year</option><option value="MONTH">Month</option><option value="HOUR">Hour</option></Select></Field>
          </div>
        </fieldset>
        <Field label="Description" required><Textarea rows={6} maxLength={4000} value={f.description} onChange={e => setF({ ...f, description: e.target.value })} placeholder="What the person will do, and what you're looking for." /></Field>
      </form>
    </Modal>
  );
}

function Pipeline({ opening, onEdit, onChanged }: { opening: Opening; onEdit: () => void; onChanged: () => void }) {
  const [list, setList] = useState<Candidate[]>([]); const [q, setQ] = useState(""); const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [adding, setAdding] = useState(false); const [openId, setOpenId] = useState<number | null>(null);
  const load = useCallback(async () => { setFailed(false); try { setList(await svc.listCandidates(opening.id, q)); } catch { setFailed(true); } finally { setLoading(false); } }, [opening.id, q]);
  useEffect(() => { const t = setTimeout(() => void load(), q ? 250 : 0); return () => clearTimeout(t); }, [load, q]);
  const refresh = () => { void load(); onChanged(); };
  return (
    <Card pad={false}>
      <CardHeader title={opening.title} subtitle={`${label(opening.employmentType)}${opening.location ? ` · ${opening.location}` : ""} · ${label(opening.status)}`}
        actions={<><Button size="sm" variant="ghost" onClick={onEdit}>Edit</Button><Button size="sm" variant="primary" onClick={() => setAdding(true)}>Add candidate</Button></>} />
      <div style={{ padding: "0 20px 14px" }}><Input aria-label="Search candidates" placeholder="Search name or email" style={{ maxWidth: 260 }} value={q} onChange={e => setQ(e.target.value)} /></div>
      {loading ? <div style={{ padding: 20 }}><SkeletonList rows={3} /></div> : failed ? <ErrorState message="Candidates couldn't be loaded." onRetry={() => void load()} />
        : <div className="rc-board">{STAGES.map(s => { const items = list.filter(c => c.stage === s); return (
          <div className="rc-col" key={s}><h4>{label(s)} <span>{items.length}</span></h4>
            {items.map(c => <button key={c.id} className="rc-card" onClick={() => setOpenId(c.id)}><b>{c.name}</b><small>{label(c.origin)} · {rDate(c.appliedAt)}{c.averageScore != null ? ` · ★ ${c.averageScore}` : ""}</small></button>)}
          </div>); })}</div>}
      {adding && <AddCandidate openingId={opening.id} open={opening.status === "OPEN"} onClose={() => setAdding(false)} onDone={() => { setAdding(false); refresh(); }} />}
      {openId != null && <CandidateModal id={openId} onClose={() => { setOpenId(null); refresh(); }} />}
    </Card>
  );
}

function AddCandidate({ openingId, open, onClose, onDone }: { openingId: number; open: boolean; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [f, setF] = useState({ name: "", email: "", phone: "", origin: "CAREERS" }); const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  const save = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (f.name.trim().length < 2) return setErr("Enter the candidate's name.");
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]{2,}$/.test(f.email.trim())) return setErr("Enter a valid email address.");
    setSaving(true);
    try { await svc.addCandidate({ openingId, name: f.name.trim(), email: f.email.trim(), phone: f.phone.trim() || undefined, origin: f.origin }); toast.success("Candidate added."); onDone(); }
    catch (x) { setErr(errorMessage(x, "We couldn't add that candidate.")); } finally { setSaving(false); }
  };
  return (
    <Modal open title="Add candidate" onClose={onClose} dismissible={!saving}
      footer={<><Button variant="ghost" onClick={onClose} disabled={saving}>Cancel</Button><Button variant="primary" loading={saving} disabled={!open} onClick={e => void save(e as unknown as FormEvent)}>Add</Button></>}>
      <form className="rc-form" onSubmit={save} noValidate>
        {!open && <Alert tone="warning">This opening isn't open. Set it to Open before adding candidates.</Alert>}
        {err && <Alert tone="error">{err}</Alert>}
        <Field label="Name" required><Input maxLength={120} value={f.name} onChange={e => setF({ ...f, name: e.target.value })} /></Field>
        <div className="rc-grid2">
          <Field label="Email" required><Input type="email" maxLength={160} value={f.email} onChange={e => setF({ ...f, email: e.target.value })} /></Field>
          <Field label="Phone"><Input maxLength={30} value={f.phone} onChange={e => setF({ ...f, phone: e.target.value })} /></Field>
        </div>
        <Field label="Where from"><Select value={f.origin} onChange={e => setF({ ...f, origin: e.target.value })}>{["CAREERS", "REFERRAL", "LINKEDIN", "AGENCY", "OTHER"].map(o => <option key={o} value={o}>{label(o)}</option>)}</Select></Field>
      </form>
    </Modal>
  );
}

function CandidateModal({ id, onClose }: { id: number; onClose: () => void }) {
  const toast = useToast(); const confirm = useConfirm(); const nav = useNavigate();
  const [c, setC] = useState<CandidateDetail | null>(null); const [failed, setFailed] = useState(false); const [busy, setBusy] = useState(false);
  const [joinRole, setJoinRole] = useState("EMPLOYEE"); const [scheduling, setScheduling] = useState(false); const [ivs, setIvs] = useState<ivc.Interview[]>([]); const [reportId, setReportId] = useState<number | null>(null);
  const loadIvs = useCallback(() => { ivc.listInterviews({ candidateId: id }).then(setIvs).catch(() => setIvs([])); }, [id]);
  useEffect(() => { loadIvs(); }, [loadIvs]);
  const [kind, setKind] = useState("INTERVIEW"); const [score, setScore] = useState(""); const [body, setBody] = useState(""); const [reason, setReason] = useState(""); const [rejecting, setRejecting] = useState(false);
  useEffect(() => { svc.getCandidate(id).then(setC).catch(() => setFailed(true)); }, [id]);
  const run = async (fn: () => Promise<CandidateDetail | void>, ok?: string) => { setBusy(true); try { const r = await fn(); if (r) setC(r); if (ok) toast.success(ok); } catch (x) { toast.error(errorMessage(x, "That didn't work.")); } finally { setBusy(false); } };
  const next = c && STAGES.indexOf(c.stage) < 3 ? STAGES[STAGES.indexOf(c.stage) + 1] : c?.stage === "INTERVIEW" ? "OFFER" : null;
  const remove = async () => { if (c && await confirm({ title: "Delete this candidate?", message: "Their details and notes are removed for good.", confirmLabel: "Delete", tone: "danger" })) { try { await svc.deleteCandidate(id); toast.success("Deleted."); onClose(); } catch (x) { toast.error(errorMessage(x, "We couldn't delete that.")); } } };

  return (
    <Modal open title={c?.name ?? "Candidate"} description={c ? `${c.opening} · ${c.email}${c.phone ? ` · ${c.phone}` : ""}` : undefined} size="lg" onClose={onClose}
      footer={c ? <Button variant="ghost" onClick={() => void remove()}>Delete candidate</Button> : undefined}>
      {failed ? <ErrorState message="This candidate couldn't be loaded." /> : !c ? <SkeletonList rows={3} /> : (
        <div className="rc-form">
          <div className="rc-actions"><Badge tone={c.stage === "HIRED" ? "success" : c.stage === "REJECTED" ? "danger" : "accent"}>{label(c.stage)}</Badge>{c.averageScore != null && <Badge>★ {c.averageScore} average</Badge>}<Badge>{label(c.origin)}</Badge></div>
          {c.rejectReason && <Alert tone="info">Rejected: {c.rejectReason}</Alert>}
          {c.stage !== "HIRED" && c.stage !== "REJECTED" && (
            <div className="rc-actions">
              {next && <Button variant="primary" loading={busy} onClick={() => void run(() => svc.moveStage(id, next))}>Move to {label(next)}</Button>}
              {c.stage === "OFFER" && <Button variant="primary" loading={busy} onClick={() => void run(() => svc.moveStage(id, "HIRED"), "Marked as hired.")}>Mark as hired</Button>}
              {!rejecting ? <Button variant="ghost" onClick={() => setRejecting(true)}>Reject…</Button> : (
                <><Input aria-label="Reason" style={{ maxWidth: 260 }} maxLength={200} placeholder="Reason for rejecting" value={reason} onChange={e => setReason(e.target.value)} /><Button variant="danger" loading={busy} disabled={reason.trim().length < 3} onClick={() => void run(() => svc.moveStage(id, "REJECTED", reason.trim()), "Rejected.")}>Confirm</Button></>)}
            </div>)}
          {c.stage === "REJECTED" && <div className="rc-actions"><Button variant="secondary" loading={busy} onClick={() => void run(() => svc.moveStage(id, "APPLIED"))}>Move back to applied</Button></div>}
          {c.stage === "HIRED" && (
            <div className="rc-actions">
              <Select aria-label="Role for the new employee" style={{ maxWidth: 170 }} value={joinRole} onChange={e => setJoinRole(e.target.value)}><option value="EMPLOYEE">Employee</option><option value="MANAGER">Manager</option><option value="HR">HR</option><option value="INTERN">Intern</option></Select>
              <Button variant="primary" loading={busy} onClick={() => void run(async () => { const r = await svc.inviteHired(id, joinRole); toast.success(r.emailSent ? `Invitation sent to ${r.email}.` : `Invitation created for ${r.email}. The email could not be delivered, so share the link from Invitations.`); }, undefined)}>Invite to join</Button>
              <small style={{ color: "var(--text-3)" }}>They get an email to set a password. Onboarding starts when they accept.</small>
            </div>)}
          {c.stage !== "HIRED" && <AgentPanel candidateId={id} closed={false} onApplied={() => { svc.getCandidate(id).then(setC).catch(() => undefined); }} />}
          <h4 style={{ margin: "6px 0 0", fontSize: 13, color: "var(--text-2)" }}>Interviews</h4>
          {c.stage !== "HIRED" && c.stage !== "REJECTED" && <div className="rc-actions"><Button variant="secondary" onClick={() => setScheduling(true)}>Schedule interview</Button></div>}
          {ivs.length === 0 && <small style={{ color: "var(--text-3)" }}>No interviews yet.</small>}
          {ivs.map(i => <div className="rc-note" key={i.id}><header><b>{i.round}</b><Badge tone={i.status === "SCHEDULED" ? "accent" : i.status === "COMPLETED" ? "success" : "neutral"}>{i.status === "NO_SHOW" ? "No-show" : label(i.status)}</Badge><span>{ivc.when(i.startsAt)}</span></header><p>{ivc.modeLabel(i.mode)} · {i.panel.map(p => p.name).join(", ")} · {i.feedbackCount}/{i.panel.length} scorecards{i.meetingUrl && i.status === "SCHEDULED" ? <> · <a href={i.meetingUrl} target="_blank" rel="noreferrer noopener">Join link</a></> : null} · <button type="button" className="link" onClick={() => setReportId(i.id)}>Report</button></p></div>)}
          <h4 style={{ margin: "6px 0 0", fontSize: 13, color: "var(--text-2)" }}>CV</h4>
          <div className="rc-actions">
            {c.cv ? <><Button variant="secondary" onClick={() => void svc.downloadCv(id, c.cv!.fileName).catch(x => toast.error(errorMessage(x, "We couldn't download the CV.")))}>Download {c.cv.fileName} ({svc.fileSize(c.cv.sizeBytes)})</Button>
              <Button variant="ghost" loading={busy} onClick={() => void run(() => svc.deleteCv(id), "CV removed.")}>Remove</Button></> : <small style={{ color: "var(--text-3)" }}>No CV yet.</small>}
            <label className="tn-btn tn-btn-ghost tn-btn-sm" style={{ cursor: "pointer" }}>{c.cv ? "Replace CV" : "Upload CV"}
              <input type="file" hidden accept=".pdf,.doc,.docx" onChange={e => { const f = e.target.files?.[0]; e.target.value = ""; if (f) void run(() => svc.uploadCv(id, f), "CV saved."); }} /></label>
          </div>
          <h4 style={{ margin: "6px 0 0", fontSize: 13, color: "var(--text-2)" }}>Notes and interview feedback</h4>
          {c.history.length === 0 && <small style={{ color: "var(--text-3)" }}>Nothing yet.</small>}
          {c.history.map(n => <div className="rc-note" key={n.id}><header><b>{n.author}</b>{n.kind === "INTERVIEW" ? <Badge tone="accent">Interview{n.score ? ` · ${n.score}/5` : ""}</Badge> : <Badge>Note</Badge>}<span>{rDate(n.at)}</span></header><p>{n.body}</p></div>)}
          <form className="rc-form" noValidate onSubmit={e => { e.preventDefault(); if (body.trim().length < 2) return; void run(async () => { const r = await svc.addNote(id, { kind, score: kind === "INTERVIEW" && score ? Number(score) : undefined, body: body.trim() }); setBody(""); setScore(""); return r; }, "Saved."); }}>
            <div className="rc-grid2">
              <Field label="Type"><Select value={kind} onChange={e => setKind(e.target.value)}><option value="INTERVIEW">Interview feedback</option><option value="NOTE">Note</option></Select></Field>
              {kind === "INTERVIEW" && <Field label="Score"><Select value={score} onChange={e => setScore(e.target.value)}><option value="">No score</option>{[1, 2, 3, 4, 5].map(n => <option key={n} value={n}>{n} / 5</option>)}</Select></Field>}
            </div>
            <Textarea rows={3} maxLength={1500} aria-label="Note" placeholder="What did you see? Be specific." value={body} onChange={e => setBody(e.target.value)} />
            <div><Button type="submit" variant="secondary" loading={busy} disabled={body.trim().length < 2}>Save</Button></div>
          </form>
        </div>)}
      {scheduling && c && <ScheduleModal candidateId={id} candidateName={c.name} onClose={() => setScheduling(false)} onDone={() => { setScheduling(false); loadIvs(); svc.getCandidate(id).then(setC).catch(() => undefined); }} />}
      {reportId != null && <ReportModal interviewId={reportId} onClose={() => setReportId(null)} />}
    </Modal>
  );
}

export type { Stage };
