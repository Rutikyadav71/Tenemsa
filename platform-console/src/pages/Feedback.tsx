/**
 * Platform feedback inbox: everything users across all companies sent from the app, with filters, summary charts and a list of wished-for features.
 * Opening an item marks it read; the team can set a status, write a private note (team only) and a public reply that the sender sees in the app.
 */
import { useCallback, useEffect, useState } from "react";
import { api, errText, fmtDate, type Page } from "../api/client";
import { Alert, Badge, Button, Field, Input, Modal, PageHead, Pager, Select, Skeleton, Stat, Textarea } from "../components/ui";

interface Item {
  id: number; companyId: number; companyName: string; submitterName: string; submitterRole: string | null; rating: number; category: string; area: string;
  message: string; wantedFeatures: string | null; pagePath: string | null; status: string; adminNote: string | null; publicReply: string | null;
  handledBy: string | null; createdAt: string; updatedAt: string;
}
interface Summary {
  total: number; averageRating: number; newCount: number; byStatus: Record<string, number>; byCategory: Record<string, number>;
  byArea: Record<string, number>; byRating: Record<string, number>; trend: { day: string; count: number; average: number }[];
}
interface Wish { id: number; companyName: string; wish: string; createdAt: string }

const STATUS = ["NEW", "READ", "PLANNED", "DONE", "DECLINED"];
const tone = { NEW: "accent", READ: "info", PLANNED: "warning", DONE: "success", DECLINED: "neutral" } as Record<string, "accent" | "info" | "warning" | "success" | "neutral">;
const label = (s: string) => s.charAt(0) + s.slice(1).toLowerCase();
const stars = (n: number) => "★".repeat(n) + "☆".repeat(5 - n);
const q = (o: Record<string, string>) => Object.entries(o).filter(([, v]) => v).map(([k, v]) => `${k}=${encodeURIComponent(v)}`).join("&");

function Dist({ title, data, order }: { title: string; data: Record<string, number>; order?: string[] }) {
  const keys = order ? order.filter(k => k in data || true) : Object.keys(data);
  const max = Math.max(1, ...keys.map(k => data[k] || 0));
  return (
    <section className="tn-card tn-card-pad" style={{ display: "grid", gap: 10 }}>
      <h2 className="tn-card-title">{title}</h2>
      {keys.map(k => (
        <div key={k} className="fbc-row"><span>{title === "Ratings" ? `${k} ★` : label(k)}</span>
          <div className="fbc-track"><div className="fbc-fill" style={{ width: `${((data[k] || 0) / max) * 100}%` }} /></div><b>{data[k] || 0}</b></div>
      ))}
    </section>
  );
}

export default function Feedback() {
  const [tab, setTab] = useState<"inbox" | "overview" | "wishes">("inbox");
  const [status, setStatus] = useState(""), [category, setCategory] = useState(""), [rating, setRating] = useState(""), [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [list, setList] = useState<Page<Item> | null>(null), [sum, setSum] = useState<Summary | null>(null), [wishes, setWishes] = useState<Wish[] | null>(null);
  const [err, setErr] = useState<string | null>(null), [open, setOpen] = useState<Item | null>(null);

  const loadSummary = useCallback(() => api<Summary>("/api/platform/feedback/summary").then(setSum).catch(e => setErr(errText(e))), []);
  const loadList = useCallback(() => api<Page<Item>>(`/api/platform/feedback?${q({ status, category, rating, q: search, page: String(page), size: "12" })}`).then(setList).catch(e => setErr(errText(e))), [status, category, rating, search, page]);

  useEffect(() => { loadSummary(); }, [loadSummary]);
  useEffect(() => { const t = setTimeout(loadList, 200); return () => clearTimeout(t); }, [loadList]);
  useEffect(() => { if (tab === "wishes" && !wishes) api<Wish[]>("/api/platform/feedback/wishes").then(setWishes).catch(e => setErr(errText(e))); }, [tab, wishes]);
  useEffect(() => { setPage(0); }, [status, category, rating, search]);

  async function show(f: Item) {
    setOpen(f);
    if (f.status === "NEW") {
      try { const u = await api<Item>(`/api/platform/feedback/${f.id}`, { method: "PUT", body: { status: "READ" } }); setOpen(u); loadList(); loadSummary(); } catch { /* the inbox still opens */ }
    }
  }

  return (
    <>
      <PageHead title="Feedback" sub="What people across every company say about Tenemsa: ratings, problems, ideas and the features they wish for. Replies appear to the sender inside the app." />
      {err && <Alert>{err}</Alert>}
      <div className="pc-grid" style={{ marginBottom: 14 }}>
        {sum ? <>
          <Stat label="Total feedback" value={sum.total} />
          <Stat label="Average rating" value={sum.total ? `${sum.averageRating} / 5` : "–"} sub={sum.total ? stars(Math.round(sum.averageRating)) : undefined} />
          <Stat label="Unread" value={sum.newCount} tone={sum.newCount ? "warning" : undefined} />
          <Stat label="Planned" value={sum.byStatus.PLANNED || 0} sub={`${sum.byStatus.DONE || 0} done`} />
        </> : <><Skeleton h={92} /><Skeleton h={92} /><Skeleton h={92} /><Skeleton h={92} /></>}
      </div>

      <div className="pc-tabs" role="tablist" aria-label="Feedback views">
        {([["inbox", "Inbox"], ["overview", "Overview"], ["wishes", "Feature wishes"]] as const).map(([id, l]) => (
          <button key={id} role="tab" aria-selected={tab === id} className={`pc-tab${tab === id ? " on" : ""}`} onClick={() => setTab(id)}>{l}</button>
        ))}
      </div>

      {tab === "inbox" && (
        <section className="tn-card">
          <div className="tn-card-head pc-filters">
            <Input type="search" placeholder="Search message, company or person…" aria-label="Search feedback" value={search} onChange={e => setSearch(e.target.value)} />
            <Select aria-label="Status" value={status} onChange={e => setStatus(e.target.value)}><option value="">All statuses</option>{STATUS.map(s => <option key={s} value={s}>{label(s)}</option>)}</Select>
            <Select aria-label="Kind" value={category} onChange={e => setCategory(e.target.value)}><option value="">All kinds</option><option value="IDEA">Ideas</option><option value="PROBLEM">Problems</option><option value="PRAISE">Praise</option><option value="QUESTION">Questions</option></Select>
            <Select aria-label="Rating" value={rating} onChange={e => setRating(e.target.value)}><option value="">Any rating</option>{[5, 4, 3, 2, 1].map(n => <option key={n} value={n}>{n} stars</option>)}</Select>
          </div>
          {!list ? <div style={{ padding: 16 }}><Skeleton h={160} /></div> : (
            <div className="pc-table-wrap">
              <table className="pc-table">
                <thead><tr><th>Rating</th><th>Feedback</th><th>From</th><th>Kind</th><th>Status</th><th>When</th></tr></thead>
                <tbody>
                  {list.content.map(f => (
                    <tr key={f.id} className={`fbc-tr${f.status === "NEW" ? " unread" : ""}`} onClick={() => show(f)} tabIndex={0} onKeyDown={e => { if (e.key === "Enter") show(f); }} aria-label={`Open feedback from ${f.submitterName}`}>
                      <td className="fbc-stars" aria-label={`${f.rating} out of 5`}>{stars(f.rating)}</td>
                      <td className="fbc-msg">{f.message.length > 110 ? f.message.slice(0, 107) + "…" : f.message}</td>
                      <td><b>{f.submitterName}</b><br /><span className="pc-muted">{f.companyName}</span></td>
                      <td>{label(f.category)}<br /><span className="pc-muted">{label(f.area)}</span></td>
                      <td><Badge tone={tone[f.status]}>{label(f.status)}</Badge></td>
                      <td className="pc-muted">{fmtDate(f.createdAt)}</td>
                    </tr>
                  ))}
                  {list.content.length === 0 && <tr><td colSpan={6} className="pc-muted" style={{ padding: 24 }}>No feedback matches.</td></tr>}
                </tbody>
              </table>
            </div>
          )}
          {list && <Pager page={list.page} pages={list.totalPages} onPage={setPage} />}
        </section>
      )}

      {tab === "overview" && sum && (
        <div className="pc-two">
          <Dist title="Ratings" data={sum.byRating} order={["5", "4", "3", "2", "1"]} />
          <Dist title="Kinds" data={sum.byCategory} />
          <Dist title="Status" data={sum.byStatus} order={STATUS} />
          <Dist title="Areas people write about" data={sum.byArea} />
          <section className="tn-card tn-card-pad" style={{ display: "grid", gap: 8 }}>
            <h2 className="tn-card-title">Last 30 days</h2>
            {sum.trend.length === 0 ? <span className="pc-muted">No feedback in the last 30 days.</span> : (
              <ul className="pc-list">{sum.trend.map(t => <li key={t.day}><div><b>{t.day}</b></div><span>{t.count} {t.count === 1 ? "message" : "messages"} · average {t.average} ★</span></li>)}</ul>
            )}
          </section>
        </div>
      )}

      {tab === "wishes" && (
        <section className="tn-card">
          <div className="tn-card-head"><h2 className="tn-card-title">What people wish Tenemsa had</h2></div>
          {!wishes ? <div style={{ padding: 16 }}><Skeleton h={120} /></div> : (
            <ul className="pc-list">
              {wishes.map(w => <li key={w.id}><div><b style={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>{w.wish}</b><span>{w.companyName} · {fmtDate(w.createdAt)}</span></div></li>)}
              {wishes.length === 0 && <li className="pc-muted">No feature wishes yet.</li>}
            </ul>
          )}
        </section>
      )}

      {open && <Detail item={open} onClose={() => setOpen(null)} onSaved={u => { setOpen(u); loadList(); loadSummary(); }} />}
    </>
  );
}

function Detail({ item, onClose, onSaved }: { item: Item; onClose: () => void; onSaved: (i: Item) => void }) {
  const [status, setStatus] = useState(item.status), [note, setNote] = useState(item.adminNote || ""), [reply, setReply] = useState(item.publicReply || "");
  const [busy, setBusy] = useState(false), [err, setErr] = useState<string | null>(null), [saved, setSaved] = useState(false);
  useEffect(() => { setStatus(item.status); setNote(item.adminNote || ""); setReply(item.publicReply || ""); }, [item.id, item.status, item.adminNote, item.publicReply]);

  async function save() {
    setBusy(true); setErr(null); setSaved(false);
    try { onSaved(await api<Item>(`/api/platform/feedback/${item.id}`, { method: "PUT", body: { status, adminNote: note, publicReply: reply } })); setSaved(true); }
    catch (e) { setErr(errText(e)); } finally { setBusy(false); }
  }

  return (
    <Modal title={`Feedback from ${item.submitterName}`} onClose={onClose} footer={<><Button onClick={onClose}>Close</Button><Button variant="primary" loading={busy} onClick={save}>Save</Button></>}>
      <div style={{ display: "grid", gap: 12 }}>
        <div><span className="fbc-stars">{stars(item.rating)}</span> <span className="pc-muted">· {label(item.category)} · {label(item.area)}</span></div>
        <div className="pc-muted">{item.companyName} · {item.submitterRole ? label(item.submitterRole) + " · " : ""}{fmtDate(item.createdAt)}{item.pagePath ? ` · from ${item.pagePath}` : ""}</div>
        <p style={{ margin: 0, whiteSpace: "pre-wrap", overflowWrap: "anywhere", lineHeight: 1.6 }}>{item.message}</p>
        {item.wantedFeatures && <p style={{ margin: 0, whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}><b>Wishes:</b> {item.wantedFeatures}</p>}
        <hr style={{ border: 0, borderTop: "1px solid var(--hairline)", width: "100%" }} />
        {err && <Alert>{err}</Alert>}
        {saved && <Alert tone="success">Saved. {reply && reply !== (item.publicReply || "") ? "The sender was notified in the app." : ""}</Alert>}
        <Field label="Status"><Select value={status} onChange={e => setStatus(e.target.value)}>{STATUS.filter(s => s !== "NEW" || item.status === "NEW").map(s => <option key={s} value={s}>{label(s)}</option>)}</Select></Field>
        <Field label="Reply to the sender" hint="Shown to them in the app and sent as a notification. 1,000 characters at most."><Textarea rows={3} maxLength={1000} value={reply} onChange={e => setReply(e.target.value)} /></Field>
        <Field label="Private note" hint="Only the Tenemsa team sees this."><Textarea rows={2} maxLength={2000} value={note} onChange={e => setNote(e.target.value)} /></Field>
        {item.handledBy && <span className="pc-muted">Last handled by {item.handledBy}</span>}
      </div>
    </Modal>
  );
}
