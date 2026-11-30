# TalkCS

A university forum platform built as a thesis project.

## Tech Stack

| Layer | Technology |
|---|---|
| Backend | Java 21 · Spring Boot 4 · Spring Security 6 |
| Database | PostgreSQL 16 |
| Auth | JWT (jjwt 0.12.6) + BCrypt |
| Frontend | React 18 · TypeScript · Vite · Tailwind CSS |
| HTTP Client | Axios |

## Features

- ✅ User registration and login with JWT authentication
- ✅ Password hashing with BCrypt
- ✅ Protected routes (frontend + backend)
- ✅ Persistent auth via localStorage
- ✅ Forum categories (admin-only creation)
- ✅ Posts per category (any authenticated user)
- ✅ Nested threaded comments with replies
- 🔜 User profile page
- 🔜 Shared calendars

## Project Structure

```
TalkCS/
├── backend/          # Spring Boot API
├── frontend/         # React + Vite app
└── docs/             # Architecture & progress docs
```

## Getting Started

### Prerequisites

- Java 21
- PostgreSQL 16
- Node.js 18+

### Backend

1. Create a PostgreSQL database called `talkcs`
2. Create a `.env` file at the project root:

```
DB_USERNAME=your_db_user
DB_PASSWORD=your_db_password
JWT_SECRET=<Base64, at least 32 bytes: openssl rand -base64 64>
# Optional, for local development: also print email confirmation links in the backend log
MAIL_LOG_LINKS=true
```

New accounts must confirm their email address before they can sign in. With the Resend
test sender, emails only reach the Resend account owner's address, so for other test
accounts set `MAIL_LOG_LINKS=true` and open the link from the backend log. Keep it off in
production.

3. Run using the start script (from the project root):

```bash
./start.sh
```

Backend runs on `http://localhost:8080`

### Frontend

```bash
cd frontend
npm install
npm run dev
```

Frontend runs on `http://localhost:5173`

## Deploying to Render

The repository contains a `Dockerfile` (one image with the backend and the built frontend)
and a `render.yaml` Blueprint that creates a free web service and a free PostgreSQL database.

1. In Render, choose **New → Blueprint** and select this repository.
2. When asked, enter `RESEND_API_KEY`. The database settings, a random `JWT_SECRET`, the
   port and the public URL (`APP_BASE_URL`, taken from Render) are set automatically.
3. After the first deploy, register an account. To make it an administrator, connect to the
   database with the *External Database URL* from Render and run
   `UPDATE users SET role='ADMIN' WHERE email='you@example.com';`

### Own domain and email to any address

With Resend's test sender, emails only reach the Resend account owner. To send to anyone:

1. Add a domain you control in Resend (for example `talkcs.yourdomain.com`) and create the DNS
   records it shows (DKIM, SPF, MX on the `send` subdomain, optionally DMARC). Wait until it is verified.
2. In the service's **Environment** on Render, set `MAIL_FROM` to an address on that domain, such as
   `noreply@talkcs.yourdomain.com`.

To serve the app at that domain as well, add it under the service's **Settings > Custom Domains**,
create the CNAME record Render shows, and set `APP_BASE_URL` to `https://talkcs.yourdomain.com` so
links in emails use it. The `onrender.com` address keeps working.

Limits of the free plan: the service sleeps after 15 minutes without traffic (the first
request then takes about a minute), and the free database (1 GB) expires after 30 days.
Uploaded files (resources and avatars) are stored in the database, so they survive restarts
and redeploys like all other data. With Resend's test sender,
emails only reach the Resend account owner's address; set `MAIL_LOG_LINKS=true` in the
service's environment to find confirmation links in the Render logs.

## API Endpoints

| Method | Endpoint | Auth | Description |
|---|---|---|---|
| POST | `/api/auth/register` | Public | Register a new user |
| POST | `/api/auth/login` | Public | Login and receive JWT token |
| GET | `/api/categories` | Required | List all categories |
| POST | `/api/categories` | ADMIN only | Create a category |
| GET | `/api/categories/{id}` | Required | Get a category by ID |
| GET | `/api/posts?categoryId={id}` | Required | Get posts in a category |
| POST | `/api/posts` | Required | Create a post |
| GET | `/api/posts/{id}` | Required | Get a post by ID |
| GET | `/api/comments?postId={id}` | Required | Get comments on a post (nested) |
| POST | `/api/comments` | Required | Create a comment or reply |
