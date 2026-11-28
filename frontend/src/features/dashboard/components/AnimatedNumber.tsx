import { useEffect, useState } from "react";
import { prefersLessMotion } from "../hooks/useInView";

/** Counts up to a number (or a "NN%" text) when it first appears. Anything else is shown as it is. */
export default function AnimatedNumber({ value }: { value: unknown }) {
  const text = value == null ? "" : String(value);
  const m = /^(\d+(?:\.\d+)?)(%?)$/.exec(text);
  const target = m ? Number(m[1]) : NaN;
  const suffix = m ? m[2] : "";
  const decimals = m && m[1].includes(".") ? m[1].split(".")[1].length : 0;
  const [n, setN] = useState(() => (Number.isNaN(target) || prefersLessMotion() ? target : 0));
  useEffect(() => {
    if (Number.isNaN(target) || prefersLessMotion()) { setN(target); return; }
    const start = performance.now(), dur = 900;
    let raf = requestAnimationFrame(function tick(t) {
      const k = Math.min(1, (t - start) / dur);
      setN(target * (1 - Math.pow(1 - k, 3)));
      if (k < 1) raf = requestAnimationFrame(tick);
    });
    return () => cancelAnimationFrame(raf);
  }, [target]);
  if (Number.isNaN(target)) return <>{text || value as string}</>;
  return <>{n.toFixed(decimals)}{suffix}</>;
}
