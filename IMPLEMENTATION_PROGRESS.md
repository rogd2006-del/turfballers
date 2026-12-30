# Implementation progress (2026-12-30)

Branch: `feat/single-turf-management`. Earlier versions: `main` (original), `feat/player-login`.

## Completed
Backend rebuild (schema, auth, members, bookings, public booking, payments, attendance, expenses,
dashboard, reports and exports, settings, audit log), all admin and public pages, local scripts,
deployment files, README with API list.

## Tested
- `scripts\start-backend.ps1 -Test`: 17 tests, 0 failures, against MySQL 8.4.11; JAR built.
- Browser, local: public request, sign-in, approve, part payment, receipt, slot grid booking,
  overlap refusal, duplicate member refusal, attendance, expense, PDF and Excel download,
  settings save, mobile width, sign-out.
- Data still present after restarting MySQL and the backend.

## Not tested
Docker build, `start.bat`, any hosted deployment, printing a receipt on paper.

## Remaining (needs the owner)
Push/merge the branch; choose database and hosting; set production variables; set the backend
address in `frontend/js/config.js`; deploy and verify.
