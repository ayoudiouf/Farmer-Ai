-- V4__rollback.sql
-- Script de retour arrière complet pour la migration V4.
-- Attention : les statuts « expire » / « echoue » écrits par la tâche planifiée restent en base
-- (ce sont des données, pas du schéma). Le code V3 les affiche tels quels.

DROP INDEX IF EXISTS idx_abonnements_statut_date_debut;
DROP INDEX IF EXISTS idx_abonnements_statut_date_fin;
DROP INDEX IF EXISTS idx_abonnements_user_date;
DROP INDEX IF EXISTS idx_diagnostics_user_date;
DROP INDEX IF EXISTS idx_diagnostics_date_analyse;
DROP INDEX IF EXISTS idx_users_role;
DROP INDEX IF EXISTS idx_users_date_creation;
DROP INDEX IF EXISTS idx_ussd_sessions_user_date;
DROP INDEX IF EXISTS idx_chat_logs_user_date;

ALTER TABLE ussd_sessions DROP COLUMN IF EXISTS user_id;
ALTER TABLE chat_logs DROP COLUMN IF EXISTS user_id;
ALTER TABLE users DROP COLUMN IF EXISTS derniere_connexion;

-- Nettoyage de l'historique Flyway pour permettre le redémarrage et la réapplication
DELETE FROM flyway_schema_history WHERE version = '4';
