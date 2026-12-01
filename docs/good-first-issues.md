# Good first issues

Ideas for newcomers. Each one is small, clear and safe to try. Maintainers: copy a block into a new GitHub issue
and add the labels shown. Contributors: comment "I'll take this" on the issue, then open a pull request.

Read [CONTRIBUTING.md](../CONTRIBUTING.md) first. Run `./mvnw test` (backend) and `npm run lint && npm run build` (frontend) before you open a pull request.

| # | Title | Area | Labels |
|---|---|---|---|
| 1 | Add a public Cancellation and Refund page | frontend | `good first issue`, `frontend` |
| 2 | Add screenshots and the demo video to the README | docs | `good first issue`, `documentation` |
| 3 | Show a friendly "server is waking up" message on slow first load | frontend | `good first issue`, `frontend` |
| 4 | Add a troubleshooting section for local setup | docs | `good first issue`, `documentation` |
| 5 | Check keyboard use and labels on the sign-in and register forms | frontend | `good first issue`, `accessibility` |
| 6 | Write clearer empty-state messages on list pages | frontend | `good first issue`, `frontend` |
| 7 | Add tests for one backend package of your choice | backend | `good first issue`, `tests` |
| 8 | Windows setup guide (PowerShell steps) | docs | `good first issue`, `documentation` |
| 9 | Prepare the site for translation (move text into one place) | frontend | `help wanted`, `i18n` |

## Details

### 1. Add a public Cancellation and Refund page
The site has Privacy, Terms and Contact pages. Add a matching **Cancellation and Refund** page, linked from the
footer, and use the same layout. Keep the wording simple and mark it as a template the owner must review.
*Where to look:* the existing legal pages under `frontend/src/features` and the footer component.

### 2. Add screenshots and the demo video to the README
Add 3 or 4 screenshots (dashboard, Kanban board, AI task suggestions, organisation) and a link to the demo video.
Store images in `docs/images/`, keep each under 500 KB.

### 3. Show a "server is waking up" message on slow first load
The free hosting plan puts the backend to sleep, so the first request can take about 30 seconds. Show a calm
message ("Waking up the server, this can take up to a minute") when the first request is slow, instead of a blank screen.
*Where to look:* the API client in `frontend/src` and the global error handling.

### 4. Troubleshooting section for local setup
List the 6 or so errors a new person is most likely to hit (wrong Java version, missing `JWT_SECRET`, port already in use,
database connection refused, `npm install` failures) with the cause and the fix. Put it in `docs/` and link it from the README.

### 5. Keyboard use and labels on the sign-in and register forms
Check that every field has a label, focus order is sensible, errors are announced, and the whole form can be used without a mouse.
Fix what you find and list it in the pull request.

### 6. Clearer empty-state messages
Find list pages that show an empty box (no employees, no projects, no invitations) and add a short message that
says what the page is for and what to do next, with a button where it makes sense.

### 7. Add tests for one backend package
Pick any package under `backend/src/main/java/com/tenemsa/platform`, read the existing tests in `backend/src/test`
for the style, and add tests for behaviour that is not covered yet. Say in the pull request what you covered.

### 8. Windows setup guide
Write the local setup steps for Windows (PowerShell): installing Java 21 and Node, setting environment variables,
starting the backend and the website. Test every command on a real machine.

### 9. Prepare for translation
Moving the visible text of one feature into a single file per language is the first step towards other languages.
Pick one small feature, do it there, and describe the approach in the pull request so we can agree before doing the rest.
