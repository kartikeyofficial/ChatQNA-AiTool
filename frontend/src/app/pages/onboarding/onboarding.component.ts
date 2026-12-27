import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-onboarding',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './onboarding.component.html',
  styleUrl: './onboarding.component.scss'
})
export class OnboardingComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly user = this.auth.currentUser;
  protected name = signal('');
  protected age = signal<number | null>(null);
  protected saving = signal(false);
  protected errorMessage = signal<string | null>(null);

  ngOnInit(): void {
    const current = this.user();
    if (current?.name) {
      this.name.set(current.name);
    }
    if (current?.age) {
      this.age.set(current.age);
    }
  }

  saveProfile(): void {
    const trimmedName = this.name().trim();
    const numericAge = Number(this.age());

    if (trimmedName.length < 2) {
      this.errorMessage.set('Please enter your name (at least 2 characters).');
      return;
    }
    if (!Number.isInteger(numericAge) || numericAge < 13 || numericAge > 120) {
      this.errorMessage.set('Please enter a valid age between 13 and 120.');
      return;
    }

    this.saving.set(true);
    this.errorMessage.set(null);

    this.auth.completeProfile(trimmedName, numericAge).subscribe({
      next: () => {
        this.saving.set(false);
        this.router.navigate(['/workspace']);
      },
      error: (err) => {
        this.saving.set(false);
        this.errorMessage.set(err.error?.message || 'Unable to save your details.');
      }
    });
  }

  signOut(): void {
    this.auth.logout();
  }
}
