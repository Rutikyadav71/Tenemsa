/**
 * Interviews page. Panel members see the interviews they are on and fill in scorecards; HR and admins (company:manage or user:update) see every interview with its report.
 * New interviews are scheduled from a candidate in Recruitment.
 */
import { useCallback, useEffect, useMemo, useState } from "react";
import { Badge, Button, Card, EmptyState, ErrorState, PageHeader, Select, SkeletonList, useConfirm, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import { can } from "../../../shared/lib/roles";
import * as svc from "../services/interviewService";
import type { Interview } from "../services/interviewService";
import FeedbackModal from "../components/FeedbackModal";
import ReportModal from "../components/ReportModal";
import ScheduleModal from "../components/ScheduleModal";
import "./interviews.css";

const TONE = { SCHEDULED: "accent", COMPLETED: "success", CANCELLED: "neutral", NO_SHOW: "warning" } as const;
type View = "upcoming" | "feedback" | "past" | "all";

/** Interviews you are on the panel of (scorecards), and for HR and admins every interview with its report. */
export default function InterviewsPage() {
  const toast = useToast(); const confirm = useConfirm();
  const hr = can("company:manage") || can("user:update");
  const [rows, setRows] = useState<Interview[]>([]); const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [view, setView] = useState<View>("upcoming");
  const [fb, setFb] = useState<Interview | null>(null); const [report, setReport] = useState<number | null>(null); const [moving, setMoving] = useState<Interview | null>(null);

  const load = useCallback(async () => {
    setFailed(false);
    try { setRows(await svc.listInterviews()); } catch { setFailed(true); } finally { setLoading(false); }
  }, []);
  useEffect(() => { void load(); }, [load]);

  const shown = useMemo(() => {
    const now = Date.now();
    const mine = (i: Interview) => hr || i.onPanel;
    const live = (i: Interview) => i.status === "SCHEDULED";
    const list = rows.filter(mine).filter(i => {
      if (view === "upcoming") return live(i) && new Date(i.startsAt).getTime() > now - 2 * 3600_000;
      if (view === "feedback") return i.onPanel && !i.mySubmitted && i.status !== "CANCELLED" && new Date(i.startsAt).getTime() < now + 15 * 60_000;
      if (view === "past") return !live(i) || new Date(i.startsAt).getTime() <= now - 2 * 3600_000;
      return true;
    });
    return view === "upcoming" ? [...list].sort((a, b) => a.startsAt.localeCompare(b.startsAt)) : list;
  }, [rows, view, hr]);

  const replace = (i: Interview) => setRows(r => r.map(x => (x.id === i.id ? i : x)));
  const act = async (fn: () => Promise<Interview>, ok: string) => { try { replace(await fn()); toast.success(ok); } catch (x) { toast.error(errorMessage(x, "That didn't work.")); } };
  const cancel = async (i: Interview) => {
    if (await confirm({ title: "Cancel this interview?", message: "The meeting is cancelled and the candidate and panel are told.", confirmLabel: "Cancel interview", tone: "danger" })) await act(() => svc.cancelInterview(i.id), "Interview cancelled.");
  };
  const needMine = rows.filter(i => i.onPanel && !i.mySubmitted && i.status !== "CANCELLED" && new Date(i.startsAt).getTime() < Date.now() + 15 * 60_000).length;

  return (
    <div className="iv-page">
      <PageHeader title="Interviews" subtitle={hr ? "Every interview, who is on the panel and what they thought. Schedule new ones from a candidate in Recruitment." : "Interviews you are on the panel of. After each one, fill in your scorecard."} />
      <div className="iv-bar">
        <Select aria-label="Show" value={view} onChange={e => setView(e.target.value as View)} style={{ maxWidth: 240 }}>
          <option value="upcoming">Upcoming</option><option value="feedback">Needs my scorecard{needMine ? ` (${needMine})` : ""}</option><option value="past">Past and closed</option><option value="all">All</option>
        </Select>
      </div>
      {loading ? <SkeletonList rows={3} /> : failed ? <ErrorState message="Interviews couldn't be loaded." onRetry={() => void load()} /> : shown.length === 0 ? (
        <Card><EmptyState title={view === "feedback" ? "No scorecards waiting" : "Nothing here"} text={view === "feedback" ? "You are all caught up." : hr ? "Open a candidate in Recruitment and choose Schedule interview." : "When you are added to an interview panel it will show here."} /></Card>
      ) : shown.map(i => (
        <Card key={i.id}>
          <div className="iv-row">
            <div className="iv-main">
              <b>{i.round}: {i.candidate}</b>
              <small>{i.opening} · {svc.when(i.startsAt)} · {i.durationMin} min · {svc.modeLabel(i.mode)}{i.location ? ` · ${i.location}` : ""}</small>
              <small>Panel: {i.panel.map(p => `${p.name}${p.submitted ? " ✓" : ""}`).join(", ")}</small>
              {i.notes && <small>Note: {i.notes}</small>}
            </div>
            <div className="iv-side">
              <Badge tone={TONE[i.status]}>{i.status === "NO_SHOW" ? "No-show" : i.status[0] + i.status.slice(1).toLowerCase()}</Badge>
              <div className="iv-actions">
                {i.meetingUrl && i.status === "SCHEDULED" && <a className="tn-btn tn-btn-primary tn-btn-sm iv-join" href={i.meetingUrl} target="_blank" rel="noreferrer noopener">Join</a>}
                {i.onPanel && i.status !== "CANCELLED" && <Button size="sm" variant={i.mySubmitted ? "ghost" : "secondary"} onClick={() => setFb(i)}>{i.mySubmitted ? "Edit my scorecard" : "Scorecard"}</Button>}
                {hr && <Button size="sm" variant="ghost" onClick={() => setReport(i.id)}>Report ({i.feedbackCount}/{i.panel.length})</Button>}
                {hr && i.status === "SCHEDULED" && <>
                  <Button size="sm" variant="ghost" onClick={() => setMoving(i)}>Move</Button>
                  <Button size="sm" variant="ghost" onClick={() => void act(() => svc.setOutcome(i.id, "NO_SHOW"), "Marked as a no-show.")}>No-show</Button>
                  <Button size="sm" variant="ghost" onClick={() => void cancel(i)}>Cancel</Button>
                </>}
              </div>
            </div>
          </div>
        </Card>
      ))}
      {fb && <FeedbackModal interview={fb} onClose={() => setFb(null)} onDone={i => { replace(i); setFb(null); }} />}
      {report != null && <ReportModal interviewId={report} onClose={() => setReport(null)} />}
      {moving && <ScheduleModal existing={moving} onClose={() => setMoving(null)} onDone={i => { replace(i); setMoving(null); }} />}
    </div>
  );
}
