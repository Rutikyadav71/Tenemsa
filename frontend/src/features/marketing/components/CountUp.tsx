import { useEffect, useState } from "react";
import { useInView } from "./Reveal";

/** A number that counts up to its value when it scrolls into view. */
export default function CountUp({ to, suffix = "" }: { to: number; suffix?: string }) {
  const [ref, shown] = useInView<HTMLSpanElement>(0.4);
  const [n, setN] = useState(() => (typeof matchMedia !== "undefined" && matchMedia("(prefers-reduced-motion: reduce)").matches ? to : 0));
  useEffect(() => {
    if (!shown || n === to) return;
    const start = performance.now(), dur = 1100;
    let raf = requestAnimationFrame(function tick(t) {
      const k = Math.min(1, (t - start) / dur);
      setN(Math.round(to * (1 - Math.pow(1 - k, 3))));
      if (k < 1) raf = requestAnimationFrame(tick);
    });
    return () => cancelAnimationFrame(raf);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [shown, to]);
  return <span ref={ref}>{n}{suffix}</span>;
}
