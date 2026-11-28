import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Alert, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, Modal, PageHeader, Select, SkeletonList, Tabs, useConfirm, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import * as svc from "../services/payrollService";
import { inr, periodLabel, type PayrollSettings, type RunDetail, type RunSummary, type StructureRow } from "../services/payrollService";
import "./payroll.css";

type Tab = "runs" | "salaries" | "rules";

/** Monthly payroll for Indian companies. Company managers only. */
export default function PayrollPage() {
  const [tab, setTab] = useState<Tab>("runs");
  return (
    <div className="pr-page">
      <PageHeader title="Payroll" subtitle="Set salaries, run each month, and publish payslips. Built on Indian PF, ESI, professional tax and income-tax (TDS) rules." />
      <Alert tone="info">The rates here are the standard Indian ones as of late 2026 and can be changed under Rules. Statutory figures change, so have your accountant or CA confirm them before you pay anyone.</Alert>
      <Tabs label="Payroll" value={tab} onChange={setTab} tabs={[{ id: "runs", label: "Monthly runs" }, { id: "salaries", label: "Salaries" }, { id: "rules", label: "Rules" }]} />
      {tab === "runs" ? <Runs /> : tab === "salaries" ? <Salaries /> : <Rules />}
    </div>
  );
}

function Runs() {
  const toast = useToast();
  const [runs, setRuns] = useState<RunSummary[]>([]); const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [creating, setCreating] = useState(false); const [openId, setOpenId] = useState<number | null>(null); const [period, setPeriod] = useState(new Date().toISOString().slice(0, 7)); const [busy, setBusy] = useState(false);
  const load = useCallback(async () => { setFailed(false); try { setRuns(await svc.listRuns()); } catch { setFailed(true); } finally { setLoading(false); } }, []);
  useEffect(() => { void load(); }, [load]);
  const create = async (e: FormEvent) => {
    e.preventDefault(); setBusy(true);
    try { const r = await svc.createRun(period); toast.success("Draft payroll prepared."); setCreating(false); await load(); setOpenId(r.id); } catch (x) { toast.error(errorMessage(x, "We couldn't prepare that payroll.")); } finally { setBusy(false); }
  };
  return (
    <Card pad={false}>
      <CardHeader title="Monthly runs" subtitle="A draft can be adjusted. Finalising publishes payslips to employees." actions={<Button variant="primary" onClick={() => setCreating(true)}>New run</Button>} />
      {loading ? <div style={{ padding: 20 }}><SkeletonList rows={3} /></div> : failed ? <ErrorState message="Payroll runs couldn't be loaded." onRetry={() => void load()} />
        : runs.length === 0 ? <EmptyState title="No payroll yet" text="Set up salaries first, then prepare your first month." />
        : runs.map(r => <button key={r.id} className="pr-row" onClick={() => setOpenId(r.id)}>
          <div className="pr-main"><b>{periodLabel(r.period)}</b><small>{r.people} people · net {inr(r.netPay)} · company cost {inr(r.employerCost)}</small></div>
          <div className="pr-side"><Badge tone={r.status === "FINALISED" ? "success" : "warning"}>{r.status === "FINALISED" ? "Finalised" : "Draft"}</Badge></div></button>)}
      {creating && (
        <Modal open title="Prepare payroll" description="Pay is worked out from each salary structure, unpaid leave and joining dates." onClose={() => setCreating(false)} dismissible={!busy}
          footer={<><Button variant="ghost" onClick={() => setCreating(false)} disabled={busy}>Cancel</Button><Button variant="primary" loading={busy} onClick={e => void create(e as unknown as FormEvent)}>Prepare</Button></>}>
          <Field label="Month"><Input type="month" value={period} onChange={e => setPeriod(e.target.value)} /></Field>
        </Modal>)}
      {openId != null && <RunModal id={openId} onClose={() => { setOpenId(null); void load(); }} />}
    </Card>
  );
}

function RunModal({ id, onClose }: { id: number; onClose: () => void }) {
  const toast = useToast(); const confirm = useConfirm();
  const [r, setR] = useState<RunDetail | null>(null); const [failed, setFailed] = useState(false); const [busy, setBusy] = useState(false);
  useEffect(() => { svc.getRun(id).then(setR).catch(() => setFailed(true)); }, [id]);
  const run = async (fn: () => Promise<RunDetail | void>, ok?: string) => { setBusy(true); try { const x = await fn(); if (x) setR(x); if (ok) toast.success(ok); } catch (e) { toast.error(errorMessage(e, "That didn't work.")); } finally { setBusy(false); } };
  const finalise = async () => { if (r && await confirm({ title: `Finalise ${periodLabel(r.period)}?`, message: "Employees will be notified and can see their payslip. A finalised payroll can't be changed or deleted.", confirmLabel: "Finalise" })) void run(() => svc.finalise(id), "Payroll finalised."); };
  const remove = async () => { if (await confirm({ title: "Delete this draft?", message: "You can prepare it again afterwards.", confirmLabel: "Delete", tone: "danger" })) { try { await svc.deleteRun(id); toast.success("Draft deleted."); onClose(); } catch (e) { toast.error(errorMessage(e, "We couldn't delete that.")); } } };
  const draft = r?.status === "DRAFT";
  return (
    <Modal open title={r ? `Payroll · ${periodLabel(r.period)}` : "Payroll"} size="lg" onClose={onClose}
      footer={r ? <>{draft && <Button variant="danger" onClick={() => void remove()}>Delete draft</Button>}<Button variant="secondary" onClick={() => void svc.downloadRegister(id, r.period).catch(e => toast.error(errorMessage(e, "The download failed.")))}>Download register (CSV)</Button>{draft && <Button variant="primary" loading={busy} onClick={() => void finalise()}>Finalise</Button>}</> : undefined}>
      {failed ? <ErrorState message="This payroll couldn't be loaded." /> : !r ? <SkeletonList rows={4} /> : (
        <div className="pr-form">
          <div className="pr-stats">
            <div className="pr-stat"><b>{inr(r.gross)}</b><span>Gross pay</span></div><div className="pr-stat"><b>{inr(r.netPay)}</b><span>Net pay</span></div>
            <div className="pr-stat"><b>{inr(r.totals.pfEmployee + r.totals.pfEmployer)}</b><span>PF to deposit</span></div><div className="pr-stat"><b>{inr(r.totals.esi)}</b><span>ESI to deposit</span></div>
            <div className="pr-stat"><b>{inr(r.totals.tds)}</b><span>TDS to deposit</span></div><div className="pr-stat"><b>{inr(r.totals.profTax)}</b><span>Professional tax</span></div>
          </div>
          {r.missing.length > 0 && <Alert tone="warning">No salary structure yet for: {r.missing.join(", ")}. They are not in this payroll.</Alert>}
          {draft && <Alert tone="info">Loss-of-pay days come from approved unpaid leave and mid-month joining. Change them here if needed; amounts update straight away.</Alert>}
          <div className="pr-scroll"><table className="pr-table"><thead><tr><th>Person</th><th>LOP days</th><th>Gross</th><th>PF</th><th>ESI</th><th>Prof. tax</th><th>TDS</th><th>Net pay</th></tr></thead>
            <tbody>{r.payslips.map(p => (
              <tr key={p.id}><td>{p.name}</td>
                <td>{draft ? <Input aria-label={`Loss of pay days for ${p.name}`} type="number" min={0} max={p.daysInPeriod} step={0.5} style={{ width: 80, textAlign: "right" }} defaultValue={p.lopDays}
                  onBlur={e => { const v = Number(e.target.value); if (!Number.isNaN(v) && v !== p.lopDays) void run(() => svc.setLop(id, p.id, v)); }} /> : p.lopDays}</td>
                <td>{inr(p.gross)}</td><td>{inr(p.pfEmployee)}</td><td>{inr(p.esiEmployee)}</td><td>{inr(p.profTax)}</td><td>{inr(p.tds)}</td><td><b>{inr(p.netPay)}</b></td></tr>))}</tbody></table></div>
        </div>)}
    </Modal>
  );
}

function Salaries() {
  const [rows, setRows] = useState<StructureRow[]>([]); const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false); const [edit, setEdit] = useState<StructureRow | null>(null);
  const load = useCallback(async () => { setFailed(false); try { setRows(await svc.listStructures()); } catch { setFailed(true); } finally { setLoading(false); } }, []);
  useEffect(() => { void load(); }, [load]);
  return (
    <Card pad={false}>
      <CardHeader title="Salaries" subtitle="Monthly pay for each person, and the tax regime they chose." />
      {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message="Salaries couldn't be loaded." onRetry={() => void load()} />
        : rows.length === 0 ? <EmptyState title="No people yet" text="Add employees first." />
        : rows.map(r => <button key={r.empId} className="pr-row" onClick={() => setEdit(r)}>
          <div className="pr-main"><b>{r.name}</b><small>{r.department ?? "No department"}{r.hasStructure ? ` · gross ${inr((r.basic ?? 0) + (r.hra ?? 0) + (r.special ?? 0) + (r.other ?? 0))} a month · net about ${inr(r.preview?.netPay)}` : ""}</small></div>
          <div className="pr-side">{r.hasStructure ? <Badge tone="neutral">{r.regime === "OLD" ? "Old regime" : "New regime"}</Badge> : <Badge tone="warning">Not set up</Badge>}</div></button>)}
      {edit && <StructureForm row={edit} onClose={() => setEdit(null)} onDone={() => { setEdit(null); void load(); }} />}
    </Card>
  );
}

function StructureForm({ row, onClose, onDone }: { row: StructureRow; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [f, setF] = useState({ basic: String(row.basic ?? ""), hra: String(row.hra ?? 0), special: String(row.special ?? 0), other: String(row.other ?? 0), regime: row.regime ?? "NEW", declaredAnnual: String(row.declaredAnnual ?? 0), ptExempt: row.ptExempt ?? false });
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  const total = (Number(f.basic) || 0) + (Number(f.hra) || 0) + (Number(f.special) || 0) + (Number(f.other) || 0);
  const save = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (!(Number(f.basic) > 0)) return setErr("Enter the monthly basic pay.");
    setSaving(true);
    try { await svc.saveStructure(row.empId, { basic: Number(f.basic), hra: Number(f.hra) || 0, special: Number(f.special) || 0, other: Number(f.other) || 0, regime: f.regime, declaredAnnual: Number(f.declaredAnnual) || 0, ptExempt: f.ptExempt }); toast.success("Salary saved."); onDone(); }
    catch (x) { setErr(errorMessage(x, "We couldn't save that salary.")); } finally { setSaving(false); }
  };
  const num = (k: "basic" | "hra" | "special" | "other" | "declaredAnnual", label: string, hint?: string) => <Field label={label} hint={hint}><Input type="number" min={0} step="any" value={f[k]} onChange={e => setF({ ...f, [k]: e.target.value })} /></Field>;
  return (
    <Modal open title={row.name} description="Monthly amounts in rupees" onClose={onClose} dismissible={!saving}
      footer={<><Button variant="ghost" onClick={onClose} disabled={saving}>Cancel</Button><Button variant="primary" loading={saving} onClick={e => void save(e as unknown as FormEvent)}>Save</Button></>}>
      <form className="pr-form" onSubmit={save} noValidate>
        {err && <Alert tone="error">{err}</Alert>}
        {(row.warnings ?? []).map(w => <Alert key={w} tone="warning">{w}</Alert>)}
        <div className="pr-grid2">{num("basic", "Basic pay")}{num("hra", "HRA")}{num("special", "Special allowance")}{num("other", "Other allowances")}</div>
        <small style={{ color: "var(--text-3)" }}>Total per month: <b>{inr(total)}</b> · per year: {inr(total * 12)}</small>
        <div className="pr-grid2">
          <Field label="Tax regime"><Select value={f.regime} onChange={e => setF({ ...f, regime: e.target.value as "NEW" | "OLD" })}><option value="NEW">New regime (default)</option><option value="OLD">Old regime</option></Select></Field>
          {f.regime === "OLD" && num("declaredAnnual", "Declared deductions a year", "80C, HRA exemption, 80D and so on")}
        </div>
        <label style={{ display: "flex", gap: 8, alignItems: "center", fontSize: 14 }}><input type="checkbox" checked={f.ptExempt} onChange={e => setF({ ...f, ptExempt: e.target.checked })} /> Exempt from professional tax</label>
      </form>
    </Modal>
  );
}

function Rules() {
  const toast = useToast();
  const [s, setS] = useState<PayrollSettings | null>(null); const [failed, setFailed] = useState(false); const [saving, setSaving] = useState(false); const [err, setErr] = useState("");
  useEffect(() => { svc.getSettings().then(setS).catch(() => setFailed(true)); }, []);
  if (failed) return <ErrorState message="The rules couldn't be loaded." />;
  if (!s) return <SkeletonList rows={4} />;
  const set = <K extends keyof PayrollSettings>(k: K, v: PayrollSettings[K]) => setS({ ...s, [k]: v });
  const n = (k: "pfCeiling" | "pfRate" | "esiLimit" | "esiEmployeeRate" | "esiEmployerRate" | "ptFixed", label: string) => <Field label={label}><Input type="number" min={0} step="any" value={s[k]} onChange={e => set(k, Number(e.target.value))} /></Field>;
  const save = async (e: FormEvent) => { e.preventDefault(); setErr(""); setSaving(true); try { setS(await svc.saveSettings(s)); toast.success("Rules saved."); } catch (x) { setErr(errorMessage(x, "We couldn't save the rules.")); } finally { setSaving(false); } };
  return (
    <Card>
      <CardHeader title="Rules" subtitle="Used for every payroll you prepare from now on. Finalised payroll is never recalculated." />
      <form className="pr-form" onSubmit={save} noValidate>
        {err && <Alert tone="error">{err}</Alert>}
        <label style={{ display: "flex", gap: 8, alignItems: "center", fontSize: 14 }}><input type="checkbox" checked={s.pfEnabled} onChange={e => set("pfEnabled", e.target.checked)} /> Provident fund (PF) applies</label>
        <div className="pr-grid2">{n("pfCeiling", "PF wage ceiling (₹ a month)")}{n("pfRate", "PF rate, employee and employer (%)")}</div>
        <label style={{ display: "flex", gap: 8, alignItems: "center", fontSize: 14 }}><input type="checkbox" checked={s.esiEnabled} onChange={e => set("esiEnabled", e.target.checked)} /> ESI applies</label>
        <div className="pr-grid2">{n("esiLimit", "ESI wage limit (₹ a month)")}<span />{n("esiEmployeeRate", "ESI employee rate (%)")}{n("esiEmployerRate", "ESI employer rate (%)")}</div>
        <label style={{ display: "flex", gap: 8, alignItems: "center", fontSize: 14 }}><input type="checkbox" checked={s.lopForAbsence} onChange={e => set("lopForAbsence", e.target.checked)} /> Count days marked Absent in attendance as loss of pay (half-days count as half)</label>
        <div className="pr-grid2">
          <Field label="Professional tax"><Select value={s.ptMode} onChange={e => set("ptMode", e.target.value as PayrollSettings["ptMode"])}><option value="NONE">None</option><option value="MAHARASHTRA">Maharashtra slabs</option><option value="FIXED">Fixed monthly amount</option></Select></Field>
          {s.ptMode === "FIXED" && n("ptFixed", "Fixed amount (₹ a month)")}
        </div>
        <Alert tone="info">PF is worked out on basic pay up to the ceiling. ESI applies when a person's monthly gross is within the limit and is rounded up to the next rupee. TDS spreads the year's estimated tax evenly over 12 months and doesn't include surcharge, bonuses or arrears.</Alert>
        <div><Button type="submit" variant="primary" loading={saving}>Save rules</Button></div>
      </form>
    </Card>
  );
}
