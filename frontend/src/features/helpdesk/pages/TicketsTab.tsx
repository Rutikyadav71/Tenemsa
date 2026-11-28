/**
 * Tickets tab of the helpdesk. Support agents (the agent prop) see all tickets by default plus a summary of open, unassigned and stale ones; everyone else sees only their own tickets.
 * Search is debounced so the list is not reloaded on every keystroke.
 */
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Alert, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, Modal, Select, SkeletonList, Textarea, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import AgentPanel from "../../agent/components/AgentPanel";
import { getChart, type OrgPerson } from "../../org/services/orgService";
import * as svc from "../services/helpdeskService";
import { hTime, label, STATUS_TONE, type Ticket, type TicketDetail, type TicketStatus } from "../services/helpdeskService";

const PRIORITY_TONE = { LOW: "neutral", MEDIUM: "info", HIGH: "danger" } as const;

export default function TicketsTab({ agent }: { agent: boolean }) {
  const [scope, setScope] = useState<"mine" | "all">(agent ? "all" : "mine");
  const [status, setStatus] = useState("ACTIVE"); const [q, setQ] = useState("");
  const [list, setList] = useState<Ticket[]>([]); const [sum, setSum] = useState<svc.DeskSummary | null>(null);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [creating, setCreating] = useState(false); const [openId, setOpenId] = useState<number | null>(null);

  const load = useCallback(async () => {
    setFailed(false); setLoading(true);
    try { setList(await svc.listTickets(scope, status, q)); if (agent) setSum(await svc.deskSummary()); } catch { setFailed(true); } finally { setLoading(false); }
  }, [scope, status, q, agent]);
  useEffect(() => { const t = setTimeout(() => void load(), q ? 250 : 0); return () => clearTimeout(t); }, [load, q]);

  return (
    <>
      {agent && sum && (
        <div className="hd-stats">
          <div className="hd-stat"><b>{sum.OPEN}</b><span>Open</span></div><div className="hd-stat"><b>{sum.IN_PROGRESS}</b><span>In progress</span></div>
          <div className="hd-stat"><b>{sum.unassigned}</b><span>Unassigned</span></div><div className="hd-stat"><b>{sum.stale}</b><span>Waiting 3+ days</span></div>
        </div>
      )}
      <Card pad={false}>
        <CardHeader title={scope === "all" ? "All tickets" : "My tickets"} subtitle="Ask IT, HR, finance or facilities for help." actions={<Button variant="primary" onClick={() => setCreating(true)}>New ticket</Button>} />
        <div className="hd-tools">
          {agent && <Select aria-label="Whose tickets" style={{ width: 150 }} value={scope} onChange={e => setScope(e.target.value as "mine" | "all")}><option value="all">Everyone's</option><option value="mine">Mine</option></Select>}
          <Select aria-label="Status" style={{ width: 150 }} value={status} onChange={e => setStatus(e.target.value)}>
            <option value="ACTIVE">Active</option><option value="">All</option>{(["OPEN", "IN_PROGRESS", "WAITING", "RESOLVED", "CLOSED"] as TicketStatus[]).map(s => <option key={s} value={s}>{label(s)}</option>)}
          </Select>
          <Input aria-label="Search" placeholder="Search subject or #" style={{ maxWidth: 220 }} value={q} onChange={e => setQ(e.target.value)} />
        </div>
        {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message="Tickets couldn't be loaded." onRetry={() => void load()} />
          : list.length === 0 ? <EmptyState title="No tickets" text="Raise a ticket and the right team will pick it up." />
          : list.map(t => (
            <button key={t.id} className="hd-row" onClick={() => setOpenId(t.id)}>
              <div className="hd-main"><b>#{t.id} · {t.subject}</b><small>{scope === "all" ? `${t.requester} · ` : ""}{label(t.category)} · updated {hTime(t.updatedAt)}{t.assignee ? ` · ${t.assignee}` : scope === "all" ? " · unassigned" : ""}</small></div>
              <div className="hd-side">{t.stale && <Badge tone="warning">Stale</Badge>}<Badge tone={PRIORITY_TONE[t.priority]}>{label(t.priority)}</Badge><Badge tone={STATUS_TONE[t.status]}>{label(t.status)}</Badge></div>
            </button>))}
      </Card>
      {creating && <NewTicket onClose={() => setCreating(false)} onDone={() => { setCreating(false); void load(); }} />}
      {openId != null && <TicketModal id={openId} agent={agent} onClose={() => { setOpenId(null); void load(); }} />}
    </>
  );
}

function NewTicket({ onClose, onDone }: { onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [f, setF] = useState({ category: "IT", priority: "MEDIUM", subject: "", body: "" }); const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  const save = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (f.subject.trim().length < 5) return setErr("Give the subject at least 5 characters.");
    if (f.body.trim().length < 10) return setErr("Describe the problem in at least 10 characters.");
    setSaving(true);
    try { await svc.createTicket({ ...f, subject: f.subject.trim(), body: f.body.trim() }); toast.success("Ticket raised."); onDone(); }
    catch (x) { setErr(errorMessage(x, "We couldn't raise that ticket.")); } finally { setSaving(false); }
  };
  return (
    <Modal open title="New ticket" onClose={onClose} dismissible={!saving}
      footer={<><Button variant="ghost" onClick={onClose} disabled={saving}>Cancel</Button><Button variant="primary" loading={saving} onClick={e => void save(e as unknown as FormEvent)}>Raise ticket</Button></>}>
      <form className="hd-form" onSubmit={save} noValidate>
        {err && <Alert tone="error">{err}</Alert>}
        <div className="hd-grid2">
          <Field label="Category"><Select value={f.category} onChange={e => setF({ ...f, category: e.target.value })}>{svc.TICKET_CATEGORIES.map(c => <option key={c} value={c}>{label(c)}</option>)}</Select></Field>
          <Field label="Priority"><Select value={f.priority} onChange={e => setF({ ...f, priority: e.target.value })}><option value="LOW">Low</option><option value="MEDIUM">Medium</option><option value="HIGH">High</option></Select></Field>
        </div>
        <Field label="Subject" required><Input maxLength={160} value={f.subject} onChange={e => setF({ ...f, subject: e.target.value })} placeholder="A short summary" /></Field>
        <Field label="What's happening?" required><Textarea rows={5} maxLength={2000} value={f.body} onChange={e => setF({ ...f, body: e.target.value })} placeholder="What you expected, what happened, and anything you tried." /></Field>
      </form>
    </Modal>
  );
}

function TicketModal({ id, agent, onClose }: { id: number; agent: boolean; onClose: () => void }) {
  const toast = useToast();
  const [t, setT] = useState<TicketDetail | null>(null); const [failed, setFailed] = useState(false); const [people, setPeople] = useState<OrgPerson[]>([]);
  const [text, setText] = useState(""); const [internal, setInternal] = useState(false); const [busy, setBusy] = useState(false);
  const load = useCallback(async () => { try { setT(await svc.getTicket(id)); } catch { setFailed(true); } }, [id]);
  useEffect(() => { void load(); }, [load]);
  useEffect(() => { if (agent) getChart().then(p => setPeople(p.filter(x => x.empId != null))).catch(() => undefined); }, [agent]);

  const run = async (fn: () => Promise<unknown>, ok?: string) => { setBusy(true); try { await fn(); if (ok) toast.success(ok); await load(); } catch (x) { toast.error(errorMessage(x, "That didn't work.")); } finally { setBusy(false); } };
  const send = (e: FormEvent) => { e.preventDefault(); if (text.trim().length < 2) return; void run(async () => { await svc.commentTicket(id, text.trim(), internal); setText(""); setInternal(false); }); };
  const closed = t?.status === "CLOSED";

  return (
    <Modal open title={t ? `#${t.id} · ${t.subject}` : "Ticket"} description={t ? `${t.requester} · ${label(t.category)} · raised ${hTime(t.createdAt)}` : undefined} size="lg" onClose={onClose}>
      {failed ? <ErrorState message="This ticket couldn't be loaded." onRetry={() => { setFailed(false); void load(); }} /> : !t ? <SkeletonList rows={3} /> : (
        <>
          <div className="hd-side" style={{ justifyContent: "flex-start", marginBottom: 10 }}><Badge tone={STATUS_TONE[t.status]}>{label(t.status)}</Badge><Badge>{label(t.priority)} priority</Badge>{t.assignee && <Badge tone="accent">{t.assignee}</Badge>}</div>
          <p className="hd-body">{t.body}</p>
          {agent && (
            <div className="hd-grid2" style={{ marginTop: 14 }}>
              <Field label="Status"><Select value={t.status} disabled={busy} onChange={e => void run(() => svc.updateTicket(id, { status: e.target.value }))}>{(["OPEN", "IN_PROGRESS", "WAITING", "RESOLVED", "CLOSED"] as TicketStatus[]).map(s => <option key={s} value={s}>{label(s)}</option>)}</Select></Field>
              <Field label="Assigned to"><Select value={t.assigneeEmpId ?? ""} disabled={busy} onChange={e => void run(() => e.target.value ? svc.updateTicket(id, { assigneeEmpId: Number(e.target.value) }) : svc.updateTicket(id, { unassign: true }))}><option value="">Unassigned</option>{people.map(p => <option key={p.userId} value={p.empId!}>{p.name}</option>)}</Select></Field>
              <Field label="Priority"><Select value={t.priority} disabled={busy} onChange={e => void run(() => svc.updateTicket(id, { priority: e.target.value }))}><option value="LOW">Low</option><option value="MEDIUM">Medium</option><option value="HIGH">High</option></Select></Field>
              <Field label="Category"><Select value={t.category} disabled={busy} onChange={e => void run(() => svc.updateTicket(id, { category: e.target.value }))}>{svc.TICKET_CATEGORIES.map(c => <option key={c} value={c}>{label(c)}</option>)}</Select></Field>
            </div>
          )}
          {agent && <AgentPanel ticketId={id} closed={closed || t.status === "RESOLVED"} onApplied={() => void load()} />}
          <div className="hd-thread">
            {t.comments.length === 0 && <small style={{ color: "var(--text-3)" }}>No replies yet.</small>}
            {t.comments.map(c => (
              <div key={c.id} className={`hd-msg${c.mine ? " mine" : ""}${c.internal ? " internal" : ""}`}>
                <header><b>{c.author}</b>{c.internal && <Badge tone="warning">Internal note</Badge>}<span>{hTime(c.at)}</span></header>
                <p className="hd-body">{c.body}</p>
              </div>))}
          </div>
          {!closed && (
            <form className="hd-form" onSubmit={send} noValidate>
              <Textarea rows={3} maxLength={2000} aria-label="Reply" value={text} onChange={e => setText(e.target.value)} placeholder={internal ? "Only agents will see this note…" : "Write a reply…"} />
              <div className="hd-actions">
                <Button type="submit" variant="primary" loading={busy} disabled={text.trim().length < 2}>{internal ? "Add note" : "Reply"}</Button>
                {agent && <label style={{ display: "flex", gap: 6, alignItems: "center", fontSize: 13.5, color: "var(--text-2)" }}><input type="checkbox" checked={internal} onChange={e => setInternal(e.target.checked)} /> Internal note</label>}
                {t.isRequester && <Button variant="ghost" disabled={busy} onClick={() => void run(() => svc.requesterAction(id, "close"), "Ticket closed.")}>Close ticket</Button>}
              </div>
            </form>
          )}
          {t.isRequester && (t.status === "RESOLVED" || closed) && <div className="hd-actions" style={{ marginTop: 10 }}><Button variant="secondary" disabled={busy} onClick={() => void run(() => svc.requesterAction(id, "reopen"), "Ticket reopened.")}>Reopen</Button></div>}
        </>
      )}
    </Modal>
  );
}
