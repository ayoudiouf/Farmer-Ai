package sn.farmerai.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

@Tag("integration")
class PostgreSQLMigrationIntegrationTest {

    private static final String PG_HOST = "localhost:5432";
    private static final String PG_USER = "farmerai_user";
    private static final String PG_PASS = "Ayou";

    // Bases jetables STRICTEMENT isolées : aucune connexion à farmerai_db ni à la production
    private static final String DB_CLEAN = "farmerai_test_clean";
    private static final String DB_PROD_RESTORE = "farmerai_test_prod_restore";

    private DataSource createDataSource(String dbName) {
        DriverManagerDataSource ds = new DriverManagerDataSource();
        ds.setDriverClassName("org.postgresql.Driver");
        ds.setUrl("jdbc:postgresql://" + PG_HOST + "/" + dbName);
        ds.setUsername(PG_USER);
        ds.setPassword(PG_PASS);
        return ds;
    }

    private boolean isPostgreSqlAvailable() {
        try (Connection conn = createDataSource("postgres").getConnection()) {
            return conn.isValid(2);
        } catch (Exception e) {
            return false;
        }
    }

    @Test
    @DisplayName("1. Base neuve jetable : Exécution séquentielle Flyway V1 -> V2 -> V3")
    void testMigrationSurBaseNeuve() throws Exception {
        if (!isPostgreSqlAvailable()) return;

        DataSource ds = createDataSource(DB_CLEAN);

        // Nettoyage complet préalable de la base jetable
        Flyway.configure()
                .dataSource(ds)
                .cleanDisabled(false)
                .load()
                .clean();

        // Application séquentielle de V1, V2 et V3
        Flyway flyway = Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load();

        var result = flyway.migrate();
        assertTrue(result.success, "La migration Flyway doit réussir");
        assertEquals("4", flyway.info().current().getVersion().getVersion(), "La version finale Flyway doit être 4");

        // Vérification de la structure
        Set<String> tables = getTableNames(ds);
        assertTrue(tables.contains("users"), "Table users présente");
        assertTrue(tables.contains("diagnostics"), "Table diagnostics présente");
        assertTrue(tables.contains("abonnements"), "Table abonnements présente");
        assertTrue(tables.contains("refresh_tokens"), "Table refresh_tokens présente");
        assertTrue(tables.contains("page_views"), "Table page_views (V3) présente");
        assertTrue(tables.contains("ussd_sessions"), "Table ussd_sessions (V3) présente");
        assertTrue(tables.contains("chat_logs"), "Table chat_logs (V3) présente");
    }

    @Test
    @DisplayName("2. Rollback V3 complet (tables + flyway_schema_history) puis ré-application")
    void testRollbackV3EtReapplication() throws Exception {
        if (!isPostgreSqlAvailable()) return;

        DataSource ds = createDataSource(DB_CLEAN);
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        // 1. S'assurer que la base jetable est propre et en V3
        Flyway.configure()
                .dataSource(ds)
                .cleanDisabled(false)
                .load()
                .clean();

        Flyway flyway = Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .target("3") // le rollback V3 suppose que V4 n'est pas appliquée (voir test 4 pour V4)
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load();
        flyway.migrate();
        assertEquals("3", flyway.info().current().getVersion().getVersion());

        // 2. Exécution du script V3__rollback.sql (traite aussi flyway_schema_history)
        InputStream stream = getClass().getResourceAsStream("/db/rollback/V3__rollback.sql");
        assertNotNull(stream, "Le fichier /db/rollback/V3__rollback.sql doit exister");
        String rollbackSql = new String(stream.readAllBytes(), StandardCharsets.UTF_8);

        jdbc.execute(rollbackSql);

        // 3. Vérification de l'état post-rollback : V3 est retiré, la base est en version 2
        assertEquals("2", flyway.info().current().getVersion().getVersion(),
                "Après rollback, la version Flyway active doit être 2");

        Set<String> tablesAfterRollback = getTableNames(ds);
        assertFalse(tablesAfterRollback.contains("page_views"), "page_views doit être supprimée");
        assertFalse(tablesAfterRollback.contains("ussd_sessions"), "ussd_sessions doit être supprimée");
        assertFalse(tablesAfterRollback.contains("chat_logs"), "chat_logs doit être supprimée");
        assertTrue(tablesAfterRollback.contains("users"), "users doit toujours exister");
        assertTrue(tablesAfterRollback.contains("diagnostics"), "diagnostics doit toujours exister");

        // 4. Ré-application de V3 via Flyway
        flyway = Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .target("3")
                .load();

        var reapplyResult = flyway.migrate();
        assertTrue(reapplyResult.success, "La ré-application de V3 doit réussir");
        assertEquals("3", flyway.info().current().getVersion().getVersion(), "Version 3 restaurée");

        Set<String> tablesReapplied = getTableNames(ds);
        assertTrue(tablesReapplied.contains("page_views"), "page_views restaurée");
        assertTrue(tablesReapplied.contains("ussd_sessions"), "ussd_sessions restaurée");
        assertTrue(tablesReapplied.contains("chat_logs"), "chat_logs restaurée");
    }

    @Test
    @DisplayName("3. Test V3 sur une restauration de sauvegarde de production (base jetable)")
    void testMigrationSurRestaurationSauvegardeProduction() throws Exception {
        if (!isPostgreSqlAvailable()) return;

        DataSource ds = createDataSource(DB_PROD_RESTORE);
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        // 1. Initialisation de la sauvegarde de production (état V2)
        Flyway.configure()
                .dataSource(ds)
                .cleanDisabled(false)
                .load()
                .clean();

        Flyway flywayV2 = Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .target("2") // Arrêt à l'état de production V2
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .load();

        flywayV2.migrate();
        assertEquals("2", flywayV2.info().current().getVersion().getVersion(), "État sauvegarde de production en V2");

        // 2. Insertion de données réelles représentatives en production
        jdbc.execute("INSERT INTO users (id, telephone, nom_complet, role) VALUES (10, '771234567', 'Moussa Diop', 'AGRICULTEUR');");
        jdbc.execute("INSERT INTO abonnements (id, user_id, plan, statut, reference_paiement) VALUES (1, '10', 'annuel', 'actif', 'ref_prod_123');");
        jdbc.execute("INSERT INTO diagnostics (id, user_id, culture_concernee, maladie_detectee) VALUES (1, 10, 'Tomate', 'Mildiou');");

        // 3. Application de la migration V3 sur cette restauration
        Flyway flywayV3 = Flyway.configure()
                .dataSource(ds)
                .locations("classpath:db/migration")
                .load();

        var result = flywayV3.migrate();
        assertTrue(result.success, "Migration V3 + V4 sur sauvegarde de production réussie");
        assertEquals("4", flywayV3.info().current().getVersion().getVersion());

        // 4. Vérification de l'intégrité absolue des données : zéro perte
        Integer userCount = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE id = 10 AND telephone = '771234567';", Integer.class);
        assertEquals(1, userCount, "L'utilisateur existant est intact");

        Integer abonnementCount = jdbc.queryForObject("SELECT COUNT(*) FROM abonnements WHERE reference_paiement = 'ref_prod_123';", Integer.class);
        assertEquals(1, abonnementCount, "L'abonnement existant est intact");

        Integer diagCount = jdbc.queryForObject("SELECT COUNT(*) FROM diagnostics WHERE id = 1 AND maladie_detectee = 'Mildiou';", Integer.class);
        assertEquals(1, diagCount, "Le diagnostic existant est intact");

        // Vérification que la nouvelle colonne V3 'montant' est présente
        assertDoesNotThrow(() -> jdbc.execute("UPDATE abonnements SET montant = 15000 WHERE id = 1;"));
    }

    @Test
    @DisplayName("4. V4 : colonnes et index ajoutés, remplissage de derniere_connexion, rollback V4 puis ré-application")
    void testMigrationV4EtRollback() throws Exception {
        if (!isPostgreSqlAvailable()) return;

        DataSource ds = createDataSource(DB_CLEAN);
        JdbcTemplate jdbc = new JdbcTemplate(ds);

        Flyway.configure().dataSource(ds).cleanDisabled(false).load().clean();

        // État de production V3 avec une session ouverte
        Flyway flywayV3 = Flyway.configure().dataSource(ds).locations("classpath:db/migration")
                .target("3").baselineOnMigrate(true).baselineVersion("0").load();
        flywayV3.migrate();
        jdbc.execute("INSERT INTO users (id, telephone, nom_complet, role) VALUES (20, '770001122', 'Fatou Sarr', 'AGRICULTEUR');");
        jdbc.execute("INSERT INTO refresh_tokens (user_id, token_hash, date_expiration, date_creation) "
                + "VALUES (20, 'h1', NOW() + INTERVAL '1 day', TIMESTAMP '2026-12-01 08:00:00'), "
                + "(20, 'h2', NOW() + INTERVAL '1 day', TIMESTAMP '2026-12-05 09:30:00');");
        jdbc.execute("INSERT INTO chat_logs (canal, langue) VALUES ('WEB', 'français');");

        // Application de V4
        Flyway flyway = Flyway.configure().dataSource(ds).locations("classpath:db/migration").load();
        assertTrue(flyway.migrate().success);
        assertEquals("4", flyway.info().current().getVersion().getVersion());

        assertEquals("2026-12-05 09:30:00.0",
                String.valueOf(jdbc.queryForObject("SELECT derniere_connexion FROM users WHERE id = 20", java.sql.Timestamp.class)),
                "derniere_connexion reprend la session la plus récente");
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM chat_logs WHERE user_id IS NULL", Integer.class),
                "les questions existantes restent anonymes");
        assertTrue(columnExists(ds, "ussd_sessions", "user_id"));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM pg_indexes WHERE indexname = 'idx_abonnements_statut_date_fin'", Integer.class));

        // Rollback V4
        InputStream stream = getClass().getResourceAsStream("/db/rollback/V4__rollback.sql");
        assertNotNull(stream, "Le fichier /db/rollback/V4__rollback.sql doit exister");
        jdbc.execute(new String(stream.readAllBytes(), StandardCharsets.UTF_8));

        assertEquals("3", flyway.info().current().getVersion().getVersion(), "Après rollback V4, la version doit être 3");
        assertFalse(columnExists(ds, "users", "derniere_connexion"));
        assertFalse(columnExists(ds, "chat_logs", "user_id"));
        assertFalse(columnExists(ds, "ussd_sessions", "user_id"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM pg_indexes WHERE indexname LIKE 'idx_abonnements_%'", Integer.class));
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE id = 20", Integer.class), "Aucune perte de données");

        // Ré-application
        flyway = Flyway.configure().dataSource(ds).locations("classpath:db/migration").load();
        assertTrue(flyway.migrate().success, "La ré-application de V4 doit réussir");
        assertEquals("4", flyway.info().current().getVersion().getVersion());
        assertTrue(columnExists(ds, "users", "derniere_connexion"));
    }

    private boolean columnExists(DataSource ds, String table, String column) {
        Integer n = new JdbcTemplate(ds).queryForObject(
                "SELECT COUNT(*) FROM information_schema.columns WHERE table_name = ? AND column_name = ?",
                Integer.class, table, column);
        return n != null && n > 0;
    }

    private Set<String> getTableNames(DataSource ds) throws Exception {
        Set<String> names = new HashSet<>();
        try (Connection conn = ds.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            try (ResultSet rs = meta.getTables(null, "public", "%", new String[]{"TABLE"})) {
                while (rs.next()) {
                    names.add(rs.getString("TABLE_NAME").toLowerCase());
                }
            }
        }
        return names;
    }
}
