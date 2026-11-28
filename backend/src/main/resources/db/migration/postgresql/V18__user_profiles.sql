-- One profile row per person. Kept apart from "users" so the sign-in table stays small and
-- so everything a person fills in about themselves lives in one place.
CREATE TABLE user_profiles (
    user_id            BIGINT       PRIMARY KEY,
    company_id         BIGINT       NOT NULL,
    -- shown to everyone in the company
    headline           VARCHAR(120),
    bio                VARCHAR(600),
    skills             VARCHAR(700),
    pronouns           VARCHAR(30),
    phone              VARCHAR(20),
    city               VARCHAR(80),
    country            VARCHAR(80),
    timezone           VARCHAR(50),
    work_mode          VARCHAR(10),
    linkedin_url       VARCHAR(200),
    github_url         VARCHAR(200),
    website_url        VARCHAR(200),
    show_birthday      BOOLEAN      NOT NULL DEFAULT FALSE,
    -- private: the person, the owner and HR only
    personal_email     VARCHAR(200),
    personal_phone     VARCHAR(20),
    date_of_birth      DATE,
    gender             VARCHAR(20),
    blood_group        VARCHAR(5),
    address            VARCHAR(300),
    emergency_name     VARCHAR(100),
    emergency_relation VARCHAR(50),
    emergency_phone    VARCHAR(20),
    -- set by the owner, an admin or HR, not by the person
    job_title          VARCHAR(100),
    employment_type    VARCHAR(20),
    date_of_joining    DATE,
    reports_to_user_id BIGINT,
    updated_at         TIMESTAMP(6) NOT NULL
);
CREATE INDEX idx_user_profiles_company ON user_profiles (company_id);
