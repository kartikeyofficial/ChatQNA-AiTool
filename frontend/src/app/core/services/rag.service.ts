import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../api.config';
import {
  DocumentSummary,
  QaResponse,
  UploadDocumentResponse
} from '../models/api.models';

@Injectable({ providedIn: 'root' })
export class RagService {
  private readonly http = inject(HttpClient);

  listDocuments(): Observable<DocumentSummary[]> {
    return this.http.get<DocumentSummary[]>(`${API_BASE_URL}/documents`);
  }

  uploadDocument(file: File): Observable<UploadDocumentResponse> {
    const formData = new FormData();
    formData.append('file', file);
    return this.http.post<UploadDocumentResponse>(`${API_BASE_URL}/documents/upload`, formData);
  }

  deleteDocument(id: number): Observable<{ message: string }> {
    return this.http.delete<{ message: string }>(`${API_BASE_URL}/documents/${id}`);
  }

  askQuestion(documentId: number, question: string, topK = 5): Observable<QaResponse> {
    return this.http.post<QaResponse>(`${API_BASE_URL}/qa/ask`, {
      documentId,
      question,
      topK
    });
  }

  listHistory(documentId?: number): Observable<QaResponse[]> {
    let params = new HttpParams();
    if (documentId !== undefined) {
      params = params.set('documentId', String(documentId));
    }
    return this.http.get<QaResponse[]>(`${API_BASE_URL}/qa/history`, { params });
  }

  deleteHistoryItem(id: number): Observable<{ message: string }> {
    return this.http.delete<{ message: string }>(`${API_BASE_URL}/qa/history/${id}`);
  }
}
