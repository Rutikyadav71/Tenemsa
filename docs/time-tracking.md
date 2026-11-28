# Time tracking and project depth (Phase 12, stage 4)

## Time logging
People with project access log time against a task or a whole project (`time_entries`). Rules: whole minutes from 1 to 24 hours, not in the future, only the last 60 days can be added or changed, at most 24 hours per person per day, only your own entries can be changed or deleted, and a task or project from another company is refused. The form accepts `1.5`, `1:30`, `1h 30m` and `90m`.

## Views
- **My timesheet:** Monday to Sunday, per-day totals, previous/next week, log form.
- **Team & workload:** per person open tasks, story points, late tasks and tasks due within 7 days (filterable by project), plus hours logged per person and per project for a date range. People without `user:view:any` see only their own hours. `GET /api/time/export` gives a CSV (admins and HR); cells that start with `=`, `+`, `-` or `@` are prefixed with an apostrophe so spreadsheets cannot run them as formulas.
- **Roadmap:** every active project's sprints on one timeline with a today line and done/total counts; unscheduled sprints are listed under their project.

## Reminders
`DueReminderJob` runs at 08:30 server time (`app.reminders.cron`): one in-app notice per person for tasks due today or tomorrow and, on Mondays, a count of overdue tasks. It runs inside the app, so with several app servers it would repeat; use one instance or move it to a scheduler with a lock.

## API (`/api/time`, needs `project:view`)
`POST/PUT/DELETE /entries`, `GET /week`, `/summary`, `/workload`, `/roadmap`, `/export`.

## Database
`V23__time_tracking.sql` (MySQL and PostgreSQL).

## Not done yet
Project members and roles (access is still company-wide by permission), start/stop timers, approval of timesheets, billable rates, estimates versus actuals on tasks, and task dependencies.
