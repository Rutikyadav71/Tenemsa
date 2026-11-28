# Interviews and meetings

HR schedules interviews for candidates, creates an online meeting through a connected app, and gets a report when the panel has filled in their scorecards.

## Flow
1. **Connect a meeting app** (once). Under Connected apps an owner or admin switches on Zoom, Google Meet or Microsoft Teams and presses "Connect for the company". HR can also connect their own account; the company connection is used first.
2. **Schedule.** In Recruitment, open a candidate and press "Schedule interview": round name, time (your own time zone), length, format, 1 to 8 interviewers. Tenemsa creates the meeting, saves the join link, tells the panel in-app and by email, and emails the candidate. A candidate in Applied or Screen moves to Interview.
3. **Clash check.** Nobody can be on two overlapping scheduled interviews; past times are refused.
4. **Move or cancel.** Moving creates the new meeting first and then removes the old one. Cancelling removes the meeting at the provider (if that fails the interview is still cancelled here and a warning is logged) and tells everyone.
5. **Scorecards.** Each interviewer rates 1 to 5, picks Strong yes / Yes / No / Strong no and adds strengths, concerns and notes. Others on the panel cannot see it. When everyone has answered, the interview becomes Completed and the person who scheduled it is notified.
6. **Report.** HR and admins open Report on an interview: average rating, scorecards in, a panel verdict (Recommend hiring, Leaning towards hiring, Leaning against, Recommend not hiring), a "split" warning when opinions differ, who is still missing, plus copy-as-text and print. `GET /api/interviews/candidate/{id}/report` combines every round.

The verdict is a rule over the recommendations (Strong yes +2, Yes +1, No -1, Strong no -2, averaged). It supports a decision; it does not make one.

## Who can do what
| | HR / admin (`company:manage` or `user:update`) | Interviewer (any employee on the panel) | Everyone else |
|---|---|---|---|
| See interviews | all | their own | none |
| Schedule, move, cancel, mark no-show, read reports | yes | no | no |
| Submit or edit own scorecard | if on the panel | yes | no |

## API
`GET /api/interviews`, `GET /api/interviews/{id}`, `POST /api/interviews`, `PUT /api/interviews/{id}/reschedule`, `POST /{id}/cancel`, `POST /{id}/outcome`, `POST /{id}/feedback`, `GET /{id}/report`, `GET /candidate/{candidateId}/report`. Times are ISO-8601 instants. Emails show times in `interviews.display-zone` (default Asia/Kolkata).

## Setting up each app
- **Zoom:** create an OAuth app (Zoom Marketplace, user-managed). Redirect URL `<backend>/api/connections/callback/zoom`. Scopes `meeting:write:meeting`, `meeting:read:list_meetings`, `user:read:user`. Set `ZOOM_CLIENT_ID` and `ZOOM_CLIENT_SECRET`. Zoom does not email guests for API meetings, so Tenemsa emails the link.
- **Google Meet:** same Google OAuth client as Calendar and Drive; add the scope `https://www.googleapis.com/auth/calendar.events` to the consent screen. Google invites the guests and the Meet link is in the event.
- **Microsoft Teams:** same Microsoft app; add the delegated permission `Calendars.ReadWrite`. Teams meetings need a work or school account.
Meeting apps are scheduling-only: "Ask my apps" never reads the calendar through them.

## Not built
Reading transcripts or recordings, AI-written interview summaries (the agent stage will use these scorecards), candidate self-scheduling, calendar free/busy lookup across accounts, reminders before the interview, interviewer feedback deadlines.

## Not tested live
Zoom, Google and Microsoft calls are covered with stubs only (`InterviewsTest`). Try each app with a real account in test before relying on it.
