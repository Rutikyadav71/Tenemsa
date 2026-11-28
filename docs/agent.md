# AI agent (approve first)

The agent reads a record and **proposes** steps. A person approves before anything changes. Works on helpdesk tickets and recruitment candidates.

## Flow
1. An admin or HR opens a ticket and clicks **Suggest next steps** (`POST /api/agent/tickets/{id}/propose`).
2. The model (prompt `agent-ticket.v1`, feature `AGENT`, metered and logged by `AiGateway`) returns up to four steps: `ASSIGN`, `SET_PRIORITY`, `SET_CATEGORY`, `REPLY`, `CREATE_TASK`.
3. Every step is checked in Java before it is stored: assignees must be an owner/admin/HR in the company, projects must be open in the company, priority/category must be valid values, a step that changes nothing is dropped, one step per type. If nothing valid is left, no proposal is created.
4. The proposal is stored as `PENDING` (table `agent_proposals`). The ticket is untouched. Only one pending proposal per ticket.
5. The approver ticks the steps they want, can edit the reply, and approves (`POST /api/agent/proposals/{id}/approve`, body `{accept:[indexes], replyText}`). Steps run through `HelpdeskService` and `IssueService` **as the approver**, in one transaction: if any step fails, none is applied and the proposal stays pending. Or reject (`/reject`).
6. Approvals and rejections are written to the audit log (`AGENT_ACTION`). Requesters get the normal ticket notifications. Tasks are labelled `ai-draft` and `from-ticket`.

## Safety
- Ticket text is fenced as untrusted data in the prompt; the contract test (`PromptContractTest`) protects this.
- Permission: `company:manage` or `user:update` for every endpoint. Proposals are company-scoped.
- The model call is outside any database transaction.

## Recruitment candidates
`POST /api/agent/candidates/{id}/propose` (prompt `agent-candidate.v1`). The agent sees the opening, the candidate's stage, notes and the interview panel summary, but **not** the name, email or phone. It may propose `MOVE_STAGE` (never to HIRED, never an illegal move; a rejection needs a reason) and `ADD_NOTE`, at most two steps. Approval goes through `RecruitmentService` as the approver; approved notes are prefixed `[AI agent, approved]`. Same endpoints approve and reject.

## Not yet
Auto-run for low-risk steps, agent support for leave and interviews, a company-wide approvals inbox.
