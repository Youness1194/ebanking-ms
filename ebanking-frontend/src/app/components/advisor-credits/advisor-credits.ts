import { CommonModule } from '@angular/common';
import { Component, inject, OnInit, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule, Validators } from '@angular/forms';

import { CreditService } from '../../services/credit.service';
import { CreditRequest, CreditStats, CreditStatus } from '../../models/credit.model';

@Component({
  selector: 'app-advisor-credits',
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './advisor-credits.html',
})
export class AdvisorCredits implements OnInit {
  private creditService = inject(CreditService);

  credits = signal<CreditRequest[]>([]);
  stats = signal<CreditStats | null>(null);
  selected = signal<CreditRequest | null>(null);
  errorMessage = signal('');

  // The dashboard period filters on the day the request was submitted.
  statusFilter = new FormControl<CreditStatus | ''>('PENDING', { nonNullable: true });
  from = new FormControl('', { nonNullable: true });
  to = new FormControl('', { nonNullable: true });
  reason = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.maxLength(500)],
  });

  ngOnInit() {
    this.reload();
  }

  reload() {
    this.errorMessage.set('');

    this.creditService.getAll(this.statusFilter.value || undefined).subscribe({
      next: (data) => this.credits.set(data),
      error: () => this.errorMessage.set('Failed to load credit requests'),
    });

    this.creditService.getStats(this.from.value, this.to.value).subscribe({
      next: (data) => this.stats.set(data),
      error: () => this.errorMessage.set('Failed to load statistics'),
    });
  }

  open(credit: CreditRequest) {
    this.selected.set(credit);
    this.reason.reset('');
  }

  decide(approved: boolean) {
    const credit = this.selected();

    if (!credit) return;
    if (this.reason.invalid) {
      this.reason.markAsTouched();
      return;
    }

    this.creditService.decide(credit.reference, approved, this.reason.value).subscribe({
      next: () => {
        this.selected.set(null);
        this.reload();
      },
      error: (err) => {
        this.errorMessage.set(err.error?.detail ?? 'Failed to record the decision');
        this.selected.set(null);
        this.reload();
      },
    });
  }

  badge(status: string): string {
    return status === 'APPROVED' ? 'bg-success' : status === 'REJECTED' ? 'bg-danger' : 'bg-warning text-dark';
  }
}
