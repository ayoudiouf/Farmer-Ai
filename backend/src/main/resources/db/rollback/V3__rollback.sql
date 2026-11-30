-- V3__rollback.sql
-- Script de retour arrière complet pour la migration V3

ALTER TABLE abonnements DROP COLUMN IF EXISTS montant;
DROP TABLE IF EXISTS chat_logs;
DROP TABLE IF EXISTS ussd_sessions;
DROP TABLE IF EXISTS page_views;

-- Nettoyage de l'historique Flyway pour permettre le redémarrage et la réapplication
DELETE FROM flyway_schema_history WHERE version = '3';
