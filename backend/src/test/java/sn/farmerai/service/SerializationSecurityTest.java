package sn.farmerai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import sn.farmerai.dto.AuthDtos.AuthSessionResponse;
import sn.farmerai.dto.AuthDtos.UserSummaryDto;
import sn.farmerai.model.Diagnostic;
import sn.farmerai.model.User;

import static org.assertj.core.api.Assertions.assertThat;

class SerializationSecurityTest {

    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());

    @Test
    @DisplayName("L'entité User ne sérialise JAMAIS le mot de passe haché")
    void userEntity_neSerialisePasLeMotDePasse() throws Exception {
        User user = User.builder()
                .id(1L)
                .telephone("771234567")
                .nomComplet("Modou Ndiaye")
                .motDePasseHash("$2a$10$SecretHashedPasswordNeverLeak")
                .role(User.Role.AGRICULTEUR)
                .build();

        String json = objectMapper.writeValueAsString(user);

        assertThat(json).doesNotContain("motDePasseHash");
        assertThat(json).doesNotContain("SecretHashedPasswordNeverLeak");
    }

    @Test
    @DisplayName("L'entité Diagnostic avec un utilisateur associé ne fuite pas le mot de passe")
    void diagnosticEntity_neFuitePasLeMotDePasseDeLUtilisateur() throws Exception {
        User user = User.builder()
                .id(1L)
                .telephone("771234567")
                .motDePasseHash("$2a$10$SecretHashedPasswordNeverLeak")
                .build();

        Diagnostic diagnostic = Diagnostic.builder()
                .id(10L)
                .agriculteur(user)
                .maladieDetectee("Mildiou")
                .cultureConcernee("Tomate")
                .build();

        String json = objectMapper.writeValueAsString(diagnostic);

        assertThat(json).doesNotContain("motDePasseHash");
        assertThat(json).doesNotContain("SecretHashedPasswordNeverLeak");
    }

    @Test
    @DisplayName("Les DTOs de session et résumé ne contiennent aucun champ de mot de passe")
    void dtos_neContiennentPasDeMotDePasse() throws Exception {
        UserSummaryDto summary = new UserSummaryDto(
                1L, "771234567", "test@farmerai.sn", "Modou", "Mil", "Thies", "AGRICULTEUR", true
        );
        String jsonSummary = objectMapper.writeValueAsString(summary);
        assertThat(jsonSummary).doesNotContain("motDePasse");

        AuthSessionResponse session = new AuthSessionResponse(
                1L, "token123", "771234567", "test@farmerai.sn", "Modou", "Mil", "Thies", "AGRICULTEUR", true
        );
        String jsonSession = objectMapper.writeValueAsString(session);
        assertThat(jsonSession).doesNotContain("motDePasse");
    }
}
