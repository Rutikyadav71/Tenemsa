-- Job openings, candidates and interview notes. See docs/recruitment.md.
CREATE TABLE job_openings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    department VARCHAR(80),
    location VARCHAR(80),
    employment_type VARCHAR(20) NOT NULL,
    description VARCHAR(4000) NOT NULL,
    status VARCHAR(10) NOT NULL,
    created_by_emp_id INT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    closed_at TIMESTAMP
);
CREATE TABLE candidates (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    opening_id BIGINT NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL,
    phone VARCHAR(30),
    origin VARCHAR(30) NOT NULL,
    stage VARCHAR(12) NOT NULL,
    reject_reason VARCHAR(200),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE TABLE candidate_notes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    candidate_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    author_emp_id INT NOT NULL,
    kind VARCHAR(10) NOT NULL,
    score INT,
    body VARCHAR(1500) NOT NULL,
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_openings_company ON job_openings (company_id, status);
CREATE INDEX idx_candidates_opening ON candidates (company_id, opening_id);
CREATE UNIQUE INDEX uq_candidate_email ON candidates (opening_id, email);
CREATE INDEX idx_candidate_notes ON candidate_notes (candidate_id);
