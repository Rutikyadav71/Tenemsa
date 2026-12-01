# Roadmap

Tenemsa is being built in phases, each reviewed and approved before the next starts — not built all at once. This document tracks what's actually done versus planned, and notes where the plan changed from the original design as real findings came up.

## Where we are now
**Phase 12 is feature-complete and the product is at release candidate for version 1.0.0.** What is left is the release checklist in [release.md](release.md): running the real checks (backend tests on a machine with Maven, MySQL migrations, a staging deploy), backups and monitoring, and a lawyer's review of the legal pages. The original phases 0-11 are below; Phase 12 is listed at the end by round.

## Status summary

| Phase | Focus | Status |
|---|---|---|
| 0 | Security foundation | ✅ Complete |
| 1 | Multi-tenant foundation (User/Company unification) | ✅ Complete |
| — | Frontend TypeScript migration | ✅ Complete (moved up from Phase 9 — see note below) |
| — | Repository cleanup & professional structure | ✅ Complete |
| 2 | Enterprise authentication | ✅ Complete |
| 3 | RBAC, exception handling, DTO/mapper pattern | ✅ Complete |
| 4a | Tenant isolation (`company_id` everywhere, WebSocket auth) | ✅ Complete |
| 4b | Company registration, workspace UI, Tenemsa branding | ✅ Complete |
| 4c | Audit logging, per-company email uniqueness, invite flow, cross-tenant tests | ✅ Complete |
| 4d | Request validation, rate limiting on public endpoints, ownership checks (chat, leave apply), leave/chat isolation tests | ✅ Complete |
| 4e | Flyway migrations, validation on entity-bound endpoints (employee/team/attendance), team and attendance isolation tests | ✅ Complete |
| 4f | Entity-id isolation hardening (`@TenantId`/RLS evaluation), shared rate-limit store, Leave/Notification DTOs | Planned |
| 5a | Project management: projects, issues, kanban board, comments (Flyway V3) | ✅ Complete |
| 5b | Sprints, backlog, story points, labels, sprint complete with carry-over (Flyway V4) | ✅ Complete |
| 5c | Project membership / private projects, issue links | Deferred, to be discussed |
| 6a | AI foundation (provider abstraction, prompts, quotas, usage log) + meeting summaries to issues (Flyway V5) | ✅ Built, awaiting first real-model test |
| 6b | Role-aware sign-in and menus: one login for everyone, HR admin sign-in, permissions in login response, workspace by role | ✅ Built |
| 6c | Task generator, message writer, project status and sprint retro, HR assistant, per-company AI switch, cost estimate, prompt contract tests (Flyway V6). Completes Phase 6 apart from the parked leave predictor | ✅ Built, awaiting first real-model test |
| 7 | Knowledge base: documents to chunks to embeddings, answers with sources (Flyway V7, pgvector) | ✅ Complete |
| 8 | Team leave approval and notifications, documents, analytics, chat overhaul (Flyway V8–V10) | ✅ Complete |
| 9 | UI/UX transformation: design system, one app shell, every screen rebuilt, settings, saved AI chats (V11–V12), accessibility pass | ✅ Complete |
| — | Large-scale demo data seeder (`docs/seed-data.md`) | ✅ Complete |
| — | Leave predictor (`ml-service`) | ⏸ Parked until requested |
| 10+ | See "Where we are now and ideas for next phases" at the end | Not started |

## Completed

### Phase 0 — Security foundation
- Externalized the JWT secret (was hardcoded in source).
- Fixed missing `@PreAuthorize` checks that let any authenticated employee create/update/delete/search other employees.
- Consolidated CORS configuration — found and removed **two** separate hardcoded CORS sources during this work (one during the original pass, a second independent `CorsFilter` bean found later during repository cleanup that had been silently running in parallel).
- Added `.env.example`, fixed `.gitignore` to actually exclude `.env`.

### Phase 1 — Multi-tenant foundation
- Merged the separate `Employee` and `Admin` entities into one `User` entity, owned by a new `Company` entity via `company_id`.
- Expanded `Role` from a binary `USER`/`ADMIN` to the full hierarchy (`SUPER_ADMIN`, `OWNER`, `HR`, `MANAGER`, `EMPLOYEE`, `INTERN`) — only two tiers are enforced today; the rest exist for Phase 3.
- JWT now carries `companyId` as a claim, avoiding a DB lookup per request just to know tenant context.
- Wrote a staged, reviewable SQL migration (`backend/migration-phase1.sql`) rather than relying on `ddl-auto=update` alone for a change this size.
- Found and fixed several authorization gaps uncovered while touching this code: `AttendanceController` and `TeamController` had no role checks on write operations at all; `UploadController` let any authenticated user overwrite anyone else's profile photo; `LeaveController` was missing checks on approve/reject/delete and on the ML-training-data export.
- A subtle bug caught before shipping: making `empId` unique per-company instead of globally (correct for multi-tenancy) would have silently broken `EmployeeSecurity.isSelf()`, which resolved users by `empId` first — two different companies' employees sharing an `empId` would have collided. Fixed by resolving the caller by email first instead.

**Resolved in 4a/4b:** (historical note) `Attendance`, `Leave`, `Team`, `Notification`, and `ChatMessage` don't carry `company_id` yet. Safe today only because the app still bootstraps a single default company — Phase 4 needs to add this before real multi-company registration goes live. See `docs/architecture.md`.

### Frontend: TypeScript migration (moved up from Phase 9)
Originally planned as part of the Phase 9 visual rebuild, moved earlier once ongoing backend changes (role hierarchy expansion, DTO reshaping) started actively breaking the JS frontend in ways a type system would have caught immediately. Converting once, now, alongside the Phase 1 backend changes was less total work than converting twice.

- All 33 frontend files converted `.jsx`/`.js` → `.tsx`/`.ts`.
- Central domain types (`src/types/models.ts`) mirroring the backend entities — including a deliberately separate `ChatRoleTag` type, kept distinct from the six-tier `Role` enum specifically because conflating them almost broke WebSocket chat delivery during the Phase 1 frontend sync.
- `tsconfig.json` uses moderate strictness (`strict: true` with `noImplicitAny` relaxed) — a deliberate choice, documented in the config itself, to avoid a same-day full conversion forcing rushed `any` typing everywhere just to reach green.
- Verified with both `tsc --noEmit` (zero errors) and a full `npm run build` (succeeds).

### Repository cleanup & professional structure
- Backend package renamed `com.rutik.ems` → `com.tenemsa.platform`; main class renamed to `TenemsaApplication`.
- Restructured into a monorepo: `backend/`, `frontend/`, `ml-service/`, `docs/`.
- Removed dead code found during the pass: an unused `AppConfig.java` (missing `@Configuration`, so its bean never actually registered — a duplicate in `SecurityConfig` was doing the real work), an orphaned `ChatUserDTO.java`, an unused `EmailService.java`.
- Fixed a genuinely broken Maven wrapper (`.mvn/wrapper/maven-wrapper.properties` was missing entirely).
- Removed two stray nested `.git` directories (frontend and ml-service) that would have broken git operations at the repo root.
- Removed a dead, unreferenced duplicate training-dataset CSV in `ml-service/`.

## Phase 2 — Enterprise authentication (history; done)

- Refresh tokens + rotation.
- Logout from one device / logout from all devices (requires token invalidation, which doesn't exist yet — JWTs are currently stateless and can't be revoked before expiry).
- Email verification, forgot/reset password flows.
- Google OAuth2 login, architected so GitHub/Microsoft can be added later without rework.

## Original plan for Phases 3–5 (history; all done)

**Phase 3 — RBAC & backend hygiene:** dynamic permission checks differentiating HR/Manager/Employee/Intern (not just the current two-tier admin/non-admin split), global `@ControllerAdvice` exception handling, DTO/mapper pattern across all controllers (several still return entities directly), pagination/filtering/sorting, Swagger/OpenAPI.

**Phase 4 — Tenant isolation & company lifecycle:** add `company_id` to `Attendance`/`Leave`/`Team`/`Notification`/`ChatMessage` with full query-level enforcement (Specification pattern), replace the single-default-company bootstrap with real company registration + invite-employee flow, audit logging, scope `email` uniqueness per-company instead of globally.

**Phase 5 — Project management:** Jira-style projects/tasks/sprints/kanban.

## Revised roadmap: Phase 6 onward (history; phases 6–9 are done)

Phases 0-5 are complete and stable and are not reopened. The old Phase 9 (frontend rebuild) is already done, and the old Phase 10 (DevOps) is deferred and not scheduled.

| Phase | Scope | Mostly uses |
|---|---|---|
| 6 | AI foundation (Spring AI + Gemini behind our own interface, prompt templates, structured output, usage/audit records, limits) and first AI features: meeting intelligence, task generator, communication writer, project assistant, HR assistant; reconnect the ML leave predictor | Spring AI; plain Java for data lookups |
| 7 | RAG knowledge base: upload, extract, chunk, embed, vector search, grounded answers with citations, tenant-scoped retrieval | Spring AI + vector store (decision needed) |
| 8 | Document management, per-user notifications (in-app + email), role dashboards and analytics | Plain Java; AI only for summaries |
| 9 | Workflow automation: triggers, conditions, registered actions, execution records, idempotency; deterministic rules first, controlled agents later | Plain Java first; Spring AI tool calling last |
| 10 | Product polish toward Jira-level UX (drag-and-drop persistence, saved filters, AI assistant entry points, automation centre, accessibility) | Existing frontend |

Dependencies: 6 before everything AI; 7 needs 6 and document storage from 8, so 8's document upload comes first or is built minimally inside 7; 9 needs notifications from 8; agents in 9 need 6's tool framework and audit.

### Decisions taken (Phase 6 start)
- **RAG runs on PostgreSQL with pgvector.** MySQL stays supported for local development only; production (e.g. Render) uses PostgreSQL. Features needing vectors (Phase 7) are PostgreSQL-only.
- **Leave predictor is parked.** `ml-service` and `leave_type` are untouched until explicitly requested.
- **Gemini via Spring AI** behind our own `AiClient` interface.

### Open decisions before Phase 6 code (now resolved, kept for history)
1. **Vector store vs. database support.** The app runs on PostgreSQL or MySQL by profile. pgvector is PostgreSQL only. Options: make RAG require PostgreSQL, or standardise on PostgreSQL. Decide before Phase 7; it does not block Phase 6.
2. **Spring AI version.** Spring AI 1.1.x (1.1.8 as of June 2026) is built on Spring Boot 3.5, matching this project. 2.0 is not recommended yet. Confirm the Gemini starter artifact when adding the dependency.
3. **Leave predictor.** `ml-service` is a Flask/scikit-learn service (logistic regression) that is called by `LeaveService` through a hardcoded URL. The backend sends a `leave_type`, but the `Leave` entity has no such column, so it is probably broken today. Options: add `leave_type` to leave requests, or retrain without it.
4. **Scope of Phase 6.** Smallest useful milestone below, then one feature at a time.

### Phase 6 first milestone (6a): AI foundation plus meeting summaries
Acceptance: a Manager pastes meeting notes, gets a structured summary (decisions, action items with owner/deadline, open questions), edits it, and explicitly creates draft issues in a project. Failures (timeout, bad output, quota) show a clear message. Every call is audited with latency and token counts. Another company can never see the result.

Likely files: `ai/AiClient` (our interface), `ai/GeminiAiClient`, `ai/PromptTemplates`, `model/AiRequestLog`, `AiService`, `MeetingSummaryService`, `AiController`, DTOs, Flyway V5, `pom.xml` Spring AI BOM, `application.properties` (key from env only), frontend `MeetingSummaryPage`. Tests with a mocked `AiClient`: structured-output parsing, invalid output handling, cross-company access, permission checks, rate limit, issue creation only after confirmation.

## Design decisions made along the way

Documented here since "why" matters as much as "what" for a project meant to demonstrate real engineering judgment:

- **Stayed on PostgreSQL, not MySQL** (original planning docs mentioned MySQL) — the codebase was already on Postgres with a working driver setup, and Postgres's JSON/full-text search support is useful for the planned Search feature without needing Elasticsearch.
- **Chat routing uses a fixed two-value tag, not the six-tier Role** — a deliberate protocol-layer decision, not an oversight. Extending chat to route by full role hierarchy is a real, separate piece of future work, not a one-line change.
- **`createdBy`/`updatedBy` columns exist but aren't populated yet** — added during Phase 1's schema work since the table was already being touched, but actually wiring "who's calling" through every write path is Phase 3 scope, not bundled in early to avoid a half-finished audit trail.

### Package-by-feature refactor
After Phase 5b the backend moved from package-by-layer to package-by-feature (see "Backend structure" in `architecture.md`). Pure file moves plus package/import updates; no behaviour change. All later phases follow the feature layout.

### Phase 6a delivered
Backend `ai` and `meeting` features, Flyway V5, frontend "Meeting AI" and "AI Usage" pages. Guardrails: AI off by default (`AI_PROVIDER=none`), key only on the server, quotas per user per hour and per company per day, hard timeout plus one retry, JSON validated with one repair attempt, usage logged without storing prompts or answers, notes treated as untrusted input, a human approves before anything is created, and issues are created with the caller's own permissions.

Ideas for later (6b+): email/announcement writer with confirmation, stand-up and sprint-retrospective drafts, HR assistant over the user's own leave/attendance, prompt evaluation test set, per-company AI on/off switch, cost estimate on the usage page, RAG on pgvector (Phase 7).

### Phase 6c delivered (Phase 6 complete)
- **Task generator** (`/api/ai/tasks/generate`, `/create`): suggests tasks from a goal, cleans the output (type, priority, points, labels), flags likely duplicates; issues exist only after a person confirms, labelled `ai-draft`.
- **Message writer** (`/api/ai/writer/draft`): announcement, reminder, feedback and similar drafts; nothing is stored or sent.
- **Project reports** (`/api/ai/projects/{id}/report`): status update or sprint retrospective. The system computes every number; the model writes it up; the numbers are returned as `basedOn`.
- **HR assistant** (`/api/ai/hr-assistant/ask`): answers questions about the caller's OWN leave and attendance. Held by every role (`ai:assistant:self`). No tools, no policy data, no other people's records.
- **Company AI switch** (`PUT /api/companies/me/ai`, Flyway V6) and **cost estimate** on the usage page (`ai.price-*` settings).
- **Prompt contract test** guards the safety rules and JSON shape of every prompt file.
- **Parked:** the leave predictor (`ml-service`, `leave_type`) until you ask for it.
- **Ready for Phase 7:** the gateway, prompts, quotas, usage log and permission model are in place; RAG adds embeddings and retrieval on PostgreSQL/pgvector.

## Phase 7: Knowledge base (built)

Upload or paste documents (pdf, docx, txt, md, csv), index them in the background, ask questions with cited answers. Tenant-scoped, audience-filtered (all staff / management), pgvector on PostgreSQL with a portable fallback. Permissions `kb:ask`, `kb:manage`, `kb:read:management`. Not stored: the original files (Phase 8). Scanned PDFs are not supported (no OCR).

## Phase 8: Team leave approval, notifications, documents, analytics (built)

- **8a:** Manager Team Leave screen (own teams only, never their own leave, shows who else is off, rejection needs a reason, decision recorded). Personal notifications with in-app plus optional email, switchable per person.
- **8b:** Document storage of original files with category and visibility (all staff, management, one employee), safe downloads, per-company storage limit, optional link to the knowledge base (closes the Phase 7 gap).
- **8c:** Insights page: personal summary for everyone; company or team dashboards with leave, attendance, headcount and task figures.
- **8d:** Chat overhaul: files sent in chat are stored in the database (no Cloudinary), shown as WhatsApp-style cards (type tile, original name, size, exact download) or image thumbnails with a preview, pending-file tray, drag and drop, paste, readable errors, read ticks that refresh.
- **Not in Phase 8:** payroll and salary figures, object storage, scheduled reports. Next is Phase 9 (workflow automation).

## Phase 9: UI/UX transformation (complete)

- **Stage 1:** design tokens with a full light/dark theme, official logo, shared component kit, readable error handling, no browser pop-ups.
- **Stage 2:** one application shell for every role: grouped sidebar, breadcrumbs, command palette, notifications and profile menu, mobile bottom bar, Access Denied page, error boundary.
- **Stage 3:** redesigned sign-in, register, workspace, password reset, verify and invite screens; one role-aware dashboard built from real data.
- **Tenemsa AI screens:** one chat for the HR assistant and document questions with saved private chats (Flyway V12), writer, task generator, project report, usage page. Provider and model names never appear in the UI.
- **Settings:** account, appearance, notifications, security (change password, signed-in devices), workspace and AI privacy, backed by `POST /api/auth/change-password` and `GET/DELETE /api/auth/sessions`.
- **Every remaining screen** (attendance, projects, board and backlog, profiles, team leaves, admin control, meetings, knowledge base, insights, audit) now uses the shared kit.
- **Checks:** axe-core (WCAG A/AA) reports no violations on the checked pages in light and dark; no horizontal scroll at phone width. See `docs/frontend.md`.

## Demo data seeder (complete)

`DemoDataSeeder` creates many companies with realistic data in every feature area, from one command, so features can be tested at scale. Documented in `docs/seed-data.md`. Verified against PostgreSQL 16; not yet run through Maven or MySQL.

## Where we are now and ideas for next phases

**State:** Phases 0–9 done; about 118 backend tests; Flyway V1–V12 on PostgreSQL and MySQL; the frontend builds with the shared design system. Not yet verified end to end with a real AI key in every feature (AI is built and unit-tested with a fake provider).

**First, use the seed data** and write down what breaks or feels slow (see the checklist in `docs/seed-data.md`). That list should decide the order below.

Ideas, not commitments:
- **Hardening (Phase 4f, deferred):** database-level tenant isolation (`@TenantId` or row-level security), shared rate-limit store, DTOs for Leave/Notification, pagination on every long list found during seed testing.
- **Payroll and compensation:** payslips, salary history, tax fields (salary exists on users but there is no payroll yet).
- **Workflow automation:** rules such as "when leave is approved, mark attendance ON_LEAVE", reminders, scheduled reports.
- **Project membership and private projects, issue links** (Phase 5c, deferred).
- **Billing and plans:** subscription tiers, per-company limits (the `subscription:manage` permission already exists).
- **Platform admin (SUPER_ADMIN):** manage tenants, usage, support access.
- **Object storage** for files instead of database storage, with virus scanning.
- **DevOps:** done: Docker Compose, CI, approved automatic deploys, nightly backups ([cicd.md](cicd.md)). Still open: error tracking, zero-downtime deploys.
- **Leave predictor** (`ml-service`), when you decide to resume it.
- **Quality:** frontend tests, end-to-end tests with the seed data, load tests on attendance and audit queries.

## Platform console

Done: separate admin app (`platform-console/`), two-administrator registration lock, authenticator 2FA, freeze/unfreeze/close/restore with audit log, company-level dashboard. Not built: announcements, plans and limits. See [platform-admin.md](platform-admin.md).

## Email and onboarding (stage 1 done)

New designed emails with a text version, no password in any email, set-your-password onboarding, welcome emails, password-changed notice. See [email.md](email.md). Stage 2 done: company announcements with email, Writer "Send to people", notices from the platform console, plan limits ([announcements.md](announcements.md)).

## Phase 10

- 10a: plans, monthly AI token budget, Razorpay subscriptions, billing page, console Plans. See [billing.md](billing.md).
- 10b: connected apps (OAuth, read only): GitHub, Google Calendar, Google Drive. See [connections.md](connections.md).
- 10c: Ask my apps, a saved AI chat that answers from the person's connected apps (read only, metered). See [connections.md](connections.md#ask-my-apps-phase-10c).

## Phase 11: public site, help and production readiness

Public pages and footer, in-app Help center with "How this works" cards and a setup checklist, lazy-loaded pages, accessibility fixes, `/api/health` with a database check, Docker Compose, deployment checklist. See [frontend.md](frontend.md#public-site-help-and-production-readiness-phase-11) and [deployment.md](deployment.md).

## Phase 12: start-up screen, profiles and People directory

Logo animation while the site loads, a full profile for every user (public, private and HR-set parts, completeness, preview), a People directory with birthdays and anniversaries, and the interview guide. See [profile.md](profile.md).

Round two (same phase): a richer start-up animation, a **Message** button on People cards and profiles that opens the chat with that person, no repeated role labels, a camera button that sits on the photo ring, one animated button style for the whole app (light and dark), scroll-driven "how to use it" stories and count-up numbers on the public site, and quick access to features from the top bar ("New" menu), dashboard shortcut tiles and links inside pages (Attendance to leave, Employees to profile and chat).

Round three (same phase): **company identity and security.** Every company has a logo (or a tidy default monogram), a brand colour and a Company page (about, contact, location, who can find it), and the logo and name appear in the sidebar, sign-in pages and the workspace finder, which is now type-ahead with logos. Sign-in, sign-up and password reset need a human check (picture puzzle, or Cloudflare Turnstile when keys are set) and an emailed 6-digit code, so bots cannot bulk-create companies or accounts. Sessions no longer drop when a tab closes (refresh rotation grace period and a cross-tab lock). Access tokens are revoked on password change, sign-out everywhere, freeze and removal; security headers on every response. See [security.md](security.md).

Round four (same phase): a **Feedback** page for everyone (rating, what to improve, features wanted) and a Feedback inbox, overview and wishes list in the platform console, with replies shown back in the app, no email. See [feedback.md](feedback.md).

Round five (same phase, stage 2): **leave policy**: leave types, holiday calendar, balances with carry-forward and adjustments, and checked leave requests. See [leave-policy.md](leave-policy.md).

Round six (same phase, stage 3): **organisation and onboarding**: departments, org chart, joiner and leaver checklists. See [org-onboarding.md](org-onboarding.md).

Round seven (same phase, stage 4): **time tracking and project depth**: timesheets, workload, sprint roadmap, due-date reminders. See [time-tracking.md](time-tracking.md).

Round eight (same phase, stage 5): **performance and goals**: goals with key results, review cycles, one-to-ones, peer feedback. See [performance.md](performance.md).

Round nine (same phase, stage 6): **helpdesk and assets**: tickets with internal notes, asset register with hand-over history. See [helpdesk-assets.md](helpdesk-assets.md).

Round ten (same phase, stage 7): **reports and data export**: six HR reports with CSV download and a full company export. See [reports-export.md](reports-export.md).

Round eleven (same phase, stage 8): **recruitment**: openings, candidate pipeline, interview feedback. See [recruitment.md](recruitment.md).

Round twelve (same phase, stage 9): **payroll for India**: salary structures, PF, ESI, professional tax, TDS, monthly runs and payslips. See [payroll.md](payroll.md). This completes the round-four plan.

## Phase 13: open source
Licence (MIT), contribution guide, code of conduct, security policy, issue templates and a list of good first issues. The project now accepts pull requests. See [good-first-issues.md](good-first-issues.md).

## Ideas for the next phase

Ordered by how much they matter before and just after launch. Ideas, not commitments.

**Before real customers**
1. **CI on every push:** done in Phase 12 (backend tests, frontend lint and build, migrations on real PostgreSQL, Docker builds; see [cicd.md](cicd.md)). Still to add: a short browser smoke test (the route sweep from Phase 11 can be turned into one).
2. **Backups, monitoring and error tracking:** automatic database backups with a tested restore, uptime checks on `/api/health`, and an error tracker for both backend and website.
3. **Tests against the real database:** run the backend tests on PostgreSQL (Testcontainers) as well as H2; so far SQL has only been proven on H2 and by hand.
4. **Legal and compliance:** lawyer review of Privacy and Terms, data export and deletion for a company, a short data-processing note for customers.

**Product features people ask for next**
- **Leave policies:** per-company holiday calendar, leave balances with accrual and carry-forward.
- **Workflow automation:** "when leave is approved, mark attendance ON_LEAVE", reminders, scheduled reports.
- **Payroll basics:** payslips, salary history, tax fields.
- **Onboarding and offboarding checklists** for new joiners and leavers.
- **Performance:** goals, review cycles, feedback.
- **Org chart and people directory.**
- **A phone-friendly installable app (PWA) with push notifications.**

**Tenemsa AI**
- **Actions with confirmation:** "apply for leave on Friday" shows a draft and asks before doing it.
- **More connected apps:** Slack, Jira, Notion; link answers to Tenemsa pages as well as app items.
- **Drive files into the knowledge base** so documents stay up to date by themselves.
- **An MCP connector** so other assistants can use a company's Tenemsa data with the same permissions.
- **The leave predictor** (`ml-service`), when you decide to resume it.

## Round thirteen: foundations for the AI agent and meetings (stage 10)
- **Payment gateway layer:** Razorpay and Stripe behind one interface, chosen in the console.
- **Company connections:** an admin connects an app once for the whole company, alongside personal sign-ins.
- **Meetings and interviews (stage 11):** Zoom, Google Meet and Teams meeting links, HR-scheduled interviews with a panel, scorecards and reports (docs/interviews.md).
- Next in this round: the AI agent (ticket to task, approve first), CV upload, careers page, project member roles.

- Stage 12 (round thirteen): approve-first AI agent for helpdesk tickets (propose, review, approve or reject; see docs/agent.md). Connect links now ask which account to use.
- Stage 13: the approve-first agent also reviews recruitment candidates (stage move and note), see docs/agent.md.
- Stage 14a: CV upload and the public careers page with an application form (see docs/recruitment.md).
- Stage 14b: project member roles (lead, member, viewer) and members-only projects, see docs/project-roles.md.
- Stage 15a: global Tenemsa Jobs board (/jobs) with search, filters, job pages and a per-company listing switch, see docs/jobs-board.md.
- Stage 15c: workflow links (leave to attendance, absence pay, hire to invitation to onboarding, planned exits), see docs/workflow-links.md.
- Stage 15b: pay and work mode on jobs, relevance sort, companies directory, saved jobs, email job alerts, sitemap and Google job data, see docs/jobs-board.md.
