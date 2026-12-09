package sn.farmerai.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import sn.farmerai.config.CustomUserDetailsService;
import sn.farmerai.config.JwtAuthFilter;
import sn.farmerai.config.JwtUtil;
import sn.farmerai.config.SecurityConfig;
import sn.farmerai.dto.AdminUtilisateurDto.*;
import sn.farmerai.model.User;
import sn.farmerai.service.AdminUtilisateurService;
import sn.farmerai.service.AdminUtilisateurService.Criteres;
import sn.farmerai.service.AdminUtilisateurService.UtilisateurIntrouvableException;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminUtilisateurController.class)
@Import({SecurityConfig.class, JwtAuthFilter.class})
class AdminUtilisateurControllerSecurityTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private AdminUtilisateurService adminUtilisateurService;
    @MockBean private JwtUtil jwtUtil;
    @MockBean private CustomUserDetailsService userDetailsService;

    private static final LocalDateTime DATE = LocalDateTime.of(2026, 12, 1, 10, 0);

    private PageResponse<UtilisateurListeItem> pageExemple() {
        return new PageResponse<>(List.of(new UtilisateurListeItem(
                7L, "Awa Ndiaye", "7712 *** ** 67", null, "Thiès", "mil", "AGRICULTEUR",
                DATE, DATE, true, "mensuel")), 0, 20, 1, 1);
    }

    private UtilisateurDetail detailExemple() {
        PaiementItem p = new PaiementItem(3L, "tok_abc", "mensuel", 1500, "actif", DATE, DATE.plusDays(30));
        return new UtilisateurDetail(
                new ProfilUtilisateur(7L, "Awa Ndiaye", "7712 *** ** 67", null, "Téléphone", "Thiès", "mil",
                        "WOLOF", "AGRICULTEUR", DATE, DATE),
                p, List.of(p),
                List.of(new DiagnosticItem(1L, "mil", "Mildiou", 0.91, DATE)),
                List.of(new QuestionItem(2L, "WEB", "français", DATE)),
                List.of(new SessionUssdItem(4L, "USSD", DATE)),
                new ActiviteTotaux(1, 1, 1, 1));
    }

    // ---------- GET /api/admin/utilisateurs ----------

    @Test
    @DisplayName("Liste : anonyme -> 401")
    void liste_anonyme_401() throws Exception {
        mockMvc.perform(get("/api/admin/utilisateurs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(adminUtilisateurService);
    }

    @Test
    @WithMockUser(username = "771234567", roles = {"AGRICULTEUR"})
    @DisplayName("Liste : AGRICULTEUR -> 403")
    void liste_agriculteur_403() throws Exception {
        mockMvc.perform(get("/api/admin/utilisateurs"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        verifyNoInteractions(adminUtilisateurService);
    }

    @Test
    @WithMockUser(username = "770000000", roles = {"ADMIN"})
    @DisplayName("Liste : ADMIN -> 200, filtres transmis, téléphone masqué uniquement")
    void liste_admin_200() throws Exception {
        when(adminUtilisateurService.lister(any(), anyInt(), anyInt())).thenReturn(pageExemple());

        String json = mockMvc.perform(get("/api/admin/utilisateurs")
                        .param("q", "awa").param("role", "agriculteur").param("abonne", "true")
                        .param("page", "0").param("taille", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.contenu[0].telephoneMasque").value("7712 *** ** 67"))
                .andExpect(jsonPath("$.contenu[0].abonne").value(true))
                .andReturn().getResponse().getContentAsString();

        verify(adminUtilisateurService).lister(eq(new Criteres("awa", User.Role.AGRICULTEUR, true)), eq(0), eq(20));
        assertThat(json).doesNotContain("\"telephone\"").doesNotContain("motDePasse");
    }

    @Test
    @WithMockUser(username = "770000000", roles = {"ADMIN"})
    @DisplayName("Liste : rôle inconnu -> 400")
    void liste_roleInvalide_400() throws Exception {
        mockMvc.perform(get("/api/admin/utilisateurs").param("role", "PIRATE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ROLE_INVALIDE"));
    }

    // ---------- GET /api/admin/utilisateurs/{id} ----------

    @Test
    @DisplayName("Fiche : anonyme -> 401")
    void fiche_anonyme_401() throws Exception {
        mockMvc.perform(get("/api/admin/utilisateurs/7"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(adminUtilisateurService);
    }

    @Test
    @WithMockUser(username = "771234567", roles = {"AGRICULTEUR"})
    @DisplayName("Fiche : AGRICULTEUR -> 403")
    void fiche_agriculteur_403() throws Exception {
        mockMvc.perform(get("/api/admin/utilisateurs/7"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(adminUtilisateurService);
    }

    @Test
    @WithMockUser(username = "770000000", roles = {"ADMIN"})
    @DisplayName("Fiche : ADMIN -> 200 avec abonnement, paiements, diagnostics, questions et sessions USSD")
    void fiche_admin_200() throws Exception {
        when(adminUtilisateurService.detail(7L)).thenReturn(detailExemple());

        String json = mockMvc.perform(get("/api/admin/utilisateurs/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.profil.telephoneMasque").value("7712 *** ** 67"))
                .andExpect(jsonPath("$.abonnementCourant.statut").value("actif"))
                .andExpect(jsonPath("$.paiements.length()").value(1))
                .andExpect(jsonPath("$.derniersDiagnostics[0].maladie").value("Mildiou"))
                .andExpect(jsonPath("$.dernieresQuestions[0].canal").value("WEB"))
                .andExpect(jsonPath("$.dernieresSessionsUssd[0].canal").value("USSD"))
                .andReturn().getResponse().getContentAsString();

        assertThat(json).doesNotContain("\"telephone\"").doesNotContain("motDePasse");
    }

    @Test
    @WithMockUser(username = "770000000", roles = {"ADMIN"})
    @DisplayName("Fiche : identifiant inconnu -> 404")
    void fiche_introuvable_404() throws Exception {
        when(adminUtilisateurService.detail(999L)).thenThrow(new UtilisateurIntrouvableException(999L));

        mockMvc.perform(get("/api/admin/utilisateurs/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("UTILISATEUR_INTROUVABLE"));
    }
}
