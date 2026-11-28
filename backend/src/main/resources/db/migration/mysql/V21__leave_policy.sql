-- Leave types, yearly balances (computed from these plus approved leave), holiday calendar. See docs/leave-policy.md.
CREATE TABLE leave_types (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id         BIGINT NOT NULL,
    name               VARCHAR(40) NOT NULL,
    days_per_year      DOUBLE NOT NULL DEFAULT 0,
    carry_forward_max  DOUBLE NOT NULL DEFAULT 0,
    unlimited          BOOLEAN NOT NULL DEFAULT FALSE,
    paid               BOOLEAN NOT NULL DEFAULT TRUE,
    active             BOOLEAN NOT NULL DEFAULT TRUE,
    color              VARCHAR(7),
    sort_order         INT NOT NULL DEFAULT 0,
    created_at         DATETIME(6) NOT NULL,
    CONSTRAINT uq_leave_type_name UNIQUE (company_id, name)
);

CREATE TABLE holidays (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id    BIGINT NOT NULL,
    holiday_date  DATE NOT NULL,
    name          VARCHAR(80) NOT NULL,
    created_at    DATETIME(6) NOT NULL,
    CONSTRAINT uq_holiday_date UNIQUE (company_id, holiday_date)
);

CREATE TABLE leave_balance_adjustments (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id     BIGINT NOT NULL,
    emp_id         INT NOT NULL,
    leave_type_id  BIGINT NOT NULL,
    balance_year   INT NOT NULL,
    days           DOUBLE NOT NULL,
    reason         VARCHAR(200) NOT NULL,
    created_by     VARCHAR(255) NOT NULL,
    created_at     DATETIME(6) NOT NULL
);
CREATE INDEX idx_leave_adj ON leave_balance_adjustments (company_id, emp_id, balance_year);

ALTER TABLE leaves ADD COLUMN leave_type_id BIGINT;
ALTER TABLE leaves ADD COLUMN days DOUBLE;
