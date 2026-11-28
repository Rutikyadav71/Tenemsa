-- Hours logged by people against project tasks or whole projects. See docs/time-tracking.md.
CREATE TABLE time_entries (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id  BIGINT NOT NULL,
    emp_id      INT NOT NULL,
    issue_id    BIGINT,
    project_id  BIGINT NOT NULL,
    work_date   DATE NOT NULL,
    minutes     INT NOT NULL,
    note        VARCHAR(200),
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_time_company_emp_date ON time_entries (company_id, emp_id, work_date);
CREATE INDEX idx_time_company_date ON time_entries (company_id, work_date);
CREATE INDEX idx_time_company_issue ON time_entries (company_id, issue_id);
