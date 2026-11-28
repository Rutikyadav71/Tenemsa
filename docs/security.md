# Security

What protects a Tenemsa workspace, how to switch each part, and what is honestly not covered yet.

## Signing in and signing up

| Protection | What it does | Setting (default) |
|---|---|---|
| Human check | A distorted-letters picture made by our server (single use, 5 minutes). If `app.captcha.turnstile-secret` and `app.captcha.turnstile-site-key` are set, Cloudflare Turnstile is used instead. Required on sign-in, admin sign-in, sign-up, forgot password and resend verification. | `app.captcha.enabled` (true) |
| Emailed code | After the password is right, a 6-digit code is emailed; it expires in 10 minutes, allows 5 wrong tries, 4 sends and a 30 second wait between sends. Sign-up uses the same step, and the company is created only after the code is entered. Codes are stored as a hash. | `app.two-factor.enabled` (true), `app.two-factor.code-minutes` (10) |
| Lockout | Repeated wrong passwords for one account or from one address are paused and answer 429 with `Retry-After`. | `app.login-lockout.enabled` (true) |
| Sign-up limits | Hidden honeypot field, disposable email domains refused (`app.signup.blocked-email-domains` adds more), 3 codes per email per hour, 5 sign-up starts per address per hour. | rate limits in `RateLimitFilter` |

With no email provider configured (`app.email.enabled=false`) codes are written to the server log at WARNING level so development still works. Do not run production that way.

## Sessions

- Access token 15 minutes, refresh token 30 days (90 with "Keep me signed in"), refresh tokens rotate.
- A rotated refresh token stays valid for `app.refresh-token.grace-seconds` (120) so two tabs, or a tab closed mid-refresh, do not sign the person out. The browser also takes a cross-tab lock around refreshing.
- Changing or resetting a password, "sign out everywhere", freezing and removing a person revoke their access tokens as well as refresh tokens (`AccessTokenRevocations`).

## Company data

- Every query is scoped by company id; cross-tenant tests cover the main modules.
- The company profile and logo can be changed only with `company:manage`; each change is audited. A company can opt out of the workspace finder (`listedPublicly`), then people need the exact address.

## Browser protections

Every API response carries `X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, `Cross-Origin-Opener-Policy`, a `default-src 'none'` content policy (not on the API docs pages) and HSTS over HTTPS.

## Known limits

- The picture puzzle and lockout counters are kept in memory: correct for one server, to be moved to a shared store (Redis) before running several.
- Access-token revocation is also in memory (see above); tokens still expire in 15 minutes on their own.
- No database-level row security (MySQL has none); isolation is enforced in the application.
- Password reset relies on one factor, the mailbox, plus the human check and rate limits.
- No authenticator-app or passkey option yet; both fit the same challenge table.
- The picture puzzle stops bulk scripts, not a determined human-assisted or AI-vision attacker. Turn on Turnstile for stronger protection.
- The backend changes in this phase were reviewed by hand and could not be compiled in the build environment: run `./mvnw test` before deploying, and test the new migrations (`V19`) on MySQL and PostgreSQL.

## Production hardening (release 1.0)
- **No internal details to users.** One exception handler turns every failure into a short plain message. Only messages our own code writes on purpose reach the screen. Database, framework and unexpected errors are logged on the server and the user sees "Something went wrong on our side". Spring's own error pages never include stack traces, exception names or messages (`server.error.*`).
- **API reference hidden.** Swagger and the OpenAPI file are disabled unless `API_DOCS=true`.
- **Public endpoints are limited.** Every public route (careers, jobs, companies, alerts, apply) has a per-IP rate limit; forms have a hidden honeypot field; alert emails need double opt-in; responses for alerts are the same whether or not an address is known.
- **Public company profile** shows only what a company chose to publish (name, tagline, description, industry, size, city, website, LinkedIn). Contact email, phone and address are never in public responses (tested).
- **Candidates' data**: CVs are checked by type and file signature, limited to 5 MB, readable only by people allowed to see recruitment, and deleted with the candidate. The AI agent never receives a candidate's name, email or phone.
- **Crash screen.** If a page fails to draw, the website shows a calm message and a reload button; technical detail goes only to the browser console.
- **Secrets** live in environment variables only. `.env` files are git-ignored; see [deployment.md](deployment.md) for the go-live checklist.
