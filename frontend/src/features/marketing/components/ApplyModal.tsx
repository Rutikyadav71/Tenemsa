import { useState, type FormEvent } from "react";
import { Alert, Button, Field, Input, Modal, Textarea } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import * as svc from "../services/careersService";

/** The application form, shared by a company's careers page and the global jobs board. */
export default function ApplyModal({ slug, company, job, onClose, onDone }: { slug: string; company: string; job: { id: number; title: string }; onClose: () => void; onDone: (m: string) => void }) {
  const [name, setName] = useState(""); const [email, setEmail] = useState(""); const [phone, setPhone] = useState(""); const [cover, setCover] = useState("");
  const [cv, setCv] = useState<File | null>(null); const [website, setWebsite] = useState(""); const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  const submit = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (name.trim().length < 2) return setErr("Enter your full name.");
    if (!/^[^@\s]+@[^@\s]+\.[^@\s]{2,}$/.test(email.trim())) return setErr("Enter a valid email address.");
    if (cv && cv.size > 5 * 1024 * 1024) return setErr("Your CV is larger than 5 MB.");
    setSaving(true);
    try { await svc.applyForJob({ slug, openingId: job.id, name: name.trim(), email: email.trim(), phone: phone.trim(), cover: cover.trim(), website, cv }); onDone(`Thank you. Your application for ${job.title} was sent to ${company}. Check your email for a confirmation.`); }
    catch (x) { setErr(errorMessage(x, "We couldn't send your application. Please try again.")); } finally { setSaving(false); }
  };
  return (
    <Modal open title={`Apply: ${job.title}`} description={company} size="md" onClose={onClose} dismissible={!saving}
      footer={<><Button variant="ghost" onClick={onClose} disabled={saving}>Cancel</Button><Button variant="primary" loading={saving} onClick={e => void submit(e as unknown as FormEvent)}>Send application</Button></>}>
      <form onSubmit={submit} noValidate style={{ display: "grid", gap: 12 }}>
        {err && <Alert tone="error">{err}</Alert>}
        <Field label="Full name"><Input value={name} maxLength={120} autoComplete="name" onChange={e => setName(e.target.value)} /></Field>
        <Field label="Email"><Input type="email" value={email} maxLength={160} autoComplete="email" onChange={e => setEmail(e.target.value)} /></Field>
        <Field label="Phone (optional)"><Input value={phone} maxLength={30} autoComplete="tel" onChange={e => setPhone(e.target.value)} /></Field>
        <Field label="CV (optional)" hint="PDF, DOC or DOCX, up to 5 MB."><input type="file" accept=".pdf,.doc,.docx" onChange={e => setCv(e.target.files?.[0] ?? null)} /></Field>
        <Field label="Cover note (optional)"><Textarea rows={4} maxLength={1400} value={cover} onChange={e => setCover(e.target.value)} /></Field>
        <div aria-hidden="true" style={{ position: "absolute", left: -9999, width: 1, height: 1, overflow: "hidden" }}>
          <label>Leave this empty<input tabIndex={-1} autoComplete="off" value={website} onChange={e => setWebsite(e.target.value)} /></label>
        </div>
        <small style={{ color: "var(--text-3)" }}>We share your details only with {company}'s hiring team.</small>
      </form>
    </Modal>
  );
}
