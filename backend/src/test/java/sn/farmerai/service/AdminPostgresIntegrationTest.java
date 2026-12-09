package sn.farmerai.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.TestPropertySource;
import sn.farmerai.dto.AdminStatsDto.DailyStatItem;
import sn.farmerai.dto.AdminUtilisateurDto.*;
import sn.farmerai.model.*;
import sn.farmerai.repository.*;
import sn.farmerai.service.AdminUtilisateurService.Criteres;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests d'intégration sur un vrai PostgreSQL (base jetable farmerai_test_admin, jamais farmerai_db) :
 * migrations Flyway V1→V4 + validation Hibernate du schéma, requêtes natives GROUP BY,
 * Specification de recherche, mises à jour en masse de la tâche planifiée.
 * Ignorés automatiquement si PostgreSQL n'est pas joignable (comme PostgreSQLMigrationIntegrationTest).
 */
@Tag("integration")
@EnabledIf("postgresDisponible")
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:postgresql://localhost:5432/" + AdminPostgresIntegrationTest.DB,
        "spring.datasource.username=farmerai_user",
        "spring.datasource.password=Ayou",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.show-sql=false",
        "spring.flyway.enabled=true"
})
@Import({AdminUtilisateurService.class, AdminStatsService.class, AbonnementMaintenanceTask.class,
        AdminPostgresIntegrationTest.Horloge.class})
class AdminPostgresIntegrationTest {

    static final String DB = "farmerai_test_admin";

    @TestConfiguration
    static class Horloge {
        @Bean Clock clock() { return Clock.systemDefaultZone(); }
    }

    static boolean postgresDisponible() {
        try (Connection c = DriverManager.getConnection("jdbc:postgresql://localhost:5432/postgres", "farmerai_user", "Ayou")) {
            try (ResultSet rs = c.createStatement().executeQuery("SELECT 1 FROM pg_database WHERE datname = '" + DB + "'")) {
                if (!rs.next()) c.createStatement().execute("CREATE DATABASE " + DB);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Autowired private EntityManager em;
    @Autowired private UserRepository userRepository;
    @Autowired private AbonnementRepository abonnementRepository;
    @Autowired private DiagnosticRepository diagnosticRepository;
    @Autowired private ChatLogRepository chatLogRepository;
    @Autowired private UssdSessionRepository ussdSessionRepository;
    @Autowired private PageViewRepository pageViewRepository;
    @Autowired private AdminUtilisateurService adminUtilisateurService;
    @Autowired private AdminStatsService adminStatsService;
    @Autowired private AbonnementMaintenanceTask maintenanceTask;

    private final LocalDateTime maintenant = LocalDateTime.now();
    private User awa;
    private User moussa;
    private User admin;

    @BeforeEach
    void donnees() {
        // Chaque test tourne dans une transaction annulée à la fin (@DataJpaTest) : on part d'une base vide
        em.createNativeQuery("TRUNCATE users, abonnements, diagnostics, chat_logs, ussd_sessions, page_views, refresh_tokens RESTART IDENTITY CASCADE")
                .executeUpdate();

        awa = userRepository.save(User.builder().nomComplet("Awa Ndiaye").telephone("771234567")
                .region("Thiès").culturePrincipale("mil").role(User.Role.AGRICULTEUR)
                .motDePasseHash("$2a$10$hash").dateCreation(maintenant.minusDays(2)).build());
        moussa = userRepository.save(User.builder().nomComplet("Moussa Diop").telephone("+221781112233")
                .region("Kaolack").role(User.Role.COOPERATIVE).dateCreation(maintenant.minusDays(1)).build());
        admin = userRepository.save(User.builder().nomComplet("Admin").email("admin@farmerai.tech")
                .role(User.Role.ADMIN).dateCreation(maintenant).build());

        // Awa : un abonnement en cours + un ancien paiement échoué
        abonnementRepository.save(Abonnement.builder().userId(String.valueOf(awa.getId())).plan("mensuel").montant(1500)
                .statut("actif").dateDebut(maintenant.minusDays(3)).dateFin(maintenant.plusDays(27)).referencePaiement("tok_awa").build());
        abonnementRepository.save(Abonnement.builder().userId(String.valueOf(awa.getId())).plan("annuel").montant(15000)
                .statut("echoue").dateDebut(maintenant.minusDays(40)).referencePaiement("tok_awa_old").build());
        // Moussa : abonnement « actif » mais échu (doit compter comme non abonné et être expiré par la tâche)
        abonnementRepository.save(Abonnement.builder().userId(String.valueOf(moussa.getId())).plan("mensuel").montant(1500)
                .statut("actif").dateDebut(maintenant.minusDays(40)).dateFin(maintenant.minusDays(10)).referencePaiement("tok_moussa").build());

        diagnosticRepository.save(Diagnostic.builder().agriculteur(awa).cultureConcernee("mil").maladieDetectee("Mildiou")
                .indiceConfiance(0.9).dateAnalyse(maintenant.minusHours(1)).build());
        chatLogRepository.save(ChatLog.builder().canal("WEB").langue("français").userId(awa.getId()).build());
        ussdSessionRepository.save(UssdSession.builder().sessionId("ussd-awa-1").userId(awa.getId()).build());
        em.flush();
        em.clear();
    }

    @Test
    @DisplayName("Liste : recherche nom / région / chiffres du téléphone, filtres rôle et abonné")
    void liste_rechercheEtFiltres() {
        assertThat(ids(adminUtilisateurService.lister(new Criteres(null, null, null), 0, 20)))
                .containsExactly(admin.getId(), moussa.getId(), awa.getId());          // plus récents d'abord

        assertThat(ids(adminUtilisateurService.lister(new Criteres("ndiaye", null, null), 0, 20))).containsExactly(awa.getId());
        assertThat(ids(adminUtilisateurService.lister(new Criteres("kaol", null, null), 0, 20))).containsExactly(moussa.getId());
        assertThat(ids(adminUtilisateurService.lister(new Criteres("78 111", null, null), 0, 20))).containsExactly(moussa.getId());
        assertThat(ids(adminUtilisateurService.lister(new Criteres("100%_", null, null), 0, 20))).isEmpty();

        assertThat(ids(adminUtilisateurService.lister(new Criteres(null, User.Role.ADMIN, null), 0, 20))).containsExactly(admin.getId());
        assertThat(ids(adminUtilisateurService.lister(new Criteres(null, null, true), 0, 20))).containsExactly(awa.getId());
        assertThat(ids(adminUtilisateurService.lister(new Criteres(null, null, false), 0, 20)))
                .containsExactly(admin.getId(), moussa.getId());

        PageResponse<UtilisateurListeItem> page = adminUtilisateurService.lister(new Criteres(null, null, null), 1, 2);
        assertThat(page.totalElements()).isEqualTo(3);
        assertThat(page.totalPages()).isEqualTo(2);
        assertThat(page.contenu()).hasSize(1);

        UtilisateurListeItem itemAwa = adminUtilisateurService.lister(new Criteres("awa", null, null), 0, 20).contenu().get(0);
        assertThat(itemAwa.abonne()).isTrue();
        assertThat(itemAwa.planActif()).isEqualTo("mensuel");
        assertThat(itemAwa.telephoneMasque()).isEqualTo("7712 *** ** 67").doesNotContain("771234567");
    }

    @Test
    @DisplayName("Fiche : abonnement courant, historique PayDunya, diagnostics, questions et sessions USSD rattachées")
    void fiche_complete() {
        UtilisateurDetail d = adminUtilisateurService.detail(awa.getId());

        assertThat(d.profil().telephoneMasque()).doesNotContain("771234567");
        assertThat(d.abonnementCourant()).isNotNull();
        assertThat(d.abonnementCourant().referencePaiement()).isEqualTo("tok_awa");
        assertThat(d.paiements()).extracting(PaiementItem::statut).containsExactly("actif", "echoue");
        assertThat(d.derniersDiagnostics()).extracting(DiagnosticItem::maladie).containsExactly("Mildiou");
        assertThat(d.dernieresQuestions()).extracting(QuestionItem::canal).containsExactly("WEB");
        assertThat(d.dernieresSessionsUssd()).hasSize(1);
        assertThat(d.totaux()).isEqualTo(new ActiviteTotaux(1, 1, 1, 2));

        assertThat(adminUtilisateurService.detail(moussa.getId()).abonnementCourant())
                .as("un abonnement actif mais échu n'est pas « courant »").isNull();
    }

    @Test
    @DisplayName("Tâche planifiée : actif échu -> expire, en_attente > 24 h -> echoue, le reste inchangé")
    void maintenance_abonnements() {
        abonnementRepository.save(Abonnement.builder().userId("999").plan("mensuel").statut("en_attente")
                .dateDebut(maintenant.minusHours(30)).referencePaiement("tok_vieux").build());
        abonnementRepository.save(Abonnement.builder().userId("999").plan("mensuel").statut("en_attente")
                .dateDebut(maintenant.minusHours(2)).referencePaiement("tok_recent").build());
        em.flush();

        AbonnementMaintenanceTask.Resultat r = maintenanceTask.executer();
        em.clear();

        assertThat(r.abonnementsExpires()).isEqualTo(1);
        assertThat(r.paiementsEchoues()).isEqualTo(1);
        assertThat(statut("tok_moussa")).isEqualTo("expire");
        assertThat(statut("tok_awa")).isEqualTo("actif");
        assertThat(statut("tok_vieux")).isEqualTo("echoue");
        assertThat(statut("tok_recent")).isEqualTo("en_attente");

        // Idempotence
        assertThat(maintenanceTask.executer()).isEqualTo(new AbonnementMaintenanceTask.Resultat(0, 0));
    }

    @Test
    @DisplayName("Statistiques : requêtes GROUP BY natives = comptages par jour, zéros pour les jours vides")
    void series_groupBy() {
        LocalDate aujourdhui = LocalDate.now();
        pageViewRepository.save(PageView.builder().visitorId("v1").path("/accueil").createdAt(aujourdhui.atTime(0, 5)).build());
        pageViewRepository.save(PageView.builder().visitorId("v1").path("/diagnostic").createdAt(aujourdhui.atTime(0, 6)).build());
        pageViewRepository.save(PageView.builder().visitorId("v2").path("/accueil").createdAt(aujourdhui.atTime(0, 7)).build());
        pageViewRepository.save(PageView.builder().visitorId("v1").path("/accueil").createdAt(aujourdhui.minusDays(1).atTime(23, 59)).build());
        pageViewRepository.save(PageView.builder().visitorId("v9").path("/accueil").createdAt(aujourdhui.minusDays(40).atTime(12, 0)).build());
        em.flush();

        List<DailyStatItem> s = adminStatsService.construireSeriesParJour(7);
        assertThat(s).hasSize(7);

        DailyStatItem j0 = s.get(6);
        assertThat(j0.date()).isEqualTo(aujourdhui);
        assertThat(j0.visiteurs()).isEqualTo(2);
        assertThat(j0.pagesVues()).isEqualTo(3);

        DailyStatItem j1 = s.get(5);
        assertThat(j1.visiteurs()).isEqualTo(1);
        assertThat(j1.pagesVues()).isEqualTo(1);

        long inscriptions = s.stream().mapToLong(DailyStatItem::inscriptions).sum();
        assertThat(inscriptions).isEqualTo(3);
        assertThat(s.stream().mapToLong(DailyStatItem::diagnostics).sum()).isEqualTo(1);
        assertThat(s.get(0)).isEqualTo(new DailyStatItem(aujourdhui.minusDays(6), 0, 0, 0, 0));
    }

    @Test
    @DisplayName("Dernière connexion : mise à jour ciblée de la seule colonne derniere_connexion")
    void derniereConnexion() {
        LocalDateTime t = LocalDateTime.of(2026, 12, 9, 8, 30);
        assertThat(userRepository.marquerConnexion(awa.getId(), t)).isEqualTo(1);
        em.clear();
        User relu = userRepository.findById(awa.getId()).orElseThrow();
        assertThat(relu.getDerniereConnexion()).isEqualTo(t);
        assertThat(relu.getMotDePasseHash()).isEqualTo("$2a$10$hash");
    }

    private String statut(String reference) {
        return abonnementRepository.findByReferencePaiement(reference).orElseThrow().getStatut();
    }

    private static List<Long> ids(PageResponse<UtilisateurListeItem> page) {
        return page.contenu().stream().map(UtilisateurListeItem::id).toList();
    }
}
