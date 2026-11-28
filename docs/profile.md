# Profiles, People directory and the start-up screen (Phase 12)

## Start-up screen

`frontend/index.html` holds a plain HTML and CSS screen (the Tenemsa logo animating) that paints before any script has downloaded. `src/shared/lib/boot.ts` removes it once the app has rendered, the fonts are ready, nothing is still downloading a page (`PageLoading` holds it) and the animation has had `MIN_MS` (1.8 s) to play. A hard limit (`MAX_MS`, 9 s) stops it ever being stuck; after 15 s it offers a reload link. It shows once per browser tab (`sessionStorage` key `tenemsa-boot`). People who ask for reduced motion get the same screen without movement. The small logo file is `public/brand/tenemsa-logo-splash.webp`.

## Profile data

Table `user_profiles` (Flyway V18, both databases), one row per user, no foreign key (deleting a person removes it in `EmployeeServiceImpl`). Three kinds of field:

| Kind | Fields | Who can change | Who can see |
|---|---|---|---|
| Public | headline, bio, skills, pronouns, work phone, city, country, time zone, work mode, LinkedIn, GitHub, website | the person | everyone in the company |
| Private | personal email and phone, date of birth, gender, blood group, home address, emergency contact | the person | the person, the owner, HR |
| Work | job title, employment type, joining date, reports to | owner, admin, HR (`user:update`) | everyone in the company |

A birthday is shown to colleagues (day and month only) only when the person switches it on. Name is changed by the person; email, department and role stay with `Employees`.

## API (`/api/profile`)

| Method | Path | What |
|---|---|---|
| GET | `/me` | my profile, with `completeness` (percent and what is missing) |
| PATCH | `/me` | change my profile. A missing field stays; `""` clears it |
| GET | `/{userId}` | a colleague's profile (private parts only when allowed) |
| PUT | `/{userId}/work` | set work details (`user:update`, audited as `PROFILE_WORK_UPDATED`) |
| GET | `/directory?q=&department=&page=&size=` | the People directory (name, department, job title, headline, skill) |
| GET | `/celebrations?days=` | birthdays (only shown ones) and work anniversaries |

Every query is filtered by the caller's company. All validation lives in `ProfileRules` (phone format, https links on the right site, real time zones, birth date 14 to 100 years ago, up to 15 skills, allowed choices) and errors come back as plain messages the screen shows as they are.

## Screens (`frontend/src/features/profile`)

- **My profile:** a summary card with a progress ring around the photo, and tabs (Overview, Work and location, Personal). Each card has its own Edit button and saves alone. "Profile strength" lists what is missing and opens the right card. "How others see me" previews the page as a colleague sees it.
- **People:** search, department filter, a "Coming up" strip, a card for each person with **Profile** and **Message** buttons. Message opens `/chat?with=<userId>`; the chat page looks the person up (`GET /api/profile/{userId}`), chooses the right chat address (owners and admins by user id, everyone else by employee id) and opens the conversation.
- **A colleague's profile** has **Message** and **Email** buttons under the badges.
- Each label (job title, role, department, work mode) is shown once, so "Employee" never appears twice.

## Tests

`ProfileTest` (8 tests): growth of completeness, refused bad values, clearing, private visibility, work details permission, cross-company isolation, directory and celebrations, deleting a person.
