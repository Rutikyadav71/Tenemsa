/**
 * Peer feedback tab: send praise or a suggestion to a colleague (optionally anonymous) and read what you received or sent.
 * A "My team" view shows feedback your direct reports received.
 */
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Alert, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Select, SkeletonList, Tabs, Textarea, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import { getChart, type OrgPerson } from "../../org/services/orgService";
import * as svc from "../services/performanceService";
import { pDate, type PeerItem } from "../services/performanceService";

type View = "received" | "given" | "team";

export default function PeerTab() {
  const toast = useToast();
  const myEmp = Number(localStorage.getItem("empId") || 0);
  const [people, setPeople] = useState<OrgPerson[]>([]); const [view, setView] = useState<View>("received");
  const [list, setList] = useState<PeerItem[]>([]); const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [f, setF] = useState({ to: "", kind: "PRAISE", message: "", anonymous: false }); const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);

  useEffect(() => { getChart().then(p => setPeople(p.filter(x => x.empId != null && x.empId !== myEmp))).catch(() => undefined); }, [myEmp]);
  const load = useCallback(async () => { setFailed(false); setLoading(true); try { setList(await svc.feedbackList(view)); } catch { setFailed(true); } finally { setLoading(false); } }, [view]);
  useEffect(() => { void load(); }, [load]);

  const send = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (!f.to) return setErr("Choose a colleague.");
    if (f.message.trim().length < 5) return setErr("Write at least 5 characters.");
    setSaving(true);
    try { await svc.giveFeedback({ toEmpId: Number(f.to), kind: f.kind, message: f.message.trim(), anonymous: f.anonymous }); toast.success("Sent."); setF({ ...f, message: "" }); if (view === "given") void load(); }
    catch (x) { setErr(errorMessage(x, "We couldn't send that.")); } finally { setSaving(false); }
  };

  return (
    <div className="pf-two">
      <Card pad={false}>
        <CardHeader title="Feedback" />
        <div style={{ padding: "0 20px" }}><Tabs label="Feedback" value={view} onChange={setView} tabs={[{ id: "received", label: "Received" }, { id: "given", label: "Sent" }, { id: "team", label: "My team" }]} /></div>
        {loading ? <div style={{ padding: 20 }}><SkeletonList rows={3} /></div> : failed ? <ErrorState message="Feedback couldn't be loaded." onRetry={() => void load()} />
          : list.length === 0 ? <EmptyState title="Nothing here yet" text={view === "received" ? "Praise and suggestions from colleagues appear here." : view === "given" ? "Feedback you send appears here." : "Feedback your direct reports received appears here."} />
          : list.map(x => (
            <div className="pf-msg" key={x.id}>
              <div className="pf-sub"><Badge tone={x.kind === "PRAISE" ? "success" : "info"}>{x.kind === "PRAISE" ? "Praise" : "Suggestion"}</Badge><b style={{ fontSize: 13 }}>{view === "received" ? `From ${x.from}` : view === "given" ? `To ${x.to}` : `${x.from} → ${x.to}`}</b>{x.anonymous && view === "given" && <Badge>Anonymous</Badge>}</div>
              <p>{x.message}</p><small>{pDate(x.at)}</small>
            </div>))}
      </Card>
      <Card pad={false}>
        <CardHeader title="Send feedback" subtitle="Be specific and kind. They will be notified." />
        <form className="pf-form" onSubmit={send} noValidate>
          {err && <Alert tone="error">{err}</Alert>}
          <Field label="Colleague" required><Select value={f.to} onChange={e => setF({ ...f, to: e.target.value })}><option value="">Choose…</option>{people.map(p => <option key={p.userId} value={p.empId!}>{p.name}</option>)}</Select></Field>
          <Field label="Type"><Select value={f.kind} onChange={e => setF({ ...f, kind: e.target.value })}><option value="PRAISE">Praise</option><option value="SUGGESTION">Suggestion to improve</option></Select></Field>
          <Field label="Message" required><Textarea rows={4} maxLength={1000} value={f.message} onChange={e => setF({ ...f, message: e.target.value })} placeholder="What did they do, and what difference did it make?" /></Field>
          <label style={{ display: "flex", gap: 8, alignItems: "center", fontSize: 13.5, color: "var(--text-2)" }}><input type="checkbox" checked={f.anonymous} onChange={e => setF({ ...f, anonymous: e.target.checked })} /> Send without my name</label>
          <Button type="submit" variant="primary" loading={saving}>Send</Button>
        </form>
      </Card>
    </div>
  );
}
