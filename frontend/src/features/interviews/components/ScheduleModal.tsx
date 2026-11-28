/**
 * Modal to schedule a new interview for a candidate, or move an existing interview to another time.
 */
import { useEffect, useMemo, useState, type FormEvent } from "react";
import { Alert, Button, Field, Input, Modal, Select, Textarea, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import { listPeople } from "../../projects/services/projectService";
import * as svc from "../services/interviewService";
import type { Interview, Mode } from "../services/interviewService";

const pad = (n: number) => String(n).padStart(2, "0");
const localInput = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`;

/** Schedule a new interview for a candidate, or move an existing one to another time. */
export default function ScheduleModal({ candidateId, candidateName, existing, onClose, onDone }: {
  candidateId?: number; candidateName?: string; existing?: Interview; onClose: () => void; onDone: (i: Interview) => void;
}) {
  const toast = useToast();
  const tomorrow = useMemo(() => { const d = new Date(); d.setDate(d.getDate() + 1); d.setHours(11, 0, 0, 0); return d; }, []);
  const [people, setPeople] = useState<{ empId: number; name: string }[]>([]);
  const [round, setRound] = useState(existing?.round ?? "Technical round");
  const [at, setAt] = useState(localInput(existing ? new Date(existing.startsAt) : tomorrow));
  const [mins, setMins] = useState(existing?.durationMin ?? 45);
  const [mode, setMode] = useState<Mode>(existing?.mode ?? "MEET");
  const [panel, setPanel] = useState<number[]>([]);
  const [url, setUrl] = useState(""); const [where, setWhere] = useState(""); const [notes, setNotes] = useState("");
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  useEffect(() => { if (!existing) listPeople().then(p => setPeople(p)).catch(() => setErr("The list of colleagues couldn't be loaded.")); }, [existing]);
  const online = svc.MODES.find(m => m.value === mode)?.online;

  const save = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (!at) return setErr("Pick a date and time.");
    if (new Date(at).getTime() < Date.now()) return setErr("Pick a time in the future.");
    if (!existing && panel.length === 0) return setErr("Choose at least one interviewer.");
    setSaving(true);
    try {
      const res = existing
        ? await svc.rescheduleInterview(existing.id, svc.toInstant(at), mins)
        : await svc.scheduleInterview({ candidateId: candidateId!, round: round.trim(), startsAt: svc.toInstant(at), durationMin: mins, mode, interviewers: panel,
            location: where.trim() || undefined, meetingUrl: url.trim() || undefined, notes: notes.trim() || undefined });
      toast.success(existing ? "Interview moved. Everyone was told." : "Interview scheduled. The candidate and panel were told.");
      onDone(res);
    } catch (x) { setErr(errorMessage(x, "We couldn't schedule that.")); } finally { setSaving(false); }
  };

  return (
    <Modal open title={existing ? "Move interview" : "Schedule interview"} description={existing ? `${existing.round} with ${existing.candidate}` : candidateName} size="lg" onClose={onClose} dismissible={!saving}
      footer={<><Button variant="ghost" onClick={onClose} disabled={saving}>Close</Button><Button variant="primary" loading={saving} onClick={e => void save(e as unknown as FormEvent)}>{existing ? "Move" : "Schedule"}</Button></>}>
      <form className="iv-form" noValidate onSubmit={e => void save(e)}>
        {err && <Alert tone="error">{err}</Alert>}
        {!existing && <Field label="Round"><Input value={round} maxLength={60} onChange={e => setRound(e.target.value)} /></Field>}
        <div className="iv-grid">
          <Field label="Date and time" hint="In your own time zone. Everyone sees it in theirs."><Input type="datetime-local" value={at} onChange={e => setAt(e.target.value)} /></Field>
          <Field label="Length"><Select value={mins} onChange={e => setMins(Number(e.target.value))}>{[30, 45, 60, 90, 120].map(m => <option key={m} value={m}>{m} minutes</option>)}</Select></Field>
        </div>
        {!existing && <>
          <Field label="How will it happen?" hint={online ? "Tenemsa creates the meeting through your connected app and sends everyone the link." : undefined}>
            <Select value={mode} onChange={e => setMode(e.target.value as Mode)}>{svc.MODES.map(m => <option key={m.value} value={m.value}>{m.label}</option>)}</Select>
          </Field>
          {mode === "ONSITE" && <Field label="Where"><Input value={where} maxLength={200} placeholder="Office, floor, room" onChange={e => setWhere(e.target.value)} /></Field>}
          {mode === "OTHER" && <Field label="Meeting link"><Input value={url} maxLength={500} placeholder="https://…" onChange={e => setUrl(e.target.value)} /></Field>}
          <Field label="Interviewers" hint="Colleagues who will meet the candidate and fill in a scorecard afterwards.">
            <div className="iv-people" role="group" aria-label="Interviewers">
              {people.map(p => <label key={p.empId}><input type="checkbox" checked={panel.includes(p.empId)} onChange={() => setPanel(s => s.includes(p.empId) ? s.filter(x => x !== p.empId) : [...s, p.empId].slice(0, 8))} /> {p.name}</label>)}
              {people.length === 0 && <small>Loading…</small>}
            </div>
          </Field>
          <Field label="Note for the panel (optional)"><Textarea rows={2} maxLength={1000} value={notes} onChange={e => setNotes(e.target.value)} /></Field>
        </>}
      </form>
    </Modal>
  );
}
