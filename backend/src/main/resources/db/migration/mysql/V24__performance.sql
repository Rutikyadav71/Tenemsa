-- Goals and key results, review cycles and reviews, 1:1 meetings, peer feedback. See docs/performance.md.
CREATE TABLE goals (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    owner_emp_id INT NOT NULL,
    title VARCHAR(160) NOT NULL,
    description VARCHAR(1000),
    period_label VARCHAR(20) NOT NULL,
    due_date DATE,
    parent_goal_id BIGINT,
    visibility VARCHAR(10) NOT NULL,
    status VARCHAR(12) NOT NULL,
    progress INT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE TABLE key_results (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    goal_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL,
    start_value DOUBLE NOT NULL,
    target_value DOUBLE NOT NULL,
    current_value DOUBLE NOT NULL,
    unit VARCHAR(20),
    sort_order INT NOT NULL
);
CREATE TABLE goal_checkins (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    goal_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    author_emp_id INT NOT NULL,
    status VARCHAR(12) NOT NULL,
    progress INT NOT NULL,
    note VARCHAR(500),
    created_at TIMESTAMP NOT NULL
);
CREATE TABLE review_cycles (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    name VARCHAR(80) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status VARCHAR(10) NOT NULL,
    created_at TIMESTAMP NOT NULL
);
CREATE TABLE reviews (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    cycle_id BIGINT NOT NULL,
    emp_id INT NOT NULL,
    manager_emp_id INT,
    self_rating INT,
    self_text VARCHAR(2000),
    self_submitted BOOLEAN NOT NULL,
    manager_rating INT,
    manager_text VARCHAR(2000),
    manager_submitted BOOLEAN NOT NULL,
    shared BOOLEAN NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE TABLE one_on_ones (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    manager_emp_id INT NOT NULL,
    report_emp_id INT NOT NULL,
    meeting_date DATE NOT NULL,
    notes VARCHAR(2000),
    created_at TIMESTAMP NOT NULL
);
CREATE TABLE one_on_one_items (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    meeting_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    kind VARCHAR(10) NOT NULL,
    body VARCHAR(300) NOT NULL,
    done BOOLEAN NOT NULL,
    added_by_emp_id INT NOT NULL,
    created_at TIMESTAMP NOT NULL
);
CREATE TABLE peer_feedback (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    from_emp_id INT NOT NULL,
    to_emp_id INT NOT NULL,
    kind VARCHAR(12) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    anonymous BOOLEAN NOT NULL,
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_goals_owner ON goals (company_id, owner_emp_id);
CREATE INDEX idx_kr_goal ON key_results (goal_id);
CREATE INDEX idx_checkin_goal ON goal_checkins (goal_id);
CREATE UNIQUE INDEX uq_review_cycle_emp ON reviews (cycle_id, emp_id);
CREATE INDEX idx_121_company ON one_on_ones (company_id, manager_emp_id, report_emp_id);
CREATE INDEX idx_121_item ON one_on_one_items (meeting_id);
CREATE INDEX idx_peer_to ON peer_feedback (company_id, to_emp_id);
CREATE INDEX idx_peer_from ON peer_feedback (company_id, from_emp_id);
