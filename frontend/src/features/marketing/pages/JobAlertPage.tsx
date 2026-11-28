import { useEffect, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { Alert, Button, SkeletonList } from "../../../shared/ui";
import PublicLayout from "../components/PublicLayout";
import { alertAction } from "../services/jobsService";

/** Landing page for the links inside alert emails. The action runs on a button press so mail scanners that pre-open links can't unsubscribe or confirm anyone. */
export default function JobAlertPage({ action }: { action: "confirm" | "unsubscribe" }) {
  const token = useSearchParams()[0].get("token") ?? "";
  const [state, setState] = useState<"ready" | "working" | "done" | "bad">(token ? "ready" : "bad");
  useEffect(() => { document.title = `${action === "confirm" ? "Confirm" : "Stop"} job alert | Tenemsa`; }, [action]);
  const run = () => { setState("working"); alertAction(action, token).then(ok => setState(ok ? "done" : "bad")).catch(() => setState("bad")); };
  const confirm = action === "confirm";
  return (
    <PublicLayout>
      <section className="mk-page mk-narrow jb">
        <h1>{confirm ? "Turn on your job alert" : "Stop job alert emails"}</h1>
        {state === "working" && <SkeletonList rows={1} />}
        {state === "ready" && (<><p className="mk-lead">{confirm ? "One click and we'll start sending new jobs that match your search." : "Click below and this alert will stop. You won't get any more emails from it."}</p>
          <Button variant="primary" onClick={run}>{confirm ? "Yes, send me new jobs" : "Stop these emails"}</Button></>)}
        {state === "done" && <Alert tone="success">{confirm ? "Your alert is on. We'll email you when matching jobs appear." : "Done. This alert has been removed."}</Alert>}
        {state === "bad" && <Alert tone="warning">This link is not valid any more. It may already have been used, or the alert was removed.</Alert>}
        <p className="mk-more"><Link to="/jobs">Browse jobs</Link></p>
      </section>
    </PublicLayout>
  );
}
