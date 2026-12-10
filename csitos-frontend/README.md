# CSITOS Frontend

Responsive React + Vite portal for CSITOS, the Computer Science and Information Technology department management system.

## Prerequisites

- Node.js 20+ and npm
- Spring Boot backend running (default port `8080`)
- PostgreSQL configured for the backend

## Install and run

```sh
cd csitos-frontend
npm install
cp .env.example .env
npm run dev
```

On Windows PowerShell use `Copy-Item .env.example .env`. Vite runs at `http://localhost:5173`, the origin allowed by the backend CORS configuration.

Set `VITE_API_BASE_URL` in `.env` to the backend origin, for example `http://localhost:8080`. Do not add `/api` to the value. The app defaults to `http://localhost:8080` if the variable is unset.

## Roles and modules

- `ADMIN`: dashboard, student and faculty profiles, subjects, faculty–subject assignments, student–semester assignments, attendance sessions and subject reports.
- `FACULTY`: dashboard, permitted student/faculty/subject reads, own attendance sessions and attendance marking.
- `STUDENT`: dashboard, subject reads, own academic/attendance information where profile identity is available from backend APIs.

Authentication follows the backend JWT login response. Registration is public and creates STUDENT user accounts only. The token is kept in browser local storage; passwords are never persisted. Backend authorization remains the security boundary.

## API integration

All requests use `src/services/api.js`, which attaches the JWT and handles unauthorized responses. Module-specific functions are in `src/services/`. Exact paths, methods, permissions, DTO fields, enums, and known gaps are documented in [API_REFERENCE.md](./API_REFERENCE.md).

The backend provides no user directory, current-user profile lookup, Student/Faculty/Admin provisioning endpoint, profile update endpoint, or aggregate dashboard endpoint. Student/Faculty IDs are distinct from the login User ID. As a result, profile-dependent self-service history and linking newly registered accounts need an ID provisioned through the existing approved backend process; the UI displays this limitation and never guesses an ID.

## Build and verification

```sh
npm run build
npm run preview
```

`npm run build` checks the production bundle. For integration verification, start the backend and frontend, then sign in with provisioned role accounts and exercise the routes available to each role. Without a running backend and database, API behavior cannot be runtime verified.
