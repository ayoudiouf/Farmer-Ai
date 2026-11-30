package sn.farmerai.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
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

        // 4. Dernières transactions PayDunya
        Map<Long, User> userCache = new HashMap<>();
        List<TransactionItem> dernieresTransactions = abonnementRepository.findTop25ByOrderByDateDebutDesc()
                .stream()
                .map(a -> {
                    String nom = "Utilisateur #" + a.getUserId();
                    String tel = "";
                    try {
                        Long uid = Long.parseLong(a.getUserId());
                        User u = userCache.computeIfAbsent(uid, id -> userRepository.findById(id).orElse(null));
                        if (u != null) {
                            nom = u.getNomComplet() != null ? u.getNomComplet() : "Agriculteur #" + u.getId();
                            tel = u.getTelephone() != null ? OtpCryptoService.masquerTelephone(u.getTelephone()) : "";
                        }
                    } catch (Exception ignored) {}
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

    private List<DailyStatItem> construireSeriesParJour(int jours) {
        LocalDate aujourdhui = LocalDate.now();
        List<DailyStatItem> result = new ArrayList<>();

        for (int i = jours - 1; i >= 0; i--) {
            LocalDate date = aujourdhui.minusDays(i);
            LocalDateTime start = date.atStartOfDay();
            LocalDateTime end = date.plusDays(1).atStartOfDay();

            long visiteurs = pageViewRepository.countVisiteursUniquesDepuis(start) - pageViewRepository.countVisiteursUniquesDepuis(end);
            long pages = pageViewRepository.countPagesVuesDepuis(start) - pageViewRepository.countPagesVuesDepuis(end);
            long users = userRepository.countByDateCreationAfter(start) - userRepository.countByDateCreationAfter(end);
            long diags = diagnosticRepository.countByDateAnalyseAfter(start) - diagnosticRepository.countByDateAnalyseAfter(end);

            result.add(new DailyStatItem(
                    date,
                    Math.max(0, visiteurs),
                    Math.max(0, pages),
                    Math.max(0, users),
                    Math.max(0, diags)
            ));
        }

        return result;
    }

    private List<RankingItem> mapperClassement(List<PageViewRepository.StatClassement> source) {
        if (source == null) return List.of();
        return source.stream()
                .limit(5)
                .map(s -> new RankingItem(s.getCle() != null ? s.getCle() : "Inconnu", s.getTotal()))
                .toList();
    }
}
