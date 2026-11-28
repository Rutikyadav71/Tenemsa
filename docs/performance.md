# Performance and goals (Phase 12, stage 5)

One **Performance** page with four tabs, for everyone; admin-only actions are marked.

## Goals and key results
- A goal has a title, period (`2026-Q4`, `2026-H1`, `2026-FY`), optional due date, visibility (company, or private to the owner, their manager and admins), an optional parent goal it supports, and up to 8 key results (start, target, current, unit).
- Progress is the average of the key results (clamped 0 to 100%); with no key results the owner sets it in a check-in. Check-ins record status (on track, at risk, behind, done), a note and who wrote it.
- The owner and admins edit; the owner's manager may also update key results and check in. Scopes: mine, my team (direct reports), everyone (what you may see).

## Review cycles (admin creates, opens, closes)
Opening a cycle creates a review for every active person, with the manager taken from the profile's "Reports to". One cycle can be open at a time. The person writes a self-review (rating 1 to 5 and at least 10 characters), the manager writes theirs, and the manager or an admin shares it. **Until shared, the person cannot see the manager's rating or words** (the API returns null). A closed cycle cannot be edited. People are notified when a cycle opens and when a review is shared.

## One-to-ones
Between a manager and a direct report only. Shared agenda and action items (tick, delete), plus notes that only the two can read. Someone else gets 403.

## Peer feedback
Praise or suggestions to a colleague, with an "anonymous" option that hides the author from everyone, admins included. At most 20 a day. Managers see what their direct reports received (authors still hidden when anonymous). The receiver is notified.

## API (`/api/performance`)
`/goals`, `/goals/{id}`, `/goals/{id}/key-results`, `/goals/{id}/checkins`, `/key-results/{id}`, `/cycles` (+ `/open`, `/close`, admin only), `/reviews/mine`, `/reviews/team`, `/reviews/{id}/self|manager|share`, `/one-on-ones` (+ `/notes`, `/items`), `/peer-feedback` (+ `/received`, `/given`, `/team`).

## Database
`V24__performance.sql` (MySQL and PostgreSQL): `goals`, `key_results`, `goal_checkins`, `review_cycles`, `reviews`, `one_on_ones`, `one_on_one_items`, `peer_feedback`.

## Not done yet
360-degree reviews with several reviewers, rating calibration, competency frameworks, goal cascading views as a tree, scheduled one-to-one reminders, and exporting review results.
