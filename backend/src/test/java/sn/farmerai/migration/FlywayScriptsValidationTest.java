package sn.farmerai.migration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlywayScriptsValidationTest {

    @Test
    @DisplayName("Validation syntaxique et présence des fichiers de migration Flyway V1 et V2")
    void testFichiersMigrationsPresentsEtValides() throws Exception {
        ClassPathResource v1 = new ClassPathResource("db/migration/V1__init_schema.sql");
        ClassPathResource v2 = new ClassPathResource("db/migration/V2__auth_refonte_and_guest_quotas.sql");

        ClassPathResource v3 = new ClassPathResource("db/migration/V3__traffic_and_admin_stats.sql");

        assertTrue(v1.exists(), "V1__init_schema.sql doit exister");
        assertTrue(v2.exists(), "V2__auth_refonte_and_guest_quotas.sql doit exister");
        assertTrue(v3.exists(), "V3__traffic_and_admin_stats.sql doit exister");

        try (InputStream is1 = v1.getInputStream();
             InputStream is2 = v2.getInputStream();
             InputStream is3 = v3.getInputStream()) {
            String sql1 = new String(is1.readAllBytes(), StandardCharsets.UTF_8);
            String sql2 = new String(is2.readAllBytes(), StandardCharsets.UTF_8);
            String sql3 = new String(is3.readAllBytes(), StandardCharsets.UTF_8);

            assertFalse(sql1.isBlank());
            assertFalse(sql2.isBlank());
            assertFalse(sql3.isBlank());

            // Vérifications des tables clés V1
            assertTrue(sql1.contains("CREATE TABLE IF NOT EXISTS users"));
            assertTrue(sql1.contains("CREATE TABLE IF NOT EXISTS diagnostics"));
            assertTrue(sql1.contains("CREATE TABLE IF NOT EXISTS abonnements"));

            // Vérifications V2
            assertTrue(sql2.contains("verification_codes"));
            assertTrue(sql2.contains("refresh_tokens"));
            assertTrue(sql2.contains("guest_usages"));
            assertTrue(sql2.contains("ip_usages"));
            assertTrue(sql2.contains("otp_request_limits"));

            // Vérifications V3 : trafic anonyme, sessions USSD dédupliquées, chat logs
            assertTrue(sql3.contains("CREATE TABLE IF NOT EXISTS page_views"));
            assertTrue(sql3.contains("CREATE TABLE IF NOT EXISTS ussd_sessions"));
            assertTrue(sql3.contains("session_id VARCHAR(100) NOT NULL UNIQUE"));
            assertFalse(sql3.contains("telephone"), "ussd_sessions ne doit jamais stocker de numéro de téléphone");
            assertTrue(sql3.contains("CREATE TABLE IF NOT EXISTS chat_logs"));
        }
    }

    @Test
    @DisplayName("V4 : migration additive présente, script de rollback présent et symétrique")
    void testMigrationV4EtRollbackPresents() throws Exception {
        ClassPathResource v4 = new ClassPathResource("db/migration/V4__admin_utilisateurs_et_abonnements.sql");
        ClassPathResource rb4 = new ClassPathResource("db/rollback/V4__rollback.sql");
        assertTrue(v4.exists(), "V4 doit exister");
        assertTrue(rb4.exists(), "Le rollback V4 doit exister");

        String sql = new String(v4.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        String rollback = new String(rb4.getInputStream().readAllBytes(), StandardCharsets.UTF_8);

        assertTrue(sql.contains("derniere_connexion"));
        assertTrue(sql.contains("ALTER TABLE chat_logs ADD COLUMN IF NOT EXISTS user_id"));
        assertTrue(sql.contains("ALTER TABLE ussd_sessions ADD COLUMN IF NOT EXISTS user_id"));
        assertFalse(sql.toLowerCase().contains("drop "), "V4 ne doit rien supprimer");
        assertFalse(sql.contains("telephone"), "V4 ne doit stocker aucun numéro de téléphone");

        java.util.regex.Matcher m = java.util.regex.Pattern.compile("CREATE INDEX IF NOT EXISTS (\\w+)").matcher(sql);
        int n = 0;
        while (m.find()) {
            n++;
            assertTrue(rollback.contains("DROP INDEX IF EXISTS " + m.group(1)), "Rollback de l'index " + m.group(1));
        }
        assertTrue(n >= 5);
        assertTrue(rollback.contains("DELETE FROM flyway_schema_history WHERE version = '4'"));
    }
}
