-- V1__init_schema.sql : Schéma initial conforme aux entités existantes

CREATE TABLE IF NOT EXISTS users (
    id BIGSERIAL PRIMARY KEY,
    photo_url VARCHAR(255),
    telephone VARCHAR(30) UNIQUE,
    nom_complet VARCHAR(255),
    region VARCHAR(100),
    langue VARCHAR(30),
    mot_de_passe_hash VARCHAR(255),
    role VARCHAR(30),
    date_creation TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS diagnostics (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT REFERENCES users(id),
    culture_concernee VARCHAR(255),
    url_photo VARCHAR(1024),
    maladie_detectee VARCHAR(255),
    indice_confiance DOUBLE PRECISION,
    recommandation VARCHAR(2000),
    date_analyse TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS abonnements (
    id BIGSERIAL PRIMARY KEY,
    user_id VARCHAR(255),
    plan VARCHAR(255),
    statut VARCHAR(255),
    date_debut TIMESTAMP,
    date_fin TIMESTAMP,
    reference_paiement VARCHAR(255)
);
