/**
 * Ready-made HR reports (headcount, leave, attendance, helpdesk, assets) with CSV download.
 * The full export of all company data is offered only to users with the company:manage permission.
 */
import { useCallback, useEffect, useState } from "react";
import { LuDownload } from "react-icons/lu";
import { Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, PageHeader, Select, SkeletonList, useToast } from "../../../shared/ui";
import { can } from "../../../shared/lib/roles";
import { errorMessage } from "../../../shared/lib/errors";
import * as svc from "../services/reportService";
import type { ReportInfo, ReportTable } from "../services/reportService";
import "./reports.css";

const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;

/** Ready-made HR reports with CSV download, and a full export of the company's data. */
export default function ReportsPage() {
  const toast = useToast();
  const [infos, setInfos] = useState<ReportInfo[]>([]); const [key, setKey] = useState("headcount");
  const [from, setFrom] = useState(iso(new Date(Date.now() - 29 * 864e5))); const [to, setTo] = useState(iso(new Date())); const [year, setYear] = useState(new Date().getFullYear());
  const [table, setTable] = useState<ReportTable | null>(null); const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(""); const [busy, setBusy] = useState(false);
  const owner = can("company:manage");
  const info = infos.find(i => i.key === key);

  useEffect(() => { svc.listReports().then(setInfos).catch(() => setFailed("Reports couldn't be loaded.")); }, []);
  const params = useCallback(() => ({ from: info?.usesRange ? from : undefined, to: info?.usesRange ? to : undefined, year: info?.usesYear ? year : undefined }), [info, from, to, year]);
  const load = useCallback(async () => {
    if (!info) return;
    setLoading(true); setFailed("");
    try { setTable(await svc.runReport(key, params())); } catch (x) { setTable(null); setFailed(errorMessage(x, "This report couldn't be built.")); } finally { setLoading(false); }
  }, [info, key, params]);
  useEffect(() => { void load(); }, [load]);

  const run = async (fn: () => Promise<void>, ok: string) => { setBusy(true); try { await fn(); toast.success(ok); } catch (x) { toast.error(errorMessage(x, "The download failed.")); } finally { setBusy(false); } };

  return (
    <div className="rp-page">
      <PageHeader title="Reports" subtitle="Headcount, leave, attendance, helpdesk and assets, ready to read or download."
        actions={owner ? <Button variant="secondary" icon={<LuDownload size={15} />} loading={busy} onClick={() => void run(svc.downloadAll, "Export downloaded.")}>Export all company data</Button> : undefined} />
      <div className="rp-layout">
        <Card pad={false}>
          <div className="rp-list">
            {infos.map(i => <button key={i.key} className="rp-item" aria-current={i.key === key} onClick={() => setKey(i.key)}><b>{i.title}</b><small>{i.description}</small></button>)}
          </div>
        </Card>
        <Card pad={false}>
          <CardHeader title={table?.title ?? info?.title ?? "Report"} actions={<Button size="sm" variant="secondary" icon={<LuDownload size={15} />} disabled={!info || !!failed} loading={busy} onClick={() => void run(() => svc.downloadCsv(key, params()), "CSV downloaded.")}>Download CSV</Button>} />
          {info && (info.usesRange || info.usesYear) && (
            <div className="rp-tools">
              {info.usesRange && <><Field label="From"><Input type="date" value={from} max={to} onChange={e => setFrom(e.target.value)} /></Field><Field label="To"><Input type="date" value={to} min={from} onChange={e => setTo(e.target.value)} /></Field></>}
              {info.usesYear && <Field label="Year"><Select value={year} onChange={e => setYear(Number(e.target.value))}>{[0, 1, 2, 3].map(n => { const y = new Date().getFullYear() - n; return <option key={y} value={y}>{y}</option>; })}</Select></Field>}
            </div>
          )}
          {table?.note && <p className="rp-note">{table.note}</p>}
          {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message={failed} onRetry={() => void load()} />
            : !table || table.rows.length === 0 ? <EmptyState title="Nothing to show" text="There is no data for these choices yet." />
            : <div className="rp-scroll"><table className="rp-table"><thead><tr>{table.columns.map(c => <th key={c}>{c}</th>)}</tr></thead>
              <tbody>{table.rows.map((r, i) => <tr key={i}>{r.map((c, j) => <td key={j}>{c}</td>)}</tr>)}</tbody></table></div>}
        </Card>
      </div>
    </div>
  );
}
