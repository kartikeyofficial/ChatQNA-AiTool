import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { AuthService } from '../services/auth.service';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const token = auth.token();
  const keys = auth.runtimeKeys();

  const headers: Record<string, string> = {};
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  if (keys.geminiApiKey) {
    headers['X-Gemini-Api-Key'] = keys.geminiApiKey;
  }
  if (keys.pineconeApiKey) {
    headers['X-Pinecone-Api-Key'] = keys.pineconeApiKey;
  }
  if (keys.pineconeIndexHost) {
    headers['X-Pinecone-Index-Host'] = keys.pineconeIndexHost;
  }

  if (Object.keys(headers).length === 0) {
    return next(req);
  }
  return next(req.clone({ setHeaders: headers }));
};
