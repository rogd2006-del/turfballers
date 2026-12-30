# ⚽ Turf-Ballers

Management system for a single football turf: an admin portal for one administrator and a public
booking page where customers need no account.

## Features

- **Admin:** dashboard with charts, members, bookings (table and daily slot grid), partial payments,
  refunds and printable receipts, attendance, expenses, daily/weekly/monthly reports (PDF and Excel),
  turf hours and rates, activity log.
- **Public:** pick a slot, request it with a name and mobile number, check status with the reference
  and the same mobile number.
- **Rules enforced by the server:** no overlapping confirmed bookings (row lock, safe under
  concurrent requests); public requests start as PENDING; balances come only from payment records;
  payments are never edited or deleted; expenses are voided, not deleted; members are deactivated,
  not deleted.

## Stack

Java 17+ · Spring Boot 3.5 (Web, Data JPA, Security, Validation) · Flyway · MySQL 8 ·
HTML, CSS and JavaScript (no build step).

## Layout

```
backend/     src/main/java/com/turfballers/{config,security,controller,service,repository,entity,dto,exception}
             src/main/resources/db/migration/   database schema
             src/test/java/                     automated tests
frontend/    pages, css/styles.css, js/api.js, js/config.js (backend address)
scripts/     local setup and start scripts (Windows PowerShell)
```

## Run locally (Windows)

Needs a JDK (17 or newer), Maven and MySQL 8 (installed, or the ZIP unpacked anywhere).

One-time setup. It creates a private database folder, the databases, and `.env.local` with random
passwords:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\setup-local.ps1 -MySqlHome "C:\path\to\mysql-8.4"
```

Then double-click `start.bat`, or run these in three separate terminals:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\start-mysql.ps1
```

```powershell
powershell -ExecutionPolicy Bypass -File scripts\start-backend.ps1
```

```powershell
powershell -ExecutionPolicy Bypass -File serve.ps1 -Port 3000
```

Open <http://localhost:3000/login.html> (admin) or <http://localhost:3000/book.html> (public).

**Admin sign-in:** `ADMIN_EMAIL` and `ADMIN_PASSWORD` in `.env.local`. The account is created on the
first start only; change the password afterwards under Settings.

**Using your own MySQL server instead:** create a database and user, copy `.env.example` to
`.env.local`, fill it in, and skip the first two commands.

## Test

With MySQL running:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\start-backend.ps1 -Test
```

This wipes and rebuilds the `turfballers_test` database, runs the tests and builds
`backend/target/turfballers-backend-2.0.0.jar`.

## Configuration

See `.env.example`. Secrets come from the environment; none are stored in the repository.

## API

Send `Authorization: Bearer <token>` on everything except `/api/public/**` and login. Errors are
`{"status": 409, "message": "..."}`; validation errors add `details` per field. Lists return
`{content, page, totalPages, totalElements}`.

| Method | Path | Notes |
|---|---|---|
| POST | `/api/auth/login` | `{email, password}` → `{token, admin}` |
| GET | `/api/auth/me` | |
| POST | `/api/auth/logout` | revokes all issued tokens |
| POST | `/api/auth/change-password` | `{currentPassword, newPassword}` |
| GET | `/api/public/info` | turf name, booking window |
| GET | `/api/public/availability?date=` | slots with price and availability |
| POST | `/api/public/bookings` | `{name, phone, email?, date, startTime}` |
| POST | `/api/public/bookings/status` | `{reference, phone}` |
| GET, POST | `/api/members` | `search, status, page, size` |
| GET, PUT, DELETE | `/api/members/{id}` | GET includes history; DELETE deactivates |
| GET, POST | `/api/bookings` | `search, status, from, to, page, size` |
| GET, PUT | `/api/bookings/{id}` | |
| PUT | `/api/bookings/{id}/status` | `{status}` |
| GET, POST | `/api/payments` | POST `{bookingId, type?, amount, method, paidOn?, referenceNumber?, notes?}` |
| GET | `/api/payments/booking/{bookingId}` | |
| GET | `/api/payments/{id}/receipt` | |
| GET, POST | `/api/attendance` | `from, to` |
| PUT | `/api/attendance/{id}` | correction |
| GET, POST | `/api/expenses` | `search, category, from, to, includeVoided` |
| PUT, DELETE | `/api/expenses/{id}` | DELETE voids, optional `{reason}` |
| GET, PUT | `/api/settings` | hours, slot length, rates |
| GET | `/api/activity` | last 100 audit entries |
| GET | `/api/dashboard/stats` | |
| GET | `/api/reports/{daily\|weekly\|monthly}` | `date`, `format=json\|pdf\|xlsx` |

Booking status: `PENDING → CONFIRMED | REJECTED | CANCELLED`, `CONFIRMED → COMPLETED | CANCELLED`.

## Deploy

Not yet deployed or verified; these are the steps.

1. **Database:** create a MySQL 8 database at a provider with a free or low-cost plan (for example
   Aiven or Railway; check current pricing). Use a TLS JDBC URL:
   `jdbc:mysql://HOST:PORT/DB?sslMode=REQUIRED`.
2. **Backend:** deploy `backend/` with its Dockerfile (Render can use `render.yaml`). Set the
   variables from `.env.example`. Use a new, empty database: this version's schema is not compatible
   with the previous one. Back up the old database first if it holds anything you need.
3. **Frontend:** put the backend's HTTPS address in `frontend/js/config.js`, then deploy the
   `frontend/` folder (Vercel uses `vercel.json`).
4. Set `APP_CORS_ORIGINS` to the site's exact address, sign in, and change the admin password.
5. Keep regular database backups.

## Known limitations

- One turf and one admin, by design. No online payment gateway.
- No email or SMS; customers check status on the booking page.
- A public request is not proof that the caller owns the mobile number (no OTP). It stays pending
  until the admin approves it.
- Rate limits are held in memory, so they reset on restart and assume one backend instance.
- No self-service password reset. If the only password is lost, delete the row in `admin_users`
  and restart with `ADMIN_EMAIL` and `ADMIN_PASSWORD` set.
- Dashboard totals are calculated from all rows on each request; fine for one turf for years, but
  not designed for very large data.
- Charts load Chart.js from a CDN.
