# Contributing to Tenemsa

Thank you for wanting to help. Tenemsa (Tenant + EMS + AI) is a **learning project**, built in the open so that
anyone can read it, run it, break it and make it better. Beginners are very welcome. You do not need to ask
permission to start: pick something, try it, and open a pull request.

## Ways to help

- Fix a bug or a typo, or make a screen easier to use.
- Pick an issue labelled **good first issue** (ideas are listed in [docs/good-first-issues.md](docs/good-first-issues.md)).
- Add a test, improve a doc, or write a missing explanation.
- Suggest a feature by opening an issue first, so we can talk before you spend time on it.

## Run it on your computer

You need Java 21, Node 20+ and PostgreSQL (or use Docker). The short version is in the [README](README.md#quick-start-local):

```bash
# Backend
cd backend && cp .env.example .env     # fill in the database settings and a JWT_SECRET
./mvnw spring-boot:run

# Website (new terminal)
cd frontend && cp .env.example .env && npm install && npm run dev
```

To fill the app with demo companies, see [docs/seed-data.md](docs/seed-data.md). Never use seed data in production.

## Before you open a pull request

```bash
cd backend  && ./mvnw test
cd frontend && npm run lint && npm run build
```

Both must pass. GitHub runs the same checks on every pull request.

## Rules of the codebase (short)

1. A new feature gets its own backend package and its own `frontend/src/features/<name>` folder, with a short doc in `docs/`.
2. Every table that belongs to a company has `company_id`, and **every query filters by it**. This is how companies stay private from each other.
3. Database changes are **new** Flyway files (for both PostgreSQL and MySQL). Never edit an old migration.
4. Messages shown to users are written for people. Never show raw server errors.
5. Add or update a test with every change in behaviour.
6. Never commit secrets (keys, passwords, tokens). Use environment variables and the `.env.example` files.

More detail: [docs/architecture.md](docs/architecture.md) and [docs/rbac-design.md](docs/rbac-design.md).

## Pull request steps

1. **Fork** the repo and create a branch: `git checkout -b fix/short-description`.
2. Make a small, focused change. Small pull requests get reviewed faster.
3. Write a clear commit message, for example `fix(leave): show the right balance after a half day`.
4. Push, open a pull request and fill in the template.
5. Be patient and kind. Review comments are about the code, not about you.

## Reporting bugs and security problems

- Normal bugs: open an issue with the bug template.
- **Security problems: do not open a public issue.** Follow [SECURITY.md](SECURITY.md).

## Code of conduct

Everyone who takes part must follow the [Code of Conduct](CODE_OF_CONDUCT.md).

## Licence

By contributing you agree that your work is released under the [MIT License](LICENSE) like the rest of the project.
