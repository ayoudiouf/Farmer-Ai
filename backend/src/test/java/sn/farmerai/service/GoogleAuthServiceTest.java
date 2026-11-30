package sn.farmerai.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import sn.farmerai.model.User;
import sn.farmerai.repository.UserRepository;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class GoogleAuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private GoogleAuthService googleAuthService;

    @Test
    @DisplayName("Fusion par email vérifié : le compte existant reçoit le google_id")
    void testFusionEmailVerifieSucces() {
        GoogleAuthService.GoogleUserPayload payload = new GoogleAuthService.GoogleUserPayload(
                "google-sub-123",
                "agri@farmerai.sn",
                true, // email vérifié
                "Samba Diallo",
                "https://avatar.png"
        );

        User existant = User.builder().id(7L).email("agri@farmerai.sn").build();

        when(userRepository.findByGoogleId("google-sub-123")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("agri@farmerai.sn")).thenReturn(Optional.of(existant));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User resultat = googleAuthService.authentifierOuCreer(payload, null);

        assertEquals(7L, resultat.getId());
        assertEquals("google-sub-123", resultat.getGoogleId());
        verify(userRepository).save(existant);
    }

    @Test
    @DisplayName("Conflit de fusion ambiguë : un compte existe avec l'email et un autre distinct avec le téléphone -> exception")
    void testFusionAmbigueDeuxComptesDistincts() {
        GoogleAuthService.GoogleUserPayload payload = new GoogleAuthService.GoogleUserPayload(
                "google-sub-999",
                "fatou@farmerai.sn",
                true,
                "Fatou Ndiaye",
                null
        );

        User compteEmail = User.builder().id(1L).email("fatou@farmerai.sn").build();
        User compteTel = User.builder().id(2L).telephone("775556677").build(); // Compte différent !

        when(userRepository.findByGoogleId("google-sub-999")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("fatou@farmerai.sn")).thenReturn(Optional.of(compteEmail));
        when(userRepository.findByTelephone("775556677")).thenReturn(Optional.of(compteTel));

        assertThrows(GoogleAuthService.FusionAmbigueException.class, () ->
                googleAuthService.authentifierOuCreer(payload, "775556677")
        );

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Nouveau compte : création d'un utilisateur quand aucun compte n'existe")
    void testCreationNouveauCompteGoogle() {
        GoogleAuthService.GoogleUserPayload payload = new GoogleAuthService.GoogleUserPayload(
                "google-new-888",
                "nouveau@farmerai.sn",
                true,
                "Ablaye Diagne",
                "https://avatar.png"
        );

        when(userRepository.findByGoogleId("google-new-888")).thenReturn(Optional.empty());
        when(userRepository.findByEmail("nouveau@farmerai.sn")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(i -> {
            User u = i.getArgument(0);
            u.setId(99L);
            return u;
        });

        User resultat = googleAuthService.authentifierOuCreer(payload, null);

        assertNotNull(resultat);
        assertEquals("google-new-888", resultat.getGoogleId());
        assertEquals("nouveau@farmerai.sn", resultat.getEmail());
        assertEquals("Ablaye Diagne", resultat.getNomComplet());
        verify(userRepository).save(any(User.class));
    }
}
