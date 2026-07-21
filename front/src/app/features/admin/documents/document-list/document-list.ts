import { Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { DocumentService } from '../../../../core/services/document.service';
import { DocumentResponse } from '../../../../core/models/document.model';
import { ErrorResponse } from '../../../../core/models/error-response.model';

const ACTIVE_STATUSES = new Set(['UPLOADED', 'PROCESSING']);
const POLL_INTERVAL_MS = 3000;

@Component({
  selector: 'app-document-list',
  imports: [],
  templateUrl: './document-list.html',
  styleUrl: './document-list.css',
})
export class DocumentList implements OnInit, OnDestroy {
  private readonly documentService = inject(DocumentService);
  private pollHandle?: ReturnType<typeof setInterval>;

  readonly documents = signal<DocumentResponse[]>([]);
  readonly loading = signal(false);
  readonly uploading = signal(false);
  readonly errorMessage = signal<string | null>(null);

  ngOnInit(): void {
    this.refresh();
    this.pollHandle = setInterval(() => {
      if (this.documents().some((doc) => ACTIVE_STATUSES.has(doc.status))) {
        this.refresh();
      }
    }, POLL_INTERVAL_MS);
  }

  ngOnDestroy(): void {
    if (this.pollHandle) {
      clearInterval(this.pollHandle);
    }
  }

  refresh(): void {
    this.loading.set(true);
    this.documentService.list().subscribe({
      next: (docs) => {
        this.documents.set(docs);
        this.loading.set(false);
      },
      error: () => this.loading.set(false),
    });
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) {
      return;
    }

    this.uploading.set(true);
    this.errorMessage.set(null);

    this.documentService.upload(file).subscribe({
      next: () => {
        this.uploading.set(false);
        input.value = '';
        this.refresh();
      },
      error: (err: HttpErrorResponse) => {
        this.uploading.set(false);
        input.value = '';
        const body = err.error as ErrorResponse | undefined;
        this.errorMessage.set(body?.message ?? 'Upload nije uspeo.');
      },
    });
  }

  deleteDocument(id: number): void {
    if (!confirm('Da li sigurno zelis da obrises ovaj dokument?')) {
      return;
    }
    this.documentService.delete(id).subscribe({
      next: () => this.refresh(),
    });
  }

  statusLabel(status: DocumentResponse['status']): string {
    switch (status) {
      case 'UPLOADED':
        return 'Uploadovan';
      case 'PROCESSING':
        return 'Obrada u toku';
      case 'INDEXED':
        return 'Indeksiran';
      case 'FAILED':
        return 'Neuspesno';
    }
  }

  formatSize(bytes: number): string {
    return `${(bytes / 1024).toFixed(1)} KB`;
  }

  statusBadgeClasses(status: DocumentResponse['status']): string {
    const base = 'rounded-full px-2 py-1 text-xs font-medium';
    if (status === 'INDEXED') {
      return `${base} bg-emerald-100 text-emerald-700 dark:bg-emerald-500/10 dark:text-emerald-400`;
    }
    if (status === 'FAILED') {
      return `${base} bg-red-100 text-red-700 dark:bg-red-500/10 dark:text-red-400`;
    }
    return `${base} bg-amber-100 text-amber-700 dark:bg-amber-500/10 dark:text-amber-400`;
  }
}
