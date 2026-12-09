package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import sn.farmerai.config.AdminCacheConfig;
import org.springframework.transaction.annotation.Transactional;
import sn.farmerai.dto.AdminStatsDto.*;
import sn.farmerai.model.Diagnostic;
import sn.farmerai.model.PageView;
import sn.farmerai.model.RefreshToken;
import sn.farmerai.model.User;
import sn.farmerai.repository.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminStatsService {

    private final PageViewRepository pageViewRepository;
    private final UserRepository userRepository;
    private final DiagnosticRepository diagnosticRepository;
    private final ChatLogRepository chatLogRepository;
    private final UssdSessionRepository ussdSessionRepository;
    private final AbonnementRepository abonnementRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    /**
     * Statistiques consolidées du dashboard. Mises en cache côté serveur
     * (app.admin.stats-cache-ttl-secondes, 20 s par défaut) : le front rafraîchit toutes les 20 s
     * et plusieurs administrateurs peuvent regarder en même temps.
     */
    @Cacheable(cacheNames = AdminCacheConfig.CACHE_STATS_ADMIN, key = "#periodeJours", sync = true)
    @Transactional(readOnly = true)
    public GlobalStatsResponse genererStatistiques(int periodeJours) {
        if (periodeJours != 7 && periodeJours != 30 && periodeJours != 90) {
            periodeJours = 30; // Défaut
        }

        LocalDateTime debutPeriode = LocalDateTime.now().minusDays(periodeJours);
        LocalDateTime debutJournee = LocalDate.now().atStartOfDay();

        // 1. Sessions actives et utilisateurs connectés
        List<RefreshToken> activeTokens = refreshTokenRepository.findActiveSessions(LocalDateTime.now());
        Map<Long, ActiveSessionItem> sessionsMap = new LinkedHashMap<>();
        for (RefreshToken rt : activeTokens) {
            User u = rt.getUser();
            if (u != null && !sessionsMap.containsKey(u.getId())) {
                sessionsMap.put(u.getId(), new ActiveSessionItem(
                        u.getId(),
                        u.getNomComplet() != null ? u.getNomComplet() : "Utilisateur #" + u.getId(),
                        u.getTelephone() != null ? OtpCryptoService.masquerTelephone(u.getTelephone()) : "Google",
                        u.getRole() != null ? u.getRole().name() : "AGRICULTEUR",
                        rt.getDateCreation(),
                        true
                ));
            }
        }
        List<ActiveSessionItem> utilisateursConnectes = new ArrayList<>(sessionsMap.values());
        long utilisateursEnLigne = utilisateursConnectes.size();

        // 2. Indicateurs KPI généraux
        long visiteursUniques = pageViewRepository.countVisiteursUniquesDepuis(debutPeriode);
        long visiteursJour = pageViewRepository.countVisiteursUniquesDepuis(debutJournee);
        long pagesVues = pageViewRepository.countPagesVuesDepuis(debutPeriode);
        long utilisateursTotal = userRepository.count();
        long nouveauxInscrits = userRepository.countByDateCreationAfter(debutPeriode);
        long diagnosticsPhoto = diagnosticRepository.countByDateAnalyseAfter(debutPeriode);
        long questionsPosees = chatLogRepository.countByDateQuestionAfter(debutPeriode);
        long sessionsUssd = ussdSessionRepository.countByDateSessionAfter(debutPeriode);

        KpiStats kpis = new KpiStats(
                visiteursUniques,
                visiteursJour,
                pagesVues,
                utilisateursTotal,
                nouveauxInscrits,
                diagnosticsPhoto,
                questionsPosees,
                sessionsUssd,
                utilisateursEnLigne
        );

        // 3. Indicateurs financiers et Abonnements PayDunya
        long revenuTotal = abonnementRepository.sumTotalRevenuActif();
        long revenuPeriode = abonnementRepository.sumRevenuDepuis(debutPeriode);
        long abonnementsActifs = abonnementRepository.countByStatut("actif");
        long abonnementsTotal = abonnementRepository.count();
        FinancialStats finance = new FinancialStats(revenuTotal, revenuPeriode, abonnementsActifs, abonnementsTotal);

        // 4. Dernières transactions PayDunya (utilisateurs chargés en une seule requête)
        List<sn.farmerai.model.Abonnement> derniersAbonnements = abonnementRepository.findTop25ByOrderByDateDebutDesc();
        Set<Long> idsUtilisateurs = new HashSet<>();
        for (var a : derniersAbonnements) {
            Long uid = parseIdUtilisateur(a.getUserId());
            if (uid != null) idsUtilisateurs.add(uid);
        }
        Map<Long, User> userCache = idsUtilisateurs.isEmpty() ? Map.of()
                : userRepository.findAllById(idsUtilisateurs).stream()
                    .collect(Collectors.toMap(User::getId, u -> u, (u1, u2) -> u1));
        List<TransactionItem> dernieresTransactions = derniersAbonnements
                .stream()
                .map(a -> {
                    String nom = "Utilisateur #" + a.getUserId();
                    String tel = "";
                    {
                        Long uid = parseIdUtilisateur(a.getUserId());
                        User u = uid != null ? userCache.get(uid) : null;
                        if (u != null) {
                            nom = u.getNomComplet() != null ? u.getNomComplet() : "Agriculteur #" + u.getId();
                            tel = u.getTelephone() != null ? OtpCryptoService.masquerTelephone(u.getTelephone()) : "";
                        }
                    }
                    return new TransactionItem(
                            a.getId(),
                            a.getReferencePaiement() != null ? a.getReferencePaiement() : ("PAY-" + a.getId()),
                            nom,
                            tel,
                            a.getPlan() != null ? a.getPlan() : "STANDARD",
                            a.getMontant() != null ? a.getMontant() : 0,
                            a.getStatut() != null ? a.getStatut() : "inconnu",
                            a.getDateDebut(),
                            a.getDateFin()
                    );
                })
                .toList();

        // 5. Flux de trafic en direct (pages vues récemment)
        List<LiveTrafficItem> fluxTraficEnDirect = pageViewRepository.findTop25ByOrderByCreatedAtDesc()
                .stream()
                .map(pv -> new LiveTrafficItem(
                        pv.getId(),
                        pv.getVisitorId() != null && pv.getVisitorId().length() > 8
                                ? pv.getVisitorId().substring(0, 8) + "..."
                                : (pv.getVisitorId() != null ? pv.getVisitorId() : "Anonyme"),
                        pv.getPath(),
                        pv.getCreatedAt()
                ))
                .toList();

        // 6. Derniers diagnostics agronomiques
        List<RecentDiagnosticItem> derniersDiagnostics = diagnosticRepository.findTop15ByOrderByDateAnalyseDesc()
                .stream()
                .map(d -> new RecentDiagnosticItem(
                        d.getId(),
                        d.getCultureConcernee() != null ? d.getCultureConcernee() : "Non précisée",
                        d.getMaladieDetectee() != null ? d.getMaladieDetectee() : "Saine",
                        d.getIndiceConfiance() != null ? d.getIndiceConfiance() : 0.95,
                        d.getAgriculteur() != null && d.getAgriculteur().getNomComplet() != null
                                ? d.getAgriculteur().getNomComplet()
                                : (d.getGuestDeviceId() != null ? "Invité (" + d.getGuestDeviceId().substring(0, Math.min(6, d.getGuestDeviceId().length())) + ")" : "Anonyme"),
                        d.getDateAnalyse()
                ))
                .toList();

        // 7. Graphiques par jour (historique sur la période)
        List<DailyStatItem> graphiquesParJour = construireSeriesParJour(periodeJours);

        // 8. Classements
        List<RankingItem> topPages = mapperClassement(pageViewRepository.topPagesVues(debutPeriode));
        List<RankingItem> topCultures = mapperClassement(diagnosticRepository.topCultures(debutPeriode));
        List<RankingItem> topMaladies = mapperClassement(diagnosticRepository.topMaladies(debutPeriode));
        List<RankingItem> topRegions = mapperClassement(userRepository.topRegions());

        ClassementsStats classements = new ClassementsStats(topPages, topCultures, topMaladies, topRegions);

        // 9. Dernières inscriptions (avec numéros masqués : 77 *** ** 67)
        List<RecentUserItem> dernieresInscriptions = userRepository.findTop10ByOrderByDateCreationDesc()
                .stream()
                .map(u -> new RecentUserItem(
                        u.getId(),
                        u.getTelephone() != null ? OtpCryptoService.masquerTelephone(u.getTelephone()) : "Compte Google",
                        u.getEmail(),
                        u.getNomComplet() != null ? u.getNomComplet() : "Non renseigné",
                        u.getRegion() != null ? u.getRegion() : "Non renseignée",
                        u.getRole() != null ? u.getRole().name() : "AGRICULTEUR",
                        u.getDateCreation()
                ))
                .toList();

        return new GlobalStatsResponse(
                periodeJours,
                kpis,
                finance,
                graphiquesParJour,
                classements,
                dernieresInscriptions,
                dernieresTransactions,
                utilisateursConnectes,
                fluxTraficEnDirect,
                derniersDiagnostics
        );
    }

    /**
     * Séries quotidiennes sur la période : 3 requêtes GROUP BY sur la date (trafic, inscriptions,
     * diagnostics) au lieu de ~8 requêtes par jour. Les jours sans activité valent 0.
     */
    List<DailyStatItem> construireSeriesParJour(int jours) {
        LocalDate aujourdhui = LocalDate.now();
        LocalDate premierJour = aujourdhui.minusDays(jours - 1L);
        LocalDateTime debut = premierJour.atStartOfDay();

        Map<LocalDate, long[]> trafic = new HashMap<>();
        for (Object[] ligne : pageViewRepository.traficParJour(debut)) {
            trafic.put(versDate(ligne[0]), new long[]{versLong(ligne[1]), versLong(ligne[2])});
        }
        Map<LocalDate, Long> inscriptions = versCarte(userRepository.inscriptionsParJour(debut));
        Map<LocalDate, Long> diagnostics = versCarte(diagnosticRepository.diagnosticsParJour(debut));

        List<DailyStatItem> result = new ArrayList<>(jours);
        for (LocalDate date = premierJour; !date.isAfter(aujourdhui); date = date.plusDays(1)) {
            long[] t = trafic.getOrDefault(date, new long[]{0L, 0L});
            result.add(new DailyStatItem(
                    date,
                    t[0],
                    t[1],
                    inscriptions.getOrDefault(date, 0L),
                    diagnostics.getOrDefault(date, 0L)
            ));
        }
        return result;
    }

    private static Map<LocalDate, Long> versCarte(List<Object[]> lignes) {
        Map<LocalDate, Long> carte = new HashMap<>();
        if (lignes == null) return carte;
        for (Object[] ligne : lignes) {
            carte.put(versDate(ligne[0]), versLong(ligne[1]));
        }
        return carte;
    }

    static LocalDate versDate(Object valeur) {
        if (valeur instanceof LocalDate d) return d;
        if (valeur instanceof java.sql.Date d) return d.toLocalDate();
        if (valeur instanceof java.sql.Timestamp t) return t.toLocalDateTime().toLocalDate();
        if (valeur instanceof LocalDateTime dt) return dt.toLocalDate();
        return LocalDate.parse(String.valueOf(valeur));
    }

    private static long versLong(Object valeur) {
        return valeur instanceof Number n ? n.longValue() : 0L;
    }

    private static Long parseIdUtilisateur(String userId) {
        if (userId == null) return null;
        try {
            return Long.parseLong(userId.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private List<RankingItem> mapperClassement(List<PageViewRepository.StatClassement> source) {
        if (source == null) return List.of();
        return source.stream()
                .limit(5)
                .map(s -> new RankingItem(s.getCle() != null ? s.getCle() : "Inconnu", s.getTotal()))
                .toList();
    }
}
