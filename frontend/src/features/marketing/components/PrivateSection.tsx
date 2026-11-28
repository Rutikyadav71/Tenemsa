import { LuBuilding2, LuDatabase, LuLock, LuShieldCheck } from "react-icons/lu";
import Reveal from "./Reveal";

/** A small animated diagram of the multi-tenant idea: each company has its own walled workspace. */
export default function PrivateSection() {
  return (
    <section className="mk-section mk-private" aria-labelledby="private">
      <div className="mk-private-copy">
        <Reveal variant="left">
          <span className="mk-kicker">Private by design</span>
          <h2 id="private">Your company's data stays your company's</h2>
          <p className="mk-lead" style={{ textAlign: "left", margin: "0 0 18px" }}>Every company gets its own workspace and its own database. There is nothing to misconfigure, because there is nothing shared.</p>
          <ul className="mk-checks">
            <li><LuShieldCheck size={18} aria-hidden="true" />Roles limit what each person sees, and the server checks again on every request</li>
            <li><LuLock size={18} aria-hidden="true" />Passwords are hashed and sessions expire</li>
            <li><LuDatabase size={18} aria-hidden="true" />Every important change is written to an audit log</li>
          </ul>
        </Reveal>
      </div>
      <Reveal variant="right">
        <div className="mk-tenants" role="img" aria-label="Diagram: three companies, each inside its own walled workspace with its own database">
          {["Northwind Labs", "Acme Studio", "Fable Foods"].map((n, i) => (
            <div key={n} className="mk-tenant" style={{ ["--i" as string]: i }}>
              <span className="lock"><LuLock size={14} /></span>
              <LuBuilding2 size={22} />
              <b>{n}</b>
              <small>own workspace · own data</small>
              <i className="db" />
            </div>
          ))}
          <svg className="mk-tenant-wall" viewBox="0 0 100 4" preserveAspectRatio="none" aria-hidden="true"><line x1="0" y1="2" x2="100" y2="2" /></svg>
        </div>
      </Reveal>
    </section>
  );
}
