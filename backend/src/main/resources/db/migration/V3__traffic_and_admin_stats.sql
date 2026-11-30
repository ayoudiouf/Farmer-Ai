-- V3__traffic_and_admin_stats.sql
-- Tables pour le suivi du trafic anonyme, les sessions USSD dédupliquées et les journaux de conseils

-- 1. Table des vues de pages (anonyme : aucun stockage d'adresse IP ni de numéro de téléphone)
CREATE TABLE IF NOT EXISTS page_views (
    id BIGSERIAL PRIMARY KEY,
    visitor_id VARCHAR(64) NOT NULL,
    path VARCHAR(100) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_page_views_created_at ON page_views(created_at);
CREATE INDEX IF NOT EXISTS idx_page_views_path ON page_views(path);

-- 2. Table des sessions USSD uniques (session_id UNIQUE pour éviter de compter chaque étape, zéro stockage de numéro)
CREATE TABLE IF NOT EXISTS ussd_sessions (
    id BIGSERIAL PRIMARY KEY,
    session_id VARCHAR(100) NOT NULL UNIQUE,
    canal VARCHAR(20) NOT NULL DEFAULT 'USSD',
    date_session TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_ussd_sessions_date ON ussd_sessions(date_session);

-- 3. Table des statistiques de requêtes au conseiller RAG (canal uniquement, respect strict de la vie privée sans stocker le texte)
CREATE TABLE IF NOT EXISTS chat_logs (
    id BIGSERIAL PRIMARY KEY,
    canal VARCHAR(20) NOT NULL, -- 'WEB', 'USSD', 'WHATSAPP'
    langue VARCHAR(30),
    date_question TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_chat_logs_date ON chat_logs(date_question);

-- 4. Montant facturé pour les abonnements (contrôle strict du montant attendu depuis la base)
ALTER TABLE abonnements ADD COLUMN IF NOT EXISTS montant INT;
