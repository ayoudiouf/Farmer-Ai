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
import sn.farmerai.dto.AdminStatsDto.ClassementsStats;
import sn.farmerai.dto.AdminStatsDto.GlobalStatsResponse;
import sn.farmerai.dto.AdminStatsDto.KpiStats;
import sn.farmerai.service.AdminStatsService;

import java.util.Collections;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AdminController.class)
@Import({SecurityConfig.class, JwtAuthFilter.class})
class AdminSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminStatsService adminStatsService;

    @MockBean
    private JwtUtil jwtUtil;

    @MockBean
    private CustomUserDetailsService userDetailsService;

    @Test
    @DisplayName("1. Requête anonyme sur /api/admin/stats -> 401 Unauthorized (via AuthenticationEntryPoint)")
    void requeteAnonyme_retourne401() throws Exception {
        mockMvc.perform(get("/api/admin/stats"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Jeton d'authentification absent ou expiré."));
    }

    @Test
    @WithMockUser(username = "771234567", roles = {"AGRICULTEUR"})
    @DisplayName("2. Utilisateur avec rôle AGRICULTEUR sur /api/admin/stats -> 403 Forbidden (via AccessDeniedHandler)")
    void utilisateurNonAdmin_retourne403() throws Exception {
        mockMvc.perform(get("/api/admin/stats"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.message").value("Accès refusé. Rôle insuffisant."));
    }

    @Test
    @WithMockUser(username = "770000000", roles = {"ADMIN"})
    @DisplayName("3. Administrateur avec rôle ADMIN sur /api/admin/stats -> 200 OK")
    void utilisateurAdmin_retourne200() throws Exception {
        KpiStats kpis = new KpiStats(10, 2, 50, 5, 1, 3, 4, 1, 2);
        sn.farmerai.dto.AdminStatsDto.FinancialStats finance = new sn.farmerai.dto.AdminStatsDto.FinancialStats(150000L, 50000L, 5L, 10L);
        ClassementsStats classements = new ClassementsStats(
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList()
        );
        GlobalStatsResponse response = new GlobalStatsResponse(
                30,
                kpis,
                finance,
                Collections.emptyList(),
                classements,
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList()
        );

        when(adminStatsService.genererStatistiques(anyInt())).thenReturn(response);

        mockMvc.perform(get("/api/admin/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.periodeJours").value(30))
                .andExpect(jsonPath("$.kpis.visiteursUniques").value(10));
    }
}
