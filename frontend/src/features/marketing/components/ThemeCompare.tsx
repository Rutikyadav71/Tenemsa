import { useState } from "react";
import Reveal from "./Reveal";

/** Drag to compare the light and dark versions of the same screen. A range input underneath keeps it keyboard accessible. */
export default function ThemeCompare() {
  const [pos, setPos] = useState(50);
  return (
    <section className="mk-section" aria-labelledby="themes">
      <Reveal><h2 id="themes">Light or dark, your call</h2><p className="mk-lead">Every screen is designed for both. Drag to compare, and each person picks their own.</p></Reveal>
      <Reveal variant="zoom">
        <div className="mk-compare" style={{ ["--pos" as string]: `${pos}%` }}>
          <figure className="mk-frame">
            <div className="mk-frame-bar" aria-hidden="true"><i /><i /><i /><span>northwind.tenemsa.app/employees</span></div>
            <div className="mk-compare-stack">
              <img src="/site/people-light.webp" width={1440} height={900} alt="The employee list in the light theme" loading="lazy" draggable={false} />
              <img className="dark" src="/site/people-dark.webp" width={1440} height={900} alt="The employee list in the dark theme" loading="lazy" draggable={false} />
              <span className="mk-compare-line" aria-hidden="true"><b>↔</b></span>
            </div>
          </figure>
          <input className="mk-compare-range" type="range" min={0} max={100} value={pos} onChange={e => setPos(Number(e.target.value))} aria-label="Compare light and dark theme" />
        </div>
      </Reveal>
    </section>
  );
}
