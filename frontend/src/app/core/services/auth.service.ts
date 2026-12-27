import { Injectable, computed, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { Observable, tap } from 'rxjs';
import { API_BASE_URL } from '../api.config';
import {
  AuthResponse,
  RuntimeKeys,
  SendOtpResponse,
  SystemInfo,
  UserProfile
} from '../models/api.models';

const TOKEN_KEY = 'chatqna_token';
const USER_KEY = 'chatqna_user';
const KEYS_STORAGE = 'chatqna_runtime_keys';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);

  readonly token = signal<string | null>(localStorage.getItem(TOKEN_KEY));
  readonly currentUser = signal<UserProfile | null>(this.readStoredUser());
  readonly systemInfo = signal<SystemInfo | null>(null);
  readonly runtimeKeys = signal<RuntimeKeys>(this.readStoredKeys());

  readonly isAuthenticated = computed(() => !!this.token() && !!this.currentUser());
  readonly isProfileCompleted = computed(() => !!this.currentUser()?.profileCompleted);

  loadSystemInfo(): Observable<SystemInfo> {
    return this.http.get<SystemInfo>(`${API_BASE_URL}/public/info`).pipe(
      tap((info) => this.systemInfo.set(info))
    );
  }

  sendOtp(email: string): Observable<SendOtpResponse> {
    return this.http.post<SendOtpResponse>(`${API_BASE_URL}/auth/otp/send`, { email });
  }

  verifyOtp(email: string, otp: string): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${API_BASE_URL}/auth/otp/verify`, { email, otp })
      .pipe(tap((res) => this.persistAuth(res)));
  }

  loginWithGoogle(idToken: string, email?: string, name?: string): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${API_BASE_URL}/auth/google`, { idToken, email, name })
      .pipe(tap((res) => this.persistAuth(res)));
  }

  loginWithApple(idToken: string, email?: string, name?: string): Observable<AuthResponse> {
    return this.http
      .post<AuthResponse>(`${API_BASE_URL}/auth/apple`, { idToken, email, name })
      .pipe(tap((res) => this.persistAuth(res)));
  }

  completeProfile(name: string, age: number): Observable<UserProfile> {
    return this.http
      .put<UserProfile>(`${API_BASE_URL}/auth/profile`, { name, age })
      .pipe(tap((user) => this.persistUser(user)));
  }

  refreshMe(): Observable<UserProfile> {
    return this.http
      .get<UserProfile>(`${API_BASE_URL}/auth/me`)
      .pipe(tap((user) => this.persistUser(user)));
  }

  saveRuntimeKeys(keys: RuntimeKeys): void {
    const cleaned: RuntimeKeys = {
      geminiApiKey: keys.geminiApiKey.trim(),
      pineconeApiKey: keys.pineconeApiKey.trim(),
      pineconeIndexHost: keys.pineconeIndexHost.trim()
    };
    this.runtimeKeys.set(cleaned);
    localStorage.setItem(KEYS_STORAGE, JSON.stringify(cleaned));
  }

  logout(): void {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    this.token.set(null);
    this.currentUser.set(null);
    this.router.navigate(['/']);
  }

  private persistAuth(res: AuthResponse): void {
    localStorage.setItem(TOKEN_KEY, res.token);
    this.token.set(res.token);
    this.persistUser(res.user);
  }

  private persistUser(user: UserProfile): void {
    localStorage.setItem(USER_KEY, JSON.stringify(user));
    this.currentUser.set(user);
  }

  private readStoredUser(): UserProfile | null {
    const raw = localStorage.getItem(USER_KEY);
    if (!raw) return null;
    try {
      return JSON.parse(raw) as UserProfile;
    } catch {
      return null;
    }
  }

  private readStoredKeys(): RuntimeKeys {
    const raw = localStorage.getItem(KEYS_STORAGE);
    if (!raw) {
      return { geminiApiKey: '', pineconeApiKey: '', pineconeIndexHost: '' };
    }
    try {
      return JSON.parse(raw) as RuntimeKeys;
    } catch {
      return { geminiApiKey: '', pineconeApiKey: '', pineconeIndexHost: '' };
    }
  }
}
