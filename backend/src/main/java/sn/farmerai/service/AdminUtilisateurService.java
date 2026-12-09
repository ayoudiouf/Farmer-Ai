package sn.farmerai.service;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.farmerai.dto.AdminUtilisateurDto.*;
import sn.farmerai.model.Abonnement;
import sn.farmerai.model.User;
import sn.farmerai.repository.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminUtilisateurService {

    public static final int TAILLE_MAX = 100;

    private final UserRepository userRepository;
    private final AbonnementRepository abonnementRepository;
    private final DiagnosticRepository diagnosticRepository;
    private final ChatLogRepository chatLogRepository;
    private final UssdSessionRepository ussdSessionRepository;
    private final Clock clock;

    /** Critères de la liste : tous optionnels. */
    public record Criteres(String recherche, User.Role role, Boolean abonne) {}

    public static class UtilisateurIntrouvableException extends RuntimeException {
        public UtilisateurIntrouvableException(Long id) {
            super("Utilisateur introuvable : " + id);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<UtilisateurListeItem> lister(Criteres criteres, int page, int taille) {
        int p = Math.max(0, page);
        int t = Math.min(Math.max(1, taille), TAILLE_MAX);
        LocalDateTime maintenant = LocalDateTime.now(clock);

        Page<User> resultat = userRepository.findAll(
                specification(criteres, maintenant),
                PageRequest.of(p, t, Sort.by(Sort.Direction.DESC, "dateCreation").and(Sort.by(Sort.Direction.DESC, "id"))));

        // Abonnements en cours de la page : une seule requête pour tous les utilisateurs affichés
        List<String> ids = resultat.getContent().stream().map(u -> String.valueOf(u.getId())).toList();
        Map<String, Abonnement> enCours = ids.isEmpty() ? Map.of()
                : abonnementRepository.findEnCoursPourUtilisateurs(ids, maintenant).stream()
                    .collect(Collectors.toMap(Abonnement::getUserId, Function.identity(), (a, b) -> a));

        List<UtilisateurListeItem> contenu = resultat.getContent().stream()
                .map(u -> {
                    Abonnement a = enCours.get(String.valueOf(u.getId()));
                    return new UtilisateurListeItem(
                            u.getId(),
                            nom(u),
                            masquer(u.getTelephone()),
                            u.getEmail(),
                            u.getRegion(),
                            u.getCulturePrincipale(),
                            u.getRole() != null ? u.getRole().name() : User.Role.AGRICULTEUR.name(),
                            u.getDateCreation(),
                            u.getDerniereConnexion(),
                            a != null,
                            a != null ? a.getPlan() : null
                    );
                })
                .toList();

        return new PageResponse<>(contenu, resultat.getNumber(), resultat.getSize(),
                resultat.getTotalElements(), resultat.getTotalPages());
    }

    @Transactional(readOnly = true)
    public UtilisateurDetail detail(Long id) {
        User u = userRepository.findById(id).orElseThrow(() -> new UtilisateurIntrouvableException(id));
        LocalDateTime maintenant = LocalDateTime.now(clock);

        ProfilUtilisateur profil = new ProfilUtilisateur(
                u.getId(),
                nom(u),
                masquer(u.getTelephone()),
                u.getEmail(),
                u.getGoogleId() != null ? "Google" : (u.getTelephone() != null ? "Téléphone" : "Email"),
                u.getRegion(),
                u.getCulturePrincipale(),
                u.getLangue() != null ? u.getLangue().name() : null,
                u.getRole() != null ? u.getRole().name() : User.Role.AGRICULTEUR.name(),
                u.getDateCreation(),
                u.getDerniereConnexion()
        );

        List<Abonnement> abonnements = abonnementRepository.findByUserIdOrderByDateDebutDesc(String.valueOf(u.getId()));
        List<PaiementItem> paiements = abonnements.stream().map(AdminUtilisateurService::versPaiement).toList();
        PaiementItem courant = abonnements.stream()
                .filter(a -> estEnCours(a, maintenant))
                .findFirst()
                .map(AdminUtilisateurService::versPaiement)
                .orElse(null);

        List<DiagnosticItem> diagnostics = diagnosticRepository.findTop10ByAgriculteur_IdOrderByDateAnalyseDesc(u.getId())
                .stream()
                .map(d -> new DiagnosticItem(d.getId(), d.getCultureConcernee(), d.getMaladieDetectee(),
                        d.getIndiceConfiance(), d.getDateAnalyse()))
                .toList();

        List<QuestionItem> questions = chatLogRepository.findTop20ByUserIdOrderByDateQuestionDesc(u.getId())
                .stream()
                .map(c -> new QuestionItem(c.getId(), c.getCanal(), c.getLangue(), c.getDateQuestion()))
                .toList();

        List<SessionUssdItem> sessions = ussdSessionRepository.findTop20ByUserIdOrderByDateSessionDesc(u.getId())
                .stream()
                .map(s -> new SessionUssdItem(s.getId(), s.getCanal(), s.getDateSession()))
                .toList();

        ActiviteTotaux totaux = new ActiviteTotaux(
                diagnosticRepository.countByAgriculteur_Id(u.getId()),
                chatLogRepository.countByUserId(u.getId()),
                ussdSessionRepository.countByUserId(u.getId()),
                abonnements.size()
        );

        return new UtilisateurDetail(profil, courant, paiements, diagnostics, questions, sessions, totaux);
    }

    static boolean estEnCours(Abonnement a, LocalDateTime maintenant) {
        return "actif".equalsIgnoreCase(a.getStatut())
                && (a.getDateFin() == null || a.getDateFin().isAfter(maintenant));
    }

    private static PaiementItem versPaiement(Abonnement a) {
        return new PaiementItem(
                a.getId(),
                a.getReferencePaiement() != null ? a.getReferencePaiement() : "PAY-" + a.getId(),
                a.getPlan(),
                a.getMontant(),
                a.getStatut(),
                a.getDateDebut(),
                a.getDateFin()
        );
    }

    private static String nom(User u) {
        return u.getNomComplet() != null && !u.getNomComplet().isBlank() ? u.getNomComplet() : "Utilisateur #" + u.getId();
    }

    private static String masquer(String telephone) {
        return telephone != null ? OtpCryptoService.masquerTelephone(telephone) : null;
    }

    /**
     * Recherche (nom, email, région ou chiffres du téléphone) + filtres rôle / abonné.
     * Le téléphone sert uniquement de critère : il n'est jamais renvoyé en clair.
     */
    static Specification<User> specification(Criteres criteres, LocalDateTime maintenant) {
        return (root, query, cb) -> {
            List<Predicate> predicats = new ArrayList<>();

            String recherche = criteres.recherche() != null ? criteres.recherche().trim() : "";
            if (!recherche.isEmpty()) {
                String motif = "%" + echapper(recherche.toLowerCase(Locale.ROOT)) + "%";
                List<Predicate> ou = new ArrayList<>();
                ou.add(cb.like(cb.lower(root.get("nomComplet")), motif, '\\'));
                ou.add(cb.like(cb.lower(root.get("email")), motif, '\\'));
                ou.add(cb.like(cb.lower(root.get("region")), motif, '\\'));
                String chiffres = recherche.replaceAll("\\D", "");
                if (chiffres.length() >= 3) {
                    ou.add(cb.like(root.get("telephone"), "%" + chiffres + "%"));
                }
                predicats.add(cb.or(ou.toArray(new Predicate[0])));
            }

            if (criteres.role() != null) {
                predicats.add(cb.equal(root.get("role"), criteres.role()));
            }

            if (criteres.abonne() != null) {
                Subquery<Long> sq = query.subquery(Long.class);
                Root<Abonnement> a = sq.from(Abonnement.class);
                sq.select(a.get("id")).where(
                        cb.equal(a.get("userId"), root.get("id").as(String.class)),
                        cb.equal(a.get("statut"), "actif"),
                        cb.or(cb.isNull(a.get("dateFin")), cb.greaterThan(a.get("dateFin"), maintenant))
                );
                predicats.add(criteres.abonne() ? cb.exists(sq) : cb.not(cb.exists(sq)));
            }

            return cb.and(predicats.toArray(new Predicate[0]));
        };
    }

    private static String echapper(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
