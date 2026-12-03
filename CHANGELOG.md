# Changelog

Format follows [Keep a Changelog](https://keepachangelog.com). Versions follow [semantic versioning](docs/release.md).

## [Unreleased]
### Security and deploys (Phase 13)
- Fixed 9 Dependabot alerts: websocket-driver, cross-spawn, minimatch and typescript-eslint (lock file only) and Apache POI 5.3.0 to 5.4.0 (CVE-2025-31672).
- Deploys now run only what changed: frontend only, backend only, or both (backend first).

### Open source (Phase 13)
- MIT licence, contributing guide, code of conduct, security policy, issue templates and good first issues. Pull requests are welcome.
- Home page demo video ("Tenemsa in 2 minutes") with skeleton, poster, lazy loading and no layout shift.

## [1.0.0] - first release
### Delivery
- GitHub Actions: CI on every pull request (backend tests, frontend lint and build, migrations on PostgreSQL 16, Docker builds), approval-gated deploy with automatic rollback, tagged releases, monthly dependency updates.
- Free production kit: Oracle Cloud server (Docker Compose, Caddy HTTPS, PostgreSQL), Cloudflare Pages website, nightly backups with off-server copy. See docs/deploy-oracle.md and docs/cicd.md.
- Fallback target Render + Neon (`DEPLOY_TARGET=render`), database-free `/api/live` check, `DB_PARAMS` for SSL databases, nightly Neon backup. See docs/deploy-render.md.
### Platform
- Multi-tenant workspaces with separated data, six roles and fine-grained permissions, audit log.
- Hardened sign-in: short-lived tokens, rotating refresh, one-time codes, lockout, Google/GitHub/Microsoft sign-in, device list.
- Platform console for the two system administrators: companies, plans, billing gateway switch, feedback inbox.
### People and time
- Employees, invitations, teams, departments and org chart, onboarding checklists.
- Attendance, leave types, holidays and balances, team leave approval, timesheets and workload.
- Performance: goals, reviews, one-to-ones, peer feedback.
### Work
- Projects, issues, kanban, backlog, sprints; project member roles and members-only projects.
- Meetings with Zoom, Google Meet and Teams links; real-time chat with files; documents with visibility rules.
### Hiring
- Openings, candidate pipeline, CV upload, interviews with panels and scorecards, reports.
- Public careers page per company and the Tenemsa Jobs board (search, filters, pay, remote/hybrid, saved jobs, email alerts, companies directory, Google sitemap and job data).
- Workflow links: approved leave appears in attendance, optional absence-as-loss-of-pay in payroll, hired candidate -> invitation -> automatic onboarding, planned exits with offboarding checklist, final-month pay and automatic account switch-off.
### Support, money and insight
- Helpdesk tickets and asset register; India payroll (PF, ESI, professional tax, TDS, payslips).
- Plans and billing through Razorpay or Stripe, switchable in the console.
- Analytics, HR reports, CSV and company export.
### Tenemsa AI
- Meeting summaries, task generator, message writer, project reports, HR assistant, knowledge-base chat, ask-my-apps.
- Approve-first agent for helpdesk tickets and recruitment candidates.
### Production readiness
- Interactive API reference off by default; internal error text never shown to users; crash screen; Flyway migrations V1-V35 for PostgreSQL and MySQL; health check; Docker Compose.
