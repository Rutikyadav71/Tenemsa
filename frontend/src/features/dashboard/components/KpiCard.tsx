import type { ReactNode } from "react";
import { Link } from "react-router-dom";
import { LuArrowUpRight } from "react-icons/lu";
import { Skeleton } from "../../../shared/ui";
import AnimatedNumber from "./AnimatedNumber";

interface Props {
  label: string;
  value: ReactNode;
  hint?: string;
  icon: ReactNode;
  tone?: "default" | "warn" | "bad" | "good";
  to?: string;
  loading?: boolean;
  /** 0 to 100: draws a thin progress bar under the number (used for rates). */
  progress?: number | null;
}

/** One headline number. Linked cards go to the screen where the number can be acted on. */
export default function KpiCard({ label, value, hint, icon, tone = "default", to, loading, progress }: Props) {
  const body = (
    <>
      <div className="top"><span>{label}</span><span className="ic" aria-hidden="true">{icon}</span></div>
      {loading ? <Skeleton width={70} height={28} /> : <div className="val"><AnimatedNumber value={value} /></div>}
      {hint && !loading && <div className="hint">{hint}</div>}
      {progress != null && !loading && <div className="bar" aria-hidden="true"><i style={{ width: `${Math.max(0, Math.min(100, progress))}%` }} /></div>}
      {to && <LuArrowUpRight className="go" size={14} aria-hidden="true" />}
    </>
  );
  const cls = `db-kpi ${tone === "default" ? "" : tone}`;
  return to ? <Link to={to} className={cls}>{body}</Link> : <div className={cls}>{body}</div>;
}
