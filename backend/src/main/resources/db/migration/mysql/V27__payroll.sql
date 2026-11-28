-- Payroll settings, salary structures, monthly runs and payslips (India). See docs/payroll.md.
CREATE TABLE payroll_settings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    pf_enabled BOOLEAN NOT NULL,
    pf_ceiling DOUBLE NOT NULL,
    pf_rate DOUBLE NOT NULL,
    esi_enabled BOOLEAN NOT NULL,
    esi_limit DOUBLE NOT NULL,
    esi_employee_rate DOUBLE NOT NULL,
    esi_employer_rate DOUBLE NOT NULL,
    pt_mode VARCHAR(12) NOT NULL,
    pt_fixed DOUBLE NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE TABLE salary_structures (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    emp_id INT NOT NULL,
    basic_monthly DOUBLE NOT NULL,
    hra_monthly DOUBLE NOT NULL,
    special_monthly DOUBLE NOT NULL,
    other_monthly DOUBLE NOT NULL,
    regime VARCHAR(3) NOT NULL,
    declared_annual DOUBLE NOT NULL,
    pt_exempt BOOLEAN NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE TABLE payroll_runs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    company_id BIGINT NOT NULL,
    period_ym VARCHAR(7) NOT NULL,
    status VARCHAR(10) NOT NULL,
    created_by_emp_id INT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    finalised_at TIMESTAMP
);
CREATE TABLE payslips (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_id BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    emp_id INT NOT NULL,
    emp_name VARCHAR(120) NOT NULL,
    days_in_period INT NOT NULL,
    lop_days DOUBLE NOT NULL,
    paid_days DOUBLE NOT NULL,
    basic DOUBLE NOT NULL,
    hra DOUBLE NOT NULL,
    special DOUBLE NOT NULL,
    other DOUBLE NOT NULL,
    gross DOUBLE NOT NULL,
    pf_employee DOUBLE NOT NULL,
    esi_employee DOUBLE NOT NULL,
    prof_tax DOUBLE NOT NULL,
    tds DOUBLE NOT NULL,
    total_deductions DOUBLE NOT NULL,
    net_pay DOUBLE NOT NULL,
    pf_employer DOUBLE NOT NULL,
    esi_employer DOUBLE NOT NULL,
    edli_admin DOUBLE NOT NULL,
    employer_cost DOUBLE NOT NULL,
    regime VARCHAR(3) NOT NULL,
    created_at TIMESTAMP NOT NULL
);
CREATE UNIQUE INDEX uq_payroll_settings ON payroll_settings (company_id);
CREATE UNIQUE INDEX uq_salary_structure ON salary_structures (company_id, emp_id);
CREATE UNIQUE INDEX uq_payroll_run ON payroll_runs (company_id, period_ym);
CREATE INDEX idx_payslips_run ON payslips (company_id, run_id);
CREATE INDEX idx_payslips_emp ON payslips (company_id, emp_id);
