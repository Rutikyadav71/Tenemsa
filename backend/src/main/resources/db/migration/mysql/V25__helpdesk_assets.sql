-- Helpdesk tickets and the company asset register. See docs/helpdesk-assets.md.
CREATE TABLE tickets (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    requester_emp_id INT NOT NULL,
    category VARCHAR(12) NOT NULL,
    subject VARCHAR(160) NOT NULL,
    body VARCHAR(2000) NOT NULL,
    priority VARCHAR(8) NOT NULL,
    status VARCHAR(12) NOT NULL,
    assignee_emp_id INT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    resolved_at TIMESTAMP
);
CREATE TABLE ticket_comments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    ticket_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    author_emp_id INT NOT NULL,
    body VARCHAR(2000) NOT NULL,
    internal_note BOOLEAN NOT NULL,
    created_at TIMESTAMP NOT NULL
);
CREATE TABLE assets (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    tag VARCHAR(40) NOT NULL,
    name VARCHAR(120) NOT NULL,
    category VARCHAR(20) NOT NULL,
    serial_number VARCHAR(80),
    purchase_date DATE,
    warranty_until DATE,
    status VARCHAR(12) NOT NULL,
    assigned_emp_id INT,
    assigned_at TIMESTAMP,
    notes VARCHAR(500),
    created_at TIMESTAMP NOT NULL
);
CREATE TABLE asset_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    asset_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    action VARCHAR(12) NOT NULL,
    emp_id INT,
    by_emp_id INT NOT NULL,
    note VARCHAR(200),
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_tickets_company ON tickets (company_id, status);
CREATE INDEX idx_tickets_requester ON tickets (company_id, requester_emp_id);
CREATE INDEX idx_ticket_comments ON ticket_comments (ticket_id);
CREATE UNIQUE INDEX uq_asset_tag ON assets (company_id, tag);
CREATE INDEX idx_assets_holder ON assets (company_id, assigned_emp_id);
CREATE INDEX idx_asset_history ON asset_history (asset_id);
