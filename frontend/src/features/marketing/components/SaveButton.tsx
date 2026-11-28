import { LuBookmark, LuBookmarkCheck } from "react-icons/lu";
import { useSavedJobs } from "../services/savedJobs";

export default function SaveButton({ jobId, label = false }: { jobId: number; label?: boolean }) {
  const { has, toggle } = useSavedJobs();
  const saved = has(jobId);
  return (
    <button type="button" className="tn-btn tn-btn-ghost tn-btn-sm" aria-pressed={saved} aria-label={saved ? "Remove from saved jobs" : "Save job"} onClick={() => toggle(jobId)}>
      {saved ? <LuBookmarkCheck aria-hidden="true" /> : <LuBookmark aria-hidden="true" />}{label && (saved ? " Saved" : " Save")}
    </button>
  );
}
