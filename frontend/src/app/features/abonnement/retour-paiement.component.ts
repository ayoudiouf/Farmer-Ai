import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';

/**
 * Page de retour après le paiement PayDunya.
 * PayDunya redirige vers /abonnement/succes (return_url) ou /abonnement/annule (cancel_url).
 * L'activation réelle de l'abonnement est faite côté serveur par le webhook IPN.
 */
@Component({
  selector: 'app-retour-paiement',
  standalone: true,
  imports: [CommonModule, RouterLink],
  templateUrl: './retour-paiement.component.html',
  styleUrl: './retour-paiement.component.css'
})
export class RetourPaiementComponent {
  readonly succes = inject(ActivatedRoute).snapshot.data['statut'] === 'succes';
}
