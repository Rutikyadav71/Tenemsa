import { useState } from "react";
import { Alert, Button, Field, Modal, Select, Textarea, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import * as svc from "../services/interviewService";
import type { Interview, Recommendation } from "../services/interviewService";

/** One interviewer's scorecard. Saved once per person; saving again replaces it. */
export default function FeedbackModal({ interview, onClose, onDone }: { interview: Interview; onClose: () => void; onDone: (i: Interview) => void }) {
  const toast = useToast();
  const [rating, setRating] = useState(0); const [rec, setRec] = useState<Recommendation | "">("");
  const [strengths, setStrengths] = useState(""); const [concerns, setConcerns] = useState(""); const [notes, setNotes] = useState("");
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  const save = async () => {
    if (!rating) return setErr("Rate the candidate from 1 to 5.");
    if (!rec) return setErr("Choose your recommendation.");
    setSaving(true); setErr("");
    try { onDone(await svc.submitFeedback(interview.id, { rating, recommendation: rec, strengths: strengths.trim() || undefined, concerns: concerns.trim() || undefined, notes: notes.trim() || undefined })); toast.success("Thank you. Your scorecard was saved."); }
    catch (x) { setErr(errorMessage(x, "We couldn't save your scorecard.")); } finally { setSaving(false); }
  };
  return (
    <Modal open title="Your scorecard" description={`${interview.round} with ${interview.candidate}`} size="lg" onClose={onClose} dismissible={!saving}
      footer={<><Button variant="ghost" onClick={onClose} disabled={saving}>Close</Button><Button variant="primary" loading={saving} onClick={() => void save()}>Submit scorecard</Button></>}>
      <div className="iv-form">
        {err && <Alert tone="error">{err}</Alert>}
        <Alert tone="info">Be specific and stick to what you saw. HR sees every scorecard together; other interviewers do not see yours.</Alert>
        <Field label="Overall rating">
          <div className="iv-stars" role="radiogroup" aria-label="Rating">
            {[1, 2, 3, 4, 5].map(n => <button key={n} type="button" role="radio" aria-checked={rating === n} className={n <= rating ? "on" : ""} onClick={() => setRating(n)}>{n}</button>)}
            <small>{["", "Poor", "Below the bar", "Meets the bar", "Strong", "Outstanding"][rating]}</small>
          </div>
        </Field>
        <Field label="Your recommendation"><Select value={rec} onChange={e => setRec(e.target.value as Recommendation)}><option value="">Choose…</option>{svc.RECOMMENDATIONS.map(r => <option key={r.value} value={r.value}>{r.label}</option>)}</Select></Field>
        <Field label="Strengths"><Textarea rows={3} maxLength={1500} value={strengths} onChange={e => setStrengths(e.target.value)} /></Field>
        <Field label="Concerns"><Textarea rows={3} maxLength={1500} value={concerns} onChange={e => setConcerns(e.target.value)} /></Field>
        <Field label="Other notes (optional)"><Textarea rows={2} maxLength={3000} value={notes} onChange={e => setNotes(e.target.value)} /></Field>
      </div>
    </Modal>
  );
}
