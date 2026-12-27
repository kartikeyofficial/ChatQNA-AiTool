export type AuthProvider = 'EMAIL_OTP' | 'GOOGLE' | 'APPLE';

export interface UserProfile {
  id: number;
  email: string;
  name: string | null;
  age: number | null;
  authProvider: AuthProvider;
  profileCompleted: boolean;
}

export interface AuthResponse {
  token: string;
  user: UserProfile;
}

export interface SendOtpResponse {
  message: string;
  email: string;
  expiresInMinutes: number;
  emailDelivered: boolean;
  devOtpPreview: string | null;
}

export interface DocumentSummary {
  id: number;
  fileName: string;
  contentType: string;
  fileSize: number;
  chunkCount: number;
  status: 'PROCESSING' | 'READY' | 'FAILED';
  extractedPreview: string | null;
  errorMessage: string | null;
  createdAt: string;
}

export interface UploadDocumentResponse {
  message: string;
  document: DocumentSummary;
}

export interface Citation {
  chunkIndex: number;
  score: number;
  excerpt: string;
}

export interface QaResponse {
  id: number;
  documentId: number;
  documentName: string;
  question: string;
  answer: string;
  citations: Citation[];
  modelUsed: string;
  createdAt: string;
}

export interface SystemInfo {
  appName: string;
  description: string;
  geminiConfigured: boolean;
  pineconeConfigured: boolean;
  googleOAuthConfigured: boolean;
  appleOAuthConfigured: boolean;
  smtpConfigured: boolean;
  demoOAuthEnabled: boolean;
  googleClientId: string;
  appleClientId: string;
  chatModel: string;
  embeddingModel: string;
}

export interface RuntimeKeys {
  geminiApiKey: string;
  pineconeApiKey: string;
  pineconeIndexHost: string;
}
