import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { DiagnosticService, Diagnostic } from '../../core/services/diagnostic.service';
import { ConseilService, ReponseConseil } from '../../core/services/conseil.service';
import { LangueService } from '../../core/services/langue.service';
import { LangueSelectorComponent } from '../../shared/langue-selector/langue-selector.component';
import { PaymentService } from '../../core/services/payment.service';
import { AuthService, UserProfile } from '../../core/services/auth.service';
import { VoiceService } from '../../core/services/voice.service';
import { SidebarComponent } from '../../shared/sidebar/sidebar.component';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, LangueSelectorComponent, SidebarComponent],
  templateUrl: './dashboard.component.html',
  styleUrl: './dashboard.component.css'
})
export class DashboardComponent implements OnInit {
  historique: Diagnostic[] = [];
  chargementHistorique = true;
  sidebarOuverte = false;

  question = '';
  reponseConseil: ReponseConseil | null = null;
  chargementConseil = false;

  chargementAbonnement = false;
  erreurAbonnement: string | null = null;

  chargementAppel = false;
  erreurAppel: string | null = null;
  appelConfirme = false;

  nomUtilisateur = '';
  prenomUtilisateur = '';
  initialesUtilisateur = '';
  roleUtilisateur = 'AGRICULTEUR';

  totalDiagnostics = 0;
  culturesSuivies: string[] = [];
  dateDernierDiagnostic: string | null = null;

  meteo = {
    temperature: 28,
    condition: 'Ensoleillé',
    humiditeSol: 45
  };

  constructor(
    private diagnosticService: DiagnosticService,
    private conseilService: ConseilService,
    private paymentService: PaymentService,
    public authService: AuthService,
    private voiceService: VoiceService,
    public langueService: LangueService,
    private router: Router
  ) {}

  ngOnInit(): void {
    this.chargerProfilUtilisateur();
    this.chargerHistoriqueDiagnostics();
  }

  private chargerProfilUtilisateur(): void {
    this.authService.getProfile().subscribe({
      next: (profile) => {
        this.appliquerProfil(profile);
      },
      error: () => {
        const cached = this.authService.getCurrentUser();
        if (cached) {
          this.appliquerProfil(cached);
        }
      }
    });
  }

  private appliquerProfil(profile: UserProfile): void {
    const nomComplet = profile.nomComplet || profile.telephone || 'Agriculteur';
    this.nomUtilisateur = nomComplet;
    this.prenomUtilisateur = nomComplet.split(' ')[0];
    this.roleUtilisateur = profile.role || 'AGRICULTEUR';
    this.initialesUtilisateur = nomComplet
      .split(' ')
      .filter(mot => mot.length > 0)
      .slice(0, 2)
      .map(mot => mot[0].toUpperCase())
      .join('');
  }

  private chargerHistoriqueDiagnostics(): void {
    this.chargementHistorique = true;
    this.diagnosticService.mesDiagnostics().subscribe({
      next: (data) => {
        this.historique = data;
        this.totalDiagnostics = data.length;

        // Extraction des cultures uniques suivies
        const cultures = new Set<string>();
        data.forEach(d => {
          if (d.cultureConcernee) cultures.add(d.cultureConcernee);
        });
        this.culturesSuivies = Array.from(cultures);

        if (data.length > 0) {
          this.dateDernierDiagnostic = data[0].dateAnalyse;
        }

        this.chargementHistorique = false;
      },
      error: () => {
        this.chargementHistorique = false;
      }
    });
  }

  poserQuestion(): void {
    if (!this.question.trim()) return;
    this.chargementConseil = true;
    this.conseilService.demander(this.question).subscribe({
      next: (res) => {
        this.reponseConseil = res;
        this.chargementConseil = false;
      },
      error: () => (this.chargementConseil = false)
    });
  }

  appelerConseiller(): void {
    this.erreurAppel = null;
    this.appelConfirme = false;
    this.chargementAppel = true;

    this.voiceService.appeler().subscribe({
      next: () => {
        this.chargementAppel = false;
        this.appelConfirme = true;
      },
      error: () => {
        this.chargementAppel = false;
        this.erreurAppel = "Impossible de lancer l'appel pour le moment. Vérifiez votre numéro de téléphone.";
      }
    });
  }

  paiementActif = false;

  souscrireAbonnement(plan: string): void {
    this.erreurAbonnement = null;

    if (!this.paiementActif) {
      this.erreurAbonnement = "🚧 Le paiement en ligne est en cours d'intégration. Cette fonctionnalité sera bientôt disponible. Merci de votre patience !";
      return;
    }

    this.chargementAbonnement = true;
    this.paymentService.abonner(plan).subscribe({
      next: (res) => {
        window.location.href = res.url;
      },
      error: () => {
        this.chargementAbonnement = false;
        this.erreurAbonnement = 'Le service de paiement est momentanément indisponible. Réessayez plus tard.';
      }
    });
  }

  deconnecter(): void {
    this.authService.logout();
    this.router.navigate(['/accueil']);
  }
}
