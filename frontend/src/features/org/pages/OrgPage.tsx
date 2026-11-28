/**
 * Organisation page with tabs: org chart, departments and "My checklist" for everyone. "Joiners & leavers" needs company:manage or user:update;
 * "Checklist templates" and department editing need company:manage. Template changes don't affect checklists already started, and only empty departments can be removed.
 */
import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { Link } from "react-router-dom";
import { LuChevronDown, LuChevronRight, LuPencil, LuPlus, LuTrash2 } from "react-icons/lu";
import { Alert, Avatar, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, PageHeader, Select, SkeletonList, Tabs, useConfirm, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import { can } from "../../../shared/lib/roles";
import * as svc from "../services/orgService";
import { OWNER_LABEL, type Checklist, type Department, type Kind, type OrgPerson, type Owner, type Step } from "../services/orgService";
import "./org.css";

type Tab = "chart" | "departments" | "mine" | "checklists" | "templates";
const workspace = () => (window.location.pathname.startsWith("/admin") ? "admin" : "user");
const pretty = (s: string) => new Date(`${s.slice(0, 10)}T00:00:00`).toLocaleDateString(undefined, { day: "numeric", month: "short" });

/** Who works where: the reporting chart, departments, and joiner/leaver checklists. */
export default function OrgPage() {
  const manage = can("company:manage", "user:update");
  const admin = can("company:manage");
  const [tab, setTab] = useState<Tab>("chart");
  const tabs = [{ id: "chart" as Tab, label: "Org chart" }, { id: "departments" as Tab, label: "Departments" }, { id: "mine" as Tab, label: "My checklist" },
    ...(manage ? [{ id: "checklists" as Tab, label: "Joiners & leavers" }] : []), ...(admin ? [{ id: "templates" as Tab, label: "Checklist templates" }] : [])];
  return (
    <div className="og-page">
      <PageHeader title="Organisation" subtitle="Who reports to whom, how people are grouped, and the steps for people joining or leaving." />
      <Tabs label="Organisation" value={tab} onChange={setTab} tabs={tabs} />
      {tab === "chart" ? <ChartTab /> : tab === "departments" ? <DepartmentsTab admin={admin} /> : tab === "mine" ? <MineTab /> : tab === "checklists" ? <ChecklistsTab /> : <TemplatesTab />}
    </div>
  );
}

// ---- chart ----
interface Node { p: OrgPerson; kids: Node[] }
function buildTree(people: OrgPerson[]): Node[] {
  const byId = new Map(people.map(p => [p.userId, { p, kids: [] as Node[] }]));
  const roots: Node[] = [];
  for (const n of byId.values()) { const m = n.p.managerUserId && byId.get(n.p.managerUserId); if (m) m.kids.push(n); else roots.push(n); }
  // People stuck in a reporting loop have no root above them; show them at the top rather than hiding them.
  const seen = new Set<number>();
  const walk = (n: Node) => { if (seen.has(n.p.userId)) return; seen.add(n.p.userId); n.kids.forEach(walk); };
  roots.forEach(walk);
  for (const n of byId.values()) if (!seen.has(n.p.userId)) { roots.push(n); walk(n); }
  const sort = (a: Node[]) => { a.sort((x, y) => x.p.name.localeCompare(y.p.name)); a.forEach(n => sort(n.kids)); };
  sort(roots);
  return roots;
}
const total = (n: Node, seen = new Set<number>()): number => { if (seen.has(n.p.userId)) return 0; seen.add(n.p.userId); return n.kids.reduce((s, k) => s + total(k, seen), 0) + 1; };

function ChartTab() {
  const [people, setPeople] = useState<OrgPerson[]>([]);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [closed, setClosed] = useState<Set<number>>(new Set());
  const [q, setQ] = useState("");
  const load = useCallback(async () => { setFailed(false); try { setPeople(await svc.getChart()); } catch { setFailed(true); } finally { setLoading(false); } }, []);
  useEffect(() => { void load(); }, [load]);
  const tree = useMemo(() => buildTree(people), [people]);
  const matches = useMemo(() => q.trim() ? people.filter(p => `${p.name} ${p.jobTitle ?? ""} ${p.department ?? ""}`.toLowerCase().includes(q.trim().toLowerCase())) : [], [people, q]);
  const toggle = (id: number) => setClosed(s => { const n = new Set(s); if (n.has(id)) n.delete(id); else n.add(id); return n; });
  const ws = workspace();

  const person = (p: OrgPerson) => (
    <Link to={`/${ws}/people/${p.userId}`}><Avatar name={p.name} src={p.profileImageUrl} size={34} /><span style={{ minWidth: 0 }}><b>{p.name}</b><small>{[p.jobTitle, p.department].filter(Boolean).join(" · ") || p.role}</small></span></Link>
  );
  const render = (n: Node) => (
    <li key={n.p.userId}>
      <div className="og-node">
        {n.kids.length ? <button className="og-toggle" aria-label={closed.has(n.p.userId) ? `Show ${n.p.name}'s team` : `Hide ${n.p.name}'s team`} aria-expanded={!closed.has(n.p.userId)} onClick={() => toggle(n.p.userId)}>{closed.has(n.p.userId) ? <LuChevronRight size={16} /> : <LuChevronDown size={16} />}</button> : <span className="og-spacer" />}
        {person(n.p)}
        {n.kids.length > 0 && <span className="og-count">{total(n) - 1} below</span>}
      </div>
      {n.kids.length > 0 && !closed.has(n.p.userId) && <ul>{n.kids.map(render)}</ul>}
    </li>
  );

  return (
    <Card pad={false}>
      <CardHeader title="Org chart" subtitle="Reporting lines come from each person's profile (Work details, Reports to)." actions={<Input aria-label="Find a person" placeholder="Find a person" value={q} onChange={e => setQ(e.target.value)} />} />
      {loading ? <div style={{ padding: 20 }}><SkeletonList rows={5} /></div> : failed ? <ErrorState message="The org chart couldn't be loaded." onRetry={() => { setLoading(true); void load(); }} />
        : people.length === 0 ? <EmptyState title="No people yet" text="Add employees and set who they report to." />
        : q.trim() ? (matches.length ? <ul className="og-tree" style={{ padding: 12 }}>{matches.map(p => <li key={p.userId}><div className="og-node">{person(p)}</div></li>)}</ul> : <EmptyState title="No one matches" text="Try a name, a job title or a department." />)
        : <ul className="og-tree" style={{ padding: 12 }}>{tree.map(render)}</ul>}
    </Card>
  );
}

// ---- departments ----
function DepartmentsTab({ admin }: { admin: boolean }) {
  const toast = useToast(); const confirm = useConfirm();
  const [list, setList] = useState<Department[]>([]); const [people, setPeople] = useState<OrgPerson[]>([]);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [editing, setEditing] = useState<number | null>(null); const [name, setName] = useState(""); const [head, setHead] = useState("");
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setFailed(false);
    try { const [d, p] = await Promise.all([svc.listDepartments(), svc.getChart()]); setList(d); setPeople(p); } catch { setFailed(true); } finally { setLoading(false); }
  }, []);
  useEffect(() => { void load(); }, [load]);
  const reset = () => { setEditing(null); setName(""); setHead(""); setErr(""); };

  const save = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (name.trim().length < 2) return setErr("Give the department a name.");
    setSaving(true);
    try { await svc.saveDepartment(editing, name.trim(), head ? Number(head) : null); toast.success(editing ? "Department updated." : "Department added."); reset(); void load(); }
    catch (x) { setErr(errorMessage(x, "We couldn't save that department.")); } finally { setSaving(false); }
  };
  const remove = async (d: Department) => {
    if (!(await confirm({ title: `Remove ${d.name}?`, message: "Only empty departments can be removed.", confirmLabel: "Remove", tone: "danger" }))) return;
    try { await svc.removeDepartment(d.id); toast.success("Department removed."); void load(); } catch (x) { toast.error(errorMessage(x, "We couldn't remove that department.")); }
  };

  return (
    <div className="og-two">
      <Card pad={false}>
        <CardHeader title="Departments" subtitle={admin ? "Renaming a department renames it for everyone in it." : undefined} />
        {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message="Departments couldn't be loaded." onRetry={() => { setLoading(true); void load(); }} />
          : list.length === 0 ? <EmptyState title="No departments yet" text={admin ? "Add the first one on the right." : "Your admin hasn't set up departments yet."} />
          : list.map(d => (
            <div className="og-row" key={d.id}>
              <div className="og-main"><b>{d.name}</b><small>{d.people} {d.people === 1 ? "person" : "people"}{d.headName ? ` · led by ${d.headName}` : ""}</small></div>
              {admin && <><Button size="sm" variant="ghost" aria-label={`Edit ${d.name}`} onClick={() => { setEditing(d.id); setName(d.name); setHead(d.headUserId ? String(d.headUserId) : ""); setErr(""); }}><LuPencil size={15} /></Button>
                <Button size="sm" variant="ghost" aria-label={`Remove ${d.name}`} onClick={() => void remove(d)}><LuTrash2 size={15} /></Button></>}
            </div>))}
      </Card>
      {admin && (
        <Card pad={false}>
          <CardHeader title={editing ? "Edit department" : "Add a department"} />
          <form className="og-form" onSubmit={save} noValidate>
            {err && <Alert tone="error">{err}</Alert>}
            <Field label="Name" required><Input value={name} maxLength={80} onChange={e => setName(e.target.value)} placeholder="e.g. Engineering" /></Field>
            <Field label="Head of department"><Select value={head} onChange={e => setHead(e.target.value)}><option value="">No one yet</option>{people.map(p => <option key={p.userId} value={p.userId}>{p.name}</option>)}</Select></Field>
            <div style={{ display: "flex", gap: 8 }}><Button type="submit" variant="primary" loading={saving}>{editing ? "Save changes" : "Add department"}</Button>{editing && <Button type="button" variant="ghost" onClick={reset}>Cancel</Button>}</div>
          </form>
        </Card>)}
    </div>
  );
}

// ---- checklist view (shared) ----
function ChecklistCard({ c, onChange }: { c: Checklist; onChange: (c: Checklist) => void }) {
  const toast = useToast();
  const [busy, setBusy] = useState<number | null>(null);
  const flip = async (id: number, done: boolean) => {
    setBusy(id);
    try { onChange(await svc.tick(id, done)); } catch (x) { toast.error(errorMessage(x, "You can't change that step.")); } finally { setBusy(null); }
  };
  const today = new Date().toISOString().slice(0, 10);
  return (
    <Card pad={false}>
      <CardHeader title={`${c.kind === "ONBOARDING" ? "Onboarding" : "Offboarding"}: ${c.name}`} subtitle={`Started ${pretty(c.startDate)} · ${c.done} of ${c.total} done`} actions={c.complete ? <Badge tone="success" dot>Complete</Badge> : undefined} />
      <div style={{ padding: "0 20px 8px" }}><div className="og-bar"><i style={{ width: `${c.total ? (100 * c.done) / c.total : 0}%` }} /></div></div>
      {(c.items ?? []).map(i => (
        <label className={`og-step${i.done ? " done" : ""}`} key={i.id}>
          <input type="checkbox" checked={i.done} disabled={busy === i.id} onChange={e => void flip(i.id, e.target.checked)} />
          <div className="og-main"><b>{i.title}</b>
            <small>{OWNER_LABEL[i.owner]}{i.dueDate ? ` · due ${pretty(i.dueDate)}` : ""}{i.done && i.doneBy ? ` · done by ${i.doneBy}` : ""}</small></div>
          {!i.done && i.dueDate && i.dueDate < today && <Badge tone="danger">Late</Badge>}
        </label>))}
    </Card>
  );
}

function MineTab() {
  const [list, setList] = useState<Checklist[]>([]);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const load = useCallback(async () => { setFailed(false); try { setList(await svc.myChecklists()); } catch { setFailed(true); } finally { setLoading(false); } }, []);
  useEffect(() => { void load(); }, [load]);
  if (loading) return <Card><SkeletonList rows={4} /></Card>;
  if (failed) return <Card pad={false}><ErrorState message="Your checklist couldn't be loaded." onRetry={() => { setLoading(true); void load(); }} /></Card>;
  if (list.length === 0) return <Card pad={false}><EmptyState title="Nothing to do" text="When HR starts an onboarding or offboarding checklist for you, your steps appear here." /></Card>;
  return <>{list.map(c => <ChecklistCard key={c.id} c={c} onChange={n => setList(l => l.map(x => x.id === n.id ? n : x))} />)}</>;
}

function ChecklistsTab() {
  const toast = useToast();
  const [list, setList] = useState<Checklist[]>([]); const [people, setPeople] = useState<OrgPerson[]>([]);
  const [open, setOpen] = useState<Checklist | null>(null);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [exits, setExits] = useState<svc.PlannedExit[]>([]); const confirm = useConfirm();
  const [f, setF] = useState({ userId: "", kind: "ONBOARDING" as Kind, startDate: "", reason: "" }); const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);

  const load = useCallback(async () => {
    setFailed(false);
    try { const [c, p, x] = await Promise.all([svc.listChecklists(), svc.getChart(), svc.listExits()]); setList(c); setPeople(p); setExits(x); } catch { setFailed(true); } finally { setLoading(false); }
  }, []);
  useEffect(() => { void load(); }, [load]);

  const start = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (!f.userId) return setErr("Choose the person.");
    if (f.kind === "OFFBOARDING") {
      if (!f.startDate) return setErr("Choose the last working day.");
      setSaving(true);
      try { setExits(await svc.planExit(Number(f.userId), f.startDate, f.reason)); toast.success("Exit planned. The checklist has started, and the account switches off after the last day."); setF({ ...f, userId: "", reason: "" }); void load(); }
      catch (x) { setErr(errorMessage(x, "We couldn't plan that exit.")); } finally { setSaving(false); }
      return;
    }
    setSaving(true);
    try { const c = await svc.startChecklist(Number(f.userId), f.kind, f.startDate); toast.success("Checklist started. The person has been notified."); setOpen(c); void load(); }
    catch (x) { setErr(errorMessage(x, "We couldn't start that checklist.")); } finally { setSaving(false); }
  };
  const cancelExit = async (x: svc.PlannedExit) => {
    if (!(await confirm({ title: `Cancel ${x.name}'s exit?`, message: "Their account stays on and payroll goes back to normal. The checklist is kept.", confirmLabel: "Cancel exit" }))) return;
    try { setExits(await svc.cancelExit(x.userId)); toast.success("Exit cancelled."); } catch (e) { toast.error(errorMessage(e, "We couldn't cancel that exit.")); }
  };
  const view = async (id: number) => { try { setOpen(await svc.getChecklist(id)); } catch (x) { toast.error(errorMessage(x, "That checklist couldn't be opened.")); } };

  return (
    <div className="og-two">
      <div style={{ display: "grid", gap: 16 }}>
        {exits.length > 0 && (
          <Card pad={false}>
            <CardHeader title="Planned exits" subtitle="Pay runs up to the last working day. The account switches off the day after." />
            {exits.map(x => (
              <div key={x.userId} className="og-row" style={{ borderTop: "1px solid var(--hairline)" }}>
                <div className="og-main"><b>{x.name}</b><small>Last day {pretty(x.lastWorkingDay)}{x.reason ? ` · ${x.reason}` : ""}</small></div>
                {x.status === "COMPLETED" ? <Badge>Account off</Badge> : <Button variant="ghost" size="sm" onClick={() => void cancelExit(x)}>Cancel</Button>}
              </div>))}
          </Card>)}
        <Card pad={false}>
          <CardHeader title="Joiners and leavers" subtitle="Everyone with a checklist, newest first." />
          {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message="Checklists couldn't be loaded." onRetry={() => { setLoading(true); void load(); }} />
            : list.length === 0 ? <EmptyState icon={<LuPlus size={24} />} title="No checklists yet" text="Start one for a new joiner or someone leaving." />
            : list.map(c => (
              <button key={c.id} className="og-row" style={{ width: "100%", background: "none", border: 0, textAlign: "left", cursor: "pointer", borderTop: "1px solid var(--hairline)" }} onClick={() => void view(c.id)}>
                <div className="og-main"><b>{c.name}</b><small>{c.kind === "ONBOARDING" ? "Onboarding" : "Offboarding"} · started {pretty(c.startDate)}{c.department ? ` · ${c.department}` : ""}</small>
                  <div className="og-bar"><i style={{ width: `${c.total ? (100 * c.done) / c.total : 0}%` }} /></div></div>
                <Badge tone={c.complete ? "success" : "warning"}>{c.done}/{c.total}</Badge>
              </button>))}
        </Card>
        {open && <ChecklistCard c={open} onChange={n => { setOpen(n); setList(l => l.map(x => x.id === n.id ? { ...x, done: n.done, complete: n.complete } : x)); }} />}
      </div>
      <Card pad={false}>
        <CardHeader title={f.kind === "OFFBOARDING" ? "Plan an exit" : "Start a checklist"} />
        <form className="og-form" onSubmit={start} noValidate>
          {err && <Alert tone="error">{err}</Alert>}
          <Field label="Person" required><Select value={f.userId} onChange={e => setF({ ...f, userId: e.target.value })}><option value="">Choose…</option>{people.map(p => <option key={p.userId} value={p.userId}>{p.name}</option>)}</Select></Field>
          <Field label="Type"><Select value={f.kind} onChange={e => setF({ ...f, kind: e.target.value as Kind })}><option value="ONBOARDING">Onboarding (joining)</option><option value="OFFBOARDING">Offboarding (leaving)</option></Select></Field>
          <Field label={f.kind === "ONBOARDING" ? "First day" : "Last day"} hint="Due dates are counted from this day. Leave empty for today."><Input type="date" value={f.startDate} onChange={e => setF({ ...f, startDate: e.target.value })} /></Field>
          {f.kind === "OFFBOARDING" && <Field label="Reason" hint="Optional. Only HR and admins see it."><Input value={f.reason} maxLength={300} onChange={e => setF({ ...f, reason: e.target.value })} /></Field>}
          <Button type="submit" variant="primary" loading={saving}>{f.kind === "OFFBOARDING" ? "Plan exit" : "Start checklist"}</Button>
        </form>
      </Card>
    </div>
  );
}

function TemplatesTab() {
  const toast = useToast();
  const [kind, setKind] = useState<Kind>("ONBOARDING");
  const [steps, setSteps] = useState<Step[]>([]);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  useEffect(() => { setLoading(true); setFailed(false); svc.getTemplate(kind).then(setSteps).catch(() => setFailed(true)).finally(() => setLoading(false)); }, [kind]);
  const set = (i: number, patch: Partial<Step>) => setSteps(s => s.map((x, j) => j === i ? { ...x, ...patch } : x));
  const save = async () => {
    setErr("");
    if (steps.some(s => s.title.trim().length < 2)) return setErr("Every step needs a title.");
    setSaving(true);
    try { setSteps(await svc.saveTemplate(kind, steps.map(s => ({ ...s, title: s.title.trim(), dueDays: Number(s.dueDays) || 0 })))); toast.success("Template saved. New checklists will use it."); }
    catch (x) { setErr(errorMessage(x, "We couldn't save the template.")); } finally { setSaving(false); }
  };
  return (
    <Card pad={false}>
      <CardHeader title="Checklist templates" subtitle="The steps copied into each new checklist. Changing a template does not change checklists already started."
        actions={<Select aria-label="Template" value={kind} onChange={e => setKind(e.target.value as Kind)}><option value="ONBOARDING">Onboarding</option><option value="OFFBOARDING">Offboarding</option></Select>} />
      {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message="The template couldn't be loaded." />
        : <div style={{ paddingBottom: 16 }}>
          {err && <div style={{ padding: "0 20px 8px" }}><Alert tone="error">{err}</Alert></div>}
          <div className="og-tpl" style={{ fontSize: 12, color: "var(--text-3)" }}><span>Step</span><span>Who does it</span><span>Due after (days)</span><span /></div>
          {steps.map((s, i) => (
            <div className="og-tpl" key={i}>
              <Input aria-label={`Step ${i + 1} title`} value={s.title} maxLength={160} onChange={e => set(i, { title: e.target.value })} />
              <Select aria-label={`Step ${i + 1} owner`} value={s.owner} onChange={e => set(i, { owner: e.target.value as Owner })}>{(Object.keys(OWNER_LABEL) as Owner[]).map(o => <option key={o} value={o}>{OWNER_LABEL[o]}</option>)}</Select>
              <Input aria-label={`Step ${i + 1} due days`} inputMode="numeric" value={s.dueDays} onChange={e => set(i, { dueDays: Number(e.target.value.replace(/\D/g, "")) || 0 })} />
              <Button size="sm" variant="ghost" aria-label={`Remove step ${i + 1}`} onClick={() => setSteps(x => x.filter((_, j) => j !== i))}><LuTrash2 size={15} /></Button>
            </div>))}
          <div style={{ display: "flex", gap: 8, padding: "12px 20px 0" }}>
            <Button variant="secondary" onClick={() => setSteps(s => [...s, { title: "", owner: "HR", dueDays: 0 }])} disabled={steps.length >= 30}>Add step</Button>
            <Button variant="primary" loading={saving} onClick={() => void save()}>Save template</Button>
          </div>
        </div>}
    </Card>
  );
}
