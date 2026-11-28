-- Feedback from people to the Tenemsa team. Read in the platform console; no email involved.
CREATE TABLE product_feedback (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id       BIGINT NOT NULL,
    company_name     VARCHAR(150) NOT NULL,
    submitter_emp_id INT NOT NULL,
    submitter_name   VARCHAR(150) NOT NULL,
    submitter_role   VARCHAR(30),
    rating           INT NOT NULL,
    category         VARCHAR(12) NOT NULL,
    area             VARCHAR(16) NOT NULL,
    message          TEXT NOT NULL,
    wanted_features  TEXT,
    page_path        VARCHAR(200),
    status           VARCHAR(10) NOT NULL,
    admin_note       TEXT,
    public_reply     TEXT,
    handled_by       VARCHAR(255),
    created_at       DATETIME(6) NOT NULL,
    updated_at       DATETIME(6) NOT NULL
);
CREATE INDEX idx_feedback_status ON product_feedback (status, created_at);
CREATE INDEX idx_feedback_company ON product_feedback (company_id, submitter_emp_id, created_at);
