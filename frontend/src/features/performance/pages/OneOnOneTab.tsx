/**
 * One-to-one meetings tab: schedule a meeting between a manager and a direct report only, then keep a shared agenda, action items and notes.
 * Agenda and notes are visible only to the two people in the meeting.
 */
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { LuTrash2 } from "react-icons/lu";
import { Alert, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, Select, SkeletonList, Textarea, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import { getChart, type OrgPerson } from "../../org/services/orgService";
import * as svc from "../services/performanceService";
import { pDate, type Meeting } from "../services/performanceService";

export default function OneOnOneTab() {
  const toast = useToast();
  const myEmp = Number(localStorage.getItem("empId") || 0);
  const [list, setList] = useState<Meeting[]>([]); const [people, setPeople] = useState<OrgPerson[]>([]);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [f, setF] = useState({ who: "", date: "" }); const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);

  const load = useCallback(async () => { setFailed(false); try { const [m, p] = await Promise.all([svc.listMeetings(), getChart()]); setList(m); setPeople(p.filter(x => x.empId != null && x.empId !== myEmp)); } catch { setFailed(true); } finally { setLoading(false); } }, [myEmp]);
  useEffect(() => { void load(); }, [load]);

  const schedule = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (!f.who) return setErr("Choose the person."); if (!f.date) return setErr("Choose the date.");
    setSaving(true);
    try { await svc.scheduleMeeting(Number(f.who), f.date); toast.success("One-to-one added."); setF({ who: "", date: "" }); void load(); }
    catch (x) { setErr(errorMessage(x, "We couldn't add that meeting.")); } finally { setSaving(false); }
  };

  return (
    <div className="pf-two">
      <div style={{ display: "grid", gap: 16 }}>
        {loading ? <Card><SkeletonList rows={4} /></Card> : failed ? <Card pad={false}><ErrorState message="Your one-to-ones couldn't be loaded." onRetry={() => { setLoading(true); void load(); }} /></Card>
          : list.length === 0 ? <Card pad={false}><EmptyState title="No one-to-ones yet" text="Add a meeting with your manager or someone who reports to you. Agenda and notes stay between the two of you." /></Card>
          : list.map(m => <MeetingCard key={m.id} m={m} onChange={() => void load()} />)}
      </div>
      <Card pad={false}>
        <CardHeader title="Add a one-to-one" subtitle="Only works between a manager and a direct report." />
        <form className="pf-form" onSubmit={schedule} noValidate>
          {err && <Alert tone="error">{err}</Alert>}
          <Field label="With" required><Select value={f.who} onChange={e => setF({ ...f, who: e.target.value })}><option value="">Choose…</option>{people.map(p => <option key={p.userId} value={p.empId!}>{p.name}</option>)}</Select></Field>
          <Field label="Date" required><Input type="date" value={f.date} onChange={e => setF({ ...f, date: e.target.value })} /></Field>
          <Button type="submit" variant="primary" loading={saving}>Add meeting</Button>
        </form>
      </Card>
    </div>
  );
}

function MeetingCard({ m, onChange }: { m: Meeting; onChange: () => void }) {
  const toast = useToast();
  const [notes, setNotes] = useState(m.notes ?? ""); const [body, setBody] = useState(""); const [kind, setKind] = useState("AGENDA");
  useEffect(() => setNotes(m.notes ?? ""), [m.notes]);
  const fail = (x: unknown) => toast.error(errorMessage(x, "That didn't work."));
  const add = async (e: FormEvent) => { e.preventDefault(); if (body.trim().length < 2) return; try { await svc.addItem(m.id, kind, body.trim()); setBody(""); onChange(); } catch (x) { fail(x); } };
  return (
    <Card pad={false}>
      <CardHeader title={`With ${m.with}`} subtitle={pDate(m.date)} actions={<Badge>{m.iAmManager ? "You are the manager" : "Your manager"}</Badge>} />
      <div style={{ padding: "0 20px 16px", display: "grid", gap: 12 }}>
        {(["AGENDA", "ACTION"] as const).map(k => (
          <div className="pf-box" key={k}><h4>{k === "AGENDA" ? "Agenda" : "Action items"}</h4>
            {m.items.filter(i => i.kind === k).length === 0 && <small style={{ color: "var(--text-3)" }}>Nothing yet.</small>}
            {m.items.filter(i => i.kind === k).map(i => (
              <label className={`pf-item${i.done ? " done" : ""}`} key={i.id}>
                <input type="checkbox" checked={i.done} onChange={e => void svc.tickItem(i.id, e.target.checked).then(onChange).catch(fail)} />
                <span style={{ flex: 1 }}>{i.body} <small style={{ color: "var(--text-3)" }}>· {i.by}</small></span>
                <Button type="button" size="sm" variant="ghost" aria-label="Delete item" onClick={() => void svc.deleteItem(i.id).then(onChange).catch(fail)}><LuTrash2 size={14} /></Button>
              </label>))}
          </div>))}
        <form className="pf-sub" onSubmit={add}>
          <Select aria-label="Type" value={kind} onChange={e => setKind(e.target.value)} style={{ width: 130 }}><option value="AGENDA">Agenda</option><option value="ACTION">Action</option></Select>
          <Input aria-label="New item" style={{ flex: 1, minWidth: 160 }} value={body} maxLength={300} onChange={e => setBody(e.target.value)} placeholder="Add a topic or action" />
          <Button type="submit" variant="secondary" size="sm" disabled={body.trim().length < 2}>Add</Button>
        </form>
        <Field label="Private notes" hint="Only you and the other person can read these."><Textarea rows={3} maxLength={2000} value={notes} onChange={e => setNotes(e.target.value)} /></Field>
        <div><Button size="sm" variant="secondary" disabled={notes === (m.notes ?? "")} onClick={() => void svc.saveNotes(m.id, notes).then(() => { toast.success("Notes saved."); onChange(); }).catch(fail)}>Save notes</Button></div>
      </div>
    </Card>
  );
}
