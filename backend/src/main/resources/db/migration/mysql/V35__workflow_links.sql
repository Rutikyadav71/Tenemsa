-- Workflow links: absence as loss of pay (optional), and employee exits. See docs/offboarding.md and docs/payroll.md.
ALTER TABLE payroll_settings ADD COLUMN lop_for_absence BOOLEAN NOT NULL DEFAULT FALSE;
CREATE TABLE employee_exits (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    last_working_day DATE NOT NULL,
    reason VARCHAR(300),
    status VARCHAR(10) NOT NULL,
    created_by VARCHAR(160),
    created_at TIMESTAMP NOT NULL,
    completed_at TIMESTAMP,
    CONSTRAINT uq_exit_user UNIQUE (company_id, user_id)
);
CREATE INDEX idx_exit_due ON employee_exits (status, last_working_day);
