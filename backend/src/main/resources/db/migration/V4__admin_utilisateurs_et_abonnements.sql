-- V4__admin_utilisateurs_et_abonnements.sql
-- Vue admin par utilisateur, statistiques GROUP BY et maintenance planifiée des abonnements.
-- Toutes les opérations sont additives (colonnes nullables, index) : aucune donnée existante n'est modifiée,
-- hormis le remplissage initial de users.derniere_connexion à partir des sessions déjà ouvertes.

-- 1. Dernière connexion de l'utilisateur (mise à jour à chaque ouverture / rafraîchissement de session)
ALTER TABLE users ADD COLUMN IF NOT EXISTS derniere_connexion TIMESTAMP;

UPDATE users u
SET derniere_connexion = rt.derniere
FROM (SELECT user_id, MAX(date_creation) AS derniere FROM refresh_tokens GROUP BY user_id) rt
WHERE rt.user_id = u.id AND u.derniere_connexion IS NULL;

-- 2. Rattachement des questions au conseiller et des sessions USSD à un compte (jamais de numéro stocké)
ALTER TABLE chat_logs ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE ussd_sessions ADD COLUMN IF NOT EXISTS user_id BIGINT REFERENCES users(id) ON DELETE SET NULL;

CREATE INDEX IF NOT EXISTS idx_chat_logs_user_date ON chat_logs(user_id, date_question);
CREATE INDEX IF NOT EXISTS idx_ussd_sessions_user_date ON ussd_sessions(user_id, date_session);

-- 3. Index pour la fiche utilisateur, la liste filtrée et les séries GROUP BY du dashboard
CREATE INDEX IF NOT EXISTS idx_users_date_creation ON users(date_creation);
CREATE INDEX IF NOT EXISTS idx_users_role ON users(role);
CREATE INDEX IF NOT EXISTS idx_diagnostics_date_analyse ON diagnostics(date_analyse);
CREATE INDEX IF NOT EXISTS idx_diagnostics_user_date ON diagnostics(user_id, date_analyse);

-- 4. Index pour les abonnements : historique par utilisateur et tâche planifiée (statut + échéance)
CREATE INDEX IF NOT EXISTS idx_abonnements_user_date ON abonnements(user_id, date_debut);
CREATE INDEX IF NOT EXISTS idx_abonnements_statut_date_fin ON abonnements(statut, date_fin);
CREATE INDEX IF NOT EXISTS idx_abonnements_statut_date_debut ON abonnements(statut, date_debut);
