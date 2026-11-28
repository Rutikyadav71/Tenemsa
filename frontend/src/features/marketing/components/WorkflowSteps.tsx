import { useEffect, useRef } from "react";
import { STEPS } from "../content";
import Reveal from "./Reveal";

/** The four-step story as a vertical timeline. The line draws itself as the page scrolls and each step number pops in. */
export default function WorkflowSteps({ detailed = false }: { detailed?: boolean }) {
  const ol = useRef<HTMLOListElement | null>(null);
  useEffect(() => {
    const el = ol.current; if (!el) return;
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) { el.style.setProperty("--p", "1"); return; }
    let raf = 0;
    const update = () => {
      raf = 0;
      const r = el.getBoundingClientRect();
      const p = Math.min(1, Math.max(0, (window.innerHeight * 0.65 - r.top) / r.height));
      el.style.setProperty("--p", p.toFixed(3));
    };
    const onScroll = () => { if (!raf) raf = requestAnimationFrame(update); };
    update();
    window.addEventListener("scroll", onScroll, { passive: true });
    window.addEventListener("resize", onScroll);
    return () => { window.removeEventListener("scroll", onScroll); window.removeEventListener("resize", onScroll); if (raf) cancelAnimationFrame(raf); };
  }, []);
  return (
    <ol className="mk-steps" ref={ol}>
      {STEPS.map((s, i) => (
        <li key={s.n}>
          <Reveal delay={i * 60} className="mk-step" variant="left">
            <span className="mk-step-n" aria-hidden="true">{s.n}</span>
            <div>
              <div className="mk-step-who">{s.who}</div>
              <h3>{s.title}</h3>
              <p>{s.text}</p>
              {detailed && <ul>{s.points.map(p => <li key={p}>{p}</li>)}</ul>}
            </div>
          </Reveal>
        </li>
      ))}
    </ol>
  );
}
