import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/services/auth.service';
import { LangueService } from '../../../core/services/langue.service';
import { LangueSelectorComponent } from '../../../shared/langue-selector/langue-selector.component';
import { environment } from '../../../../environments/environment';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, LangueSelectorComponent],
  templateUrl: './login.component.html',
  styleUrl: './login.component.css'
})
export class LoginComponent implements OnInit {
  modeConnexion: 'OTP' | 'PASSWORD' = 'OTP';
  etapeOtp: 'DEMANDE' | 'VERIFICATION' = 'DEMANDE';
  canalChoisi: 'SMS' | 'WHATSAPP' = 'SMS';
  whatsAppOtpActive = environment.whatsAppOtpTemplateApproved === true;

  telephone = '';
  codeOtp = '';
  motDePasse = '';

  erreur = '';
  messageSucces = '';
  chargement = false;
  afficherMotDePasse = false;
  vueEnSavoirPlus = false;

  constructor(
    private authService: AuthService,
    private router: Router,
    public langueService: LangueService
  ) {}

  ngOnInit(): void {
    if (this.authService.isLoggedIn()) {
      this.redirigerApresConnexion();
    }
  }

  basculerMode(mode: 'OTP' | 'PASSWORD'): void {
    this.modeConnexion = mode;
    this.erreur = '';
    this.messageSucces = '';
  }

  toggleAfficherMotDePasse(): void {
    this.afficherMotDePasse = !this.afficherMotDePasse;
  }

  basculerEnSavoirPlus(actif: boolean): void {
    this.vueEnSavoirPlus = actif;
  }

  envoyerCodeOtp(): void {
    if (!this.telephone.trim()) {
      this.erreur = 'Veuillez saisir votre numéro de téléphone.';
      return;
    }
    this.erreur = '';
    this.messageSucces = '';
    this.chargement = true;

    this.authService.demanderOtp(this.telephone, this.canalChoisi).subscribe({
      next: (res) => {
        this.chargement = false;
        this.etapeOtp = 'VERIFICATION';
        this.messageSucces = res.message || 'Code envoyé !';
      },
      error: (err) => {
        this.chargement = false;
        this.erreur = err.error?.message || 'Erreur lors de l\'envoi du code. Réessayez.';
      }
    });
  }

  verifierCodeOtp(): void {
    if (!this.codeOtp.trim() || this.codeOtp.trim().length !== 6) {
      this.erreur = 'Veuillez saisir le code à 6 chiffres.';
      return;
    }
    this.erreur = '';
    this.chargement = true;

    const guestDeviceId = localStorage.getItem('farmerai_guest_device_id') || undefined;

    this.authService.verifierOtp(this.telephone, this.codeOtp.trim(), guestDeviceId).subscribe({
      next: () => {
        this.chargement = false;
        this.redirigerApresConnexion();
      },
      error: (err) => {
        this.chargement = false;
        this.erreur = err.error?.message || 'Code invalide ou expiré.';
      }
    });
  }

  recommencerOtp(): void {
    this.etapeOtp = 'DEMANDE';
    this.codeOtp = '';
    this.erreur = '';
    this.messageSucces = '';
  }

  private redirigerApresConnexion(): void {
    if (this.authService.isAdmin()) {
      this.router.navigate(['/admin']);
    } else {
      this.router.navigate(['/mon-espace']);
    }
  }
}
