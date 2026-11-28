# Payroll, India (Phase 12, stage 9)

Company managers (`company:manage`) run payroll. Everyone else sees only their own published payslips under **My payslips**.

> **Check the figures before paying anyone.** Rates and ceilings below were the published ones when this was built (November 2026). They are stored per company and editable under *Payroll > Rules*, because statutory figures change. Have your accountant or CA confirm them.

## Loss of pay
Loss of pay comes from approved unpaid leave, from planned exits (days after the last working day) and, if switched on in Rules, from days marked Absent in attendance. See [workflow-links.md](workflow-links.md).

## Flow
1. **Rules**: PF, ESI and professional tax settings (defaults below).
2. **Salaries**: per person monthly basic, HRA, special and other allowances, tax regime (new by default, or old with declared yearly deductions), and a professional-tax exemption flag. A preview of deductions and net pay is shown.
3. **Monthly run**: creates a *draft* payslip for every active person with a salary and a joining date on or before the month end. Loss-of-pay (LOP) days come from approved **unpaid** leave (weekdays) and joining mid-month, and can be edited per person while the run is a draft.
4. **Finalise**: locks the run, notifies employees (in-app), and makes payslips visible. A finalised run can't be edited or deleted; a draft can be deleted and prepared again.
5. **Register**: CSV with every figure per person (formula-safe), audited.

## What is calculated
| Item | Rule used |
|---|---|
| Earnings | Monthly amounts, prorated by paid days / calendar days of the month |
| PF (employee and employer) | 12% of earned basic, capped at the wage ceiling (default **₹25,000**, raised from ₹15,000 by an EPF notification dated 17 Sep 2026) |
| EDLI + admin | 1% of the same base, paid by the employer on top |
| ESI | Applies when the full monthly gross is at most **₹21,000**: 0.75% employee, 3.25% employer, rounded up to the next rupee |
| Professional tax | None, Maharashtra slabs (up to ₹7,500 nil; ₹7,501 to ₹10,000 ₹175; above that ₹200, ₹300 in February), or a fixed monthly amount |
| TDS (income tax) | Yearly tax estimated from the monthly structure, spread evenly over 12 months, never more than the month's pay |

Tax regimes (salaried individual, from the current Finance Act):
- **New regime (default)**: standard deduction ₹75,000; slabs 0 to 4L nil, 4 to 8L 5%, 8 to 12L 10%, 12 to 16L 15%, 16 to 20L 20%, 20 to 24L 25%, above 24L 30%; rebate makes tax nil up to ₹12L taxable, with marginal relief just above; 4% cess.
- **Old regime**: standard deduction ₹50,000; slabs 0 to 2.5L nil, 5% to 5L, 20% to 10L, 30% above; rebate up to ₹12,500 when taxable income is within ₹5L; declared deductions (80C, HRA exemption, 80D and so on) and professional tax come off first; 4% cess.

A warning appears if basic is below 50% of total pay: under the labour codes, "wages" for PF and gratuity should be at least half of total remuneration.

## Not covered
Surcharge, bonus and arrears, gratuity, leave encashment, loans and advances, reimbursements, labour welfare fund, tax already deducted by a previous employer, perquisites, other states' professional-tax slabs (use a fixed amount), PF/ESI challan and return files, Form 16, bank payment files, and per-month TDS true-up. Money is stored as rounded two-decimal values.

## API (`/api/payroll`)
`/settings`, `/structures` (+ `/{empId}`), `/runs` (+ `/{id}`, `/{id}/payslips/{slipId}`, `/{id}/finalise`, `/{id}/csv`), `/my` (+ `/{slipId}`). Changes are audited as `PAYROLL_CHANGED`.

## Database
`V27__payroll.sql` (MySQL and PostgreSQL): `payroll_settings`, `salary_structures`, `payroll_runs`, `payslips`.

## Sources checked
Income tax slabs for FY 2026-27 (Business Today, 1 Apr 2026); EPF ceiling revision (Khaitan & Co, 22 Sep 2026); Maharashtra professional tax slabs (BankBazaar). ESI limit and rates are the long-standing statutory ones and weren't changed in the sources found.
