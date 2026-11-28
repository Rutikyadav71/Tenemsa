-- Project member roles and members-only projects. Existing projects stay open to the whole company. See docs/project-roles.md.
ALTER TABLE projects ADD COLUMN members_only BOOLEAN NOT NULL DEFAULT FALSE;
CREATE TABLE project_members (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    project_id BIGINT NOT NULL,
    emp_id INT NOT NULL,
    role VARCHAR(8) NOT NULL,
    added_by_emp_id INT,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uq_project_member UNIQUE (project_id, emp_id)
);
CREATE INDEX idx_project_members_emp ON project_members (company_id, emp_id);
