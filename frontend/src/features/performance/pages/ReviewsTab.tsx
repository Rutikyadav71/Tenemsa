/**
 * Performance reviews tab. Everyone writes a self-review for the open cycle and sees their manager's review once it is shared; managers write reviews
 * for people who report to them. Users with company:manage also see all reviews, can write for people without a manager, and create, open and close review cycles.
 */
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Alert, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, SkeletonList, Textarea, useConfirm, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import { can } from "../../../shared/lib/roles";
import * as svc from "../services/performanceService";
import { pDate, type Cycle, type Review } from "../services/performanceService";

function Rating({ value, onChange, disabled, label }: { value: number | null; onChange: (n: number) => void; disabled?: boolean; label: string }) {
  return <div className="pf-stars" role="group" aria-label={label}>{[1, 2, 3, 4, 5].map(n => <button type="button" key={n} aria-pressed={value === n} aria-label={`${n} out of 5`} disabled={disabled} onClick={() => onChange(n)}>{n}</button>)}</div>;
}

/** One side of a review: read-only once submitted, a form until then. */
function Side({ title, rating, text, submitted, editable, onSave }: { title: string; rating: number | null; text: string | null; submitted: boolean; editable: boolean; onSave: (r: { rating: number | null; text: string; submit: boolean }) => Promise<void> }) {
  const [r, setR] = useState<number | null>(rating); const [t, setT] = useState(text ?? ""); const [busy, setBusy] = useState(false); const [err, setErr] = useState("");
  useEffect(() => { setR(rating); setT(text ?? ""); }, [rating, text]);
  const go = async (submit: boolean) => {
    setErr("");
    if (submit && (r == null || t.trim().length < 10)) return setErr("Choose a rating and write at least 10 characters.");
    setBusy(true); try { await onSave({ rating: r, text: t, submit }); } catch (x) { setErr(errorMessage(x, "We couldn't save that.")); } finally { setBusy(false); }
  };
  if (!editable || submitted) return <div className="pf-box"><h4>{title}</h4>{rating != null ? <Badge tone="accent">{rating} / 5</Badge> : <small style={{ color: "var(--text-3)" }}>Not written yet.</small>}{text && <p>{text}</p>}</div>;
  return (
    <div className="pf-box"><h4>{title}</h4>
      {err && <Alert tone="error">{err}</Alert>}
      <Field label="Rating"><Rating label={`${title} rating`} value={r} onChange={setR} /></Field>
      <Field label="Your words"><Textarea rows={5} maxLength={2000} value={t} onChange={e => setT(e.target.value)} placeholder="What went well, what to improve, examples…" /></Field>
      <div className="pf-sub"><Button variant="secondary" size="sm" disabled={busy} onClick={() => void go(false)}>Save draft</Button><Button variant="primary" size="sm" loading={busy} onClick={() => void go(true)}>Submit</Button></div>
    </div>
  );
}

export default function ReviewsTab() {
  const admin = can("company:manage");
  const [mine, setMine] = useState<Review[]>([]); const [team, setTeam] = useState<Review[]>([]); const [cycles, setCycles] = useState<Cycle[]>([]);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [cycleFilter, setCycleFilter] = useState("");
  const toast = useToast();

  const load = useCallback(async () => {
    setFailed(false);
    try {
      const [m, c] = await Promise.all([svc.myReviews(), svc.listCycles()]); setMine(m); setCycles(c);
      const open = c.find(x => x.status === "OPEN");
      setTeam(await svc.teamReviews(cycleFilter ? Number(cycleFilter) : admin ? open?.id : undefined));
    } catch { setFailed(true); } finally { setLoading(false); }
  }, [admin, cycleFilter]);
  useEffect(() => { void load(); }, [load]);

  const share = async (id: number) => { try { await svc.shareReview(id); toast.success("Shared. They can now read it."); void load(); } catch (x) { toast.error(errorMessage(x, "We couldn't share that review.")); } };

  if (loading) return <Card><SkeletonList rows={4} /></Card>;
  if (failed) return <Card pad={false}><ErrorState message="Reviews couldn't be loaded." onRetry={() => { setLoading(true); void load(); }} /></Card>;
  return (
    <div style={{ display: "grid", gap: 16 }}>
      {admin && <Cycles cycles={cycles} onChange={() => void load()} />}
      <Card pad={false}>
        <CardHeader title="My reviews" subtitle="Write your self-review. Your manager's review appears here once they share it." />
        {mine.length === 0 ? <EmptyState title="No review in progress" text="When your company opens a review cycle, it appears here." />
          : mine.map(r => (
            <div key={r.id} style={{ padding: 20, display: "grid", gap: 12, borderTop: "1px solid var(--hairline)" }}>
              <div className="pf-sub"><b>{r.cycleName}</b><Badge tone={r.cycleStatus === "OPEN" ? "success" : "neutral"}>{r.cycleStatus === "OPEN" ? `Open · due ${pDate(r.dueDate)}` : "Closed"}</Badge>{r.manager && <span style={{ fontSize: 12.5, color: "var(--text-3)" }}>Manager: {r.manager}</span>}</div>
              <Side title="Your self-review" rating={r.selfRating} text={r.selfText} submitted={r.selfSubmitted} editable={r.cycleStatus === "OPEN"} onSave={async x => { await svc.saveSelf(r.id, { rating: x.rating, text: x.text, submit: x.submit }); toast.success(x.submit ? "Submitted." : "Draft saved."); void load(); }} />
              {r.shared ? <div className="pf-box"><h4>From your manager</h4><Badge tone="accent">{r.managerRating} / 5</Badge><p>{r.managerText}</p></div>
                : r.selfSubmitted && <small style={{ color: "var(--text-3)" }}>Your manager hasn't shared their review yet.</small>}
            </div>))}
      </Card>
      <Card pad={false}>
        <CardHeader title={admin ? "All reviews" : "Reviews I write"} subtitle={admin ? "Pick a cycle. Admins can write for anyone without a manager." : "People who report to you."}
          actions={cycles.length > 0 ? <select className="tn-select" aria-label="Cycle" value={cycleFilter} onChange={e => setCycleFilter(e.target.value)}><option value="">{admin ? "Open cycle" : "All cycles"}</option>{cycles.map(c => <option key={c.id} value={c.id}>{c.name}</option>)}</select> : undefined} />
        {team.length === 0 ? <EmptyState title="Nothing to review" text={admin ? "Open a cycle to create reviews." : "No one reports to you in an open cycle."} />
          : team.map(r => (
            <div key={r.id} style={{ padding: 20, display: "grid", gap: 12, borderTop: "1px solid var(--hairline)" }}>
              <div className="pf-sub"><b>{r.person}</b><span style={{ fontSize: 12.5, color: "var(--text-3)" }}>{r.cycleName}</span><Badge tone={r.selfSubmitted ? "success" : "warning"}>{r.selfSubmitted ? "Self-review in" : "Waiting for self-review"}</Badge>{r.shared && <Badge tone="accent">Shared</Badge>}</div>
              <div className="pf-two" style={{ gridTemplateColumns: "repeat(auto-fit,minmax(260px,1fr))" }}>
                <div className="pf-box"><h4>Their self-review</h4>{r.selfRating != null ? <Badge tone="accent">{r.selfRating} / 5</Badge> : <small style={{ color: "var(--text-3)" }}>Not written yet.</small>}{r.selfText && <p>{r.selfText}</p>}</div>
                <Side title="Manager review" rating={r.managerRating} text={r.managerText} submitted={r.shared || (r.managerSubmitted && r.cycleStatus !== "OPEN")} editable={r.cycleStatus === "OPEN" && !r.shared}
                  onSave={async x => { await svc.saveManager(r.id, { rating: x.rating, text: x.text, submit: x.submit }); toast.success(x.submit ? "Submitted." : "Draft saved."); void load(); }} />
              </div>
              {r.managerSubmitted && !r.shared && r.cycleStatus === "OPEN" && <div><Button size="sm" variant="primary" onClick={() => void share(r.id)}>Share with {r.person}</Button></div>}
            </div>))}
      </Card>
    </div>
  );
}

function Cycles({ cycles, onChange }: { cycles: Cycle[]; onChange: () => void }) {
  const toast = useToast(); const confirm = useConfirm();
  const [f, setF] = useState({ name: "", startDate: "", endDate: "" }); const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  const create = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (f.name.trim().length < 3) return setErr("Name the cycle, for example “H2 2026 review”.");
    if (!f.startDate || !f.endDate) return setErr("Choose the start and end dates.");
    setSaving(true);
    try { await svc.createCycle({ name: f.name.trim(), startDate: f.startDate, endDate: f.endDate }); toast.success("Cycle created as a draft."); setF({ name: "", startDate: "", endDate: "" }); onChange(); }
    catch (x) { setErr(errorMessage(x, "We couldn't create that cycle.")); } finally { setSaving(false); }
  };
  const act = async (c: Cycle, what: "open" | "close") => {
    const ok = await confirm({ title: what === "open" ? `Open ${c.name}?` : `Close ${c.name}?`, message: what === "open" ? "Everyone active gets a review and a notification." : "Nobody can edit reviews in this cycle afterwards.", confirmLabel: what === "open" ? "Open" : "Close" });
    if (!ok) return;
    try { await (what === "open" ? svc.openCycle(c.id) : svc.closeCycle(c.id)); toast.success(what === "open" ? "Cycle opened." : "Cycle closed."); onChange(); } catch (x) { toast.error(errorMessage(x, "That didn't work.")); }
  };
  return (
    <Card pad={false}>
      <CardHeader title="Review cycles" subtitle="Create a cycle, open it for everyone, close it when done." />
      {cycles.map(c => (
        <div className="pf-row" key={c.id}>
          <div className="pf-main"><b>{c.name}</b><small>{pDate(c.startDate)} to {pDate(c.endDate)} · {c.selfDone}/{c.reviews} self-reviews · {c.managerDone}/{c.reviews} manager reviews · {c.shared} shared</small></div>
          <Badge tone={c.status === "OPEN" ? "success" : c.status === "DRAFT" ? "warning" : "neutral"}>{c.status === "OPEN" ? "Open" : c.status === "DRAFT" ? "Draft" : "Closed"}</Badge>
          {c.status === "DRAFT" && <Button size="sm" variant="primary" onClick={() => void act(c, "open")}>Open</Button>}
          {c.status === "OPEN" && <Button size="sm" variant="secondary" onClick={() => void act(c, "close")}>Close</Button>}
        </div>))}
      <form className="pf-form" onSubmit={create} noValidate style={{ borderTop: cycles.length ? "1px solid var(--hairline)" : undefined }}>
        {err && <Alert tone="error">{err}</Alert>}
        <div className="tn-form-grid" style={{ gridTemplateColumns: "repeat(auto-fit,minmax(180px,1fr))" }}>
          <Field label="Name"><Input value={f.name} maxLength={80} onChange={e => setF({ ...f, name: e.target.value })} placeholder="H2 2026 review" /></Field>
          <Field label="Starts"><Input type="date" value={f.startDate} onChange={e => setF({ ...f, startDate: e.target.value })} /></Field>
          <Field label="Reviews due"><Input type="date" min={f.startDate} value={f.endDate} onChange={e => setF({ ...f, endDate: e.target.value })} /></Field>
        </div>
        <div><Button type="submit" variant="secondary" loading={saving}>Create cycle</Button></div>
      </form>
    </Card>
  );
}
