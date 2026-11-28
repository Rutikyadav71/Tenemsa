# Reports and data export (Phase 12, stage 7)

Admins and HR (`company:manage` or `user:update`) open **Reports** in the admin workspace.

| Report | What it shows |
|---|---|
| Headcount | Active and left people by department and role, joiners per month for 12 months |
| People roster | Emp ID, name, e-mail, role, department, job title, employment type, start date, manager, status |
| Leave summary | Approved and pending days per person and leave type for a chosen year |
| Attendance summary | Present, late, half day, absent, on leave and hours per person for a date range (max 400 days) |
| Helpdesk | Tickets raised in a range by category, still open, and average hours to resolve |
| Assets | The whole register with who holds each item |

Every report can be read on screen or downloaded as CSV (UTF-8 with BOM so Excel shows accents). Cells beginning with `=`, `+`, `-` or `@` are prefixed with `'` so they can't run as spreadsheet formulas.

**Export all company data** (only `company:manage`): one zip with people, leave summary (this and last year), attendance for the last 12 months, helpdesk tickets and assets. Salary, passwords and private profile data (birthday, personal contact, address, emergency contact) are never included. Timesheets keep their own export on the Time page.

Downloads are audited as `REPORT_EXPORTED`.

## API
`GET /api/reports`, `GET /api/reports/{key}?from&to&year`, `GET /api/reports/{key}/csv`, `GET /api/reports/export/all`.

## Not done yet
Scheduled e-mailed reports, charts inside reports, custom report builder, PDF output, and deleting a company's data on request (the platform console can freeze or close a company).
