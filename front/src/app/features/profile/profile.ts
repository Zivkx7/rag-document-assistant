import { Component, OnInit, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { AuthService } from '../../core/services/auth.service';
import { UserProfile } from '../../core/models/user.model';
import { ErrorResponse } from '../../core/models/error-response.model';

@Component({
  selector: 'app-profile',
  imports: [ReactiveFormsModule, DatePipe],
  templateUrl: './profile.html',
})
export class Profile implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly authService = inject(AuthService);

  readonly profile = signal<UserProfile | null>(null);
  readonly loadingProfile = signal(false);

  readonly passwordLoading = signal(false);
  readonly passwordError = signal<string | null>(null);
  readonly passwordSuccess = signal(false);

  readonly passwordForm = this.fb.nonNullable.group({
    currentPassword: ['', Validators.required],
    newPassword: ['', [Validators.required, Validators.minLength(8)]],
    confirmPassword: ['', Validators.required],
  });

  ngOnInit(): void {
    this.loadingProfile.set(true);
    this.authService.getProfile().subscribe({
      next: (profile) => {
        this.profile.set(profile);
        this.loadingProfile.set(false);
      },
      error: () => this.loadingProfile.set(false),
    });
  }

  submitPasswordChange(): void {
    if (this.passwordForm.invalid || this.passwordLoading()) {
      return;
    }

    const { currentPassword, newPassword, confirmPassword } = this.passwordForm.getRawValue();
    this.passwordError.set(null);
    this.passwordSuccess.set(false);

    if (newPassword !== confirmPassword) {
      this.passwordError.set('Nova lozinka i potvrda se ne poklapaju');
      return;
    }

    this.passwordLoading.set(true);
    this.authService.changePassword({ currentPassword, newPassword }).subscribe({
      next: () => {
        this.passwordLoading.set(false);
        this.passwordSuccess.set(true);
        this.passwordForm.reset();
      },
      error: (err: HttpErrorResponse) => {
        this.passwordLoading.set(false);
        const body = err.error as ErrorResponse | undefined;
        this.passwordError.set(body?.message ?? 'Promena lozinke nije uspela.');
      },
    });
  }
}
