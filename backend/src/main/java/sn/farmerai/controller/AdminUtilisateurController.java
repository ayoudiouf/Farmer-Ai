package sn.farmerai.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import sn.farmerai.dto.AdminUtilisateurDto.PageResponse;
import sn.farmerai.dto.AdminUtilisateurDto.UtilisateurDetail;
import sn.farmerai.dto.AdminUtilisateurDto.UtilisateurListeItem;
import sn.farmerai.model.User;
import sn.farmerai.service.AdminUtilisateurService;
import sn.farmerai.service.AdminUtilisateurService.Criteres;
import sn.farmerai.service.AdminUtilisateurService.UtilisateurIntrouvableException;

import java.util.Locale;
import java.util.Map;

/** Vue admin par utilisateur. Protégé par SecurityConfig : /api/admin/** exige le rôle ADMIN. */
@RestController
@RequestMapping("/api/admin/utilisateurs")
@RequiredArgsConstructor
public class AdminUtilisateurController {

    private final AdminUtilisateurService adminUtilisateurService;

    @GetMapping
    public ResponseEntity<?> lister(
            @RequestParam(value = "q", required = false) String recherche,
            @RequestParam(value = "role", required = false) String role,
            @RequestParam(value = "abonne", required = false) Boolean abonne,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "taille", defaultValue = "20") int taille) {

        User.Role roleFiltre = null;
        if (role != null && !role.isBlank()) {
            try {
                roleFiltre = User.Role.valueOf(role.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest().body(Map.of(
                        "code", "ROLE_INVALIDE",
                        "message", "Rôle inconnu. Valeurs possibles : AGRICULTEUR, COOPERATIVE, ADMIN."));
            }
        }

        PageResponse<UtilisateurListeItem> resultat =
                adminUtilisateurService.lister(new Criteres(recherche, roleFiltre, abonne), page, taille);
        return ResponseEntity.ok(resultat);
    }

    @GetMapping("/{id}")
    public ResponseEntity<UtilisateurDetail> detail(@PathVariable("id") Long id) {
        return ResponseEntity.ok(adminUtilisateurService.detail(id));
    }

    @ExceptionHandler(UtilisateurIntrouvableException.class)
    public ResponseEntity<Map<String, String>> introuvable(UtilisateurIntrouvableException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("code", "UTILISATEUR_INTROUVABLE", "message", "Cet utilisateur n'existe pas."));
    }
}
