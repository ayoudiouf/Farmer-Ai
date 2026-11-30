import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { BehaviorSubject, Observable, catchError, finalize, from, map, of, shareReplay, switchMap, tap, throwError } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface UserProfile {
  id: number;
  telephone: string | null;
  email: string | null;
  nomComplet: string | null;
  culturePrincipale: string | null;
  region: string | null;
  role: 'AGRICULTEUR' | 'COOPERATIVE' | 'ADMIN';
  onboardingComplete: boolean;
}

export interface SessionResponse {
  id: number;
  token: string;
  telephone: string | null;
  email: string | null;
  nomComplet: string | null;
  culturePrincipale: string | null;
  region: string | null;
  role: 'AGRICULTEUR' | 'COOPERATIVE' | 'ADMIN';
  onboardingComplete: boolean;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly apiUrl = `${environment.apiUrl}/auth`;
  private readonly tokenKey = 'farmerai_token';
  private readonly userKey = 'farmerai_user';

  private inMemoryToken: string | null = null;
  private currentUserSubject = new BehaviorSubject<UserProfile | null>(null);
  public currentUser$ = this.currentUserSubject.asObservable();

  private authChannel: BroadcastChannel | null = null;

  constructor(private http: HttpClient) {
    this.inMemoryToken = sessionStorage.getItem(this.tokenKey) || localStorage.getItem(this.tokenKey);
    const cachedUser = localStorage.getItem(this.userKey);
    if (cachedUser) {
      try {
        this.currentUserSubject.next(JSON.parse(cachedUser));
      } catch (e) {
        localStorage.removeItem(this.userKey);
      }
    }

    if (typeof BroadcastChannel !== 'undefined') {
      this.authChannel = new BroadcastChannel('farmerai_auth_sync');
      this.authChannel.onmessage = (event) => {
        if (event.data?.type === 'TOKEN_REFRESHED') {
          this.setToken(event.data.token);
          if (event.data.user) {
            this.setCurrentUser(event.data.user);
          }
        } else if (event.data?.type === 'LOGOUT') {
          this.clearLocalSession();
        }
      };
    }
  }

  demanderOtp(telephone: string, canal: string = 'SMS', turnstileToken: string = ''): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${this.apiUrl}/otp/envoyer`, {
      telephone,
      canal,
      turnstileToken
    });
  }

  verifierOtp(telephone: string, code: string, guestDeviceId?: string): Observable<SessionResponse> {
    return this.http.post<SessionResponse>(`${this.apiUrl}/otp/verifier`, {
      telephone,
      code,
      guestDeviceId
    }, { withCredentials: true }).pipe(
      tap((res) => this.handleSessionSuccess(res))
    );
  }

  connexionGoogle(idToken: string, guestDeviceId?: string): Observable<SessionResponse> {
    return this.http.post<SessionResponse>(`${this.apiUrl}/google`, {
      idToken,
      guestDeviceId
    }, { withCredentials: true }).pipe(
      tap((res) => this.handleSessionSuccess(res))
    );
  }

  // Verrou centralisé partagé par l'intercepteur, les guards et les requêtes concurrentes
  private refreshObservable$: Observable<SessionResponse> | null = null;
  private readonly REFRESH_LOCK_NAME = 'farmerai_auth_refresh_lock';
  private readonly REFRESH_TIMESTAMP_KEY = 'farmerai_last_refresh_ts';

  /**
   * Rafraîchissement sécurisé avec verrou unique :
   * - Un seul appel réseau partagé entre tous les appels concurrents (intercepteur et guards).
   * - En cas d'échec, toutes les requêtes en attente reçoivent l'erreur.
   * - Entre onglets : Web Locks API empêche les collisions simultanées.
   * - Envoi systématique de withCredentials: true pour le cookie HttpOnly.
   */
  refreshToken(): Observable<SessionResponse> {
    if (this.refreshObservable$) {
      return this.refreshObservable$;
    }

    this.refreshObservable$ = from(this.obtenirSessionViaWebLock()).pipe(
      switchMap((sessionRecuperee) => {
        if (sessionRecuperee) {
          return of(sessionRecuperee);
        }
        return this.executerHttpRefresh();
      }),
      shareReplay(1),
      finalize(() => {
        this.refreshObservable$ = null;
      })
    );

    return this.refreshObservable$;
  }

  private async obtenirSessionViaWebLock(): Promise<SessionResponse | null> {
    if (typeof navigator !== 'undefined' && 'locks' in navigator) {
      return new Promise<SessionResponse | null>((resolve) => {
        navigator.locks.request(this.REFRESH_LOCK_NAME, async () => {
          const dernierRefresh = parseInt(localStorage.getItem(this.REFRESH_TIMESTAMP_KEY) || '0', 10);
          const maintenant = Date.now();
          if (maintenant - dernierRefresh < 4000 && this.getToken() && this.getCurrentUser()) {
            const cachedUser = this.getCurrentUser()!;
            resolve({
              id: cachedUser.id,
              token: this.getToken()!,
              telephone: cachedUser.telephone,
              email: cachedUser.email,
              nomComplet: cachedUser.nomComplet,
              culturePrincipale: cachedUser.culturePrincipale,
              region: cachedUser.region,
              role: cachedUser.role,
              onboardingComplete: cachedUser.onboardingComplete
            });
            return;
          }
          resolve(null);
        }).catch(() => resolve(null));
      });
    }
    return null;
  }

  private executerHttpRefresh(): Observable<SessionResponse> {
    return this.http.post<SessionResponse>(`${this.apiUrl}/refresh`, {}, {
      withCredentials: true,
      headers: { 'X-Requested-With': 'XMLHttpRequest' }
    }).pipe(
      tap((res) => {
        localStorage.setItem(this.REFRESH_TIMESTAMP_KEY, Date.now().toString());
        this.handleSessionSuccess(res);
        this.authChannel?.postMessage({
          type: 'TOKEN_REFRESHED',
          token: res.token,
          user: this.extractProfile(res)
        });
      }),
      catchError((err) => {
        this.clearLocalSession();
        return throwError(() => err);
      })
    );
  }

  getProfile(): Observable<UserProfile> {
    return this.http.get<UserProfile>(`${this.apiUrl}/me`, { withCredentials: true }).pipe(
      tap((user) => this.setCurrentUser(user))
    );
  }

  completerOnboarding(nomComplet: string, region: string, culturePrincipale: string): Observable<any> {
    return this.http.put(`${this.apiUrl}/onboarding`, {
      nomComplet,
      region,
      culturePrincipale
    });
  }

  logout(): Observable<any> {
    this.clearLocalSession();
    this.authChannel?.postMessage({ type: 'LOGOUT' });
    return this.http.post(`${this.apiUrl}/logout`, {}, { withCredentials: true }).pipe(
      catchError(() => of(null))
    );
  }

  register(data: any): Observable<any> {
    // Dans FarmerAI 2.0, l'OTP et Google créent et connectent automatiquement le compte.
    return of({ success: true });
  }

  clearLocalSession(): void {
    this.inMemoryToken = null;
    sessionStorage.removeItem(this.tokenKey);
    localStorage.removeItem(this.tokenKey);
    localStorage.removeItem(this.userKey);
    this.currentUserSubject.next(null);
  }

  setToken(token: string): void {
    this.inMemoryToken = token;
    sessionStorage.setItem(this.tokenKey, token);
    localStorage.setItem(this.tokenKey, token);
  }

  getToken(): string | null {
    return this.inMemoryToken;
  }

  isLoggedIn(): boolean {
    return !!this.inMemoryToken;
  }

  isAdmin(): boolean {
    const user = this.currentUserSubject.value;
    return user?.role === 'ADMIN';
  }

  getCurrentUser(): UserProfile | null {
    return this.currentUserSubject.value;
  }

  getNomComplet(): string | null {
    return this.currentUserSubject.value?.nomComplet || null;
  }

  getUserId(): number | null {
    return this.currentUserSubject.value?.id || null;
  }

  private handleSessionSuccess(res: SessionResponse): void {
    this.setToken(res.token);
    const profile = this.extractProfile(res);
    this.setCurrentUser(profile);
  }

  private setCurrentUser(user: UserProfile): void {
    this.currentUserSubject.next(user);
    localStorage.setItem(this.userKey, JSON.stringify(user));
  }

  private extractProfile(res: SessionResponse): UserProfile {
    return {
      id: res.id,
      telephone: res.telephone,
      email: res.email,
      nomComplet: res.nomComplet,
      culturePrincipale: res.culturePrincipale,
      region: res.region,
      role: res.role || 'AGRICULTEUR',
      onboardingComplete: res.onboardingComplete
    };
  }
}
