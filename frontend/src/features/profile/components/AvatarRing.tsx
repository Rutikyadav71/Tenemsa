import { useEffect, useState, type ReactNode } from "react";

/** A progress ring drawn around the profile photo. It fills up when the page opens (instantly for people who ask for less motion). */
export default function AvatarRing({ percent, size = 128, children }: { percent: number | null; size?: number; children: ReactNode }) {
  const [shown, setShown] = useState(0);
  useEffect(() => {
    if (percent == null) return;
    const id = requestAnimationFrame(() => setShown(percent));
    return () => cancelAnimationFrame(id);
  }, [percent]);
  const r = size / 2 - 4, c = 2 * Math.PI * r;
  return (
    <div className="pr-ring" style={{ width: size, height: size }}>
      {percent != null && (
        <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} aria-hidden="true">
          <circle cx={size / 2} cy={size / 2} r={r} className="pr-ring-track" />
          <circle cx={size / 2} cy={size / 2} r={r} className="pr-ring-bar" strokeDasharray={c} strokeDashoffset={c * (1 - shown / 100)} transform={`rotate(-90 ${size / 2} ${size / 2})`} />
        </svg>
      )}
      <div className="pr-ring-inner" style={{ inset: percent != null ? 9 : 0 }}>{children}</div>
      {percent != null && <span className="pr-ring-pct" aria-label={`Profile ${percent} percent complete`}>{percent}%</span>}
    </div>
  );
}
