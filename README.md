# Tenemsa

**Tenemsa** is a multi-tenant business operating system for growing companies: people, attendance, leave, payroll, projects, hiring, helpdesk, chat and AI assistants in one secure workspace. Many companies run side by side with fully separated data.

**Version 1.0.0** (release candidate) · see [CHANGELOG.md](CHANGELOG.md) and the [release guide](docs/release.md).

![System context](docs/diagrams/01-system-context.png)

## What it does

| Area | Highlights |
|---|---|
| **Workspaces and security** | Company registration, invitations, six roles with fine-grained permissions, audit log, hardened sign-in (one-time codes, lockout, rotating tokens, device list), Google / GitHub / Microsoft sign-in |
| **People and time** | Employees, teams, departments and org chart, onboarding checklists, attendance, leave types and balances, holidays, timesheets, performance reviews |
| **Work** | Projects with kanban, backlog and sprints, project member roles, meetings with Zoom / Google Meet / Teams links, real-time chat, documents |
| **Hiring** | Openings, candidate pipeline, CV upload, interviews with scorecards, public careers page per company, **Tenemsa Jobs** board with search, pay, remote/hybrid, saved jobs, email alerts and Google job data |
| **Support and money** | Helpdesk and asset register, India payroll (PF, ESI, professional tax, TDS), plans and billing with Razorpay or Stripe |
| **Insight** | Analytics, HR reports, CSV and company export |
| **Tenemsa AI** | Meeting summaries, task generator, message writer, project reports, HR assistant, knowledge-base chat, approve-first agent for tickets and candidates. Off until a key is configured; limits and a company switch included |

## Repository layout

```
Tenemsa/
├── backend/           Spring Boot 3.5 / Java 21: REST + WebSocket API, Flyway migrations, tests
├── frontend/          React 19 + TypeScript + Vite: the website and the workspace app
├── platform-console/  Small separate admin app for the two platform administrators
├── ml-service/        Flask leave-prediction service (parked, optional)
├── docs/              Architecture (with diagrams), API, database, deployment, feature guides
├── docker-compose.yml Run database + backend + frontend together
├── CHANGELOG.md       Release notes
└── PHASE-*-COMMITS.md Commit-by-commit notes written while each phase was built
```
Each folder has its own README with setup details.

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.5, Spring Security, Spring Data JPA, Flyway, PostgreSQL 14+ (MySQL also supported) |
| Frontend | React 19, TypeScript, Vite, React Router, Recharts, STOMP/SockJS |
| Auth | JWT access tokens, rotating refresh tokens, BCrypt, OAuth2 |
| AI | One gateway, swappable provider, versioned prompts, RAG on pgvector |
| Payments | Razorpay and Stripe behind one interface |
| Real time | WebSocket (STOMP) for chat and notifications |

## Quick start (local)

You need Java 21, Node 20+, and an empty PostgreSQL database.

```bash
# 1. Backend
cd backend
cp .env.example .env            # fill in database settings, generate a secret:  openssl rand -base64 64  -> JWT_SECRET
./mvnw spring-boot:run          # Flyway creates the tables on first start; it refuses to start without JWT_SECRET (on purpose)

# 2. Website (new terminal)
cd frontend
cp .env.example .env            # points at http://localhost:8080
npm install
npm run dev
```
Open the address Vite prints. To use MySQL set `SPRING_PROFILES_ACTIVE=mysql`. To fill the database with demo companies run the backend with `--tenemsa.seed.enabled=true` (see [docs/seed-data.md](docs/seed-data.md); never in production).

Everything in Docker: `docker compose up --build` (see [docs/deployment.md](docs/deployment.md)).

## Tests and checks

```bash
cd backend  && ./mvnw test                 # 265 tests on in-memory H2
cd frontend && npm run lint && npm run build
```

## Where to read next

| I want to... | Read |
|---|---|
| understand the whole system | [docs/architecture.md](docs/architecture.md) (12 diagrams) |
| see every document | [docs/README.md](docs/README.md) |
| deploy to production, free and always on | [docs/deploy-oracle.md](docs/deploy-oracle.md), [docs/cicd.md](docs/cicd.md), then [docs/release.md](docs/release.md) |
| call the API | [docs/api.md](docs/api.md) |
| understand the tables | [docs/database.md](docs/database.md) |
| know who can do what | [docs/rbac-design.md](docs/rbac-design.md) |
| see what is built and what is next | [docs/roadmap.md](docs/roadmap.md) |

## Contributing

Tenemsa is a learning project and **pull requests are welcome**, from first-timers too. Start with
[CONTRIBUTING.md](CONTRIBUTING.md) and the list of [good first issues](docs/good-first-issues.md).
Please follow the [Code of Conduct](CODE_OF_CONDUCT.md) and report security problems privately ([SECURITY.md](SECURITY.md)).

The rules in short:

- A new feature gets its own package (backend) and its own `features/<name>` folder (frontend), with a short doc in `docs/`. Rules are in [docs/architecture.md](docs/architecture.md).
- Every table that belongs to a company has `company_id`, and every query filters by it.
- Database changes are new Flyway files for both PostgreSQL and MySQL, never edits to old ones.
- Messages shown to users are written for people; never show raw server text.
- Add or update a test with every behaviour change.

## License

[MIT](LICENSE). You may use, copy and change the code, as long as the licence notice stays.
