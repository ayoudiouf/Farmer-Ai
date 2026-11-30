package sn.farmerai.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import sn.farmerai.model.Diagnostic;
import sn.farmerai.model.User;
import sn.farmerai.repository.DiagnosticRepository;
import sn.farmerai.repository.UserRepository;
import sn.farmerai.service.CurrentUserResolver;
import sn.farmerai.service.PhotoStorageService;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DiagnosticSecurityIsolationTest {

    @Mock private DiagnosticRepository diagnosticRepository;
    @Mock private UserRepository userRepository;
    @Mock private PhotoStorageService photoStorageService;
    @Mock private CurrentUserResolver currentUserResolver;

    @InjectMocks
    private DiagnosticController diagnosticController;

    @Test
    @DisplayName("L'utilisateur A ne peut PAS accéder à la photo du diagnostic de l'utilisateur B (403)")
    void utilisateurA_nePeutPasVoirPhotoDeB() {
        User userB = User.builder().id(200L).telephone("772000000").role(User.Role.AGRICULTEUR).build();
        Diagnostic diagB = Diagnostic.builder()
                .id(1L)
                .agriculteur(userB)
                .urlPhoto("2026-07-22/photo_b.jpg")
                .build();

        User userA = User.builder().id(100L).telephone("771000000").role(User.Role.AGRICULTEUR).build();

        when(diagnosticRepository.findById(1L)).thenReturn(Optional.of(diagB));
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.of(userA));
        when(currentUserResolver.isCurrentUserAdmin()).thenReturn(false);

        ResponseEntity<Resource> response = diagnosticController.getPhotoDiagnostic(1L, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(photoStorageService);
    }

    @Test
    @DisplayName("Dès qu'un diagnostic invité est rattaché à un compte, le guestDeviceId ne donne PLUS accès (403)")
    void diagnosticRattache_guestDeviceIdNeDonnePlusAcces() {
        User userProprietaire = User.builder().id(50L).telephone("775000000").role(User.Role.AGRICULTEUR).build();
        Diagnostic diagRattache = Diagnostic.builder()
                .id(2L)
                .agriculteur(userProprietaire) // Désormais rattaché à un compte
                .guestDeviceId("device-guest-123")
                .urlPhoto("2026-07-22/photo.jpg")
                .build();

        when(diagnosticRepository.findById(2L)).thenReturn(Optional.of(diagRattache));
        when(currentUserResolver.resolveCurrentUser()).thenReturn(Optional.empty()); // Non connecté
        when(currentUserResolver.isCurrentUserAdmin()).thenReturn(false);

        // L'attaquant ou l'ancien appareil tente d'accéder via l'en-tête X-Guest-Device-Id
        ResponseEntity<Resource> response = diagnosticController.getPhotoDiagnostic(2L, "device-guest-123");

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        verifyNoInteractions(photoStorageService);
    }

    @Test
    @DisplayName("Un administrateur a le droit de visualiser la photo d'un diagnostic")
    void admin_peutVisualiserPhoto() throws Exception {
        User userB = User.builder().id(200L).telephone("772000000").role(User.Role.AGRICULTEUR).build();
        Diagnostic diagB = Diagnostic.builder()
                .id(1L)
                .agriculteur(userB)
                .urlPhoto("2026-07-22/photo_b.jpg")
                .build();

        when(diagnosticRepository.findById(1L)).thenReturn(Optional.of(diagB));
        when(currentUserResolver.isCurrentUserAdmin()).thenReturn(true);

        Path dummyPath = Paths.get("target").toAbsolutePath();
        when(photoStorageService.charger("2026-07-22/photo_b.jpg")).thenReturn(dummyPath);

        ResponseEntity<Resource> response = diagnosticController.getPhotoDiagnostic(1L, null);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }
}
