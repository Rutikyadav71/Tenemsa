-- Company brand and profile: logo, colour and the details an organisation normally keeps on file.
ALTER TABLE companies ADD COLUMN logo_url       VARCHAR(500);
ALTER TABLE companies ADD COLUMN brand_color    VARCHAR(7);
ALTER TABLE companies ADD COLUMN tagline        VARCHAR(160);
ALTER TABLE companies ADD COLUMN description    VARCHAR(1000);
ALTER TABLE companies ADD COLUMN legal_name     VARCHAR(150);
ALTER TABLE companies ADD COLUMN industry       VARCHAR(60);
ALTER TABLE companies ADD COLUMN company_size   VARCHAR(20);
ALTER TABLE companies ADD COLUMN founded_year   INT;
ALTER TABLE companies ADD COLUMN website        VARCHAR(200);
ALTER TABLE companies ADD COLUMN contact_email  VARCHAR(200);
ALTER TABLE companies ADD COLUMN phone          VARCHAR(30);
ALTER TABLE companies ADD COLUMN address        VARCHAR(300);
ALTER TABLE companies ADD COLUMN city           VARCHAR(80);
ALTER TABLE companies ADD COLUMN country        VARCHAR(80);
ALTER TABLE companies ADD COLUMN timezone       VARCHAR(50);
ALTER TABLE companies ADD COLUMN linkedin_url   VARCHAR(200);
ALTER TABLE companies ADD COLUMN listed_publicly BOOLEAN NOT NULL DEFAULT TRUE;
CREATE INDEX idx_companies_name ON companies (name);

-- Emailed one-time codes: second step of every sign-in and the check that a new company's owner has a real mailbox.
-- Only a hash of the code is stored.
CREATE TABLE auth_challenges (
    id            VARCHAR(40)  PRIMARY KEY,
    purpose       VARCHAR(20)  NOT NULL,
    user_id       BIGINT,
    company_id    BIGINT,
    email         VARCHAR(255) NOT NULL,
    display_name  VARCHAR(100),
    payload       VARCHAR(1500),
    code_hash     VARCHAR(64)  NOT NULL,
    attempts      INT          NOT NULL DEFAULT 0,
    sends         INT          NOT NULL DEFAULT 1,
    remember_me   BOOLEAN      NOT NULL DEFAULT FALSE,
    device_label  VARCHAR(255),
    ip            VARCHAR(64),
    created_at    TIMESTAMP(6)  NOT NULL,
    last_sent_at  TIMESTAMP(6)  NOT NULL,
    expires_at    TIMESTAMP(6)  NOT NULL,
    consumed      BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_auth_challenges_expires ON auth_challenges (expires_at);

-- A refresh token that was just exchanged stays usable for a short grace period, so a tab that closes or a second
-- tab that races the first no longer signs the person out. Rotated tokens do not show up as separate devices.
ALTER TABLE refresh_tokens ADD COLUMN rotated_at TIMESTAMP(6);
