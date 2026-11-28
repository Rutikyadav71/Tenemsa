/**
 * Goals tab: goals for a period (such as 2026-Q4) viewed as My goals, My team or Everyone. Each goal has measurable key results and its progress follows them;
 * owners post check-ins, and a goal is either company-visible or private. Edit and check-in rights are decided per goal by the server.
 */
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { LuPlus, LuTrash2 } from "react-icons/lu";
import { Alert, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, Modal, Select, SkeletonList, Textarea, useConfirm, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import * as svc from "../services/performanceService";
import { STATUS_LABEL, STATUS_TONE, currentPeriod, pDate, type Goal, type GoalStatus } from "../services/performanceService";

const num = (s: string) => (s.trim() === "" ? NaN : Number(s));

export default function GoalsTab() {
  const [scope, setScope] = useState("mine"); const [period, setPeriod] = useState(currentPeriod());
  const [list, setList] = useState<Goal[]>([]); const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [creating, setCreating] = useState(false); const [openId, setOpenId] = useState<number | null>(null);

  const load = useCallback(async () => { setFailed(false); setLoading(true); try { setList(await svc.listGoals(scope, period)); } catch { setFailed(true); } finally { setLoading(false); } }, [scope, period]);
  useEffect(() => { void load(); }, [load]);

  return (
    <>
      <Card pad={false}>
        <CardHeader title="Goals" subtitle="Each goal has measurable key results. Progress follows them automatically."
          actions={<div className="pf-sub">
            <Select aria-label="Whose goals" style={{ width: 150 }} value={scope} onChange={e => setScope(e.target.value)}><option value="mine">My goals</option><option value="team">My team</option><option value="company">Everyone</option></Select>
            <Input aria-label="Period" style={{ width: 110 }} value={period} onChange={e => setPeriod(e.target.value.toUpperCase())} placeholder="2026-Q4" />
            <Button variant="primary" size="sm" icon={<LuPlus size={15} />} onClick={() => setCreating(true)}>New goal</Button>
          </div>} />
        {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message="Goals couldn't be loaded." onRetry={() => void load()} />
          : list.length === 0 ? <EmptyState title="No goals here yet" text={scope === "mine" ? "Create a goal with key results you can measure, such as signups or tickets closed." : "Nothing to show for this period."} />
          : list.map(g => (
            <button className="pf-row pf-goal" key={g.id} onClick={() => setOpenId(g.id)}>
              <div className="pf-main"><b>{g.title}</b><small>{scope !== "mine" ? `${g.ownerName} · ` : ""}{g.period}{g.dueDate ? ` · due ${pDate(g.dueDate)}` : ""}{g.parentTitle ? ` · supports “${g.parentTitle}”` : ""}</small>
                <div className={`pf-bar ${g.status}`} role="progressbar" aria-valuenow={g.progress} aria-valuemin={0} aria-valuemax={100} aria-label={`${g.title} progress`}><i style={{ width: `${g.progress}%` }} /></div></div>
              <Badge tone={STATUS_TONE[g.status]}>{g.progress}% · {STATUS_LABEL[g.status]}</Badge>
            </button>))}
      </Card>
      {creating && <NewGoal onClose={() => setCreating(false)} onDone={() => { setCreating(false); void load(); }} />}
      {openId != null && <GoalDetail id={openId} onClose={() => { setOpenId(null); void load(); }} />}
    </>
  );
}

function NewGoal({ onClose, onDone }: { onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [f, setF] = useState({ title: "", description: "", period: currentPeriod(), dueDate: "", visibility: "COMPANY", parent: "" });
  const [krs, setKrs] = useState([{ title: "", start: "0", target: "100", unit: "" }]);
  const [parents, setParents] = useState<Goal[]>([]);
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  useEffect(() => { svc.listGoals("company", f.period).then(setParents).catch(() => undefined); }, [f.period]);

  const submit = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (f.title.trim().length < 3) return setErr("Give the goal a title (at least 3 characters).");
    const used = krs.filter(k => k.title.trim());
    for (const k of used) { const a = num(k.start), b = num(k.target); if (Number.isNaN(a) || Number.isNaN(b)) return setErr("Key result numbers must be numbers."); if (a === b) return setErr("A key result's start and target must differ."); }
    setSaving(true);
    try {
      await svc.createGoal({ title: f.title.trim(), description: f.description.trim() || undefined, periodLabel: f.period, dueDate: f.dueDate || undefined, visibility: f.visibility, parentGoalId: f.parent ? Number(f.parent) : null,
        keyResults: used.map(k => ({ title: k.title.trim(), startValue: Number(k.start), targetValue: Number(k.target), unit: k.unit.trim() || undefined })) });
      toast.success("Goal created."); onDone();
    } catch (x) { setErr(errorMessage(x, "We couldn't create that goal.")); } finally { setSaving(false); }
  };

  return (
    <Modal open title="New goal" size="lg" onClose={onClose} dismissible={!saving}
      footer={<><Button variant="ghost" onClick={onClose} disabled={saving}>Cancel</Button><Button variant="primary" loading={saving} onClick={e => void submit(e as unknown as FormEvent)}>Create goal</Button></>}>
      <form className="pf-form" style={{ padding: 0 }} onSubmit={submit} noValidate>
        {err && <Alert tone="error">{err}</Alert>}
        <Field label="Goal" required><Input value={f.title} maxLength={160} onChange={e => setF({ ...f, title: e.target.value })} placeholder="e.g. Make onboarding faster for new customers" /></Field>
        <Field label="Why it matters"><Textarea rows={2} maxLength={1000} value={f.description} onChange={e => setF({ ...f, description: e.target.value })} /></Field>
        <div className="tn-form-grid">
          <Field label="Period" hint="2026-Q4, 2026-H1 or 2026-FY"><Input value={f.period} onChange={e => setF({ ...f, period: e.target.value.toUpperCase() })} /></Field>
          <Field label="Due date"><Input type="date" value={f.dueDate} onChange={e => setF({ ...f, dueDate: e.target.value })} /></Field>
        </div>
        <div className="tn-form-grid">
          <Field label="Who can see it"><Select value={f.visibility} onChange={e => setF({ ...f, visibility: e.target.value })}><option value="COMPANY">Everyone in the company</option><option value="PRIVATE">Me, my manager and admins</option></Select></Field>
          <Field label="Supports another goal"><Select value={f.parent} onChange={e => setF({ ...f, parent: e.target.value })}><option value="">None</option>{parents.map(p => <option key={p.id} value={p.id}>{p.title} ({p.ownerName})</option>)}</Select></Field>
        </div>
        <div style={{ display: "grid", gap: 8 }}>
          <b style={{ fontSize: 13 }}>Key results</b>
          {krs.map((k, i) => (
            <div key={i} style={{ display: "grid", gridTemplateColumns: "minmax(0,2fr) 80px 80px 90px auto", gap: 8, alignItems: "center" }}>
              <Input aria-label={`Key result ${i + 1}`} value={k.title} maxLength={160} onChange={e => setKrs(a => a.map((x, j) => j === i ? { ...x, title: e.target.value } : x))} placeholder="What will you measure?" />
              <Input aria-label="Start" inputMode="decimal" value={k.start} onChange={e => setKrs(a => a.map((x, j) => j === i ? { ...x, start: e.target.value } : x))} />
              <Input aria-label="Target" inputMode="decimal" value={k.target} onChange={e => setKrs(a => a.map((x, j) => j === i ? { ...x, target: e.target.value } : x))} />
              <Input aria-label="Unit" value={k.unit} maxLength={20} onChange={e => setKrs(a => a.map((x, j) => j === i ? { ...x, unit: e.target.value } : x))} placeholder="unit" />
              <Button type="button" size="sm" variant="ghost" aria-label="Remove key result" onClick={() => setKrs(a => a.filter((_, j) => j !== i))}><LuTrash2 size={15} /></Button>
            </div>))}
          <div><Button type="button" size="sm" variant="secondary" disabled={krs.length >= 8} onClick={() => setKrs(a => [...a, { title: "", start: "0", target: "100", unit: "" }])}>Add key result</Button></div>
          <small style={{ color: "var(--text-3)" }}>Columns: what, start value, target value, unit. Without key results you set the progress yourself.</small>
        </div>
      </form>
    </Modal>
  );
}

function GoalDetail({ id, onClose }: { id: number; onClose: () => void }) {
  const toast = useToast(); const confirm = useConfirm();
  const [g, setG] = useState<Goal | null>(null); const [failed, setFailed] = useState(false);
  const [vals, setVals] = useState<Record<number, string>>({});
  const [ci, setCi] = useState({ status: "", progress: "", note: "" }); const [busy, setBusy] = useState(false); const [err, setErr] = useState("");
  const [nk, setNk] = useState({ title: "", start: "0", target: "100", unit: "" });

  const apply = useCallback((x: Goal) => { setG(x); setVals(Object.fromEntries(x.keyResults.map(k => [k.id, String(k.current)]))); setCi(c => ({ ...c, status: x.status, progress: String(x.progress) })); }, []);
  useEffect(() => { svc.getGoal(id).then(apply).catch(() => setFailed(true)); }, [id, apply]);

  const run = async (fn: () => Promise<Goal | void>, ok?: string) => {
    setBusy(true); setErr("");
    try { const r = await fn(); if (r) apply(r); if (ok) toast.success(ok); } catch (x) { setErr(errorMessage(x, "That didn't work.")); } finally { setBusy(false); }
  };
  const remove = async () => {
    if (!g || !(await confirm({ title: "Delete this goal?", message: "Its key results and check-ins are deleted too.", confirmLabel: "Delete", tone: "danger" }))) return;
    try { await svc.deleteGoal(g.id); toast.success("Goal deleted."); onClose(); } catch (x) { toast.error(errorMessage(x, "We couldn't delete that goal.")); }
  };

  return (
    <Modal open title={g?.title ?? "Goal"} description={g ? `${g.ownerName} · ${g.period}${g.dueDate ? ` · due ${pDate(g.dueDate)}` : ""}` : undefined} size="lg" onClose={onClose}>
      {failed ? <ErrorState message="This goal couldn't be loaded." /> : !g ? <SkeletonList rows={4} /> : (
        <div style={{ display: "grid", gap: 16 }}>
          {err && <Alert tone="error">{err}</Alert>}
          {g.description && <p style={{ margin: 0, fontSize: 14, color: "var(--text-2)" }}>{g.description}</p>}
          <div className={`pf-bar ${g.status}`} role="progressbar" aria-valuenow={g.progress} aria-valuemin={0} aria-valuemax={100} aria-label="Progress"><i style={{ width: `${g.progress}%` }} /></div>
          <div className="pf-sub"><Badge tone={STATUS_TONE[g.status]}>{g.progress}% · {STATUS_LABEL[g.status]}</Badge>{g.visibility === "PRIVATE" && <Badge>Private</Badge>}{g.parentTitle && <span style={{ fontSize: 12.5, color: "var(--text-3)" }}>Supports “{g.parentTitle}”</span>}</div>

          <div className="pf-box"><h4>Key results</h4>
            {g.keyResults.length === 0 && <small style={{ color: "var(--text-3)" }}>No key results. Progress is set with a check-in.</small>}
            {g.keyResults.map(k => (
              <div className="pf-kr" key={k.id}>
                <div><b style={{ fontSize: 13.5 }}>{k.title}</b><div style={{ fontSize: 12, color: "var(--text-3)" }}>{k.start} → {k.target}{k.unit ? ` ${k.unit}` : ""} · {k.percent}%</div></div>
                <Input aria-label={`Current value for ${k.title}`} inputMode="decimal" disabled={!g.canCheckin} value={vals[k.id] ?? ""} onChange={e => setVals({ ...vals, [k.id]: e.target.value })} />
                <div className="pf-sub">
                  {g.canCheckin && <Button size="sm" variant="secondary" disabled={busy || Number.isNaN(num(vals[k.id] ?? ""))} onClick={() => void run(() => svc.setKeyResult(k.id, Number(vals[k.id])), "Updated.")}>Save</Button>}
                  {g.canEdit && <Button size="sm" variant="ghost" aria-label={`Remove ${k.title}`} disabled={busy} onClick={() => void run(() => svc.deleteKeyResult(k.id))}><LuTrash2 size={15} /></Button>}
                </div>
              </div>))}
            {g.canEdit && g.keyResults.length < 8 && (
              <div style={{ display: "grid", gridTemplateColumns: "minmax(0,2fr) 70px 70px 80px auto", gap: 8, marginTop: 6 }}>
                <Input aria-label="New key result" placeholder="Add a key result" value={nk.title} maxLength={160} onChange={e => setNk({ ...nk, title: e.target.value })} />
                <Input aria-label="Start" inputMode="decimal" value={nk.start} onChange={e => setNk({ ...nk, start: e.target.value })} />
                <Input aria-label="Target" inputMode="decimal" value={nk.target} onChange={e => setNk({ ...nk, target: e.target.value })} />
                <Input aria-label="Unit" placeholder="unit" value={nk.unit} maxLength={20} onChange={e => setNk({ ...nk, unit: e.target.value })} />
                <Button size="sm" variant="secondary" disabled={busy || nk.title.trim().length < 3 || Number.isNaN(num(nk.start)) || Number.isNaN(num(nk.target))}
                  onClick={() => void run(async () => { const r = await svc.addKeyResult(g.id, { title: nk.title.trim(), startValue: Number(nk.start), targetValue: Number(nk.target), unit: nk.unit.trim() || undefined }); setNk({ title: "", start: "0", target: "100", unit: "" }); return r; })}>Add</Button>
              </div>)}
          </div>

          {g.canCheckin && (
            <div className="pf-box"><h4>Check in</h4>
              <div className="tn-form-grid">
                <Field label="Status"><Select value={ci.status} onChange={e => setCi({ ...ci, status: e.target.value })}>{(Object.keys(STATUS_LABEL) as GoalStatus[]).map(s => <option key={s} value={s}>{STATUS_LABEL[s]}</option>)}</Select></Field>
                {g.keyResults.length === 0 && <Field label="Progress %"><Input inputMode="numeric" value={ci.progress} onChange={e => setCi({ ...ci, progress: e.target.value.replace(/\D/g, "") })} /></Field>}
              </div>
              <Field label="Update"><Textarea rows={2} maxLength={500} value={ci.note} onChange={e => setCi({ ...ci, note: e.target.value })} placeholder="What changed? Any blockers?" /></Field>
              <div><Button variant="primary" size="sm" loading={busy} onClick={() => void run(async () => { const r = await svc.checkin(g.id, { status: ci.status, progress: g.keyResults.length ? undefined : Number(ci.progress || 0), note: ci.note.trim() || undefined }); setCi(c => ({ ...c, note: "" })); return r; }, "Check-in saved.")}>Save check-in</Button></div>
            </div>)}

          {(g.checkins?.length ?? 0) > 0 && <div className="pf-box"><h4>History</h4>{g.checkins!.map(c => <div key={c.id} style={{ fontSize: 13 }}><b>{c.author}</b> · {STATUS_LABEL[c.status]} · {c.progress}% · <span style={{ color: "var(--text-3)" }}>{pDate(c.at)}</span>{c.note && <div style={{ color: "var(--text-2)" }}>{c.note}</div>}</div>)}</div>}
          {g.canEdit && <div><Button variant="ghost" size="sm" onClick={() => void remove()}>Delete goal</Button></div>}
        </div>)}
    </Modal>
  );
}
