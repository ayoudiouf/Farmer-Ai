package sn.farmerai.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * DTO de la vue admin « Utilisateurs ». Aucun champ ne porte le téléphone en clair
 * ni le hash de mot de passe : seuls des numéros masqués (ex. « 7712 *** ** 67 ») sortent du serveur.
 */
public class AdminUtilisateurDto {

    public record PageResponse<T>(
            List<T> contenu,
            int page,
            int taille,
            long totalElements,
            int totalPages
    ) {}

    public record UtilisateurListeItem(
            Long id,
            String nomComplet,
            String telephoneMasque,
            String email,
            String region,
            String culturePrincipale,
            String role,
            LocalDateTime dateInscription,
            LocalDateTime derniereConnexion,
            boolean abonne,
            String planActif
    ) {}

    public record ProfilUtilisateur(
            Long id,
            String nomComplet,
            String telephoneMasque,
            String email,
            String typeCompte,
            String region,
            String culturePrincipale,
            String langue,
            String role,
            LocalDateTime dateInscription,
            LocalDateTime derniereConnexion
    ) {}

    public record PaiementItem(
            Long id,
            String referencePaiement,
            String plan,
            Integer montantFcfa,
            String statut,
            LocalDateTime dateDebut,
            LocalDateTime dateFin
    ) {}

    public record DiagnosticItem(
            Long id,
            String culture,
            String maladie,
            Double certitude,
            LocalDateTime dateAnalyse
    ) {}

    /** Le texte des questions n'est pas conservé (choix V3 de respect de la vie privée) : canal, langue et date seulement. */
    public record QuestionItem(
            Long id,
            String canal,
            String langue,
            LocalDateTime dateQuestion
    ) {}

    public record SessionUssdItem(
            Long id,
            String canal,
            LocalDateTime dateSession
    ) {}

    public record ActiviteTotaux(
            long diagnostics,
            long questions,
            long sessionsUssd,
            long paiements
    ) {}

    public record UtilisateurDetail(
            ProfilUtilisateur profil,
            PaiementItem abonnementCourant,
            List<PaiementItem> paiements,
            List<DiagnosticItem> derniersDiagnostics,
            List<QuestionItem> dernieresQuestions,
            List<SessionUssdItem> dernieresSessionsUssd,
            ActiviteTotaux totaux
    ) {}
}
