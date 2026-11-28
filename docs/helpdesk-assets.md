# Helpdesk and assets (Phase 12, stage 6)

## Tickets
Anyone can raise a ticket to IT, HR, finance, facilities or other (subject, description, priority). Limit: 10 a day per person.
- **Requester**: sees only their own tickets, can reply, close their ticket, and reopen it once resolved or closed. A reply on a resolved ticket reopens it; a reply on a waiting ticket moves it back to in progress.
- **Agents** (admins and anyone with `user:update`, e.g. HR): see every ticket, assign, change status, priority and category, and write **internal notes** that the requester never sees.
- Statuses: OPEN, IN_PROGRESS, WAITING, RESOLVED, CLOSED. Closed tickets take no more replies.
- Tickets not updated for 3 days while active are flagged "stale"; the agent summary shows open, in progress, unassigned and stale counts.
- In-app notifications: assignee on assignment and on a requester reply; requester on agent reply and status changes.

## Assets
Register kept by agents: unique tag per company (upper-cased), name, category, serial, purchase and warranty dates, notes.
- Statuses AVAILABLE, ASSIGNED, IN_REPAIR, RETIRED. Hand out only available assets, to active people; return before repair or retire; assets are retired, never deleted, so the history stays.
- Every create, hand-out, return and status change is recorded with who did it (last 50 shown) and audited as `ASSET_CHANGED`.
- Flags: warranty ending within 30 days, and assets held by people who have left (frozen).
- Everyone sees "My assets"; the assignee is notified.

## API
`/api/helpdesk/tickets` (+ `/{id}`, `/{id}/comments`, `/{id}/requester-action`), `/api/helpdesk/summary`; `/api/assets` (+ `/mine`, `/summary`, `/{id}/assign|return|status|history`).

## Database
`V25__helpdesk_assets.sql` (MySQL and PostgreSQL): `tickets`, `ticket_comments`, `assets`, `asset_history`.

## Not done yet
Attachments on tickets, SLAs and response timers, canned replies, e-mail-to-ticket, asset depreciation, and bulk import of assets.
