# Release guide: version 1.0.0

How Tenemsa is versioned, what must be true before the first public release, and what is known to be missing. Read with [deployment.md](deployment.md) and [security.md](security.md).

## Versioning
Semantic versioning, as most products do: `MAJOR.MINOR.PATCH`.
- **1.0.0**: first release real customers use.
- **1.0.x**: bug fixes only.
- **1.x.0**: new features that do not break anything (new pages, new endpoints, new migrations).
- **2.0.0**: a change that forces customers to do something (removed endpoint, data move).
The number lives in `backend/pom.xml` and `frontend/package.json` (platform console has its own). Every release gets a section in [`../CHANGELOG.md`](../CHANGELOG.md) and a git tag `v1.0.0`.

Database changes only move forward: a new file `V35__...sql` for each vendor. Never edit a migration that has been released.

## Release steps
1. Run everything: `cd backend && ./mvnw test`, `cd frontend && npm run lint && npm run build`, same for `platform-console`.
2. Run the backend once against a **staging** database with `DDL_AUTO=validate`. If it starts, the entities and migrations agree.
3. If you chose MySQL: run V1-V35 on a real MySQL server first (V19 onward was never run on one).
4. Build images, deploy to staging, click through the checklist below.
5. Update `CHANGELOG.md`, tag `v1.0.0`, deploy the same images to production.
6. Watch `/api/health`, the error tracker and the logs for the first day.

## Before real customers (checklist)
- [ ] All tests green on your machine (`./mvnw test`).
- [ ] Staging deploy works with HTTPS and the real domain.
- [ ] `JWT_SECRET`, database password and every API key are new, long and only in environment variables.
- [ ] `API_DOCS=false`, `DDL_AUTO=validate`, `SHOW_SQL=false`.
- [ ] Real email provider configured; send a test to a Gmail and an Outlook address (check spam folder, set SPF and DKIM on the sending domain).
- [ ] Payment gateway in live mode with a real small payment and a refund tested; webhook URL registered.
- [ ] Google, GitHub and Microsoft sign-in apps published (Google "Testing" mode only allows listed test users).
- [ ] Zoom, Google Meet and Teams apps approved if interviews will use them.
- [ ] AI key set, monthly limits checked, one real answer verified per feature.
- [ ] Daily database backup, and **one restore tested**.
- [ ] Uptime check on `/api/health`; an error tracker for backend and website.
- [ ] Privacy Policy and Terms reviewed by a lawyer; payroll rates (PF, ESI, professional tax, TDS) confirmed by a Chartered Accountant.
- [ ] Sitemap submitted in Google Search Console; a test job page checked in Google's Rich Results Test.
- [ ] Demo data seeder **never** run in production (`tenemsa.seed.enabled` stays false).

## Smoke test after every deploy (10 minutes)
Register a company -> verify email -> sign in -> invite a person -> apply leave and approve it -> create a project and move an issue -> post a job, open `/jobs`, apply with a CV -> move the candidate to Hired and invite them -> create a ticket and let the agent propose -> open Billing -> sign out. Also open `/jobs`, `/companies`, `/sitemap.xml`.

## Known gaps and honest limits in 1.0.0
Not blockers, but customers will ask:
- **Workflow links are in** (leave -> attendance, absences -> payroll, hired -> invitation -> onboarding, planned exits; see [workflow-links.md](workflow-links.md)). Still manual: final-settlement amounts (notice pay, leave encashment, gratuity).
- **Notifications:** people cannot yet choose per-event email settings beyond on/off.
- **Data rights:** no self-service "export all my company data" or "delete my company" button (a support-run process only).
- **Mobile:** the site is responsive, but there is no installable app or push notification.
- **Search:** one global search across people, projects, tickets and documents does not exist; only the command palette and per-page search.
- **Languages and currencies:** English only; payroll is India only.
- **Quality checks:** backend tests ran on H2 only; there is no automatic CI yet and no browser end-to-end test suite.
- **Platform:** one server instance. Rate limits and some caches are in memory, so running several backend instances needs a shared store first (Redis).

## Suggested 1.1 and 1.2
1. Final settlement in payroll.
2. CI on every push, tests on PostgreSQL (Testcontainers), a short Playwright smoke suite.
3. Company data export and delete, notification preferences, global search.
4. Shared rate-limit store, PWA with push.
