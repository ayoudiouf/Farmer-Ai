import { Component, OnDestroy, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Params, Router, RouterModule } from '@angular/router';
import { Subscription } from 'rxjs';
import { AdminService, UtilisateurDetail } from '../../../core/services/admin.service';
import { AuthService } from '../../../core/services/auth.service';
import { classeStatut, formatDate, libelleRole, libelleStatut } from './admin-format';

@Component({
  selector: 'app-admin-utilisateur-fiche',
  standalone: true,
  imports: [CommonModule, RouterModule],
  templateUrl: './admin-utilisateur-fiche.component.html',
  styleUrls: ['../admin-dashboard.component.css', './admin-utilisateurs.component.css', './admin-utilisateur-fiche.component.css']
})
export class AdminUtilisateurFicheComponent implements OnInit, OnDestroy {
  fiche: UtilisateurDetail | null = null;
  chargement = true;
  erreur: string | null = null;
  introuvable = false;

  /** Filtres de la liste, conservés pour le lien « Retour à la liste ». */
  retourParams: Params = {};

  readonly formatDate = formatDate;
  readonly libelleRole = libelleRole;
  readonly libelleStatut = libelleStatut;
  readonly classeStatut = classeStatut;

  private id = 0;
  private subs: Subscription[] = [];

  constructor(
    private adminService: AdminService,
    private authService: AuthService,
    private route: ActivatedRoute,
    private router: Router
  ) {}

  ngOnInit(): void {
    this.retourParams = this.route.snapshot.queryParams;
    this.subs.push(this.route.paramMap.subscribe(pm => {
      this.id = Number(pm.get('id'));
      this.charger();
    }));
  }

  ngOnDestroy(): void {
    this.subs.forEach(s => s.unsubscribe());
  }

  charger(): void {
    this.chargement = true;
    this.erreur = null;
    this.introuvable = false;

    if (!Number.isInteger(this.id) || this.id <= 0) {
      this.chargement = false;
      this.introuvable = true;
      return;
    }

    this.subs.push(this.adminService.getUtilisateur(this.id).subscribe({
      next: (f) => {
        this.fiche = f;
        this.chargement = false;
      },
      error: (err) => {
        this.chargement = false;
        if (err?.status === 404) {
          this.introuvable = true;
        } else if (err?.status === 403) {
          this.erreur = 'Accès refusé : vous devez posséder les privilèges Administrateur.';
        } else {
          this.erreur = 'Impossible de charger la fiche de cet utilisateur. Veuillez réessayer.';
        }
      }
    }));
  }

  libelleCanal(canal: string): string {
    switch ((canal || '').toUpperCase()) {
      case 'WEB': return 'Application web';
      case 'USSD': return 'USSD';
      case 'WHATSAPP': return 'WhatsApp';
      default: return canal || '—';
    }
  }

  pourcentage(certitude: number | null): string {
    return certitude == null ? '—' : `${Math.round(certitude * 100)} %`;
  }

  deconnecter(): void {
    this.authService.logout().subscribe(() => this.router.navigate(['/login']));
  }
}
