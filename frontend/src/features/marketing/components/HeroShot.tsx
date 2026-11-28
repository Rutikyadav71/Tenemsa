import { useEffect, useRef } from "react";
import { LuCalendarCheck, LuSparkles, LuTrendingUp } from "react-icons/lu";
import Shot from "./Shot";

/** The hero picture: the real dashboard that tilts gently as you scroll, with chips floating around it. */
export default function HeroShot() {
  const ref = useRef<HTMLDivElement | null>(null);
  useEffect(() => {
    const el = ref.current;
    if (!el || matchMedia("(prefers-reduced-motion: reduce)").matches) return;
    let raf = 0;
    const tick = () => {
      raf = 0;
      const k = Math.min(1, Math.max(0, window.scrollY / 520));
      el.style.setProperty("--k", k.toFixed(3));
    };
    const onScroll = () => { if (!raf) raf = requestAnimationFrame(tick); };
    tick();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => { window.removeEventListener("scroll", onScroll); if (raf) cancelAnimationFrame(raf); };
  }, []);
  return (
    <div className="mk-hero-shot" ref={ref}>
      <div className="mk-tilt"><Shot name="dashboard" priority /></div>
      <div className="mk-chip mk-chip-a" aria-hidden="true"><span className="ic amber"><LuCalendarCheck size={16} /></span><div><b>3 leave requests</b><small>waiting for a decision</small></div></div>
      <div className="mk-chip mk-chip-b" aria-hidden="true"><span className="ic green"><LuTrendingUp size={16} /></span><div><b>92% attendance</b><small>last 30 days</small></div></div>
      <div className="mk-chip mk-chip-c" aria-hidden="true"><span className="ic accent"><LuSparkles size={16} /></span><div><b>Ask Tenemsa AI</b><small>14 days of leave left</small></div></div>
    </div>
  );
}
