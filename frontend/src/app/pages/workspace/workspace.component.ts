import { CommonModule, DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { DocumentSummary, QaResponse } from '../../core/models/api.models';
import { AuthService } from '../../core/services/auth.service';
import { RagService } from '../../core/services/rag.service';

@Component({
  selector: 'app-workspace',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, DatePipe],
  templateUrl: './workspace.component.html',
  styleUrl: './workspace.component.scss'
})
export class WorkspaceComponent implements OnInit {
  protected readonly auth = inject(AuthService);
  private readonly rag = inject(RagService);

  protected readonly user = this.auth.currentUser;
  protected readonly systemInfo = this.auth.systemInfo;

  protected documents = signal<DocumentSummary[]>([]);
  protected selectedDocId = signal<number | null>(null);
  protected history = signal<QaResponse[]>([]);
  protected activeTab = signal<'chat' | 'history'>('chat');

  protected question = signal('');
  protected uploading = signal(false);
  protected asking = signal(false);
  protected dragOver = signal(false);
  protected errorBanner = signal<string | null>(null);
  protected successBanner = signal<string | null>(null);

  // Settings Modal (Gemini & Pinecone keys)
  protected showSettings = signal(false);
  protected geminiKeyInput = signal('');
  protected pineconeKeyInput = signal('');
  protected pineconeHostInput = signal('');

  // Profile Edit Modal
  protected showProfileModal = signal(false);
  protected editName = signal('');
  protected editAge = signal<number | null>(null);
  protected savingProfile = signal(false);

  protected readonly selectedDocument = computed(() =>
    this.documents().find((d) => d.id === this.selectedDocId()) ?? null
  );

  protected readonly activeDocumentChats = computed(() => {
    const docId = this.selectedDocId();
    if (!docId) return [];
    return this.history().filter((item) => item.documentId === docId);
  });

  protected readonly keysReady = computed(() => {
    const info = this.systemInfo();
    const keys = this.auth.runtimeKeys();
    const geminiOk = !!info?.geminiConfigured || !!keys.geminiApiKey;
    const pineconeOk = !!info?.pineconeConfigured || !!keys.pineconeApiKey;
    return geminiOk && pineconeOk;
  });

  ngOnInit(): void {
    this.auth.loadSystemInfo().subscribe({ error: () => {} });
    this.auth.refreshMe().subscribe({ error: () => {} });
    this.loadDocuments();
    this.loadHistory();
  }

  loadDocuments(): void {
    this.rag.listDocuments().subscribe({
      next: (docs) => {
        this.documents.set(docs);
        if (!this.selectedDocId() && docs.length > 0) {
          const ready = docs.find((d) => d.status === 'READY') ?? docs[0];
          this.selectedDocId.set(ready.id);
        }
      },
      error: (err) => this.errorBanner.set(err.error?.message || 'Failed to load documents.')
    });
  }

  loadHistory(): void {
    this.rag.listHistory().subscribe({
      next: (items) => this.history.set(items),
      error: () => {}
    });
  }

  selectDocument(doc: DocumentSummary): void {
    this.selectedDocId.set(doc.id);
    this.activeTab.set('chat');
    this.errorBanner.set(null);
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) {
      this.uploadFile(file);
      input.value = '';
    }
  }

  onDrop(event: DragEvent): void {
    event.preventDefault();
    this.dragOver.set(false);
    const file = event.dataTransfer?.files?.[0];
    if (file) {
      this.uploadFile(file);
    }
  }

  onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.dragOver.set(true);
  }

  onDragLeave(): void {
    this.dragOver.set(false);
  }

  uploadFile(file: File): void {
    this.uploading.set(true);
    this.errorBanner.set(null);
    this.successBanner.set(null);

    this.rag.uploadDocument(file).subscribe({
      next: (res) => {
        this.uploading.set(false);
        this.documents.update((list) => [res.document, ...list]);
        this.selectedDocId.set(res.document.id);
        this.activeTab.set('chat');
        this.successBanner.set(res.message);
      },
      error: (err) => {
        this.uploading.set(false);
        this.loadDocuments();
        this.errorBanner.set(
          err.error?.message || 'Upload or vector indexing failed. Check Gemini & Pinecone settings.'
        );
      }
    });
  }

  deleteDocument(doc: DocumentSummary, event: Event): void {
    event.stopPropagation();
    this.errorBanner.set(null);
    this.rag.deleteDocument(doc.id).subscribe({
      next: () => {
        this.documents.update((list) => list.filter((d) => d.id !== doc.id));
        this.history.update((list) => list.filter((h) => h.documentId !== doc.id));
        if (this.selectedDocId() === doc.id) {
          const nextDoc = this.documents()[0] ?? null;
          this.selectedDocId.set(nextDoc ? nextDoc.id : null);
        }
      },
      error: (err) => this.errorBanner.set(err.error?.message || 'Could not delete document.')
    });
  }

  useSuggestedPrompt(prompt: string): void {
    this.question.set(prompt);
  }

  askQuestion(): void {
    const doc = this.selectedDocument();
    const q = this.question().trim();
    if (!doc) {
      this.errorBanner.set('Please upload and select a document first.');
      return;
    }
    if (!q) return;

    this.asking.set(true);
    this.errorBanner.set(null);
    this.successBanner.set(null);

    this.rag.askQuestion(doc.id, q).subscribe({
      next: (res) => {
        this.asking.set(false);
        this.question.set('');
        this.history.update((items) => [res, ...items]);
      },
      error: (err) => {
        this.asking.set(false);
        this.errorBanner.set(
          err.error?.message || 'Could not generate answer. Please check your Gemini & Pinecone keys.'
        );
      }
    });
  }

  deleteHistoryItem(id: number): void {
    this.rag.deleteHistoryItem(id).subscribe({
      next: () => this.history.update((items) => items.filter((i) => i.id !== id)),
      error: (err) => this.errorBanner.set(err.error?.message || 'Could not delete history entry.')
    });
  }

  openSettings(): void {
    const current = this.auth.runtimeKeys();
    this.geminiKeyInput.set(current.geminiApiKey);
    this.pineconeKeyInput.set(current.pineconeApiKey);
    this.pineconeHostInput.set(current.pineconeIndexHost);
    this.showSettings.set(true);
  }

  saveSettings(): void {
    this.auth.saveRuntimeKeys({
      geminiApiKey: this.geminiKeyInput(),
      pineconeApiKey: this.pineconeKeyInput(),
      pineconeIndexHost: this.pineconeHostInput()
    });
    this.showSettings.set(false);
    this.successBanner.set('AI & Pinecone settings saved for this browser.');
  }

  openProfileModal(): void {
    const u = this.user();
    this.editName.set(u?.name ?? '');
    this.editAge.set(u?.age ?? null);
    this.showProfileModal.set(true);
  }

  saveProfile(): void {
    const name = this.editName().trim();
    const age = Number(this.editAge());
    if (name.length < 2 || !Number.isInteger(age) || age < 13 || age > 120) {
      this.errorBanner.set('Please enter a valid name and age (13–120).');
      return;
    }
    this.savingProfile.set(true);
    this.auth.completeProfile(name, age).subscribe({
      next: () => {
        this.savingProfile.set(false);
        this.showProfileModal.set(false);
        this.successBanner.set('Profile updated.');
      },
      error: (err) => {
        this.savingProfile.set(false);
        this.errorBanner.set(err.error?.message || 'Could not update profile.');
      }
    });
  }

  formatSize(bytes: number): string {
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }
}
