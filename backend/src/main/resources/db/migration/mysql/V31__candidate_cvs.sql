-- CVs attached to candidates (uploaded by HR or sent through the public careers page). See docs/recruitment.md.
CREATE TABLE candidate_cvs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    candidate_id BIGINT NOT NULL,
    file_name VARCHAR(120) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    size_bytes BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uq_candidate_cv UNIQUE (candidate_id)
);
CREATE TABLE candidate_cv_files (
    cv_id BIGINT PRIMARY KEY,
    content MEDIUMBLOB NOT NULL
);
