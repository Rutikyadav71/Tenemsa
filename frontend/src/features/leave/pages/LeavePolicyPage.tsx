/**
 * Admin page for leave policy: leave types and yearly allowances, the company holiday calendar (weekends are always off) and manual balance adjustments.
 * Every balance adjustment is recorded and can be looked up by employee ID.
 */
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { LuPencil, LuTrash2 } from "react-icons/lu";
import { Alert, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, PageHeader, Select, SkeletonList, Tabs, useConfirm, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import * as svc from "../services/leavePolicyService";
import { fmtDays, type Adjustment, type Holiday, type LeaveType } from "../services/leavePolicyService";
import "./leavePolicy.css";

type Tab = "types" | "holidays" | "adjust";
const blank = { name: "", daysPerYear: "18", carryForwardMax: "0", unlimited: false, paid: true, active: true, color: "#5B5BD6" };
const prettyDate = (s: string) => new Date(`${s}T00:00:00`).toLocaleDateString(undefined, { weekday: "short", day: "numeric", month: "short", year: "numeric" });

/** Admin: leave types and allowances, the company holiday calendar, and manual balance adjustments. */
export default function LeavePolicyPage() {
  const [tab, setTab] = useState<Tab>("types");
  return (
    <div className="lp-page">
      <PageHeader title="Leave policy" subtitle="Set how much leave people get, which days are holidays, and correct balances when needed." />
      <Tabs label="Leave policy" value={tab} onChange={setTab} tabs={[{ id: "types", label: "Leave types" }, { id: "holidays", label: "Holidays" }, { id: "adjust", label: "Adjust balance" }]} />
      {tab === "types" ? <TypesTab /> : tab === "holidays" ? <HolidaysTab /> : <AdjustTab />}
    </div>
  );
}

function TypesTab() {
  const toast = useToast(); const confirm = useConfirm();
  const [types, setTypes] = useState<LeaveType[]>([]);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [editing, setEditing] = useState<number | null>(null);
  const [f, setF] = useState(blank);
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setFailed(false);
    try { setTypes(await svc.listTypes(true)); } catch { setFailed(true); } finally { setLoading(false); }
  }, []);
  useEffect(() => { void load(); }, [load]);

  const reset = () => { setEditing(null); setF(blank); setErr(""); };
  const edit = (t: LeaveType) => { setEditing(t.id); setErr(""); setF({ name: t.name, daysPerYear: String(t.daysPerYear), carryForwardMax: String(t.carryForwardMax), unlimited: t.unlimited, paid: t.paid, active: t.active, color: t.color || "#5B5BD6" }); };

  const save = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (f.name.trim().length < 2) return setErr("Give the leave type a name.");
    const days = Number(f.daysPerYear), carry = Number(f.carryForwardMax);
    if (!f.unlimited && (!Number.isFinite(days) || days < 0 || days > 365)) return setErr("Days per year must be between 0 and 365.");
    if (!f.unlimited && (!Number.isFinite(carry) || carry < 0 || carry > 365)) return setErr("Carry-forward must be between 0 and 365.");
    setSaving(true);
    try {
      const body = { name: f.name.trim(), daysPerYear: f.unlimited ? 0 : days, carryForwardMax: f.unlimited ? 0 : carry, unlimited: f.unlimited, paid: f.paid, active: f.active, color: f.color };
      if (editing) await svc.updateType(editing, body); else await svc.createType(body);
      toast.success(editing ? "Leave type updated." : "Leave type added.");
      reset(); void load();
    } catch (x) { setErr(errorMessage(x, "We couldn't save that leave type.")); } finally { setSaving(false); }
  };

  const remove = async (t: LeaveType) => {
    if (!(await confirm({ title: `Remove ${t.name}?`, message: "If anyone has used it, it is switched off instead so their history stays intact.", confirmLabel: "Remove", tone: "danger" }))) return;
    try { const r = await svc.removeType(t.id); toast.success(r === "deleted" ? "Leave type removed." : "Leave type switched off because it has been used."); if (editing === t.id) reset(); void load(); }
    catch (x) { toast.error(errorMessage(x, "We couldn't remove that leave type.")); }
  };

  return (
    <div className="lp-two" style={{ gridTemplateColumns: "minmax(0,1.3fr) minmax(0,1fr)", alignItems: "start" }}>
      <Card pad={false}>
        <CardHeader title="Leave types" subtitle="Everyone gets these allowances each calendar year." />
        {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message="Leave types couldn't be loaded." onRetry={() => { setLoading(true); void load(); }} />
          : types.length === 0 ? <EmptyState title="No leave types" text="Add the first one on the right." />
          : types.map(t => (
            <div className="lp-row" key={t.id}>
              <span className="lp-dot" style={{ background: t.color || "var(--accent)" }} />
              <div className="lp-main">
                <b>{t.name} {!t.active && <Badge tone="neutral">Off</Badge>}</b>
                <small>{t.unlimited ? "No limit" : `${fmtDays(t.daysPerYear)} days a year`}{!t.unlimited && t.carryForwardMax > 0 ? ` · carry up to ${fmtDays(t.carryForwardMax)}` : ""} · {t.paid ? "Paid" : "Unpaid"}</small>
              </div>
              <div className="lp-actions">
                <Button size="sm" variant="ghost" aria-label={`Edit ${t.name}`} onClick={() => edit(t)}><LuPencil size={15} /></Button>
                <Button size="sm" variant="ghost" aria-label={`Remove ${t.name}`} onClick={() => void remove(t)}><LuTrash2 size={15} /></Button>
              </div>
            </div>))}
      </Card>
      <Card pad={false}>
        <CardHeader title={editing ? "Edit leave type" : "Add a leave type"} />
        <form className="lp-form" onSubmit={save} noValidate>
          {err && <Alert tone="error">{err}</Alert>}
          <Field label="Name" required><Input value={f.name} maxLength={40} onChange={e => setF({ ...f, name: e.target.value })} placeholder="e.g. Study leave" /></Field>
          <div className="lp-checks"><label><input type="checkbox" checked={f.unlimited} onChange={e => setF({ ...f, unlimited: e.target.checked })} /> No limit</label></div>
          {!f.unlimited && (
            <div className="tn-form-grid">
              <Field label="Days per year"><Input inputMode="decimal" value={f.daysPerYear} onChange={e => setF({ ...f, daysPerYear: e.target.value })} /></Field>
              <Field label="Carry forward up to" hint="Unused days moving into next year."><Input inputMode="decimal" value={f.carryForwardMax} onChange={e => setF({ ...f, carryForwardMax: e.target.value })} /></Field>
            </div>)}
          <div className="lp-checks">
            <label><input type="checkbox" checked={f.paid} onChange={e => setF({ ...f, paid: e.target.checked })} /> Paid</label>
            <label><input type="checkbox" checked={f.active} onChange={e => setF({ ...f, active: e.target.checked })} /> Available to request</label>
            <label>Colour <input type="color" value={f.color} onChange={e => setF({ ...f, color: e.target.value })} aria-label="Colour" /></label>
          </div>
          <div style={{ display: "flex", gap: 8 }}>
            <Button type="submit" variant="primary" loading={saving}>{editing ? "Save changes" : "Add leave type"}</Button>
            {editing && <Button type="button" variant="ghost" onClick={reset}>Cancel</Button>}
          </div>
        </form>
      </Card>
    </div>
  );
}

function HolidaysTab() {
  const toast = useToast(); const confirm = useConfirm();
  const thisYear = new Date().getFullYear();
  const [year, setYear] = useState(thisYear);
  const [list, setList] = useState<Holiday[]>([]);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [date, setDate] = useState(""); const [name, setName] = useState("");
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setFailed(false); setLoading(true);
    try { setList(await svc.listHolidays(year)); } catch { setFailed(true); } finally { setLoading(false); }
  }, [year]);
  useEffect(() => { void load(); }, [load]);

  const add = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (!date) return setErr("Choose the holiday date.");
    if (name.trim().length < 2) return setErr("Give the holiday a name.");
    setSaving(true);
    try { await svc.addHoliday(date, name.trim()); toast.success("Holiday added."); setDate(""); setName(""); if (Number(date.slice(0, 4)) === year) void load(); else setYear(Number(date.slice(0, 4))); }
    catch (x) { setErr(errorMessage(x, "We couldn't add that holiday.")); } finally { setSaving(false); }
  };
  const remove = async (h: Holiday) => {
    if (!(await confirm({ title: `Remove ${h.name}?`, message: "It will count as a working day again for leave requests.", confirmLabel: "Remove", tone: "danger" }))) return;
    try { await svc.removeHoliday(h.id); toast.success("Holiday removed."); void load(); } catch (x) { toast.error(errorMessage(x, "We couldn't remove that holiday.")); }
  };

  return (
    <div className="lp-two" style={{ gridTemplateColumns: "minmax(0,1.3fr) minmax(0,1fr)", alignItems: "start" }}>
      <Card pad={false}>
        <CardHeader title="Holiday calendar" subtitle="Weekends are always off. Holidays are not counted against leave."
          actions={<Select aria-label="Year" value={year} onChange={e => setYear(Number(e.target.value))}>{[thisYear - 1, thisYear, thisYear + 1, thisYear + 2].map(y => <option key={y} value={y}>{y}</option>)}</Select>} />
        {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message="Holidays couldn't be loaded." onRetry={() => void load()} />
          : list.length === 0 ? <EmptyState title={`No holidays for ${year}`} text="Add your public holidays so they aren't deducted from anyone's leave." />
          : list.map(h => (
            <div className="lp-row" key={h.id}>
              <div className="lp-main"><b>{h.name}</b><small>{prettyDate(h.date)}</small></div>
              <Button size="sm" variant="ghost" aria-label={`Remove ${h.name}`} onClick={() => void remove(h)}><LuTrash2 size={15} /></Button>
            </div>))}
      </Card>
      <Card pad={false}>
        <CardHeader title="Add a holiday" />
        <form className="lp-form" onSubmit={add} noValidate>
          {err && <Alert tone="error">{err}</Alert>}
          <Field label="Date" required><Input type="date" value={date} onChange={e => setDate(e.target.value)} /></Field>
          <Field label="Name" required><Input value={name} maxLength={80} onChange={e => setName(e.target.value)} placeholder="e.g. Founders Day" /></Field>
          <Button type="submit" variant="primary" loading={saving}>Add holiday</Button>
        </form>
      </Card>
    </div>
  );
}

function AdjustTab() {
  const toast = useToast();
  const thisYear = new Date().getFullYear();
  const [types, setTypes] = useState<LeaveType[]>([]);
  const [f, setF] = useState({ empId: "", leaveTypeId: "", year: String(thisYear), days: "", reason: "" });
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  const [history, setHistory] = useState<Adjustment[]>([]);
  const [lookedUp, setLookedUp] = useState<number | null>(null);

  useEffect(() => { svc.listTypes(true).then(t => { setTypes(t); setF(x => ({ ...x, leaveTypeId: x.leaveTypeId || String(t.find(a => a.active && !a.unlimited)?.id ?? "") })); }).catch(() => setErr("Leave types couldn't be loaded.")); }, []);

  const loadHistory = async (emp: number) => { try { setHistory(await svc.listAdjustments(emp)); setLookedUp(emp); } catch { /* shown only as empty */ } };

  const submit = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    const emp = Number(f.empId), days = Number(f.days);
    if (!/^\d+$/.test(f.empId.trim())) return setErr("Enter the employee's ID.");
    if (!f.leaveTypeId) return setErr("Choose a leave type.");
    if (!Number.isFinite(days) || days === 0) return setErr("Enter the days to add, or a minus number to deduct.");
    if (f.reason.trim().length < 3) return setErr("Give a short reason.");
    setSaving(true);
    try {
      await svc.adjustBalance({ empId: emp, leaveTypeId: Number(f.leaveTypeId), year: Number(f.year), days, reason: f.reason.trim() });
      toast.success("Balance adjusted."); setF({ ...f, days: "", reason: "" }); void loadHistory(emp);
    } catch (x) { setErr(errorMessage(x, "We couldn't adjust that balance.")); } finally { setSaving(false); }
  };

  const name = (id: number) => types.find(t => t.id === id)?.name ?? "Leave";
  return (
    <div className="lp-two" style={{ gridTemplateColumns: "minmax(0,1fr) minmax(0,1fr)", alignItems: "start" }}>
      <Card pad={false}>
        <CardHeader title="Adjust a balance" subtitle="Add days (a bonus, a correction) or deduct them. Every change is recorded." />
        <form className="lp-form" onSubmit={submit} noValidate>
          {err && <Alert tone="error">{err}</Alert>}
          <Field label="Employee ID" required><Input inputMode="numeric" value={f.empId} onChange={e => setF({ ...f, empId: e.target.value })} onBlur={() => /^\d+$/.test(f.empId.trim()) && void loadHistory(Number(f.empId))} /></Field>
          <div className="tn-form-grid">
            <Field label="Leave type" required><Select value={f.leaveTypeId} onChange={e => setF({ ...f, leaveTypeId: e.target.value })}>{types.filter(t => t.active && !t.unlimited).map(t => <option key={t.id} value={t.id}>{t.name}</option>)}</Select></Field>
            <Field label="Year"><Select value={f.year} onChange={e => setF({ ...f, year: e.target.value })}>{[thisYear - 1, thisYear, thisYear + 1].map(y => <option key={y} value={y}>{y}</option>)}</Select></Field>
          </div>
          <Field label="Days" required hint="Use a minus sign to deduct, e.g. -2."><Input inputMode="decimal" value={f.days} onChange={e => setF({ ...f, days: e.target.value })} /></Field>
          <Field label="Reason" required><Input value={f.reason} maxLength={200} onChange={e => setF({ ...f, reason: e.target.value })} placeholder="e.g. Long-service award" /></Field>
          <Button type="submit" variant="primary" loading={saving}>Save adjustment</Button>
        </form>
      </Card>
      <Card pad={false}>
        <CardHeader title="Recent adjustments" subtitle={lookedUp ? `Employee ${lookedUp}` : "Enter an employee ID to see their history."} />
        {history.length === 0 ? <EmptyState title="Nothing to show" text="Adjustments for the chosen person appear here." />
          : history.map(a => (
            <div className="lp-row" key={a.id}>
              <div className="lp-main"><b>{a.days > 0 ? "+" : ""}{fmtDays(a.days)} · {name(a.leaveTypeId)} · {a.year}</b><small>{a.reason} · by {a.by}</small></div>
            </div>))}
      </Card>
    </div>
  );
}
