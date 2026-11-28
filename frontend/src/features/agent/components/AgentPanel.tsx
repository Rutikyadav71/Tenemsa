import { useCallback, useEffect, useState } from "react";
import { Alert, Badge, Button, Textarea, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import * as svc from "../services/agentService";
import type { Proposal } from "../services/agentService";

/** Approve-first agent for one ticket: it suggests steps, a person picks which to apply. Nothing changes before "Approve". */
export default function AgentPanel({ ticketId, candidateId, closed, onApplied }: { ticketId?: number; candidateId?: number; closed: boolean; onApplied: () => void }) {
  const subjectId = (ticketId ?? candidateId) as number;
  const forCandidate = candidateId != null;
  const toast = useToast();
  const [list, setList] = useState<Proposal[]>([]);
  const [busy, setBusy] = useState(false);
  const [picked, setPicked] = useState<number[]>([]);
  const [reply, setReply] = useState("");
  const pending = list.find(p => p.status === "PENDING");
  const last = list.find(p => p.status !== "PENDING");

  const load = useCallback(async () => { try { setList(await (forCandidate ? svc.candidateProposals(subjectId) : svc.ticketProposals(subjectId))); } catch { /* the panel is optional */ } }, [subjectId, forCandidate]);
  useEffect(() => { void load(); }, [load]);
  useEffect(() => {
    if (pending) { setPicked(pending.actions.map((_, i) => i)); setReply(pending.actions.find(a => a.type === "REPLY")?.reply ?? ""); }
  }, [pending?.id]); // eslint-disable-line react-hooks/exhaustive-deps

  const run = async (fn: () => Promise<unknown>, ok: string, applied = false) => {
    setBusy(true);
    try { await fn(); toast.success(ok); await load(); if (applied) onApplied(); } catch (x) { toast.error(errorMessage(x, "That didn't work.")); } finally { setBusy(false); }
  };
  const toggle = (i: number) => setPicked(p => p.includes(i) ? p.filter(x => x !== i) : [...p, i]);
  const replyIndex = pending ? pending.actions.findIndex(a => a.type === "REPLY") : -1;

  return (
    <div className="hd-agent" style={{ margin: "14px 0", padding: 12, border: "1px solid var(--border)", borderRadius: 10, background: "var(--surface-2, transparent)" }}>
      <div style={{ display: "flex", alignItems: "center", gap: 8, flexWrap: "wrap" }}>
        <b>AI agent</b><Badge tone="accent">Approve first</Badge>
        {!pending && !closed && <Button size="sm" variant="secondary" loading={busy} style={{ marginLeft: "auto" }}
          onClick={() => void run(() => (forCandidate ? svc.proposeForCandidate(subjectId) : svc.proposeForTicket(subjectId)), "The agent has a suggestion for you.")}>Suggest next steps</Button>}
      </div>
      {!pending && last && <small style={{ display: "block", marginTop: 8, color: "var(--text-3)" }}>Last suggestion {last.status.toLowerCase()}{last.outcome ? `: ${last.outcome}` : "."}</small>}
      {!pending && !last && <small style={{ display: "block", marginTop: 8, color: "var(--text-3)" }}>The agent reads this ticket and proposes steps. You choose which ones happen.</small>}
      {pending && (
        <div style={{ marginTop: 10 }}>
          <p style={{ margin: "0 0 8px" }}>{pending.summary}</p>
          {pending.actions.map((a, i) => (
            <label key={i} style={{ display: "flex", gap: 8, alignItems: "flex-start", padding: "6px 0" }}>
              <input type="checkbox" checked={picked.includes(i)} onChange={() => toggle(i)} aria-label={svc.describe(a)} />
              <span><b>{svc.describe(a)}</b>{a.reason && <small style={{ display: "block", color: "var(--text-3)" }}>{a.reason}</small>}
                {a.type === "CREATE_TASK" && a.description && <small style={{ display: "block", color: "var(--text-3)" }}>{a.description}</small>}</span>
            </label>))}
          {replyIndex >= 0 && picked.includes(replyIndex) && <Textarea rows={3} maxLength={1500} aria-label="Reply the agent will send" value={reply} onChange={e => setReply(e.target.value)} />}
          <Alert tone="info">Approving applies only the ticked steps, as you. Read them first: a rejection or a reply reaches real people.</Alert>
          <div className="hd-actions" style={{ marginTop: 8 }}>
            <Button variant="primary" loading={busy} disabled={picked.length === 0 || (replyIndex >= 0 && picked.includes(replyIndex) && reply.trim().length < 2)}
              onClick={() => void run(() => svc.approveProposal(pending.id, picked, replyIndex >= 0 && picked.includes(replyIndex) ? reply.trim() : undefined), "Done. The steps were applied.", true)}>Approve {picked.length} step{picked.length === 1 ? "" : "s"}</Button>
            <Button variant="ghost" disabled={busy} onClick={() => void run(() => svc.rejectProposal(pending.id), "Suggestion rejected.")}>Reject</Button>
          </div>
        </div>)}
    </div>
  );
}
