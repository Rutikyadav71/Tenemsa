import { useEffect } from "react";
import { SkeletonList, Skeleton } from "../../shared/ui";
import { bootHold, bootRelease } from "../../shared/lib/boot";

/** Shown for a moment while a page's code downloads. Inside the app it keeps the sidebar and top bar in place. */
export default function PageLoading({ full = false }: { full?: boolean }) {
  // The full-screen version is what shows while the very first page downloads; keep the start-up screen up until it is gone.
  useEffect(() => { if (!full) return; bootHold(); return bootRelease; }, [full]);
  return (
    <div role="status" aria-live="polite" aria-label="Loading" style={full ? { minHeight: "60vh", display: "grid", alignContent: "center", maxWidth: 520, margin: "0 auto", padding: 24, gap: 12 } : { display: "grid", gap: 12, paddingTop: 8 }}>
      <Skeleton width="40%" height={26} />
      <SkeletonList rows={4} />
    </div>
  );
}
