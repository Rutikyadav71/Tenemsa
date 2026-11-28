# Feedback

People tell the Tenemsa team what to improve and what to add. It never uses email: feedback is stored in the database and read in the platform console.

## For people (company app)

- **Feedback** page (Resources group, also in the Ctrl+K search): 1-5 star rating, kind (idea, problem, praise, question), the part of Tenemsa it is about, what to improve (10 to 4,000 characters) and an optional "What would you like us to add?".
- The page the person was on (path only, never a query string) is attached. Name, role and company are attached so the team can follow up inside the app.
- Limit: 5 pieces per person per hour (service) and 10 per address per hour (rate limiter).
- "Your feedback" lists what they sent, its status (Sent, Seen by the team, Planned, Done, Not planned) and any reply from the team. A reply or a Planned/Done/Not planned change creates an in-app notification that opens the Feedback page.

## For the Tenemsa team (platform console)

- **Feedback** in the console sidebar, with an unread badge (refreshed every minute).
- **Inbox:** search, filter by status, kind and rating; opening a message marks it Read; set the status, write a reply the sender sees, and a private note only the team sees.
- **Overview:** averages and breakdowns by rating, kind, status and area, plus the last 30 days.
- **Feature wishes:** every "What would you like us to add?" in one list, for roadmap planning.
- Status and reply changes are written to the console audit log (`FEEDBACK_UPDATED`).

## API

| Method and path | Who | What |
|---|---|---|
| `POST /api/feedback` | any signed-in person | send feedback |
| `GET /api/feedback/mine` | any signed-in person | own feedback, status and replies |
| `GET /api/platform/feedback` | console | list with `status`, `category`, `area`, `rating`, `q`, `page`, `size` |
| `GET /api/platform/feedback/summary` | console | totals, average, breakdowns, trend |
| `GET /api/platform/feedback/wishes` | console | feature wishes |
| `PUT /api/platform/feedback/{id}` | console | `status`, `adminNote`, `publicReply` |

Database: `product_feedback` (migration `V20`). Tests: `FeedbackTest`.
