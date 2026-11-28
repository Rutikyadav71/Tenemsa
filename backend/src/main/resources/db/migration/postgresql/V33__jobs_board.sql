-- Companies can keep their Open jobs off the global Tenemsa Jobs board. See docs/jobs-board.md.
ALTER TABLE companies ADD COLUMN jobs_listed BOOLEAN NOT NULL DEFAULT TRUE;
