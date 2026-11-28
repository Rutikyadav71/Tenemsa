# Recruitment (Phase 12, stage 8)

For admins and HR only (`company:manage` or `user:update`). Candidates' details are never visible to anyone else.

## Openings
Title, department, location, type (full time, part time, contract, intern), description, status DRAFT / OPEN / CLOSED. Candidates can be added only to an OPEN opening. Closing keeps all candidates; deleting an opening deletes its candidates and notes (asked to confirm).

## Candidates and the pipeline
Stages: APPLIED, SCREEN, INTERVIEW, OFFER, HIRED, REJECTED.
- Name, email (validated, unique per opening, case-insensitive), phone, where from (careers, referral, LinkedIn, agency, other).
- Move forward or back between applied and offer. HIRED only from OFFER and final. REJECTED needs a reason and can only go back to APPLIED.
- Notes (anyone with access) and interview feedback with a 1 to 5 score; the average shows on the card.
- A hired candidate has an "Add as employee" shortcut to the normal add-person form (no data is copied automatically).
- Candidates and notes can be deleted, for people who ask for their data to be removed.

## Dashboard numbers
Open jobs, active candidates, interviewing, offers out, hired in the last 90 days.

## API (`/api/recruitment`)
`/summary`, `/openings` (+ `/{id}`, `/{id}/candidates`), `/candidates` (+ `/{id}`, `/{id}/stage`, `/{id}/notes`). All changes are audited as `RECRUITMENT_CHANGED`.

## Database
`V26__recruitment.sql` (MySQL and PostgreSQL): `job_openings`, `candidates` (unique opening + email), `candidate_notes`.

## Not done yet
CV/resume file upload, public careers page and application form, interview scheduling with the calendar, interviewer assignment and hiring-manager access, offer letters, e-mails to candidates, and copying a hired candidate into a new employee automatically.

## CVs and the public careers page (round five)
- **CV upload:** HR can attach, replace, download and remove a CV on a candidate (`POST/GET/DELETE /api/recruitment/candidates/{id}/cv`). PDF, DOC or DOCX, up to 5 MB. The type is decided from the file's own first bytes, not the name or what the browser says; the file is stored in the database (`candidate_cvs`, `candidate_cv_files`, V31) and downloaded as an attachment with `nosniff`. Deleting a candidate or opening deletes their CVs.
- **Public careers page:** `/careers/{company-slug}` lists only jobs with status Open (`GET /api/public/careers/{slug}`) and lets anyone apply (`POST /api/public/careers/apply`, multipart, optional CV and cover note). Applicants land in the pipeline with origin CAREERS, get a confirmation email, and the owner and HR get an in-app notice. A hidden form field catches simple bots, the endpoint is rate limited per IP (5 applications an hour), frozen or closed companies show nothing, and a person who already applied to a job cannot apply again.
- HR sees the careers link at the top of the Recruitment page.
- Not built: resume parsing, applicant self-service status page, custom application questions.
