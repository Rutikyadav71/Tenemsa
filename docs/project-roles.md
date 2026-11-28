# Project member roles

Until now every person with the project permission saw every project in their company. Projects can now be limited to chosen people, and people in a project get a role.

## Roles
| Role | Can do |
|---|---|
| **Lead** | Everything a member can, and add, change or remove members and switch "members only" on or off. The project's named lead (set when the project is created) counts as Lead automatically. |
| **Member** | Create and work on issues, as before. |
| **Viewer** | Read the project (board, issues, backlog). Cannot create, edit, move or comment on issues, or change sprints. |

Owners and admins (`company:manage`) and anyone with `project:manage` can always manage members. Owners and admins see every project.

## Members only
- **Off (the default for every existing project):** everyone in the company who can see projects still sees it. Roles still apply: a Viewer stays read-only.
- **On:** only members, the project's lead and owners/admins can see it. Everyone else gets "not found" (404), including through the issue, sprint, AI and agent endpoints, so the project does not reveal itself. A manager who switches it on without being a member is added as Lead so they cannot lock themselves out.

## API
`GET /api/projects/{id}/members`, `PUT /api/projects/{id}/members` (`{empId, role}`), `DELETE /api/projects/{id}/members/{empId}`, `PUT /api/projects/{id}/access` (`{membersOnly}`). Changes are audited (PROJECT_UPDATED) and an added person gets an in-app notice. Table `project_members`, column `projects.members_only` (V32).

## Known limits
Time tracking, reports and the "assigned to me" list still read by company and by assignment, so a person who is assigned an issue in a project keeps seeing that issue on their own list. The AI agent may propose a task in a members-only project that the approver cannot see; approval then fails with "Project not found" and nothing changes.
