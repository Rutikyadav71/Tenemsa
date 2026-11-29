# Deploy for free on Render + Neon (fallback to Oracle)

Use this when the Oracle Cloud account or free capacity is not available ([deploy-oracle.md](deploy-oracle.md) is the better, more production-like route). The pipeline is the same: pull request checks, approval, automatic deploy, only the backend target differs ([cicd.md](cicd.md)).

| Part | Where | Address |
|---|---|---|
| API + chat | Render free web service, running the image the pipeline built | `https://tenemsa-api.onrender.com` |
| Database | Neon free PostgreSQL | private connection string |
| Website | Cloudflare Pages | `https://tenemsa.pages.dev` |
| Keep-awake | UptimeRobot free monitor | pings `/api/live` every 5 minutes |
| Backups | GitHub Actions nightly to Cloudflare R2 | bucket `tenemsa-backups` |

Free-tier terms change; check each pricing page the day you sign up.

## Read this first: what the free tier costs you

- **Render's free instance sleeps after 15 minutes without a request.** The 5-minute pinger (step 5) prevents that, but it is a workaround, not a guarantee. Scheduled jobs (07:30 job alerts, nightly account switch-off) only run while the service is awake.
- **512 MB of memory and a very small CPU.** The settings in `render.yaml` keep Java to 320 MB. It has not been run on a Render free instance, so if it is killed for memory, lower `-Xmx` or switch to Oracle. **Starting takes 2 to 5 minutes** (35 migrations on a tiny CPU), so every deploy is a few minutes of downtime.
- **No outgoing email on ports 25, 465 and 587** from Render free services ([Render announcement](https://render.com/changelog/free-web-services-will-no-longer-allow-outbound-traffic-to-smtp-ports)). Password-reset, invitation and job-alert emails need an SMTP provider that offers **port 2525** (Brevo, Mailgun and SendGrid do; confirm in their docs). Set `MAIL_PORT=2525`.
- **Neon sleeps after 5 idle minutes** and wakes in about a second. It has a monthly compute allowance (100 compute-hours on the free plan) and 1 GB of storage. That is why the pinger uses `/api/live`, which does not touch the database: a database check every 5 minutes would keep Neon awake all month and use the allowance up.
- Render itself describes the free tier as not meant for production. Treat this as a demo and portfolio setup.

## Step 1: Neon database

1. Sign up at neon.com. Create a project: PostgreSQL **16**, region **Singapore** (AWS ap-southeast-1) to sit next to Render's Singapore region, database name `tenemsa`.
2. **Connect** dialog: turn **Connection pooling OFF** (migrations need a direct connection). Copy the host (looks like `ep-xxxx.ap-southeast-1.aws.neon.tech`), the user and the password.
3. Also copy the full connection string; it becomes the `NEON_DATABASE_URL` secret in step 7.

## Step 2: Publish the first image

Render pulls the image from GitHub's registry, so the image must exist and be public.

1. Complete Step 0 of [deploy-oracle.md](deploy-oracle.md) (repository settings, merge the `.github/` files) and set the repository variable `DEPLOY_TARGET` = `render` (step 7).
2. Run **Actions > Deploy > Run workflow**. When it reaches *Waiting for approval*, the image is already published: **Reject** the deployment (the Render secret does not exist yet).
3. GitHub profile > **Packages > tenemsa-backend > Package settings > Change visibility > Public**. The code is public in this repository, and the image has no secrets in it.

## Step 3: Render service

1. render.com > **New > Blueprint** > pick the repository. It reads `render.yaml` (edit the `image.url` first so it has your GitHub name in lower case).
2. Render asks for the values marked `sync: false`:

| Key | Value |
|---|---|
| `DB_HOST` | the Neon host from step 1 |
| `DB_NAME` | `tenemsa` |
| `DATABASE_USERNAME`, `DATABASE_PASSWORD` | from Neon |
| `JWT_SECRET` | `openssl rand -base64 64` |
| `FRONTEND_URL`, `CORS_ALLOWED_ORIGINS` | `https://tenemsa.pages.dev` (your Pages address, no trailing slash) |
| `BACKEND_URL` | `https://tenemsa-api.onrender.com` |

3. Optional features (mail, billing, AI, connected apps) are added later in **Environment** with the names listed in [deployment.md](deployment.md). For mail use `MAIL_PORT=2525`.
4. Service **Settings > Deploy Hook**: copy the URL. It is a secret (it lets anyone start a deploy). It becomes `RENDER_DEPLOY_HOOK` in step 7.
5. Do not let Render redeploy by itself: `autoDeployTrigger` is off, so the pipeline decides what runs.

## Step 4: Cloudflare Pages

Same as [deploy-oracle.md](deploy-oracle.md) step 8, with `API_ORIGIN` = `https://tenemsa-api.onrender.com`.

## Step 5: Keep it awake and watch it

UptimeRobot (free) > new HTTP(s) monitor on `https://tenemsa-api.onrender.com/api/live`, interval 5 minutes, email alerts. Do **not** point it at `/api/health` (see above).

## Step 6: Backups to R2

R2 bucket and keys: [deploy-oracle.md](deploy-oracle.md) step 9, items 1 and 2. The workflow `backup-neon.yml` then dumps the database every night at 02:00 India time and keeps 30 days. Run it once by hand (Actions > Backup Neon database > Run workflow) and check the file appears in the bucket.

Restore, from your own computer with PostgreSQL 16 tools installed:

```bash
rclone copy r2:tenemsa-backups/<file>.sql.gz .        # or download it in the Cloudflare dashboard
gunzip -c <file>.sql.gz | psql "<NEON_DATABASE_URL>"
```

Neon also keeps a few hours of point-in-time history on the free plan, which helps after a mistake today but is not a backup.

## Step 7: GitHub secrets, variables, protection

*Secrets*: `RENDER_DEPLOY_HOOK`, `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`, `NEON_DATABASE_URL` (`postgresql://user:password@host/tenemsa?sslmode=require`, direct host), `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`, `R2_ENDPOINT`.

*Variables*: `DEPLOY_TARGET` = `render`, `API_URL` = `https://tenemsa-api.onrender.com`, `SITE_URL`, `CF_PAGES_PROJECT`, `R2_BUCKET` (if not `tenemsa-backups`), and the `VITE_*` values from [deploy-oracle.md](deploy-oracle.md) step 10.

*Environments* and *branch protection*: exactly as [deploy-oracle.md](deploy-oracle.md) steps 10 and 11.1. You do not need the `SERVER_*` secrets.

## Step 8: First real deploy

1. Run **Actions > Deploy** (or merge to `main`) and **Approve** when asked.
2. The log shows Render being told which image to run, then waits up to 15 minutes for `/api/live` and then checks the database. The first start is the slowest.
3. Open `https://tenemsa-api.onrender.com/api/health`: `{"status":"UP","database":"UP"}`. Open the site and register your company.

## Rolling back

Deploy > Run workflow > `rollback_to` = an older `sha-...` tag (listed on the package page). Render restarts on that image. Database changes are not undone: keep migrations backward compatible ([cicd.md](cicd.md)).

## If something goes wrong

| Symptom | Likely cause |
|---|---|
| Deploy waits then fails at "Wait until the new version answers" | The service is crashing or out of memory: Render > Logs. Lower `-Xmx` in `JAVA_OPTS`, or fix the setting it names. |
| Logs say `Connection refused` or `SSL` errors to the database | Wrong `DB_HOST`, the pooled host was used, or `DB_PARAMS` is missing (`?sslmode=require`). |
| Flyway fails with a lock or timeout | The pooled Neon host was used; use the direct one. |
| Hook call returns 400 | `image.url` in Render does not match the image the workflow sends (same registry, owner and name; only the tag differs). |
| Image pull fails | The package is still private (step 2.3). |
| Emails never arrive | Render blocks ports 25/465/587; use a provider on 2525. |
| Slow first page after a quiet period | Neon waking up (about a second) or Render waking if the pinger stopped. |

## Moving to Oracle later

Nothing in the application changes. Follow [deploy-oracle.md](deploy-oracle.md), set `DEPLOY_TARGET` = `oracle`, and move the data with a Neon dump (step 6) restored into the new PostgreSQL.
