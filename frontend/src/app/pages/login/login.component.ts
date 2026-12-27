import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';
import { AuthResponse } from '../../core/models/api.models';

declare global {
  interface Window {
    google?: {
      accounts?: {
        id?: {
          initialize: (config: {
            client_id: string;
            callback: (response: { credential: string }) => void;
          }) => void;
          prompt: () => void;
        };
      };
    };
  }
}

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule, RouterLink],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss'
})
export class LoginComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly systemInfo = this.auth.systemInfo;

  protected step = signal<'email' | 'otp'>('email');
  protected email = signal('');
  protected otp = signal('');
  protected devOtpPreview = signal<string | null>(null);
  protected infoBanner = signal<string | null>(null);
  protected errorMessage = signal<string | null>(null);
  protected loading = signal(false);

  // Optional modal for local Google/Apple email customization when OAuth keys aren't configured
  protected socialPromptProvider = signal<'GOOGLE' | 'APPLE' | null>(null);
  protected socialEmail = signal('');
  protected socialName = signal('');

  ngOnInit(): void {
    this.auth.loadSystemInfo().subscribe({ error: () => {} });
  }

  sendOtp(): void {
    const trimmed = this.email().trim();
    if (!trimmed) {
      this.errorMessage.set('Please enter your email address first.');
      return;
    }
    this.loading.set(true);
    this.errorMessage.set(null);
    this.infoBanner.set(null);

    this.auth.sendOtp(trimmed).subscribe({
      next: (res) => {
        this.loading.set(false);
        this.step.set('otp');
        this.devOtpPreview.set(res.devOtpPreview);
        this.infoBanner.set(res.message);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err.error?.message || 'Could not send 6-digit OTP.');
      }
    });
  }

  fillPreviewOtp(): void {
    const code = this.devOtpPreview();
    if (code) {
      this.otp.set(code);
    }
  }

  verifyOtp(): void {
    const code = this.otp().trim();
    if (!/^\d{6}$/.test(code)) {
      this.errorMessage.set('Please enter the 6-digit numeric code.');
      return;
    }
    this.loading.set(true);
    this.errorMessage.set(null);

    this.auth.verifyOtp(this.email().trim(), code).subscribe({
      next: (res) => this.handleAuthSuccess(res),
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err.error?.message || 'Invalid or expired 6-digit code.');
      }
    });
  }

  resetToEmail(): void {
    this.step.set('email');
    this.otp.set('');
    this.devOtpPreview.set(null);
    this.infoBanner.set(null);
    this.errorMessage.set(null);
  }

  continueWithGoogle(): void {
    this.errorMessage.set(null);
    const info = this.systemInfo();
    if (info?.googleOAuthConfigured && info.googleClientId && window.google?.accounts?.id) {
      window.google.accounts.id.initialize({
        client_id: info.googleClientId,
        callback: (response) => {
          this.loading.set(true);
          this.auth.loginWithGoogle(response.credential).subscribe({
            next: (res) => this.handleAuthSuccess(res),
            error: (err) => {
              this.loading.set(false);
              this.errorMessage.set(err.error?.message || 'Google sign-in failed.');
            }
          });
        }
      });
      window.google.accounts.id.prompt();
      return;
    }

    this.socialPromptProvider.set('GOOGLE');
    this.socialEmail.set('');
    this.socialName.set('');
  }

  continueWithApple(): void {
    this.errorMessage.set(null);
    this.socialPromptProvider.set('APPLE');
    this.socialEmail.set('');
    this.socialName.set('');
  }

  submitSocialDemo(): void {
    const provider = this.socialPromptProvider();
    if (!provider) return;

    this.loading.set(true);
    this.errorMessage.set(null);
    const email = this.socialEmail().trim() || undefined;
    const name = this.socialName().trim() || undefined;

    const req$ = provider === 'GOOGLE'
      ? this.auth.loginWithGoogle('demo:google', email, name)
      : this.auth.loginWithApple('demo:apple', email, name);

    req$.subscribe({
      next: (res) => {
        this.socialPromptProvider.set(null);
        this.handleAuthSuccess(res);
      },
      error: (err) => {
        this.loading.set(false);
        this.errorMessage.set(err.error?.message || 'Social sign-in failed.');
      }
    });
  }

  closeSocialModal(): void {
    this.socialPromptProvider.set(null);
  }

  private handleAuthSuccess(res: AuthResponse): void {
    this.loading.set(false);
    if (res.user.profileCompleted) {
      this.router.navigate(['/workspace']);
    } else {
      this.router.navigate(['/onboarding']);
    }
  }
}
