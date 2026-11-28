import { useState, type FormEvent } from "react";
import { Alert, Button, Field, Input, Modal, Select } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import * as svc from "../services/jobsService";
import type { Filters } from "../services/jobsService";

/** Email alerts for a search. No account: the person confirms their address from an email, and every email has a one-click unsubscribe. */
export default function JobAlertModal({ filters, onClose }: { filters: Filters; onClose: () => void }) {
  const [email, setEmail] = useState(""); const [freq, setFreq] = useState<"DAILY" | "WEEKLY">("DAILY"); const [website, setWebsite] = useState("");
  const [busy, setBusy] = useState(false); const [err, setErr] = useState(""); const [sent, setSent] = useState(false);
  const watching = [filters.q && `"${filters.q}"`, filters.department, filters.type && svc.TYPE_LABEL[filters.type], filters.workMode && svc.MODE_LABEL[filters.workMode], filters.location && `in ${filters.location}`, filters.company && `at ${filters.company}`].filter(Boolean).join(", ");
  const submit = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]{2,}$/.test(email.trim())) return setErr("Enter a valid email address.");
    setBusy(true);
    try { await svc.createAlert({ email: email.trim(), keywords: filters.q, location: filters.location, workMode: filters.workMode, type: filters.type, department: filters.department, company: filters.company, frequency: freq, website }); setSent(true); }
    catch (x) { setErr(errorMessage(x, "We couldn't create the alert. Please try again.")); } finally { setBusy(false); }
  };
  return (
    <Modal open title="Get new jobs by email" description={watching ? `Watching: ${watching}` : undefined} size="sm" onClose={onClose} dismissible={!busy}
      footer={sent ? <Button variant="primary" onClick={onClose}>Done</Button> : <><Button variant="ghost" onClick={onClose} disabled={busy}>Cancel</Button><Button variant="primary" loading={busy} onClick={e => void submit(e as unknown as FormEvent)}>Create alert</Button></>}>
      {sent ? <Alert tone="success">Check your inbox. We sent a message to {email.trim()}; click the button in it to turn the alert on. Nothing is sent until you do.</Alert> : (
        <form onSubmit={submit} noValidate style={{ display: "grid", gap: 12 }}>
          {err && <Alert tone="error">{err}</Alert>}
          <Field label="Your email"><Input type="email" value={email} maxLength={160} autoComplete="email" onChange={e => setEmail(e.target.value)} /></Field>
          <Field label="How often"><Select value={freq} onChange={e => setFreq(e.target.value as "DAILY" | "WEEKLY")}><option value="DAILY">Daily (only when there are new jobs)</option><option value="WEEKLY">Weekly summary</option></Select></Field>
          <div aria-hidden="true" style={{ position: "absolute", left: -9999, width: 1, height: 1, overflow: "hidden" }}><label>Leave empty<input tabIndex={-1} autoComplete="off" value={website} onChange={e => setWebsite(e.target.value)} /></label></div>
          <small style={{ color: "var(--text-3)" }}>You can stop the emails with one click from any of them. We use your address only for this alert.</small>
        </form>)}
    </Modal>
  );
}
