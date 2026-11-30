# ReadNest – library seat booking (full-stack)

Real version of the ReadNest prototype APK.

| Part | Tech | Where data goes |
|---|---|---|
| Backend API | Java 17+ · Spring Boot 3.3 · Maven | – |
| Students (consumers) | Spring Data **MongoDB** | `readnest` database → `consumers` collection |
| Librarians, admins, libraries, seats, bookings | Spring Data JPA + **SQLite** (laptop, tests) / **PostgreSQL** (servers, Flyway) | `backend/data/readnest.db` / `DATABASE_URL` |
| Uploaded files | local folder / private **S3 or Cloudflare R2** bucket (`STORAGE_TYPE=s3`) | `backend/uploads` / bucket |
| Rate limits (servers) | **Redis** (`REDIS_URL`) | – |
| Frontend | React 18 + TypeScript + Vite | – |
| Maps | Leaflet + OpenStreetMap (free, no API key) | – |

## Run it (two terminals)

Prerequisites: JDK 17 or 21, Maven 3.9+, Node.js 20/22 LTS, MongoDB Community Server running on `localhost:27017`.

```bash
# Terminal 1 – backend (http://localhost:8080)
cd backend
mvn spring-boot:run

# Terminal 2 – frontend (http://localhost:5173)
cd frontend
npm install
npm run dev
```

Open http://localhost:5173 → choose **Student / Librarian / Admin** → log in or create a profile.

### Separate apps per role (own ports)

The backend listens on **8080** (students and library owners) and **8082** (admin API only:
`/api/admin/**` answers 404 on 8080, so 8082 can be kept off the internet with a firewall).
The frontend can run as one app or as three:

| Command (in `frontend`) | App | Address | Its API calls go to |
|---|---|---|---|
| `npm run dev` | all roles in one (used by the tests) | http://localhost:5173 | 8080, admin calls 8082 |
| `npm run dev:student` | students only | http://localhost:5173 | 8080 |
| `npm run dev:owner` | library owners only | http://localhost:5174 | 8080 |
| `npm run dev:admin` | admins only | http://localhost:5175 | 8082 |
| `npm run dev:apps` | student + owner + admin together | 5173 / 5174 / 5175 | as above |

Each app contains only its own screens. Logging in to the wrong app shows a link to the right one.
`ADMIN_PORT=0` puts everything back on one port. Builds: `npm run build:student` / `build:owner` /
`build:admin` (into `dist/<role>`), or `npm run build:apps` for all three.

## Deploy for real users

See **[DEPLOY.md](DEPLOY.md)**: Render (backend + the three apps) and MongoDB Atlas, step by step, in two versions:
**Scale** (`render.yaml`: several backend servers, PostgreSQL, Redis, S3/R2) or **Pilot** (`deploy/render-pilot.yaml`:
one server, SQLite on a disk). Also what changes on a real server (`APP_ENV=prod`: no demo accounts, first admin from
`ADMIN_EMAIL`/`ADMIN_PASSWORD`, secret admin invite code, KYC encryption key).

### Documentation

- Start with the [Project Handbook](docs/ReadNest-Project-Handbook.pdf): architecture, ER diagrams, install and run, test results, cloud and phone-app plans.
- [ReadNest Guide](docs/ReadNest-Guide.pdf) — using the student, owner and admin apps.
- [Architecture and Deployment](docs/ReadNest-Architecture-and-Deployment.pdf) — diagrams and deployment notes.
- [Testing](docs/testing/TESTING.md): [test map](docs/testing/TEST-MAP.csv), [test cases](docs/testing/ReadNest-Test-Cases.xlsx), [test report](docs/testing/ReadNest-Test-Report.pdf).
- [HANDOFF.md](HANDOFF.md) — architecture, every setting, probes and CI for a cloud engineer.

Everything "like production" on one computer: `docker compose up --build` (see `docker-compose.yml`).
Clean zip for the hand-off: `.\make-handoff-zip.ps1`.

### Demo accounts (created automatically on first run)

| Role | Email | Password | Stored in |
|---|---|---|---|
| Admin | admin@readnest.local | Admin@123 | SQLite |
| Librarian | owner@readnest.local | Owner@123 | SQLite |
| Student | student@readnest.local | Student@123 | MongoDB |

Sample owners `owner2/owner3/owner4@readnest.local` (password `Owner@123`) each run one sample library with coupons **EXAM20** / **FIRST10**.

Admin sign-up needs the invite code from `application.properties` (`READNEST-ADMIN-2026`).

**Set `app.seed.lat` / `app.seed.lng` in `backend/src/main/resources/application.properties` to your own city before the first run**, so the sample libraries appear near your real location. (To re-seed: stop the backend, delete `backend/data/readnest.db`, drop the `readnest` database in MongoDB Compass, start again.)

## Features

Looks like the ReadNest APK: same colours, Outfit font, line icons, illustrated libraries, dark pill dock, bottom sheets, dark mode, and a two-column desktop layout.

- **Student:** onboarding, real GPS + city picker, OpenStreetMap libraries, categories / filters / sort, Picked for you, recently viewed, photos + 360° tour, live seats per zone, day / week / month passes, coupons, peak & weekend prices, closed days, pay at desk / UPI QR / **wallet with cashback**, QR ticket with progress steps, GPS self check-in, receipt (print / share), cancellation with refund rules, reviews, saved libraries, **study timer, daily goal, streak, achievements**, notifications, help centre with tickets.
- **Library owner:** identity verification (Aadhaar / PAN / UPI QR), one library with photos and tour, **zones and bulk seat editing**, live seat layout, check-in / check-out / mark paid, **pricing (peak slot, weekends, passes, seat-type multipliers)**, **closed days**, coupons, reviews with replies, **earnings, weekly settlements, bank details**, **insights with tips**, notifications.
- **Admin:** analytics from both databases, approve / reject / suspend libraries, verify documents, **commission & cashback settings, per-library commission**, **transactions and refunds**, **fraud / risk alerts**, **library ranking with boost**, users, support queue, **CSV reports**.

## Demo mode (separate from your real data)

On the start screen, tap **"New here? Try the demo"**. The demo page lists every feature for Student, Library owner and Admin; tap a role or a feature to open it.

- The demo runs **only inside that browser tab**. All API calls are answered by `frontend/src/demo/demoApi.ts` with sample data, so nothing is sent to Spring Boot, SQLite or MongoDB.
- You can book, cancel, add wallet money, run the study timer, check students in and approve libraries; it all resets when you press **Exit** or close the tab.
- Your real login is untouched: demo uses `sessionStorage`, real login uses `localStorage`.
- The yellow bar at the top switches between Student / Owner / Admin or exits.

## Removing the old demo libraries

`app.seed.sample-libraries=false` stops demo libraries from being created, and `app.seed.remove-samples=true` deletes the old ones (owner2/3/4@readnest.local) at start-up. Look for `DEMO CLEANUP:` in the backend log.

## The look

- **Intro tour** (first launch, or "Watch the intro again"): a short loader over a misty forest with a glowing library cabin and a big % counter, then 7 slides, one per feature. Each slide has its own colour, an animated illustration, feature chips, a progress pill and Back / Next. Swipe, arrow keys or Esc work too.
- **Welcome screen**: the forest scene inside a rounded glass frame, a stacked headline, and a frosted card with Student / Owner / Admin tabs.
- **Explore**: a sky-and-clouds header (forest at dusk in dark mode) holding the search bar, and a rating chip on every library photo.
- All scenes are drawn in code (`frontend/src/utils/scenery.ts`), so there are no photos to download or license. Users who ask their device for reduced motion get a still version.

## Going live checklist

### 1. Online payments (Razorpay)
1. Sign up at dashboard.razorpay.com (free). Switch to **Test Mode** → Settings → API Keys → Generate.
2. Before starting the backend, in the same PowerShell window:
   ```powershell
   $env:RAZORPAY_KEY_ID="rzp_test_xxxxxxxx"
   $env:RAZORPAY_KEY_SECRET="your_test_secret"
   mvn spring-boot:run
   ```
3. Students now see **Pay online** (UPI, cards, net banking) and wallet top-ups go through Razorpay.
   Test mode moves no real money — use Razorpay's test UPI ID / test cards.
- The seat is held 20 minutes while paying; unpaid online bookings are released automatically.
- The server verifies Razorpay's signature before marking anything paid (`RazorpaySignature.java`).
- After deploying, add a webhook (Settings → Webhooks → `https://your-site/api/payments/webhook`, event `payment.captured`) and set `RAZORPAY_WEBHOOK_SECRET`.
- Going live = complete Razorpay KYC and swap to `rzp_live_` keys.

### 2. Email codes (OTP login + email verification)
Without SMTP settings, codes are printed in the backend terminal (look for `EMAIL (not sent ...)`).
To send real emails (Gmail example — needs a Google "App password"):
```powershell
$env:SMTP_HOST="smtp.gmail.com"; $env:SMTP_USER="you@gmail.com"; $env:SMTP_PASSWORD="your-app-password"
$env:MAIL_FROM="ReadNest <you@gmail.com>"
```
Phone SMS OTP needs a paid SMS provider (MSG91, Twilio); `OtpService` is the place to add it.

### 3. Double-booking protection
`seat_holds` table: one row per seat + day + part of day with a UNIQUE constraint, so the database itself
refuses a second booking. Bookings also use optimistic locking (`@Version`). Existing bookings are upgraded at start-up.

### 4. Self check-in = desk QR + GPS
Owner: **More → Desk check-in QR → Print poster**. Students scan it (or type the 6 characters) and share GPS.
Both must match. "New code" makes old posters useless.

### 5. Security
- **JWT secret:** set `JWT_SECRET` (make one with `openssl rand -base64 48`). The app refuses to start if it is missing or shorter than 32 bytes.
- **HTTPS:** on Render / Railway / AWS the host gives you HTTPS. To test GPS and the camera on your phone today, run a free tunnel: `cloudflared tunnel --url http://localhost:5173` and open the `https://….trycloudflare.com` address on the phone.
- Login is limited to 10 tries per 15 minutes, code requests to 20 per hour.
- Security headers (no framing, HSTS, referrer policy) are on.
- `CORS_ORIGINS` = your real website address in production.

### 6. Privacy & legal (ask a lawyer before launch)
- Owners must tick a consent box before uploading documents; the time and consent version are stored.
- Aadhaar and PAN **images are deleted after verification** (`app.kyc.delete-id-files-after-verify=true`); only the last 4 Aadhaar digits and the PAN number stay.
- A plain-language privacy notice is at `/privacy` (marked as a draft).
- Have a lawyer check: consent text, privacy notice, data retention and deletion requests under India's Digital Personal Data Protection Act, 2023, and whether you may collect Aadhaar at all for this purpose.

### Tests

592 test cases in `docs/testing/ReadNest-Test-Cases.xlsx`; 543 of them are automated (610 automated tests in all),
13 more are checked on the live site with `npm run test:deploy`.
Full guide, including running them one by one in VS Code: **`docs/testing/TESTING.md`**.

```powershell
.\run-tests.ps1                      # everything, then writes TEST-RESULTS.md to share
cd backend;  mvn test                # 362 API tests + 71 unit tests (needs MongoDB running; uses throwaway test databases)
cd frontend; npm test                # 24 Vitest unit tests
cd frontend; npx playwright install chromium; npm run test:e2e   # 150 browser tests in demo mode
```
Build without running tests: `mvn clean package -DskipTests`.

The same backend tests on PostgreSQL + Redis + S3 (plus 3 more tagged `cloud`): see TESTING.md, "Cloud check".

## One-jar build

```bash
cd frontend && npm run build
# copy everything inside frontend/dist into backend/src/main/resources/static
cd ../backend && mvn clean package -DskipTests
ADMIN_PORT=0 java -jar target/readnest-backend-1.0.0.jar   # whole app on http://localhost:8080
# (ADMIN_PORT=0: the one-jar app serves everything, admin API included, on one port.
#  Windows PowerShell: $env:ADMIN_PORT="0"; java -jar target/readnest-backend-1.0.0.jar)
```

## API quick test

Open `backend/api.http` in VS Code with the **REST Client** extension and click "Send Request".

## Project layout

```
backend/src/main/java/com/readnest/
  auth/       register, login, /api/me (decides MongoDB vs SQLite by role)
  consumer/   Consumer document + favourites       (MongoDB)
  staff/      StaffUser entity (librarian, admin)  (SQLite)
  library/    Library, Seat, nearby search, owner CRUD (SQLite)
  booking/    Booking, availability, cancel/refund, check-in (SQLite)
  admin/      admin stats, approvals, users, owner dashboard
  security/   JWT create/verify + request filter
  config/     SecurityConfig, DataSeeder, PostgreSQL switch, job locks, request ids
  auth/       (also) refresh tokens: /api/auth/refresh, /api/auth/logout
  idempotency/ Idempotency-Key on money actions (bookings, payments, top-ups)
  crypto/     AES-256-GCM for KYC fields (PAN)
  files/      file storage: local folder or S3 / R2
  common/     Role, AuthUser, errors, geo maths
frontend/src/
  api/        one file per backend area (axios)
  context/    AuthContext – who is logged in
  hooks/      useGeolocation – real device location
  components/ layout, map, seat grid, cards, small UI
  pages/      auth/ consumer/ owner/ admin/ shared/
```
