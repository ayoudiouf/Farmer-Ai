package sn.farmerai.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public class AdminStatsDto {

    public record GlobalStatsResponse(
            int periodeJours,
            KpiStats kpis,
            FinancialStats finance,
            List<DailyStatItem> graphiquesParJour,
            ClassementsStats classements,
            List<RecentUserItem> dernieresInscriptions,
            List<TransactionItem> dernieresTransactions,
            List<ActiveSessionItem> utilisateursConnectes,
            List<LiveTrafficItem> fluxTraficEnDirect,
            List<RecentDiagnosticItem> derniersDiagnostics
    ) {}

    public record KpiStats(
            long visiteursUniques,
            long visiteursJour,
            long pagesVues,
            long utilisateursInscritsTotal,
            long nouveauxInscrits,
            long diagnosticsPhoto,
            long questionsPosees,
            long sessionsUssd,
            long utilisateursEnLigne
    ) {}

    public record FinancialStats(
            long revenuTotalFcfa,
            long revenuPeriodeFcfa,
            long abonnementsActifs,
            long abonnementsTotal
    ) {}

    public record TransactionItem(
            Long id,
            String referencePaiement,
            String utilisateurNom,
            String telephoneMasque,
            String plan,
            Integer montantFcfa,
            String statut,
            LocalDateTime datePaiement,
            LocalDateTime dateFin
    ) {}

    public record ActiveSessionItem(
            Long userId,
            String nomComplet,
            String telephoneMasque,
            String role,
            LocalDateTime derniereConnexion,
            boolean enLigne
    ) {}

    public record LiveTrafficItem(
            Long id,
            String visitorIdMasque,
            String path,
            LocalDateTime dateVisite
    ) {}

    public record RecentDiagnosticItem(
            Long id,
            String culture,
            String maladie,
            Double certitude,
            String utilisateurNom,
            LocalDateTime dateAnalyse
    ) {}

    public record DailyStatItem(
            LocalDate date,
            long visiteurs,
            long pagesVues,
            long inscriptions,
            long diagnostics
    ) {}

    public record ClassementsStats(
            List<RankingItem> topPages,
            List<RankingItem> topCultures,
            List<RankingItem> topMaladies,
            List<RankingItem> topRegions
    ) {}

    public record RankingItem(
            String cle,
            long total
    ) {}

    public record RecentUserItem(
            Long id,
            String telephoneMasque,
            String email,
            String nomComplet,
            String region,
            String role,
            LocalDateTime dateCreation
    ) {}
}
