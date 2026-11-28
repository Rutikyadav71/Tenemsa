import { useEffect, useRef, useState, type FormEvent, type KeyboardEvent } from "react";
import { Link } from "react-router-dom";
import { LuSearch } from "react-icons/lu";
import { lookupWorkspace, getRememberedWorkspace, rememberWorkspace, searchWorkspaces } from "../services/companyService";
import type { WorkspaceLookup } from "../../../shared/types/models";
import { errorMessage } from "../../../shared/lib/errors";
import { Alert, CompanyLogo } from "../../../shared/ui";
import AuthLayout from "../../auth/components/AuthLayout";
import "./workspace.css";

/** Type a company name (or address): matching companies appear with their logos; pick yours and carry on. */
export default function FindWorkspacePage() {
  const [q, setQ] = useState(getRememberedWorkspace());
  const [results, setResults] = useState<WorkspaceLookup[]>([]);
  const [picked, setPicked] = useState<WorkspaceLookup | null>(null);
  const [searching, setSearching] = useState(false);
  const [searched, setSearched] = useState(false);
  const [error, setError] = useState("");
  const [active, setActive] = useState(-1);
  const seq = useRef(0);

  useEffect(() => {
    const term = q.trim();
    setActive(-1);
    if (picked && picked.name === term) return;
    if (term.length < 2) { setResults([]); setSearched(false); setSearching(false); return; }
    setSearching(true);
    const ctl = new AbortController(); const mine = ++seq.current;
    const t = setTimeout(async () => {
      try {
        const list = await searchWorkspaces(term, ctl.signal);
        if (mine !== seq.current) return;
        // Someone who types the exact address should still find it even if the company isn't publicly listed.
        if (!list.some(w => w.slug === term.toLowerCase()) && /^[a-z0-9-]{3,}$/.test(term.toLowerCase())) {
          const exact = await lookupWorkspace(term).catch(() => null);
          if (exact && mine === seq.current) list.unshift(exact);
        }
        if (mine !== seq.current) return;
        setResults(list); setError("");
      } catch (e) {
        if (!ctl.signal.aborted && mine === seq.current) setError(errorMessage(e, "We couldn't search right now. Try again."));
      } finally { if (mine === seq.current) { setSearching(false); setSearched(true); } }
    }, 220);
    return () => { clearTimeout(t); ctl.abort(); };
  }, [q, picked]);

  const choose = (w: WorkspaceLookup) => { setPicked(w); setQ(w.name); setResults([]); rememberWorkspace(w.slug); };

  const onKey = (e: KeyboardEvent<HTMLInputElement>) => {
    if (!results.length) return;
    if (e.key === "ArrowDown") { e.preventDefault(); setActive(a => (a + 1) % results.length); }
    if (e.key === "ArrowUp") { e.preventDefault(); setActive(a => (a <= 0 ? results.length - 1 : a - 1)); }
    if (e.key === "Enter" && active >= 0) { e.preventDefault(); choose(results[active]); }
    if (e.key === "Escape") setResults([]);
  };
  const submit = (e: FormEvent) => { e.preventDefault(); if (results.length === 1) choose(results[0]); };

  const showEmpty = searched && !searching && !results.length && !picked && q.trim().length >= 2;

  return (
    <AuthLayout title="Find your workspace" subtitle="Start typing your company's name. We'll show matching workspaces.">
      <form className="au-form" onSubmit={submit} noValidate role="search">
        {error && <Alert tone="error">{error}</Alert>}
        <div className="ws-box">
          <LuSearch className="ws-ico" size={17} aria-hidden="true" />
          <input className="ws-input" value={q} autoFocus autoCapitalize="none" autoComplete="off" spellCheck={false} placeholder="Company name or address, e.g. Northwind"
            role="combobox" aria-expanded={results.length > 0} aria-controls="ws-list" aria-autocomplete="list" aria-label="Company name or workspace address"
            onChange={e => { setQ(e.target.value); setPicked(null); }} onKeyDown={onKey} />
          {searching && <span className="ws-spin" aria-hidden="true" />}
        </div>
        {results.length > 0 && (
          <ul id="ws-list" className="ws-list" role="listbox" aria-label="Matching workspaces">
            {results.map((w, i) => (
              <li key={w.slug} role="option" aria-selected={i === active}>
                <button type="button" className={`ws-item${i === active ? " on" : ""}`} onClick={() => choose(w)} onMouseEnter={() => setActive(i)}>
                  <CompanyLogo name={w.name} logoUrl={w.logoUrl} color={w.brandColor} size={38} />
                  <span className="ws-meta"><strong>{w.name}</strong><small>{w.slug}</small></span>
                </button>
              </li>
            ))}
          </ul>
        )}
        {showEmpty && <p className="ws-empty">No workspace matches “{q.trim()}”. Check the spelling, or ask your administrator for the exact address.</p>}
      </form>

      {picked && (
        <div className="ws-picked" aria-live="polite">
          <div className="ws-picked-head">
            <CompanyLogo name={picked.name} logoUrl={picked.logoUrl} color={picked.brandColor} size={48} />
            <div><small>Workspace selected</small><strong>{picked.name}</strong></div>
          </div>
          <div className="au-row" style={{ flexWrap: "nowrap" }}>
            <Link className="tn-btn tn-btn-secondary" style={{ flex: 1 }} to={`/auth/employee?workspace=${encodeURIComponent(picked.slug)}`}>I'm an employee</Link>
            <Link className="tn-btn tn-btn-primary" style={{ flex: 1 }} to={`/auth/admin?workspace=${encodeURIComponent(picked.slug)}`}>I'm an admin</Link>
          </div>
        </div>
      )}

      <div className="au-switch">
        <span>New to Tenemsa? <Link className="au-link" to="/register">Create a workspace</Link></span>
        <Link className="au-link" to="/">Back to home</Link>
      </div>
    </AuthLayout>
  );
}
