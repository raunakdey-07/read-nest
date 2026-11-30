# ReadNest – hand-off for the cloud engineer

ReadNest lets students find and book seats in study libraries. Library owners list their library, and admins approve
owners and keep an eye on the money. This page covers everything you need to run it on several servers.
The overview with diagrams (architecture, ER diagrams, packages, test results) is `docs/ReadNest-Project-Handbook.pdf`.
For click-by-click Render steps, see [DEPLOY.md](DEPLOY.md). For tests, see [docs/testing/TESTING.md](docs/testing/TESTING.md).

> **Before anything else:** the GitHub Actions run (`.github/workflows/ci.yml`) must be green on the commit you
> deploy, all four jobs. `backend-cloud` is the job that runs the whole backend suite on PostgreSQL + Redis + MinIO.

---

## 1. Architecture

```
 Browser ──► student app ─┐   (3 static React builds: student / owner / admin;
         ──► owner app   ─┼──  each forwards /api/* to the backend, so cookies are first-party and there is no CORS)
         ──► admin app   ─┘
                           │
                           ▼
              Load balancer ──► readnest-api × N   (Spring Boot 3.3, Java 17, stateless, port $PORT)
                                   │   │   │   │
          PostgreSQL 16 ◄──────────┘   │   │   └──► S3 / Cloudflare R2 (private bucket: photos, payment QR, KYC files)
          owners, libraries, seats,    │   └──────► Redis (login / OTP rate limits, shared by all servers)
          bookings, payments, coupons, ▼
          refresh tokens, idempotency  MongoDB Atlas (students: profile, wallet, saved, OTP codes, notifications)
```

| Piece | Where it lives in the code | Notes |
|---|---|---|
| SQL entities | `backend/src/main/java/com/readnest/**` (JPA) | PostgreSQL on servers, SQLite on laptops/tests. Chosen by `DATABASE_URL` / `DB_URL` |
| Migrations | `backend/src/main/resources/db/migration/postgresql/V*.sql` | Flyway, run at start-up; Hibernate `ddl-auto=validate` |
| Students | MongoDB (`consumers` and friends) | Indexes created automatically at start (`auto-index-creation=true`) |
| Files | `files/BlobStore` → `LocalBlobStore` or `S3BlobStore` | `STORAGE_TYPE=s3`. The bucket stays private; the backend checks who is asking and streams the file |
| Rate limits | `common/RateLimits` → `RedisRateLimitStore` | Sliding window in a Lua script. With `REDIS_URL` empty, the limits are per server |
| Jobs | `config/ScheduledJobs` + `config/JobLock` | PostgreSQL advisory lock, so only one server runs each job at a time |
| Front-ends | `frontend/` (Vite) | `npm run build:student | build:owner | build:admin` → `frontend/dist/<role>` |

## 2. What makes a backend server stateless

Any server can take any request, and servers can be added or removed at any time:

* **Logins:** a JWT access token (15 minutes with `JWT_EXPIRY_MINUTES=15`) plus a refresh cookie `rn_refresh`
  (HttpOnly, `SameSite=Strict`, `Path=/api/auth`, 30 days). Refresh tokens are stored hashed in PostgreSQL, rotated
  on every use, and the whole login is revoked if an old token comes back (with a 10-second grace for two tabs).
  `JWT_SECRET` must be **the same on every server**.
* **No sessions** and no sticky sessions needed.
* **Files** are in the bucket, not on local disk (`STORAGE_TYPE=s3`).
* **Rate limits** are in Redis (`REDIS_URL`).
* **Double-booking protection** is in the database: a unique constraint on `(seat_id, date, part)` in `seat_holds`,
  plus `@Version` optimistic locking on bookings. It holds across servers without a distributed lock.
* **Money counters** are atomic: the wallet balance and top-up limit use a MongoDB `findAndModify`, the coupon use
  count uses an SQL `update … set used_count = used_count + 1`, and OTP attempts use `findAndModify`.
* **Double taps:** clients send `Idempotency-Key` on bookings, payments and top-ups. The first response is stored
  in `idempotency_keys` (24 hours) and replayed with `Idempotent-Replayed: true`. You get 409 while the first
  request is still running and 422 if the same key comes with a different body.
* **Jobs:** expiring unpaid online bookings (every 5 minutes) and clean-ups (hourly) run under a PostgreSQL advisory lock.
  `JOBS_ENABLED=false` switches them off on a server completely, if you want a dedicated worker.
* **Shutdown:** `server.shutdown=graceful` with a 25-second drain.

## 3. Settings (environment variables)

Required on every server unless the table says otherwise. Secrets belong in the platform's secret store, not in git.

| Variable | Example / default | What it does |
|---|---|---|
| `APP_ENV` | `prod` | `prod` turns on the real-server rules: no demo accounts, and the server refuses to start with a development KYC key |
| `PORT` | set by the platform | HTTP port (default 8080) |
| `ADMIN_PORT` | `0` | `0` = admin API on the same port (protected by admin login). Any other port serves `/api/admin/**` only there, so you can keep it private |
| `DATABASE_URL` | `postgresql://user:pass@host:5432/readnest` | PostgreSQL (Render/Heroku/Railway style). Or use `DB_URL=jdbc:postgresql://…` + `DB_USER` + `DB_PASSWORD`. **Neither set = SQLite** |
| `DB_POOL_SIZE` | `10` | Hikari pool per server. Servers × pool size must stay below the database's connection limit (or put PgBouncer in front) |
| `MONGODB_URI` | `mongodb+srv://…/readnest` | MongoDB Atlas |
| `MONGODB_DB` | `readnest` | database name |
| `REDIS_URL` | `redis://host:6379` or `rediss://…` | shared rate limits. If it is set but unreachable, the server refuses to start; if Redis drops later, requests are let through and an error is logged |
| `JWT_SECRET` | `openssl rand -base64 48` | required; signs access tokens. Same on all servers |
| `JWT_EXPIRY_MINUTES` | `15` | access-token life (the app refreshes quietly) |
| `JWT_REFRESH_DAYS` | `30` | refresh-cookie life |
| `KYC_ENCRYPTION_KEY` | `openssl rand -base64 32` | AES-256-GCM key for PAN numbers (`enc:v1:` in the database). **Back it up. There is no key rotation yet, so never change it once data exists** |
| `STORAGE_TYPE` | `s3` | `local` (pilot) or `s3` |
| `S3_BUCKET`, `S3_REGION` | `readnest-files`, `ap-south-1` / `auto` (R2) | |
| `S3_ENDPOINT` | empty (AWS) / `https://<acct>.r2.cloudflarestorage.com` | MinIO/R2; path-style is used automatically when an endpoint is set (`S3_PATH_STYLE` overrides) |
| `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY` | | leave both empty to use the default AWS credential chain (IAM role / IRSA) |
| `S3_PREFIX` | empty | optional key prefix (one bucket for several environments) |
| `S3_SSE` | `true` on AWS | server-side AES-256 (R2 always encrypts) |
| `CORS_ORIGINS` | `https://app…,https://owner…,https://admin…` | only needed if the apps call the API cross-origin (with the `/api/*` rewrite they do not) |
| `ADMIN_INVITE_CODE` | random | needed to sign up as admin. Sign-up is closed in prod while it is empty or the default |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_NAME` | | creates the first admin on an empty database. Remove the password afterwards |
| `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASSWORD`, `MAIL_FROM` | | login codes by email (without SMTP they only go to the log) |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` | `rzp_live_…` | online payment. Webhook URL: `https://<api>/api/payments/webhook`, event `payment.captured` |
| `LOG_FORMAT` | `json` | one JSON object per line with `requestId` (and `userId`). `text` is for laptops |
| `JOBS_ENABLED` | `true` | see section 2 |
| `UPLOAD_DIR`, `DATA_DIR`, `BACKUP_*` | | pilot only (SQLite + local files) |
| `JAVA_TOOL_OPTIONS` | e.g. `-XX:+UseG1GC` | extra JVM flags without rebuilding the image (the default command uses SerialGC sized for 512 MB) |

Front-end build variables (per static app): `VITE_STUDENT_URL`, `VITE_OWNER_URL`, `VITE_ADMIN_URL` (the three public
addresses, used for "switch app" links) and optionally `VITE_API_URL` (empty = same origin `/api`, which is the recommended setup).

At start-up in prod, the log prints a `PRODUCTION` block with warnings for anything missing: SMTP, Razorpay test keys,
localhost in CORS, local files with PostgreSQL, no Redis with PostgreSQL, long tokens.

## 4. Health, probes, logs

| Endpoint | Use |
|---|---|
| `GET /actuator/health/liveness` | liveness probe (the process is alive) |
| `GET /actuator/health/readiness` | readiness probe / load-balancer health check (SQL and MongoDB reachable) |
| `GET /api/health` | human check: `status`, `sql`, `postgresql` or `sqlite`, `mongodb` (no versions in prod) |

* Give the first start about **90 seconds** before the probes count: Flyway and the Spring start-up take time.
* Every response carries `X-Request-Id`. If the load balancer sends one, it is reused. It is also on every log line.
* Logs go to stdout only. Ship them with the platform's log driver (CloudWatch, Datadog, Loki, …).

## 5. Databases

**PostgreSQL**
* Tables come from Flyway (`V1__readnest_schema.sql`, `V2__refresh_tokens_and_idempotency.sql`), tested on PostgreSQL 16.
  The next change is `V3__….sql`. Never edit a migration that has already run.
* `spring.flyway.baseline-on-migrate=true` is meant for an **empty** database. Do not point it at a database that has
  other tables in it.
* Backups and point-in-time recovery come from the provider (Render, RDS, Cloud SQL). The app's own SQLite backup is
  switched off on PostgreSQL.
* At start-up the app adds a few `CREATE INDEX IF NOT EXISTS` indexes and encrypts any PAN still stored in plain text
  (`SchemaUpgrades`). Both are idempotent and safe with several servers starting together.

**MongoDB Atlas.** M0 is fine for a pilot; use M10+ for real traffic (backups, no throttling). Allow the servers'
egress IPs in Atlas → Network Access.

**Redis.** Holds only rate-limit counters with TTLs. Use `noeviction`; no persistence is needed.

**Bucket.** Private. CORS is not needed (the browser never talks to it). Turn on versioning if you want undo.
KYC images are deleted after an admin verifies them (`app.kyc.delete-id-files-after-verify=true`).

### Moving from the pilot (SQLite) to PostgreSQL

If you start fresh on the Scale setup, there is nothing to move. If a pilot already has real data, note that **no
migration tool is included**:

1. Create the PostgreSQL schema by starting the new backend once against the empty database (Flyway runs).
2. Stop it, then copy the data only (for example with `pgloader` in *data only* mode from the latest SQLite backup).
   Copy the files from the pilot's `uploads/media` and `uploads/kyc` into the bucket under `media/` and `kyc/`.
3. Reset the sequences (`select setval(...)` per table) and start the servers. Plain PAN values are encrypted automatically.
4. Rehearse this on a copy first.

## 6. Security notes

* The admin API can live on its own port (`ADMIN_PORT=8082`) that you keep off the internet. On Render it shares the
  port and relies on the admin role.
* **Client IP for rate limits:** `server.forward-headers-strategy=framework` takes the client IP from `X-Forwarded-For`.
  Make sure your edge (load balancer / CDN) **overwrites** that header instead of appending to what the client sent.
  Otherwise someone can fake IPs to get around the per-IP login limit. A WAF rule on `/api/auth/*` is a good extra layer.
* Cookies are `Secure` in prod. Serve everything over HTTPS (the platform terminates TLS).
* Security headers (`X-Frame-Options`, `nosniff`, `Referrer-Policy`) are set on the static sites in `render.yaml`.
  The API sets its own.
* Secrets to rotate if leaked: `JWT_SECRET` (rotating it logs everyone out), Razorpay keys, SMTP, S3 keys.
  Do **not** rotate `KYC_ENCRYPTION_KEY` (see section 3).
* Legal: Aadhaar/PAN handling must be checked by a lawyer under India's DPDP Act before collecting real KYC documents.

## 7. CI (`.github/workflows/ci.yml`)

| Job | What it runs |
|---|---|
| `backend` | `mvn test` with a MongoDB service: SQLite, exactly like a laptop |
| `backend-cloud` | the same tests on PostgreSQL 16 + Redis 7 + MinIO, plus the 3 tests tagged `cloud` (`-Dsurefire.excludedGroups=none`) |
| `frontend` | Vitest unit tests, `tsc` + build of the three apps, Playwright browser tests (demo mode, no backend) |
| `image` | `docker build backend` |

Deployment is not wired into CI. With Render, auto-deploy from the main branch is enough. Elsewhere, add a deploy job after these.

Run the stack locally: `docker compose up --build` (PostgreSQL, MongoDB, Redis, MinIO, backend on :8080).
`--profile two` starts a second backend on :8081 against the same data, so you can check statelessness by hand.

## 8. The external review: what was done

| Review point | Status |
|---|---|
| SQLite → PostgreSQL + Flyway, HikariCP | **Done** for servers (laptops and the default tests keep SQLite on purpose) |
| Local uploads → S3 / R2 | **Done** (`STORAGE_TYPE=s3`). Pre-signed URLs were *not* used on purpose: every file request is checked by the backend (a KYC file only for its owner and admins). Add a CDN in front of `/api/files/media/**` if photo traffic grows |
| In-memory rate limits → Redis | **Done** |
| Seat-hold TTLs in Redis / distributed locks | **Not needed**: holds are protected by a database unique constraint (works across servers), and unpaid holds expire through a locked job. Redis locks would add a second source of truth |
| Repo hygiene (target/, bin/, .db in the zip) | **Done**: `.gitignore`, plus `make-handoff-zip.ps1` for a clean zip |
| Razorpay webhooks with HMAC | **Already existed** (`/api/payments/webhook`, `payment.captured`). `refund.processed` is not handled: refunds go to the wallet, not back to the card |
| Encrypt KYC / bank data | **Done** for the PAN (AES-256-GCM). Aadhaar is stored only as its last 4 digits; bank accounts only as their last 4 digits. ID images are deleted after verification and served only to the owner and admins |
| Refresh tokens, 15-minute access tokens | **Done** (rotation + reuse detection, logout endpoint) |
| Idempotency keys on bookings and top-ups | **Done** (bookings, payment orders, wallet top-ups) |
| JSON logs with a trace id | **Done** (`LOG_FORMAT=json`, `requestId`). For distributed tracing, add the OpenTelemetry Java agent through `JAVA_TOOL_OPTIONS` |
| Liveness / readiness probes, graceful shutdown | **Done** |
| QR check-in | **Already existed** (rotating desk QR + GPS distance check) |
| Waitlist, GST invoices, push / WhatsApp, owner payouts (RazorpayX Route), PostGIS search, OAuth / 2FA | **Product roadmap**, not blockers for hosting. Nearby search filters in memory after a SQL query, which is fine for thousands of libraries; switch to PostGIS when there are many more |

## 9. Checklist for the first production deploy

1. CI green on the commit. Optionally run `docker compose up --build`, then log in and book once.
2. Create PostgreSQL, Redis, the bucket and MongoDB Atlas. Fill in the secrets from section 3, and back up `KYC_ENCRYPTION_KEY`.
3. Deploy **one** server first. Wait for the Flyway lines and `Started ReadNestApplication`, and check that
   `/actuator/health/readiness` returns 200. Then scale to N.
4. Run `cd frontend && npm run test:deploy -- --api=… --student=… --owner=… --admin=…` (13 live checks).
5. Set the Razorpay webhook and SMTP, and remove `ADMIN_PASSWORD`.
6. Set alerts for 5xx rate, readiness failures, database connections, and Redis/Mongo errors in the logs.
