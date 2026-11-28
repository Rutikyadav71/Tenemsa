-- AI agent (approve-first): what the agent suggests, and who decided. See docs/agent.md.
CREATE TABLE agent_proposals (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    subject_type VARCHAR(12) NOT NULL,
    subject_id BIGINT NOT NULL,
    status VARCHAR(10) NOT NULL,
    summary VARCHAR(600) NOT NULL,
    actions_json TEXT NOT NULL,
    model VARCHAR(80),
    prompt_version VARCHAR(40),
    requested_by_emp_id INT NOT NULL,
    decided_by_emp_id INT,
    decided_at TIMESTAMP NULL,
    outcome VARCHAR(600),
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_agent_proposals_company ON agent_proposals (company_id, status);
CREATE INDEX idx_agent_proposals_subject ON agent_proposals (company_id, subject_type, subject_id);
