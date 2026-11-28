-- Jobs: work mode and pay range. Job alerts: email subscriptions to a saved search. See docs/jobs-board.md.
ALTER TABLE job_openings ADD COLUMN work_mode VARCHAR(8) NOT NULL DEFAULT 'ONSITE';
ALTER TABLE job_openings ADD COLUMN salary_min INT;
ALTER TABLE job_openings ADD COLUMN salary_max INT;
ALTER TABLE job_openings ADD COLUMN salary_currency VARCHAR(3);
ALTER TABLE job_openings ADD COLUMN salary_period VARCHAR(5);

CREATE TABLE job_alerts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    email VARCHAR(160) NOT NULL,
    token VARCHAR(64) NOT NULL,
    confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    keywords VARCHAR(80),
    location VARCHAR(80),
    work_mode VARCHAR(8),
    job_type VARCHAR(10),
    department VARCHAR(80),
    company_slug VARCHAR(80),
    frequency VARCHAR(6) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    confirmed_at TIMESTAMP NULL,
    last_sent_at TIMESTAMP NULL,
    CONSTRAINT uq_job_alert_token UNIQUE (token)
);
CREATE INDEX idx_job_alerts_email ON job_alerts (email);
