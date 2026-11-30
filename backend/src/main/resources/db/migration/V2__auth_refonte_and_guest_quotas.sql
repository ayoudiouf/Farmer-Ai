-- V2__auth_refonte_and_guest_quotas.sql
-- Évolution pour l'authentification sans mot de passe, Google One Tap et le mode invité

-- 1. Table users : assouplissement et nouveaux champs
ALTER TABLE users ALTER COLUMN telephone DROP NOT NULL;
ALTER TABLE users ALTER COLUMN mot_de_passe_hash DROP NOT NULL;
ALTER TABLE users ADD COLUMN IF NOT EXISTS email VARCHAR(255) UNIQUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS google_id VARCHAR(255) UNIQUE;
ALTER TABLE users ADD COLUMN IF NOT EXISTS culture_principale VARCHAR(100);

-- 2. Table diagnostics : support des invités
ALTER TABLE diagnostics ALTER COLUMN user_id DROP NOT NULL;
ALTER TABLE diagnostics ADD COLUMN IF NOT EXISTS guest_device_id VARCHAR(100);
CREATE INDEX IF NOT EXISTS idx_diagnostics_guest_device ON diagnostics(guest_device_id);
CREATE INDEX IF NOT EXISTS idx_diagnostics_date_analyse ON diagnostics(date_analyse);

-- 3. Table des codes de vérification OTP
CREATE TABLE IF NOT EXISTS verification_codes (
    id BIGSERIAL PRIMARY KEY,
    telephone VARCHAR(30) NOT NULL,
    code_hash VARCHAR(255) NOT NULL,
    canal VARCHAR(20) NOT NULL DEFAULT 'SMS',
    date_expiration TIMESTAMP NOT NULL,
    tentatives INT NOT NULL DEFAULT 0,
    consomme BOOLEAN NOT NULL DEFAULT FALSE,
    date_creation TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_verification_tel ON verification_codes(telephone);
CREATE INDEX IF NOT EXISTS idx_verification_active ON verification_codes(telephone, consomme, date_expiration);

-- 4. Table des Refresh Tokens (Session 30 jours)
CREATE TABLE IF NOT EXISTS refresh_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(255) NOT NULL UNIQUE,
    date_expiration TIMESTAMP NOT NULL,
    revoque BOOLEAN NOT NULL DEFAULT FALSE,
    date_creation TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_refresh_token_hash ON refresh_tokens(token_hash);
CREATE INDEX IF NOT EXISTS idx_refresh_token_user ON refresh_tokens(user_id);

-- 5. Table des quotas invités par Device ID (3 essais cumulés max, max 2 diagnostics photo)
CREATE TABLE IF NOT EXISTS guest_usages (
    id BIGSERIAL PRIMARY KEY,
    device_id VARCHAR(100) NOT NULL UNIQUE,
    nombre_diagnostics INT NOT NULL DEFAULT 0,
    nombre_questions INT NOT NULL DEFAULT 0,
    total_essais INT NOT NULL DEFAULT 0,
    premier_essai TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    dernier_essai TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_guest_device ON guest_usages(device_id);

-- 6. Table de limitation des essais par IP (15 par jour max car IP 4G/mobiles partagées)
CREATE TABLE IF NOT EXISTS ip_usages (
    id BIGSERIAL PRIMARY KEY,
    ip_address VARCHAR(45) NOT NULL,
    date_jour DATE NOT NULL,
    nombre_essais INT NOT NULL DEFAULT 1,
    CONSTRAINT uq_ip_jour UNIQUE(ip_address, date_jour)
);
CREATE INDEX IF NOT EXISTS idx_ip_usages_lookup ON ip_usages(ip_address, date_jour);

-- 7. Table de rate limiting pour les envois de SMS/OTP (anti-fraude)
CREATE TABLE IF NOT EXISTS otp_request_limits (
    id BIGSERIAL PRIMARY KEY,
    identifiant VARCHAR(100) NOT NULL, -- téléphone ou IP
    type_identifiant VARCHAR(20) NOT NULL, -- 'PHONE' ou 'IP'
    fenetre_temps TIMESTAMP NOT NULL,
    compteur INT NOT NULL DEFAULT 1
);
CREATE INDEX IF NOT EXISTS idx_otp_limits ON otp_request_limits(identifiant, type_identifiant, fenetre_temps);
