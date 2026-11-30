import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router, NavigationEnd } from '@angular/router';
import { filter } from 'rxjs';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class TrafficService {
  private readonly apiUrl = `${environment.apiUrl}/tracking/page-view`;
  private readonly storageKey = 'farmerai_vid';
  private visitorId: string;

  constructor(private http: HttpClient, private router: Router) {
    this.visitorId = this.obtenirOuCreerVisitorId();
    this.initialiserEcouteNavigation();
  }

  private obtenirOuCreerVisitorId(): string {
    let vid = localStorage.getItem(this.storageKey);
    if (!vid) {
      vid = this.genererUuid();
      localStorage.setItem(this.storageKey, vid);
    }
    return vid;
  }

  private initialiserEcouteNavigation(): void {
    this.router.events.pipe(
      filter((e): e is NavigationEnd => e instanceof NavigationEnd)
    ).subscribe((event) => {
      this.enregistrerPage(event.urlAfterRedirects || event.url);
    });
  }

  private enregistrerPage(path: string): void {
    // Nettoie l'URL : suppression des query parameters (?...) et ancres (#...)
    const cleanPath = path.split('?')[0].split('#')[0];

    this.http.post(this.apiUrl, {
      visitorId: this.visitorId,
      path: cleanPath
    }).subscribe({
      next: () => {},
      error: () => {} // Erreur silencieuse : ne doit jamais impacter l'utilisateur
    });
  }

  private genererUuid(): string {
    if (typeof crypto !== 'undefined' && crypto.randomUUID) {
      return crypto.randomUUID();
    }
    return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
      const r = Math.random() * 16 | 0;
      const v = c === 'x' ? r : (r & 0x3 | 0x8);
      return v.toString(16);
    });
  }
}
