import { useEffect, useState } from "react";
import { Alert, Badge, Button, ErrorState, Modal, SkeletonList, useToast } from "../../../shared/ui";
import * as svc from "../services/interviewService";
import type { Report } from "../services/interviewService";

/** The scorecards of one interview in one view, with a plain-language summary. HR and admins only. */
export default function ReportModal({ interviewId, onClose }: { interviewId: number; onClose: () => void }) {
  const toast = useToast();
  const [r, setR] = useState<Report | null>(null); const [failed, setFailed] = useState(false);
  useEffect(() => { svc.getReport(interviewId).then(setR).catch(() => setFailed(true)); }, [interviewId]);
  const copy = async () => { if (!r) return; try { await navigator.clipboard.writeText(r.text); toast.success("Report copied."); } catch { toast.error("Copy didn't work. Use Print instead."); } };
  const s = r?.summary; const v = s ? svc.VERDICT[s.verdict] : null;
  return (
    <Modal open title="Interview report" description={r ? `${r.interview.round} with ${r.interview.candidate}, ${svc.when(r.interview.startsAt)}` : undefined} size="lg" onClose={onClose}
      footer={r ? <><Button variant="ghost" onClick={() => window.print()}>Print</Button><Button variant="secondary" onClick={() => void copy()}>Copy as text</Button></> : undefined}>
      {failed ? <ErrorState message="The report couldn't be loaded." /> : !r || !s || !v ? <SkeletonList rows={3} /> : (
        <div className="iv-form iv-report">
          <div className="iv-sum">
            <div><b>{s.averageRating ?? "-"}</b><span>average rating (of 5)</span></div>
            <div><b>{s.submitted}/{s.expected}</b><span>scorecards in</span></div>
            <div><Badge tone={v.tone}>{v.label}</Badge><span>panel verdict</span></div>
          </div>
          {s.split && <Alert tone="info">The panel is split: some interviewers recommend hiring and others do not. Talk it through before deciding.</Alert>}
          {r.pending.length > 0 && <Alert tone="info">Still waiting for: {r.pending.join(", ")}.</Alert>}
          {r.scorecards.map(c => (
            <article className="iv-card" key={c.empId}>
              <header><b>{c.name}</b><Badge>{c.rating} / 5</Badge><Badge tone={c.recommendation.endsWith("YES") ? "success" : "danger"}>{svc.RECOMMENDATIONS.find(x => x.value === c.recommendation)?.label}</Badge></header>
              {c.strengths && <p><strong>Strengths:</strong> {c.strengths}</p>}
              {c.concerns && <p><strong>Concerns:</strong> {c.concerns}</p>}
              {c.notes && <p><strong>Notes:</strong> {c.notes}</p>}
            </article>
          ))}
          {r.scorecards.length === 0 && <small>No scorecards yet.</small>}
          <small className="iv-foot">This summary supports the decision. A person makes it.</small>
        </div>)}
    </Modal>
  );
}
