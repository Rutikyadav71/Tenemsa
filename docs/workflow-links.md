# Workflow links (release 1.0)

Features that were separate now work as one flow. Tests: `WorkflowLinksTest`. Migration: V35.

## 1. Approved leave shows in attendance
`LeaveAttendanceSync` (leave/service). When a leave request becomes **Approved**, every working day in it (no weekends, no company holidays) is marked **ON_LEAVE** in attendance. When the approval is withdrawn or the request is deleted, only the rows it created are removed (they carry `marked_by = "leave:<id>"`). A day where the person already checked in is never overwritten; a day a manager marked Present/Late/Half day is left alone.

## 2. Payroll and absences
Payroll already deducted **approved unpaid leave** as loss of pay (LOP). New and optional: Payroll -> Rules -> "Count days marked Absent in attendance as loss of pay". When on, each weekday marked ABSENT counts 1 day and each HALF_DAY counts 0.5, added to the payslip's LOP days (still editable on the draft before finalising). ON_LEAVE days are never counted twice. Off by default because many companies do not mark absences. Column `payroll_settings.lop_for_absence`.

## 3. Hired candidate -> invitation -> onboarding
On a candidate in the **Hired** stage, "Invite to join" (choose a role) creates a normal invitation using the candidate's name, email and the opening's department. Same rules as Invitations: plan limits, expiry, email, audit. When the person **accepts**, the company's **onboarding checklist starts automatically**. `POST /api/recruitment/candidates/{id}/invite {role}`.

## 4. Offboarding and exits
Org -> Joiners and leavers -> type "Offboarding (leaving)" becomes **Plan an exit**: person, last working day (within the last 30 days to the next year), optional reason. It:
1. starts the **offboarding checklist**,
2. keeps the person working until the last day,
3. makes **payroll** pay them up to the last working day (days after it count as LOP) and still include them in that month even if the account is already off,
4. **switches the account off** and revokes every refresh token the night after the last day (a session that is already open stops working when its short-lived access token expires, within 15 minutes, and cannot be renewed) (`exits.sweep.cron`, default 00:10 server time).
"Cancel exit" before the sweep restores normal pay. The owner cannot be offboarded and you cannot plan your own exit. Endpoints: `GET/POST /api/org/exits`, `DELETE /api/org/exits/{userId}`; needs `company:manage` or `user:update`. Table `employee_exits`.

Not covered: final-settlement amounts (notice pay, leave encashment, gratuity) and handing over data ownership. Do those by hand for now.
