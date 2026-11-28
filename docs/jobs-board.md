# Tenemsa Jobs (global jobs board)

A public page where anyone can search the open roles of every company that lists its jobs, and apply without an account.

## Pages
- `/jobs`: search by title, skill, company or department, plus city. Filters: job type, department, company, date posted (24 hours, 7 days, 30 days). Newest first, 10 per page. Filters and page are kept in the address bar, so a search can be shared or bookmarked.
- `/jobs/{id}`: the full job, an "About the company" box (tagline, industry, size, city, website from the company profile) and **Apply now**.
- `/careers/{company-slug}`: the company's own page (unchanged); it now links to the board.
- Links: "Jobs" in the public header, a Jobs column in the footer, and a "Latest jobs" strip on the home page (hidden when there are no jobs).

## What appears
Only jobs with status **Open**, from companies that are **active** (not suspended or closed) and have **"Also list our open jobs on the Tenemsa Jobs board"** switched on. The switch is on the Recruitment page (default on, because an Open job is already public on the company's careers page). Turning it off removes the company from the board and its job pages; its own careers page keeps working. Drafts and closed jobs never appear. Nothing about candidates is exposed.

## API (public, rate limited to 90 requests a minute per IP)
`GET /api/public/jobs?q&location&type&department&company&posted&page&size`, `GET /api/public/jobs/facets` (values for the filter boxes), `GET /api/public/jobs/{id}`. Applying uses `POST /api/public/careers/apply` as before. HR: `GET/PUT /api/recruitment/listing`. Column `companies.jobs_listed` (V33).
Search text is matched with plain `contains`; `%` and `_` are treated as ordinary characters.

## Pay and work mode
Each opening has a **work mode** (on-site, hybrid, remote) and an optional **pay range** (lowest, highest, currency, per year/month/hour), set in the opening form on the Recruitment page. Pay is all-or-nothing: both numbers or neither. It shows on the job card, job page, company careers page and in Google's job data. Currencies: INR, USD, EUR, GBP, AED, SGD, AUD, CAD. INR yearly pay reads as "₹8-12 lakh a year". Columns added in V34.

## Search and ranking
Sort is **Best match** (default: a title hit counts most, then company, department, description; ties newest first) or **Newest**. New filter: remote / hybrid / on-site. `GET /api/public/jobs?...&workMode=&sort=new`.

## Companies for applicants
- `/companies`: directory of every company that lists jobs, with search, a short profile and open-role count. API `GET /api/public/companies?q&page&size`.
- Companies hiring strip on `/jobs` and on every job page, each card linking to that company's careers page.
- The job page "About" box and the careers page header show description, industry, size, founded year, city, website and LinkedIn. **Never** shown: contact email, phone, street address.

## Job alerts (no account)
"Email me new jobs" on `/jobs` (uses the current search) and "Alert me to similar jobs" on a job page. Double opt-in: the person gets a confirmation email and nothing else is sent until they click it. Daily (only when something new) or weekly. Every email has a one-click unsubscribe. Max 5 alerts per address; unconfirmed alerts are deleted after 3 days. Sender runs daily at 07:30 server time (`jobs.alerts.cron`). Pages: `/jobs/alerts/confirm`, `/jobs/alerts/unsubscribe` (the action runs on a button press so mail scanners can't trigger it). Rate limited; hidden honeypot field.

## Saved jobs
Bookmark icon on every job; list at `/jobs/saved`. Stored in the browser only (localStorage), up to 100; closed jobs drop out. Endpoint `GET /api/public/jobs/batch?ids=1,2` (max 30).

## Google
`/sitemap.xml` (static pages, every open job, every careers page) and `/robots.txt` (blocks app and API paths, points to the sitemap) come from the backend. Google only reads them at the site root, so `frontend/nginx.conf` proxies those two paths to `backend:8080`; if you use another proxy, do the same. Set `app.frontend-url` so links are absolute. Job pages also carry JobPosting structured data (salary, remote, date posted). Submit the sitemap in Google Search Console.

## Not built yet
Featured/promoted jobs, saved searches inside an account, company reviews.
