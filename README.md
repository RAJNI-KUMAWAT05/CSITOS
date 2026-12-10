# CSITOS – Smart Academic Department Management System

CSITOS is a full-stack academic department management portal built with **React + Vite** (`csitos-frontend`), **Java 21 + Spring Boot** (`csitos-backend`), and **PostgreSQL + PostGIS**.

## Repository Structure

```text
CSITOS/
  csitos-frontend/   # React 18 + Vite + Tailwind CSS SPA
  csitos-backend/    # Spring Boot 4 + Spring Security + JPA REST API
  README.md
```

## Core Features

- **Role-Based Portals:** `ADMIN`, `FACULTY`, and `STUDENT` authentication and route guards with stateless JWT.
- **Academic Administration:** Student & faculty provisioning, class sections, bulk `.csv`/`.xlsx` student import, subjects, faculty–subject assignments, semester tracking, timetable, and lab allocations.
- **Attendance Management:** Secure attendance session generation (`CSIT-*` codes with expiry), student self check-in, live roster marking, audit trail, session finalization, and CSV/Excel register export.
- **Internal Marks:** Assessment creation, marks entry with validation, publication controls, and student published-marks view.
- **Smart Assistant:** Role-scoped conversational assistant backed by live database queries (with optional `GEMINI_API_KEY` / `OPENAI_API_KEY` support).

## Local Setup

### 1. Database (PostgreSQL 16 + PostGIS 3.4)
Create a PostgreSQL database (e.g., `csitos-db`) and configure connection environment variables.

### 2. Backend (`csitos-backend`)
Copy `csitos-backend/.env.example` and set required environment variables (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS`):

```bash
cd csitos-backend
./mvnw.cmd spring-boot:run   # Windows
./mvnw spring-boot:run       # macOS/Linux
```

For production builds:
```bash
./mvnw.cmd clean package
java -jar target/csitos-backend-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

### 3. Frontend (`csitos-frontend`)
Copy `csitos-frontend/.env.example` to `.env` if targeting a non-default backend URL (`VITE_API_BASE_URL`):

```bash
cd csitos-frontend
npm install
npm run dev
```

For production builds:
```bash
npm run build
```
