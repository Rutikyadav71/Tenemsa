# Organisation and onboarding (Phase 12, stage 3)

## Departments
A managed list per company (`org_departments`). The first time a company opens it, departments already typed on people become real departments. Admins (`company:manage`) can add, rename (renames it on everyone in it), set a head and remove (only when empty). A person's department is still the text on their record, so older screens keep working.

## Org chart
`GET /api/org/chart` lists active people with manager (from the profile "Reports to"), job title and department. The page builds a collapsible tree, supports search, and shows anyone stuck in a reporting loop at the top instead of hiding them.

## Joiner and leaver checklists
- One template per kind (ONBOARDING, OFFBOARDING) per company, kept as JSON in `checklist_templates`. Sensible defaults apply until an admin edits it (1 to 30 steps; owner EMPLOYEE, MANAGER, HR or IT; due days counted from the first or last day).
- HR or admins start a checklist for a person (`POST /api/org/checklists`); steps are copied from the template with due dates, the person gets an in-app notice, and a second open checklist of the same kind is refused. Changing a template never changes checklists already started.
- Who can tick a step: admins/HR any step; the person their own steps; their manager the manager steps. The tick records who and when. Late steps are flagged.
- Everyone sees their own checklist under **Organisation > My checklist**.

## API (`/api/org`)
`GET /departments`, `GET /chart`, `GET /checklists/mine`, `GET /checklists/{id}` (own, or manager), `PUT /checklists/items/{id}`; `POST/PUT/DELETE /departments`, `PUT /templates/{kind}` need `company:manage`; `GET /templates/{kind}`, `GET/POST /checklists` need `company:manage` or `user:update`.

## Database
`V22__org_onboarding.sql` (MySQL and PostgreSQL): `org_departments`, `checklist_templates`, `checklists`, `checklist_items`.

## Not done yet
Starting onboarding automatically when someone is added, freezing the account when the last offboarding step is done, document collection inside a checklist, and a designations table (job title stays free text on the profile).
