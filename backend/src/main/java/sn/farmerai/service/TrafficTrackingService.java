package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import sn.farmerai.model.PageView;
import sn.farmerai.repository.PageViewRepository;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class TrafficTrackingService {

    private final PageViewRepository pageViewRepository;
    private final CurrentUserResolver currentUserResolver;

    // Liste blanche stricte des routes autorisées au suivi
    private static final Set<String> ROUTES_AUTORISEES = Set.of(
            "/accueil",
            "/diagnostic",
            "/mon-espace",
            "/dashboard",
            "/profil",
            "/historique",
            "/a-propos",
            "/conditions",
            "/login",
            "/register"
    );

    // Limitation de débit en mémoire par IP (hash éphémère, aucune adresse IP n'est persistée en base de données)
    private final Map<Integer, IpRateBucket> rateLimitMemoire = new ConcurrentHashMap<>();

    private static class IpRateBucket {
        long timestampMinute = System.currentTimeMillis() / 60000;
        int count = 0;
    }

    /**
     * Enregistre une vue de page après validation des règles de sécurité et filtrage des administrateurs.
     * Cette méthode doit être appelée depuis le thread HTTP pour extraire correctement le rôle admin.
     */
    public void enregistrerVue(String visitorId, String cheminBrut, String clientIp) {
        try {
            // 1. Les visites des administrateurs ne sont jamais comptabilisées (vérifié sur le thread HTTP)
            if (currentUserResolver.isCurrentUserAdmin()) {
                log.debug("Visite ignorée : utilisateur administrateur.");
                return;
            }

            // 2. Nettoyage et normalisation de l'URL (suppression des paramètres et fragments)
            String cheminPropre = nettoyerChemin(cheminBrut);
            if (cheminPropre == null || !ROUTES_AUTORISEES.contains(cheminPropre)) {
                log.debug("Chemin ignoré hors liste blanche : {}", cheminBrut);
                return;
            }

            // 3. Validation de l'identifiant visiteur (fourni par le client)
            if (visitorId == null || visitorId.isBlank() || visitorId.length() > 64) {
                log.debug("Identifiant visiteur invalide ignoré.");
                return;
            }

            // 4. Limitation du débit par IP en mémoire (anti-DDoS / spam) : max 60 requêtes/minute par IP
            if (clientIp != null && estRateLimite(clientIp)) {
                log.warn("Rate-limit en mémoire déclenché pour le suivi de trafic.");
                return;
            }

            // 5. Enregistrement asynchrone fail-safe
            persisterVueAsync(visitorId.trim(), cheminPropre);
        } catch (Exception e) {
            // Une erreur de suivi ne doit JAMAIS bloquer l'utilisateur
            log.warn("Erreur silencieuse lors de l'enregistrement de la vue de page : {}", e.getMessage());
        }
    }

    @Async
    public void persisterVueAsync(String visitorId, String path) {
        try {
            PageView pv = PageView.builder()
                    .visitorId(visitorId)
                    .path(path)
                    .createdAt(LocalDateTime.now())
                    .build();
            pageViewRepository.save(pv);
        } catch (Exception e) {
            log.warn("Échec d'enregistrement en base pour PageView : {}", e.getMessage());
        }
    }

    private boolean estRateLimite(String clientIp) {
        int ipHash = clientIp.hashCode();
        long minuteCourante = System.currentTimeMillis() / 60000;

        IpRateBucket bucket = rateLimitMemoire.compute(ipHash, (k, v) -> {
            if (v == null || v.timestampMinute != minuteCourante) {
                IpRateBucket nouveau = new IpRateBucket();
                nouveau.timestampMinute = minuteCourante;
                nouveau.count = 1;
                return nouveau;
            }
            v.count++;
            return v;
        });

        // Nettoyage occasionnel si la map grandit
        if (rateLimitMemoire.size() > 5000) {
            rateLimitMemoire.entrySet().removeIf(e -> e.getValue().timestampMinute < minuteCourante);
        }

        return bucket.count > 60;
    }

    public static String nettoyerChemin(String path) {
        if (path == null) return null;
        String clean = path.trim();
        int idxQuery = clean.indexOf('?');
        if (idxQuery != -1) {
            clean = clean.substring(0, idxQuery);
        }
        int idxHash = clean.indexOf('#');
        if (idxHash != -1) {
            clean = clean.substring(0, idxHash);
        }
        if (clean.length() > 1 && clean.endsWith("/")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        return clean.toLowerCase();
    }
}
