# Deploy for free on Oracle Cloud, with automatic deploys from GitHub

Follow this top to bottom once (about 2 to 3 hours, mostly waiting for sign-ups). After that, every merged change deploys itself. How it works is in [cicd.md](cicd.md).

**What you will end with**

| Part | Where | Address |
|---|---|---|
| Website | Cloudflare Pages | `https://tenemsa.pages.dev` (your project name) |
| API + chat + PostgreSQL + HTTPS | Oracle Cloud Always Free VM | `https://tenemsa-api.duckdns.org` (your name) |
| Images | GitHub Container Registry | `ghcr.io/<you>/tenemsa-backend` |
| Backups | Cloudflare R2 | bucket `tenemsa-backups` |

Free-tier terms change. Check each provider's pricing page on the day you sign up. Names below (`tenemsa`, `tenemsa-api`) are examples; pick your own and use them everywhere.

## Step 0: GitHub preparation

1. Repository settings: **Settings > Actions > General > Workflow permissions**: *Read repository contents* (the workflows ask for more only where needed).
2. **Private or public?** Two GitHub features used here, *required approval before deploy* and *branch protection*, are free only on **public** repositories, or on private ones with GitHub Pro/Team (Pro is free for students through the GitHub Student Developer Pack). Nothing secret is in the repository, so public is fine. If you keep it private without Pro, the pipeline still works but you lose the approval gate and the merge blocking.
3. Merge the branch that adds `.github/`, `deploy/` and `frontend/functions/` into `main` (through a pull request, as usual). The first CI run will start; fix anything red before continuing.

## Step 1: Oracle Cloud account

1. Sign up at oracle.com/cloud/free. It needs a phone number and a **credit/debit card** for identity (prepaid and virtual cards are usually refused). You are not charged for Always Free resources.
2. Choose your **home region** carefully: it cannot be changed, and free capacity differs by region. Pick the nearest to your users (for India: Mumbai or Hyderabad).
3. **Upgrade to "Pay As You Go"** (Billing > Upgrade) once the account is active. You still pay nothing while you stay inside Always Free limits. Oracle can reclaim Always Free machines that stay idle, and accounts upgraded to Pay As You Go are widely reported to be exempt (check Oracle's current terms). Do not create anything outside the Always Free shapes. Then set a budget alert of 1 dollar (Billing > Budgets) so any accidental cost emails you.

## Step 2: Create the server

1. **Compute > Instances > Create instance**.
2. Image: **Canonical Ubuntu 24.04**. Shape: **Ampere (Arm) VM.Standard.A1.Flex**, **2 OCPU and 12 GB** (the current free allowance; use less if the console says so).
3. Networking: create a new public subnet, **assign a public IPv4 address**.
4. SSH keys: *generate a key pair* and **download the private key**, or paste your own public key.
5. Boot volume: 50 GB is fine (200 GB total is free).
6. If you get **"Out of host capacity"**, that is common: try another availability domain, try again later, or use fewer OCPUs. Oracle's AMD micro shape (1 GB) is too small for this project.
7. When it is running, go to the instance > Attached VNICs > IPv4 addresses and **change the public IP to a Reserved public IP** (free), so the address never changes.

## Step 3: Open the web ports in Oracle's network

**Networking > Virtual Cloud Networks > your VCN > Security Lists > Default > Add ingress rules**:

| Source CIDR | Protocol | Destination port |
|---|---|---|
| `0.0.0.0/0` | TCP | `80` |
| `0.0.0.0/0` | TCP | `443` |

(The server's own firewall is opened by the setup script in step 5. Oracle needs both.)

## Step 4: A free name for the API (DuckDNS)

1. Go to duckdns.org, sign in with GitHub, create a sub-domain such as `tenemsa-api`, and set its **current ip** to the reserved IP from step 2.
2. Your API address is now `https://tenemsa-api.duckdns.org` (Caddy will get the certificate in step 8).
3. Later, if you buy a domain (about 800 rupees a year), point an `api.` record at the same IP and change two values; nothing else.

## Step 5: Prepare the server

From your computer (use the private key from step 2):

```bash
ssh -i ~/Downloads/ssh-key.key ubuntu@<reserved-ip>
curl -fsSL https://raw.githubusercontent.com/<you>/Tenemsa/main/deploy/server-setup.sh | sudo bash
exit        # log in again so the docker group applies
```

(If the repository is private, copy `deploy/server-setup.sh` over with `scp` and run `sudo bash server-setup.sh`.)

It installs Docker, security updates, fail2ban, opens ports 80/443, adds swap, creates `/opt/tenemsa`, and schedules the 02:00 nightly backup.

## Step 6: A key for GitHub to deploy with

On **your computer** (not the server):

```bash
ssh-keygen -t ed25519 -f deploy_key -N "" -C "github-deploy"
ssh-copy-id -i deploy_key.pub -o IdentityFile=~/Downloads/ssh-key.key ubuntu@<reserved-ip>   # or append deploy_key.pub to ~/.ssh/authorized_keys on the server
ssh-keyscan -t ed25519 <reserved-ip>      # prints one line: this becomes SERVER_HOST_KEY
```

Keep `deploy_key` (private) for step 10, then delete the local copy once it is stored in GitHub.

## Step 7: The server's secret settings

On the server:

```bash
cd /opt/tenemsa
nano .env.prod          # paste the contents of deploy/.env.prod.example from the repository, then fill it in
chmod 600 .env.prod
```

Fill in at least: `API_DOMAIN`, `ACME_EMAIL`, `DATABASE_PASSWORD` (`openssl rand -base64 24`), `JWT_SECRET` (`openssl rand -base64 64`), `FRONTEND_URL`, `BACKEND_URL` and `CORS_ALLOWED_ORIGINS` (these three must use your real Cloudflare Pages address, decided in step 9). Optional features (mail, billing, AI, connected apps) stay off until their values are filled; see [deployment.md](deployment.md).

Never turn on demo data in production.

## Step 8: Cloudflare Pages (the website)

1. Create a free Cloudflare account. **Workers & Pages > Create > Pages > Upload assets**, name the project `tenemsa` (this becomes `tenemsa.pages.dev`), and upload any small file to create it (the pipeline replaces it).
2. Project **Settings > Variables and Secrets > Production**: add a plain variable `API_ORIGIN` = `https://tenemsa-api.duckdns.org`. (The sitemap and robots.txt functions use it.)
3. **API token**: My Profile > API Tokens > Create Token > choose **Create Custom Token** with one permission: **Account > Cloudflare Pages > Edit**. Copy the token.
4. Your **Account ID** is on the Workers & Pages overview page (right side).

## Step 9: Off-server backups on Cloudflare R2

1. In Cloudflare: **R2 > Create bucket** `tenemsa-backups` (free 10 GB; it asks for a card but is free at this size).
2. **R2 > Manage API tokens > Create** with *Object Read & Write* limited to that bucket. Copy the access key, secret and the S3 endpoint.
3. On the server: copy `deploy/.env.backup.example` to `/opt/tenemsa/.env.backup`, fill in the key, secret and endpoint, `chmod 600` it.
4. Optional: a free healthchecks.io check; put its ping URL in `BACKUP_PING_URL` so you get an email if backups ever stop.
5. After the first deploy (step 11), test: `cd /opt/tenemsa && ./backup.sh test` should print "Copied off-server".

## Step 10: Give GitHub its secrets and settings

**Repository > Settings > Secrets and variables > Actions**

*Secrets*

| Name | Value |
|---|---|
| `SERVER_HOST` | the reserved IP |
| `SERVER_USER` | `ubuntu` |
| `SERVER_SSH_KEY` | the whole content of `deploy_key` (private key) |
| `SERVER_HOST_KEY` | the line printed by `ssh-keyscan` |
| `CLOUDFLARE_API_TOKEN` | step 8.3 |
| `CLOUDFLARE_ACCOUNT_ID` | step 8.4 |

*Variables*

| Name | Value |
|---|---|
| `API_URL` | `https://tenemsa-api.duckdns.org` |
| `SITE_URL` | `https://tenemsa.pages.dev` |
| `CF_PAGES_PROJECT` | `tenemsa` |
| `VITE_SUPPORT_EMAIL`, `VITE_LEGAL_NAME`, `VITE_LEGAL_ADDRESS` | your details (empty is allowed; the pages say so) |
| `VITE_GOVERNING_LAW` | `India` |
| `VITE_LEGAL_REVIEWED` | `false` until a lawyer has read Privacy and Terms |

*Environments* (**Settings > Environments**)

1. Create **`production`**: tick **Required reviewers** and add yourself. Deploys pause here until you approve.
2. Create **`production-site`**: no reviewers (you already approved the backend; the site follows it).

## Step 11: Protect `main`, then deploy for the first time

1. **Settings > Rules > Rulesets > New branch ruleset** for `main`: require a pull request, require status checks **Backend tests**, **Frontend lint and build**, **Database migrations on PostgreSQL 16**, **Docker image builds**, and block force pushes. (The check names only appear in the list after CI has run once.)
2. Push or merge to `main`. Open **Actions > Deploy**. When it shows *Waiting*, press **Review deployments > Approve**.
3. Watch the log: image build (first time about 10 to 15 minutes because it builds for Arm), then the server step, then Cloudflare.
4. Open `https://tenemsa-api.duckdns.org/api/health`: it should say `{"status":"UP","database":"UP"}`. Open the site, register your company, and test sign-in.

## Step 12: Monitoring (free)

- **UptimeRobot** or **Better Stack**: a check on `https://tenemsa-api.duckdns.org/api/health` every 5 minutes, with email alerts. This also tells you quickly if Oracle ever stops the machine.
- Look at the server: `docker compose -f /opt/tenemsa/compose.prod.yml logs -f backend`.

## Daily life after this

| You want to | Do this |
|---|---|
| Ship a change | Branch, pull request, wait for green, merge, approve the deploy. |
| Cut a version | Bump `backend/pom.xml`, edit `CHANGELOG.md`, merge, `git tag v1.0.1 && git push origin v1.0.1`. |
| Undo a bad release | Actions > Deploy > Run workflow > `rollback_to` = an older `sha-...` tag. |
| Restore data | On the server: `./restore.sh backups/<file>.sql.gz`. |
| Check the backups work | Once a month, restore the latest into a spare database or a test machine. A backup you never restored is a guess. |
| Change a secret | Edit `/opt/tenemsa/.env.prod`, then `docker compose -f compose.prod.yml --env-file .env.prod up -d`. |

## If something goes wrong

| Symptom | Likely cause |
|---|---|
| Caddy cannot get a certificate | DuckDNS points to the wrong IP, or port 80/443 is closed in Oracle's security list (step 3) or the server firewall. `docker compose logs caddy` says which. |
| Site loads but every call fails with a CORS error | `CORS_ALLOWED_ORIGINS` is not exactly the Pages address (no trailing slash). |
| Deploy turns red and says it rolled back | The new version did not start: read the log lines it prints (often a missing setting or a migration error). |
| `docker login` or pull fails on the server | The workflow gives a token only during the deploy; a manual `docker compose pull` needs `docker login ghcr.io` with a personal token (read:packages). |
| Out of memory | Lower `JAVA_OPTS` in `.env.prod` or use the 12 GB shape; check `docker stats`. |
| Sitemap shows a Cloudflare error | `API_ORIGIN` is missing in the Pages project variables (step 8.2). |

## Things this guide could not test for you

The workflows, Dockerfile change and server scripts were checked for syntax, and the compose file was validated, but they have not been run against your accounts. Expect to fix small things on the first run (a permission, a name). The first run of Deploy is the real test, so keep the Actions log open.
