/**
 * Time and workload page: log hours against tasks, see the week, check team workload and read the sprint roadmap.
 * Users with the user:view:any permission see everyone's hours and can export CSV; others see only their own.
 */
import { useCallback, useEffect, useMemo, useState, type FormEvent } from "react";
import { Link } from "react-router-dom";
import { LuChevronLeft, LuChevronRight, LuDownload, LuTrash2 } from "react-icons/lu";
import { Alert, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, PageHeader, Select, SkeletonList, Tabs, useConfirm, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import { can } from "../../../shared/lib/roles";
import type { Issue, Project } from "../../../shared/types/models";
import { listProjects, myIssues } from "../../projects/services/projectService";
import * as svc from "../services/timeService";
import { addDays, fmtMinutes, iso, mondayOf, parseDuration, type Load, type RoadProject, type Summary, type TimeRow, type Workload } from "../services/timeService";
import "./time.css";

type Tab = "timesheet" | "team" | "roadmap";
const ws = () => (window.location.pathname.startsWith("/admin") ? "admin" : "user");
const dayName = (s: string) => new Date(`${s}T12:00:00`).toLocaleDateString(undefined, { weekday: "long", day: "numeric", month: "short" });

/** Log time, see the week, check team workload and read the sprint roadmap. */
export default function TimePage() {
  const [tab, setTab] = useState<Tab>("timesheet");
  return (
    <div className="tt-page">
      <PageHeader title="Time & workload" subtitle="Log the hours you work on tasks, see who has how much on, and plan around sprints." />
      <Tabs label="Time and workload" value={tab} onChange={setTab} tabs={[{ id: "timesheet", label: "My timesheet" }, { id: "team", label: "Team & workload" }, { id: "roadmap", label: "Roadmap" }]} />
      {tab === "timesheet" ? <Timesheet /> : tab === "team" ? <Team /> : <Roadmap />}
    </div>
  );
}

function Timesheet() {
  const toast = useToast(); const confirm = useConfirm();
  const [monday, setMonday] = useState(() => mondayOf(new Date()));
  const [rows, setRows] = useState<TimeRow[]>([]);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [tasks, setTasks] = useState<Issue[]>([]); const [projects, setProjects] = useState<Project[]>([]);
  const today = iso(new Date());
  const [f, setF] = useState({ target: "", date: today, duration: "", note: "" });
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);

  const load = useCallback(async () => { setFailed(false); try { setRows(await svc.getWeek(iso(monday))); } catch { setFailed(true); } finally { setLoading(false); } }, [monday]);
  useEffect(() => { setLoading(true); void load(); }, [load]);
  useEffect(() => { myIssues().then(setTasks).catch(() => undefined); listProjects().then(setProjects).catch(() => undefined); }, []);

  const days = useMemo(() => Array.from({ length: 7 }, (_, i) => iso(addDays(monday, i))), [monday]);
  const total = rows.reduce((s, r) => s + r.minutes, 0);
  const isThisWeek = iso(monday) === iso(mondayOf(new Date()));

  const submit = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    const mins = parseDuration(f.duration);
    if (!f.target) return setErr("Choose a task or a project.");
    if (mins == null || mins < 1) return setErr("Enter the time, for example 1.5, 1h 30m or 90m.");
    if (mins > 1440) return setErr("That is more than 24 hours.");
    setSaving(true);
    try {
      const [kind, id] = f.target.split(":");
      await svc.logTime({ issueId: kind === "i" ? Number(id) : null, projectId: kind === "p" ? Number(id) : null, date: f.date, minutes: mins, note: f.note.trim() || undefined });
      toast.success("Time logged."); setF({ ...f, duration: "", note: "" });
      const d = mondayOf(new Date(`${f.date}T12:00:00`)); if (iso(d) !== iso(monday)) setMonday(d); else void load();
    } catch (x) { setErr(errorMessage(x, "We couldn't log that time.")); } finally { setSaving(false); }
  };
  const remove = async (r: TimeRow) => {
    if (!(await confirm({ title: "Delete this entry?", message: `${fmtMinutes(r.minutes)} on ${r.issueKey ?? r.projectName}.`, confirmLabel: "Delete", tone: "danger" }))) return;
    try { await svc.deleteTime(r.id); void load(); } catch (x) { toast.error(errorMessage(x, "We couldn't delete that entry.")); }
  };

  return (
    <div className="tt-two">
      <Card pad={false}>
        <CardHeader title={`${dayName(days[0])} to ${dayName(days[6])}`} subtitle={`${fmtMinutes(total)} logged this week`}
          actions={<div className="tt-nav">
            <Button size="sm" variant="ghost" aria-label="Previous week" onClick={() => setMonday(addDays(monday, -7))}><LuChevronLeft size={16} /></Button>
            <Button size="sm" variant="secondary" disabled={isThisWeek} onClick={() => setMonday(mondayOf(new Date()))}>This week</Button>
            <Button size="sm" variant="ghost" aria-label="Next week" onClick={() => setMonday(addDays(monday, 7))}><LuChevronRight size={16} /></Button>
          </div>} />
        {loading ? <div style={{ padding: 20 }}><SkeletonList rows={5} /></div> : failed ? <ErrorState message="Your timesheet couldn't be loaded." onRetry={() => { setLoading(true); void load(); }} />
          : days.map(d => {
            const list = rows.filter(r => r.date === d); const sum = list.reduce((s, r) => s + r.minutes, 0);
            return (
              <div className="tt-day" key={d}>
                <div className={`tt-dayhead${d === today ? " today" : ""}`}><b>{dayName(d)}{d === today ? " · today" : ""}</b><span>{sum ? fmtMinutes(sum) : "—"}</span></div>
                {list.map(r => (
                  <div className="tt-entry" key={r.id}>
                    <div className="tt-main"><b>{r.issueKey ? `${r.issueKey} · ${r.issueTitle}` : `${r.projectName} (general)`}</b><small>{r.projectName}{r.note ? ` · ${r.note}` : ""}</small></div>
                    <span className="tt-time">{fmtMinutes(r.minutes)}</span>
                    <Button size="sm" variant="ghost" aria-label="Delete entry" onClick={() => void remove(r)}><LuTrash2 size={15} /></Button>
                  </div>))}
              </div>);
          })}
      </Card>
      <Card pad={false}>
        <CardHeader title="Log time" />
        <form className="tt-form" onSubmit={submit} noValidate>
          {err && <Alert tone="error">{err}</Alert>}
          <Field label="Task or project" required>
            <Select value={f.target} onChange={e => setF({ ...f, target: e.target.value })}>
              <option value="">Choose…</option>
              {tasks.length > 0 && <optgroup label="My open tasks">{tasks.map(t => <option key={t.id} value={`i:${t.id}`}>{t.key} · {t.title}</option>)}</optgroup>}
              {projects.length > 0 && <optgroup label="General project time">{projects.map(p => <option key={p.id} value={`p:${p.id}`}>{p.name}</option>)}</optgroup>}
            </Select>
          </Field>
          <div className="tn-form-grid">
            <Field label="Day" required><Input type="date" max={today} value={f.date} onChange={e => setF({ ...f, date: e.target.value })} /></Field>
            <Field label="Time" required hint="1.5, 1h 30m or 90m"><Input value={f.duration} onChange={e => setF({ ...f, duration: e.target.value })} placeholder="1h 30m" /></Field>
          </div>
          <Field label="Note"><Input value={f.note} maxLength={200} onChange={e => setF({ ...f, note: e.target.value })} placeholder="What did you do? (optional)" /></Field>
          <Button type="submit" variant="primary" loading={saving}>Log time</Button>
        </form>
      </Card>
    </div>
  );
}

function Team() {
  const toast = useToast();
  const everyone = can("user:view:any");
  const [from, setFrom] = useState(() => iso(mondayOf(new Date()))); const [to, setTo] = useState(() => iso(new Date()));
  const [project, setProject] = useState(""); const [projects, setProjects] = useState<Project[]>([]);
  const [sum, setSum] = useState<Summary | null>(null); const [load, setLoad] = useState<Workload | null>(null);
  const [failed, setFailed] = useState(false); const [loading, setLoading] = useState(true);

  const fetchAll = useCallback(async () => {
    setFailed(false); setLoading(true);
    try { const p = project ? Number(project) : undefined; const [s, w] = await Promise.all([svc.getSummary(from, to, p), svc.getWorkload(p)]); setSum(s); setLoad(w); }
    catch { setFailed(true); } finally { setLoading(false); }
  }, [from, to, project]);
  useEffect(() => { void fetchAll(); }, [fetchAll]);
  useEffect(() => { listProjects().then(setProjects).catch(() => undefined); }, []);

  const maxP = Math.max(1, ...(sum?.byPerson.map(p => p.minutes) ?? [1])); const maxJ = Math.max(1, ...(sum?.byProject.map(p => p.minutes) ?? [1]));
  const exp = async () => { try { await svc.exportCsv(from, to); } catch (x) { toast.error(errorMessage(x, "The export failed.")); } };

  return (
    <div style={{ display: "grid", gap: 16 }}>
      <Card pad={false}>
        <CardHeader title="Filters" actions={everyone ? <Button size="sm" variant="secondary" icon={<LuDownload size={15} />} onClick={() => void exp()}>Export CSV</Button> : undefined} />
        <div className="tt-form" style={{ gridTemplateColumns: "repeat(auto-fit,minmax(160px,1fr))" }}>
          <Field label="From"><Input type="date" value={from} onChange={e => setFrom(e.target.value)} /></Field>
          <Field label="To"><Input type="date" min={from} value={to} onChange={e => setTo(e.target.value)} /></Field>
          <Field label="Project"><Select value={project} onChange={e => setProject(e.target.value)}><option value="">All projects</option>{projects.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}</Select></Field>
        </div>
      </Card>
      {loading ? <Card><SkeletonList rows={4} /></Card> : failed || !sum || !load ? <Card pad={false}><ErrorState message="Team time couldn't be loaded." onRetry={() => void fetchAll()} /></Card> : (
        <>
          <div className="tt-two">
            <Card pad={false}>
              <CardHeader title="Workload" subtitle={`${load.openTotal} open tasks${load.unassigned ? ` · ${load.unassigned} unassigned` : ""}`} />
              {load.people.length === 0 ? <EmptyState title="No open work" text="Assigned tasks that aren't done appear here." /> : (
                <>
                  <div className="tt-load head"><span>Person</span><span>Open</span><span>Points</span><span>Late</span><span>Due soon</span></div>
                  {load.people.map((p: Load) => (
                    <div className="tt-load" key={p.empId}><span style={{ color: "var(--text-1)" }}>{p.name}</span><span>{p.open}</span><span>{p.points}</span><span>{p.overdue ? <Badge tone="danger">{p.overdue}</Badge> : "0"}</span><span>{p.dueSoon}</span></div>))}
                </>)}
            </Card>
            <Card pad={false}>
              <CardHeader title="Hours logged" subtitle={`${fmtMinutes(sum.totalMinutes)} in this range${everyone ? "" : " (yours)"}`} />
              {sum.byPerson.length === 0 ? <EmptyState title="No time logged" text="Nothing was logged in this range." /> : <>
                {sum.byPerson.map(p => <div className="tt-line" key={p.empId}><span>{p.name}</span><div className="tt-bar"><i style={{ width: `${(100 * p.minutes) / maxP}%` }} /></div><b>{fmtMinutes(p.minutes)}</b></div>)}
                <div style={{ padding: "8px 20px 0", fontSize: 12, color: "var(--text-3)" }}>By project</div>
                {sum.byProject.map(p => <div className="tt-line" key={p.projectId}><span>{p.name}</span><div className="tt-bar"><i style={{ width: `${(100 * p.minutes) / maxJ}%` }} /></div><b>{fmtMinutes(p.minutes)}</b></div>)}
              </>}
            </Card>
          </div>
          {load.people.length > 0 && <div style={{ fontSize: 12.5, color: "var(--text-3)" }}>Late = open tasks past their due date. Due soon = due in the next 7 days. Hours in the last 7 days: {load.people.filter(p => p.loggedMinutes7d).map(p => `${p.name} ${fmtMinutes(p.loggedMinutes7d)}`).join(" · ") || "none"}.</div>}
        </>)}
    </div>
  );
}

function Roadmap() {
  const [data, setData] = useState<RoadProject[]>([]);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const load = useCallback(async () => { setFailed(false); try { setData(await svc.getRoadmap()); } catch { setFailed(true); } finally { setLoading(false); } }, []);
  useEffect(() => { void load(); }, [load]);

  const dated = data.flatMap(p => p.sprints).filter(s => s.startDate && s.endDate);
  const t = (s: string) => new Date(`${s}T12:00:00`).getTime();
  const nowT = Date.now();
  const min = dated.length ? Math.min(...dated.map(s => t(s.startDate!)), nowT) - 7 * 86400000 : nowT - 30 * 86400000;
  const max = dated.length ? Math.max(...dated.map(s => t(s.endDate!)), nowT) + 7 * 86400000 : nowT + 60 * 86400000;
  const pos = (ms: number) => `${Math.max(0, Math.min(100, (100 * (ms - min)) / (max - min)))}%`;
  const span = max - min;
  const months: number[] = []; for (let d = new Date(min); d.getTime() < max; d = new Date(d.getFullYear(), d.getMonth() + 1, 1)) months.push(new Date(d.getFullYear(), d.getMonth(), 1).getTime());

  return (
    <Card pad={false}>
      <CardHeader title="Sprint roadmap" subtitle="Every active project's sprints on one timeline. The red line is today." />
      {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message="The roadmap couldn't be loaded." onRetry={() => { setLoading(true); void load(); }} />
        : data.length === 0 ? <EmptyState title="No projects yet" text="Create a project and plan sprints to see them here." />
        : <div className="tt-road">
          <div className="tt-lane"><span /><div style={{ position: "relative", height: 18, fontSize: 11.5, color: "var(--text-3)" }}>{months.map(m => m >= min && <span key={m} style={{ position: "absolute", left: pos(m), whiteSpace: "nowrap" }}>{new Date(m).toLocaleDateString(undefined, new Date(m).getMonth() === 0 ? { month: "short", year: "numeric" } : { month: "short" })}</span>)}</div></div>
          {data.map(p => (
            <div key={p.id}>
              <div className="tt-lane"><span><Link to={`/${ws()}/projects/${p.id}`}><b>{p.name}</b></Link></span>
                <div className="tt-track" aria-label={`${p.name} sprints`}>
                  {p.sprints.filter(s => s.startDate && s.endDate).map(s => {
                    const l = Math.max(0, ((t(s.startDate!) - min) / span) * 100), w = Math.max(2, ((t(s.endDate!) - t(s.startDate!) + 86400000) / span) * 100);
                    return <Link key={s.id} to={`/${ws()}/projects/${p.id}/backlog`} className={`tt-sprint ${s.status}`} style={{ left: `${l}%`, width: `${Math.min(w, 100 - l)}%` }} title={`${s.name}: ${s.done}/${s.issues} done, ${s.points} points${s.goal ? ` · ${s.goal}` : ""}`}>{s.name} · {s.done}/{s.issues}</Link>;
                  })}
                  <span className="tt-today" style={{ left: pos(nowT) }} aria-hidden />
                </div></div>
              {p.sprints.some(s => !s.startDate || !s.endDate) && <div style={{ fontSize: 12, color: "var(--text-3)", padding: "0 0 6px 162px" }}>Not scheduled: {p.sprints.filter(s => !s.startDate || !s.endDate).map(s => s.name).join(", ")}</div>}
              {p.sprints.length === 0 && <div style={{ fontSize: 12, color: "var(--text-3)", padding: "0 0 6px 162px" }}>No sprints yet.</div>}
            </div>))}
        </div>}
    </Card>
  );
}
