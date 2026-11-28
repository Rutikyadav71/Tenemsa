import { useCallback, useEffect, useState } from "react";
import { Badge, Button, Card, CardHeader, EmptyState, ErrorState, Modal, PageHeader, SkeletonList } from "../../../shared/ui";
import * as svc from "../services/payrollService";
import { inr, periodLabel, type Payslip } from "../services/payrollService";
import "./payroll.css";

/** Every person sees their own published payslips; they can print or save one as PDF from the browser. */
export default function PayslipsPage() {
  const [list, setList] = useState<Payslip[] | null>(null); const [failed, setFailed] = useState(false); const [open, setOpen] = useState<Payslip | null>(null);
  const load = useCallback(() => { setFailed(false); svc.myPayslips().then(setList).catch(() => setFailed(true)); }, []);
  useEffect(() => { load(); }, [load]);
  return (
    <div className="pr-page">
      <PageHeader title="My payslips" subtitle="Your pay for each month, once your company has published it." />
      <Card pad={false}>
        <CardHeader title="Payslips" />
        {failed ? <ErrorState message="Your payslips couldn't be loaded." onRetry={load} /> : !list ? <div style={{ padding: 20 }}><SkeletonList rows={3} /></div>
          : list.length === 0 ? <EmptyState title="No payslips yet" text="Your payslip appears here after payroll is finalised." />
          : list.map(p => <button key={p.id} className="pr-row" onClick={() => setOpen(p)}><div className="pr-main"><b>{periodLabel(p.period ?? "")}</b><small>{p.paidDays} of {p.daysInPeriod} days paid</small></div><div className="pr-side"><Badge tone="success">{inr(p.netPay)}</Badge></div></button>)}
      </Card>
      {open && <SlipModal p={open} onClose={() => setOpen(null)} />}
    </div>
  );
}

function SlipModal({ p, onClose }: { p: Payslip; onClose: () => void }) {
  const row = (k: string, v: number, bold = false) => <><dt className={bold ? "total" : undefined}>{k}</dt><dd className={bold ? "total" : undefined}>{inr(v)}</dd></>;
  return (
    <Modal open title="Payslip" size="lg" onClose={onClose} footer={<Button variant="secondary" onClick={() => window.print()}>Print or save as PDF</Button>}>
      <div className="pr-slip pr-print">
        <h3>{p.name}</h3>
        <small style={{ color: "var(--text-3)" }}>{periodLabel(p.period ?? "")} · {p.paidDays} of {p.daysInPeriod} days paid{p.lopDays > 0 ? ` (${p.lopDays} days loss of pay)` : ""}</small>
        <div className="pr-cols">
          <div><h4 style={{ margin: "14px 0 0", fontSize: 13, color: "var(--text-2)" }}>Earnings</h4><dl>{row("Basic", p.basic)}{row("HRA", p.hra)}{row("Special allowance", p.special)}{p.other > 0 && row("Other allowances", p.other)}{row("Gross pay", p.gross, true)}</dl></div>
          <div><h4 style={{ margin: "14px 0 0", fontSize: 13, color: "var(--text-2)" }}>Deductions</h4><dl>{row("Provident fund", p.pfEmployee)}{p.esiEmployee > 0 && row("ESI", p.esiEmployee)}{p.profTax > 0 && row("Professional tax", p.profTax)}{row("Income tax (TDS)", p.tds)}{row("Total deductions", p.totalDeductions, true)}</dl></div>
        </div>
        <dl><dt className="total" style={{ fontSize: 16 }}>Net pay</dt><dd className="total" style={{ fontSize: 16 }}>{inr(p.netPay)}</dd></dl>
        <small style={{ color: "var(--text-3)" }}>Employer also pays PF {inr(p.pfEmployer)}{p.esiEmployer > 0 ? `, ESI ${inr(p.esiEmployer)}` : ""}. Tax regime: {p.regime === "OLD" ? "old" : "new"}. This is a computer-generated payslip.</small>
      </div>
    </Modal>
  );
}
