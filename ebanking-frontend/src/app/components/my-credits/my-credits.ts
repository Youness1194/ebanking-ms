import { CommonModule } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { CreditService } from '../../services/credit.service';
import { CreditRequest } from '../../models/credit.model';
import { NotificationService } from '../../services/notification.service';
import { AppNotification } from '../../models/notification.model';

@Component({
  selector: 'app-my-credits',
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './my-credits.html',
})
export class MyCredits implements OnInit {
  private creditService = inject(CreditService);
  private notificationService = inject(NotificationService);

  credits = signal<CreditRequest[]>([]);
  notifications = signal<AppNotification[]>([]);
  errorMessage = signal('');
  successMessage = signal('');
  submitting = signal(false);
  discordCode = signal('');

  form = new FormGroup({
    amount: new FormControl<number | null>(null, [Validators.required, Validators.min(1)]),
    durationMonths: new FormControl<number>(12, {
      nonNullable: true,
      validators: [Validators.required, Validators.min(1), Validators.max(360)],
    }),
  });

  ngOnInit() {
    this.load();
  }

  load() {
    // A failed notification call is not worth an error banner: the table below shows the same status.
    this.notificationService.getMine().subscribe({
      next: (data) => this.notifications.set(data),
    });
    this.creditService.getMine().subscribe({
      next: (data) => this.credits.set(data),
      error: () => this.errorMessage.set('Failed to load your credit requests'),
    });
  }

  submit() {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }

    this.submitting.set(true);
    this.errorMessage.set('');
    this.successMessage.set('');

    const { amount, durationMonths } = this.form.getRawValue();

    this.creditService.submit({ amount: amount!, durationMonths }).subscribe({
      next: (created) => {
        this.successMessage.set(`Request ${created.reference} submitted. An advisor will review it.`);
        this.form.reset({ amount: null, durationMonths: 12 });
        this.submitting.set(false);
        this.load();
      },
      error: (err) => {
        this.errorMessage.set(err.error?.detail ?? 'Failed to submit the request');
        this.submitting.set(false);
      },
    });
  }

  linkDiscord() {
    this.creditService.discordLinkCode().subscribe({
      next: (res) => this.discordCode.set(res.code),
      error: () => this.errorMessage.set('Could not create a Discord code'),
    });
  }

  badge(status: string): string {
    return status === 'APPROVED' ? 'bg-success' : status === 'REJECTED' ? 'bg-danger' : 'bg-warning text-dark';
  }
}
