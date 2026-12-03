# CI/CD: how a change reaches production

**CI** (continuous integration) means a robot checks every change before it is merged. **CD** (continuous delivery) means a robot ships the merged change to the live system. Here both run on **GitHub Actions**, which is free for public repositories and has a monthly free allowance for private ones.

The set-up steps are in [deploy-oracle.md](deploy-oracle.md) (recommended) or [deploy-render.md](deploy-render.md) (fallback, chosen with the repository variable `DEPLOY_TARGET`). This page explains what happens and why.

## The journey of one change

```
 you                      GitHub                                   production
  |  git push branch       |
  |----------------------->|  CI runs on the pull request
  |  open pull request     |   1. Backend tests (all tests, H2)
  |                        |   2. Frontend lint + type-check + build
  |                        |   3. Database migrations on real PostgreSQL 16
  |                        |   4. Docker images build
  |  review, merge         |  (a red check blocks the merge)
  |----------------------->|  Deploy runs on main
  |                        |   5. Checks run again on the merged code
  |                        |   6. Backend image built (amd64 + arm64), pushed to ghcr.io as sha-1a2b3c4
  |  press "Approve"       |   7. Pauses: waits for you
  |----------------------->|   8. Server: back up DB, pull image, restart, wait for /api/health = UP
  |                        |      if not healthy within ~3 min: automatic rollback to the previous image
  |                        |   9. Frontend built and published to Cloudflare Pages  ------> live
```

Tag `v1.0.1` and GitHub also creates a **Release** with notes from [CHANGELOG.md](../CHANGELOG.md).

## Only what changed is deployed
The first job of `deploy.yml` ("What changed") compares the merge with the previous commit on `main` and decides:

| What changed | What runs |
|---|---|
| only `frontend/` | checks for the frontend, then the website deploy. The backend is skipped. |
| only `backend/`, `deploy/` or `render.yaml` | checks for the backend, image build, your approval, backend deploy. The website is skipped. |
| both | backend first, then the website (the site never calls an API that is not there yet). If the backend fails, the website is not deployed. |
| only docs, README, licence, issue templates, Dependabot settings | nothing is deployed |
| `deploy.yml` or `ci.yml` themselves, or a manual run | both, once, so a broken pipeline shows up now |
| a manual rollback | backend only |

The run page shows a short summary ("What this run deploys") so you can see why. Pull requests always run all four checks. To change the rules, edit the two `grep` lines in the "What changed" step.

## The files

| File | Purpose |
|---|---|
| `.github/workflows/ci.yml` | The four checks. Runs on every pull request, and again on `main` as the first step of the deploy. |
| `.github/workflows/deploy.yml` | Checks, image, approval, backend deploy, frontend deploy. Also a manual **Run workflow** button for emergency rollback. |
| `.github/workflows/backup-neon.yml` | Nightly Neon database dump to Cloudflare R2 (Render + Neon setup only; switched on with the variable `BACKUP_NEON=true`). |
| `render.yaml` | Render service description (runs the pipeline's image, autodeploy off). |
| `.github/workflows/release.yml` | Creates a GitHub Release when you push a `vX.Y.Z` tag. |
| `.github/dependabot.yml` | Monthly pull requests for library updates. CI checks each one. |
| `.github/pull_request_template.md` | The checklist shown when opening a pull request. |
| `deploy/compose.prod.yml` | The production stack: Caddy (HTTPS), backend, PostgreSQL. |
| `deploy/Caddyfile` | HTTPS, compression, security headers, WebSocket pass-through. |
| `deploy/deploy.sh` | Runs on the server: backup, pull, restart, health check, rollback. |
| `deploy/backup.sh`, `restore.sh` | Nightly database dump with off-server copy; restore. |
| `deploy/server-setup.sh` | One-time server preparation (Docker, firewall, updates, swap, nightly backup job). |
| `deploy/.env.prod.example`, `.env.backup.example` | Templates for the two secret files that live only on the server. |
| `frontend/functions/*.js` | Serve `/sitemap.xml` and `/robots.txt` on Cloudflare Pages (the API builds them). |
| `frontend/public/_headers` | Security headers and cache rules on Cloudflare Pages. |

## What each check protects you from

| Check | Catches |
|---|---|
| Backend tests | A feature that stopped working; a broken build. |
| Frontend lint and build | Type errors and a website that does not compile. |
| Migrations on PostgreSQL 16 | A database change that works in the tests (in-memory database) but fails on the real one, or a table the code does not match. The app is started with `DDL_AUTO=validate`, the same as production. |
| Docker builds | A change that breaks the container images. |
| Health check at deploy | A release that builds but cannot start (wrong setting, bad migration). It never receives traffic: the old version is put back. |
| Approval gate | You decide the moment of going live. |

## Versions

- **Every deploy** has an image tag `sha-<first 7 letters of the commit>`. That is the exact code that is running, and what you give to the rollback button.
- **Releases** use semantic versions (`1.0.1` bug fix, `1.1.0` new feature, `2.0.0` breaking change). To release: raise the version in `backend/pom.xml`, add a section to `CHANGELOG.md`, merge, then `git tag v1.0.1 && git push origin v1.0.1`. The release workflow refuses a tag that does not match `pom.xml`. See [release.md](release.md).

## Rules that keep production safe

1. **Never edit a migration that has already been released.** Add a new one (`V36__...sql`). Flyway refuses a changed old file.
2. **Make database changes backward compatible.** A rollback puts the old code back on the *new* database. Add a column first and use it in the next release; remove a column only after no running version reads it.
3. **Secrets never go in git.** They live in GitHub Secrets (for the pipeline) and in `.env.prod` on the server.
4. **Production never changes tables by itself** (`DDL_AUTO=validate`); only migrations do.

## When Maven Central says "429 Too Many Requests"
GitHub's build servers are shared, so Maven Central sometimes throttles them. It is not a problem in your code. The pipeline defends itself in three places:
- The Maven wrapper download is cached and retried (`ci.yml`).
- Libraries are pre-downloaded with retries (`backend/mvn-retry.sh`, used by `ci.yml` and by `backend/dockerfile`): two tries on Maven Central, then three tries through a Google-hosted mirror (`backend/maven-mirror-settings.xml`), waiting longer each time.
- If a run still fails with 429 or a download error, press **Re-run failed jobs**; it normally passes a few minutes later.

## Rolling back

- **Automatic:** the deploy script does it when the new version is not healthy.
- **Manual, code only:** GitHub > Actions > Deploy > *Run workflow* > enter an older tag such as `sha-1a2b3c4` (the list is on the package page under the repository). It skips the checks, still asks for approval, and starts that version.
- **Manual, data:** `./restore.sh <backup file>` on the server. Backups exist from every deploy and every night.
- **Frontend:** Cloudflare Pages > Deployments > pick an older one > *Rollback*.

## Limits of this setup (worth knowing)

- **One server, one copy of the database.** A server failure means downtime until you restore a backup on a new one. That is normal at this price (free); the off-server backup is what protects the data.
- **A deploy restarts the backend**, so users see a few seconds of errors. Zero-downtime needs two copies and a load balancer, which does not fit a free single server.
- **No end-to-end browser tests yet.** The route sweep from Phase 11 could become one ([roadmap](roadmap.md)).
- **The rate limiter is in memory**, so run one backend copy only until it uses a shared store.
