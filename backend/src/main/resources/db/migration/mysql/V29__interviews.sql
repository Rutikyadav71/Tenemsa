-- Interviews: scheduling (with an online meeting link), the panel, and each interviewer's scorecard. See docs/interviews.md.
CREATE TABLE interviews (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    candidate_id BIGINT NOT NULL,
    opening_id BIGINT NOT NULL,
    round_name VARCHAR(60) NOT NULL,
    starts_at TIMESTAMP NOT NULL,
    duration_min INT NOT NULL,
    meeting_mode VARCHAR(12) NOT NULL,
    meeting_url VARCHAR(500),
    external_id VARCHAR(160),
    location VARCHAR(200),
    notes VARCHAR(1000),
    status VARCHAR(12) NOT NULL,
    created_by_emp_id INT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_interviews_company ON interviews (company_id, starts_at);
CREATE INDEX idx_interviews_candidate ON interviews (company_id, candidate_id);
CREATE TABLE interview_panel (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    interview_id BIGINT NOT NULL,
    emp_id INT NOT NULL,
    CONSTRAINT uq_interview_panel UNIQUE (interview_id, emp_id)
);
CREATE TABLE interview_feedback (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    interview_id BIGINT NOT NULL,
    emp_id INT NOT NULL,
    rating INT NOT NULL,
    recommendation VARCHAR(12) NOT NULL,
    strengths VARCHAR(1500),
    concerns VARCHAR(1500),
    notes VARCHAR(3000),
    submitted_at TIMESTAMP NOT NULL,
    CONSTRAINT uq_interview_feedback UNIQUE (interview_id, emp_id)
);
