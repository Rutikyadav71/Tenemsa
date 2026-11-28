# Leave policy (Phase 12, stage 2)

Leave types, a holiday calendar and yearly balances, so leave requests are checked instead of just recorded.

## How it works
- **Leave types** per company (`leave_types`). A new company gets Annual (18 days, carry up to 5), Sick (8), Casual (6) and Unpaid (no limit), created the first time anyone asks. Admins (`company:manage`) can add, edit, switch off or remove types in **Leave policy**. A type that has been used is switched off, not deleted.
- **Holidays** (`holidays`): one per date per company. Weekends are always off. Neither counts against leave.
- **Balances are computed**, not stored: allowance + carry-forward + manual adjustments - approved - pending. Carry-forward is the lesser of the type's limit and what was left last year (one year back only).
- **Adjustments** (`leave_balance_adjustments`) add or deduct days with a required reason and are audited.
- **Applying**: when a request names a `leaveTypeId`, the server checks the dates, that there is at least one working day, no overlap with the person's pending or approved leave, and that the balance covers every year the request touches (unlimited types skip this). The working days are saved on the request (`leaves.days`). Requests without a leave type behave as before, so older clients keep working.
- The apply form shows balances, the leave type, and a live preview ("3 working days · 11 left after this" or the reason it cannot go ahead).

## API (`/api/leave-policy`)
`GET /types`, `GET /holidays?year`, `GET /balance?year&empId`, `GET /preview` for everyone signed in (other people's balances need `leave:view:any`); `POST/PUT/DELETE /types`, `POST/DELETE /holidays`, `POST /balance/adjust`, `GET /balance/adjustments` need `company:manage`.

## Database
`V21__leave_policy.sql` (MySQL and PostgreSQL): three tables and `leaves.leave_type_id`, `leaves.days`.

## Not done yet
Half days, per-employee or per-role allowances, joining-date proration and weekend patterns other than Saturday/Sunday.
