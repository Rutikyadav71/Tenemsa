import { LuBanknote } from "react-icons/lu";
import { Badge } from "../../../shared/ui";
import * as svc from "../services/jobsService";
import type { Pay } from "../services/jobsService";

export default function PayBadges({ job }: { job: Pay }) {
  const pay = svc.salaryText(job);
  return (<>
    {job.workMode !== "ONSITE" && <Badge tone="success">{svc.MODE_LABEL[job.workMode]}</Badge>}
    {pay && <Badge><LuBanknote aria-hidden="true" /> {pay}</Badge>}
  </>);
}
