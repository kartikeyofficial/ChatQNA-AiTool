# ChatQNA — Calm Document Q&A System Using RAG

A serene **Beige & Baby Pink** RAG Question & Answering application where users upload documents and ask questions grounded strictly in their uploaded files.

## Tech Stack
- **Frontend:** Angular 21 (Standalone Components, Signals, Routing, HttpClient)
- **Backend:** Spring Boot 4.1.1 with **Maven** (`backend/pom.xml`) and `application.properties`
- **Relational Database:** MySQL 8 (User auth, 6-digit OTP codes, profiles, uploaded documents, Q&A history)
- **Vector Database:** Pinecone Vector Database (Namespace-isolated per user with `documentId` metadata filter)
- **AI Embeddings & Model:** Google Gemini API (`gemini-embedding-001` at 768 dimensions + `gemini-2.5-flash`)
- **OTP Email Sender:** `rajputkartikey10@gmail.com` via Gmail SMTP (`smtp.gmail.com:587`)

## Key Features
- **Home Page (`/`):** Explains how ChatQNA works, supported file formats, and architecture in a soothing beige & baby-pink aesthetic.
- **Authentication (`/login`):**
  - **Continue with Google** (Google Identity Services ID token verification + local fallback for dev)
  - **Continue with Apple ID** (Apple JWKS JWT verification + local fallback for dev)
  - **Email + 6-Digit OTP** (Generates and verifies expiring 6-digit codes stored hashed in MySQL; sends from `rajputkartikey10@gmail.com` when `SMTP_PASSWORD` Gmail App Password is set, or shows dev preview locally)
- **Profile Onboarding (`/onboarding`):** Captures the user's **Name** and **Age** right after authentication.
- **RAG Q&A Studio (`/workspace`):**
  - Upload `.pdf`, `.docx`, `.txt`, `.md`, `.csv`, `.json`, `.html`
  - Chunk text, generate Gemini embeddings, and upsert vectors into Pinecone
  - Ask questions about any uploaded document with inline Pinecone source citations
  - Browse and manage saved Q&A history in MySQL
  - Configure Gemini & Pinecone keys via environment variables or directly in the in-app **AI & Pinecone Vector Setup** modal

## Quick Start

### 1. Start MySQL
```bash
docker compose up -d
```
Or point `MYSQL_HOST`, `MYSQL_PORT`, `MYSQL_DB`, `MYSQL_USER`, `MYSQL_PASSWORD` to an existing MySQL 8 instance.

### 2. Configure Gmail App Password for OTP (`rajputkartikey10@gmail.com`)
In `application.properties` (or `.env`), `spring.mail.username` and `app.otp.sender-email` are pre-set to `rajputkartikey10@gmail.com`. Export `SMTP_PASSWORD` with a Gmail App Password so real 6-digit OTP emails are delivered to users' inboxes.

### 3. Create a Pinecone Index
Create a Pinecone index (e.g. `rag-qna-index`) with:
- **Dimensions:** `768` (matches `app.gemini.embedding-dimension=768`)
- **Metric:** `cosine`

### 4. Run the Spring Boot Backend (Maven)
```bash
cd backend
mvn spring-boot:run
```
Backend runs on `http://localhost:8080`.

### 5. Run the Angular 21 Frontend
```bash
cd frontend
npm install
npm start
```
Frontend runs on `http://localhost:4200`.

## Running Automated Tests
- **Backend (`mvn test`):**
  ```bash
  cd backend && mvn test
  ```
- **Frontend (`npm test` / `npm run build`):**
  ```bash
  cd frontend && npm test -- --watch=false && npm run build
  ```
