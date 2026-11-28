-- Managed department list, onboarding/offboarding checklist templates and the checklists started for people. See docs/org-onboarding.md.
CREATE TABLE org_departments (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id   BIGINT NOT NULL,
    name         VARCHAR(80) NOT NULL,
    head_user_id BIGINT,
    created_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_org_department UNIQUE (company_id, name)
);

CREATE TABLE checklist_templates (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id  BIGINT NOT NULL,
    kind        VARCHAR(12) NOT NULL,
    items_json  TEXT NOT NULL,
    updated_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_checklist_template UNIQUE (company_id, kind)
);

CREATE TABLE checklists (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id  BIGINT NOT NULL,
    user_id     BIGINT NOT NULL,
    kind        VARCHAR(12) NOT NULL,
    start_date  DATE NOT NULL,
    created_by  VARCHAR(255),
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_checklists_company_user ON checklists (company_id, user_id);

CREATE TABLE checklist_items (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    checklist_id  BIGINT NOT NULL,
    company_id    BIGINT NOT NULL,
    title         VARCHAR(160) NOT NULL,
    owner         VARCHAR(12) NOT NULL,
    due_date      DATE,
    done          BOOLEAN NOT NULL DEFAULT FALSE,
    done_by       VARCHAR(150),
    done_at       TIMESTAMP NULL,
    sort_order    INT NOT NULL DEFAULT 0
);
CREATE INDEX idx_checklist_items_list ON checklist_items (checklist_id);
