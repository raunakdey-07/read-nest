# Deploying ReadNest for real users (Render + MongoDB Atlas)

There are two Render Blueprints. Pick one before you start:

| | **Scale** – `render.yaml` (default) | **Pilot** – `deploy/render-pilot.yaml` |
|---|---|---|
| Backend servers | 2 (add more any time) | 1 |
| SQL database | Render PostgreSQL (Flyway migrations) | SQLite file on a Render disk |
| Uploaded files | private S3 / Cloudflare R2 bucket | the same disk |
| Rate limits | Render Key Value (Redis), shared | in the server's memory |
| Deploys | no pause (rolling) | about a minute of pause |
| Good for | many cities, a cloud engineer looking after it | one city, a few thousand users |

A cloud engineer taking over should read **[HANDOFF.md](HANDOFF.md)** first. The steps below work for both;
lines marked **(Scale)** or **(Pilot)** apply to only one.

The parts on the internet:

| Part | Where | Address (default) |
|---|---|---|
| Backend (Spring Boot) | Render web service `readnest-api` | https://readnest-api.onrender.com |
| SQL database **(Scale)** | Render PostgreSQL `readnest-db` + Key Value `readnest-kv` | (internal) |
| Uploaded files **(Scale)** | a private Cloudflare R2 or AWS S3 bucket | (internal) |
| Student app | Render static site `readnest-student` | https://readnest-student.onrender.com |
| Library-owner app | Render static site `readnest-owner` | https://readnest-owner.onrender.com |
| Admin app | Render static site `readnest-admin` | https://readnest-admin.onrender.com |
| Students' data (MongoDB) | MongoDB Atlas, free M0 cluster | (connection string) |

Everything on Render is described in the Blueprint file, so Render creates all parts in one go.
You need: a GitHub account, a Render account, a MongoDB Atlas account, about 45 minutes.

**Cost:** the three apps and MongoDB Atlas M0 are free. **(Pilot)** the backend needs Render's smallest *paid*
instance, because only paid services can have a disk. **(Scale)** two backend instances, a paid PostgreSQL
(for backups and point-in-time recovery), a Key Value instance and the bucket (R2 has a free tier); for real
traffic also move MongoDB Atlas to a paid cluster (M10+). Check current prices on each pricing page before you start.

---

## Step 1 – Run all tests once

In VS Code: **Terminal → Run Task → ReadNest: run ALL tests + PDF report**. Deploy only when it says
0 failed.

## Step 2 – MongoDB Atlas (students' data)

1. Go to https://www.mongodb.com/cloud/atlas/register and sign up.
2. **Create a cluster → M0 (Free)**. Provider **AWS**, region **Mumbai (ap-south-1)**. Name: `readnest`.
3. **Database Access → Add New Database User**: choose a username, click **Autogenerate Secure Password**,
   copy the password somewhere safe. Role: **Read and write to any database**.
4. **Network Access → Add IP Address → Allow access from anywhere** (`0.0.0.0/0`).
   (Render's servers do not have one fixed address on the small plan. The long random password protects the database.)
5. **Database → Connect → Drivers**. Copy the connection string Atlas gives you. It contains your username,
   password and cluster address, so treat the whole line as a secret. Atlas includes the driver options you need.
6. Add the database name **`readnest`** to that connection string, then set it as **MONGODB_URI** in your
   deployment platform's secret store (on Render, the service's Environment tab). Do not put it in git, in a
   tracked `.env` file, or in chat and logs. For local runs, export it in the terminal before starting the backend.

> The free M0 cluster has no automatic backups. When you have real students, move to a paid Atlas tier
> with backups, or export regularly (Atlas → Collections → Export).

## Step 2b – File storage bucket (Scale only)

Cloudflare R2 (cheap, no fees for downloads) or AWS S3. Example with R2:

1. Cloudflare dashboard → **R2 → Create bucket** → name `readnest-files`, location **Asia-Pacific**. Leave public access **off**.
2. **R2 → Manage API tokens → Create API token**, permission **Object Read & Write**, only this bucket.
   Copy the **Access Key ID**, the **Secret Access Key** and the **endpoint** (`https://<account-id>.r2.cloudflarestorage.com`).
3. You will type them in Step 4 as `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY`, `S3_ENDPOINT`, with `S3_BUCKET=readnest-files`
   and `S3_REGION=auto`. (AWS S3: leave `S3_ENDPOINT` empty, `S3_REGION=ap-south-1`, and add `S3_SSE=true`.)

The backend serves every file itself after checking who is asking (KYC files only to that owner and admins),
so the bucket never needs to be public.

Also make the **KYC encryption key** now and keep a copy in a password manager. It encrypts PAN numbers; if it is lost,
those numbers cannot be read again:

```bash
openssl rand -base64 32
```

## Step 3 – Put the project on GitHub (private)

1. In VS Code open the project folder, click **Source Control** (left bar) → **Publish to GitHub** →
   choose **Publish to GitHub private repository**.
2. Check the list of files it offers. It must **not** contain `backend/data/`, `backend/uploads/`,
   `*.db`, `node_modules` or `test-report` (the `.gitignore` already leaves them out).
   Your laptop's database has the demo accounts in it: it must never go to the server.

## Step 4 – Render (backend + three apps)

1. Go to https://render.com, sign up with GitHub.
2. **New → Blueprint**. Pick your ReadNest repository. **(Scale)** keep the Blueprint path `render.yaml`.
   **(Pilot)** set the Blueprint path to `deploy/render-pilot.yaml`. Render shows the services it will create.
3. It asks for the secret settings (the ones marked `sync: false`):

   | Setting | What to type |
   |---|---|
   | `MONGODB_URI` | the line from Step 2.6 |
   | `KYC_ENCRYPTION_KEY` | the key from Step 2b (Pilot: make one the same way) |
   | `S3_BUCKET`, `S3_REGION`, `S3_ENDPOINT`, `S3_ACCESS_KEY_ID`, `S3_SECRET_ACCESS_KEY` | **(Scale)** from Step 2b |
   | `ADMIN_EMAIL` | your own email address: the first admin account |
   | `ADMIN_PASSWORD` | 12+ characters with letters and numbers (not a demo password) |
   | `SMTP_HOST`, `SMTP_USER`, `SMTP_PASSWORD`, `MAIL_FROM` | your email service (Step 5). You can fill these later |
   | `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` | leave empty for now (Step 6) |

4. Click **Apply**. The first build takes about 10 minutes (Maven downloads everything once).
5. Open **readnest-api → Logs**. Wait for `Started ReadNestApplication` and
   `Created the first admin account …`. Then open https://readnest-api.onrender.com/api/health. It must show
   `"status":"UP"` with `sql` and `mongodb` both `UP` (and `postgresql` **(Scale)** or `sqlite` **(Pilot)**).
6. **Check the addresses.** In the Render dashboard, look at the address of each service. If any of them is
   not exactly the one in the table at the top (Render adds letters when a name is taken), edit
   `render.yaml` at every line marked `<-- ADDRESS` and in `CORS_ORIGINS`, commit, push, and in Render click
   **Blueprint → Sync**.
7. **Remove `ADMIN_PASSWORD`** from readnest-api → Environment once the admin exists (it is only used once).

## Step 5 – Email for login codes (needed for real users)

Without email, login codes are only written in the server log. Any SMTP service works, for example:

* **Brevo** (free tier): Settings → SMTP & API → SMTP key.
  `SMTP_HOST=smtp-relay.brevo.com`, `SMTP_PORT=587`, `SMTP_USER`=the login shown there, `SMTP_PASSWORD`=the SMTP key.
* **Gmail** (for testing only): turn on 2-step verification, create an **App password**.
  `SMTP_HOST=smtp.gmail.com`, `SMTP_USER`=your Gmail address, `SMTP_PASSWORD`=the app password.

Set `MAIL_FROM`, e.g. `ReadNest <no-reply@yourdomain.in>`. Save → the backend restarts.

## Step 6 – Razorpay (online payments, optional)

1. Test first: Razorpay dashboard → **Test Mode** → API Keys. Put `rzp_test_…` keys in `RAZORPAY_KEY_ID`
   and `RAZORPAY_KEY_SECRET`. No real money moves.
2. **Webhooks → Add**: URL `https://readnest-api.onrender.com/api/payments/webhook`, event
   `payment.captured`, set a secret and put the same secret in `RAZORPAY_WEBHOOK_SECRET`.
3. Real money: Razorpay must first approve your business (their KYC). Then switch to **Live Mode**,
   create `rzp_live_…` keys and a live webhook, and replace the three values.

## Step 7 – Try it as real users

1. **Admin app** → log in with `ADMIN_EMAIL` / `ADMIN_PASSWORD`. Settings → check commission and cashback.
2. **Owner app** → create an owner account → KYC → add a library → seats → submit.
3. **Admin app** → Approvals → verify KYC and approve the library.
4. **Student app** → create a student account (with your real email: the login code must arrive) →
   find the library → book → ticket → owner app → check in.

## Step 8 – Check the live site automatically

In VS Code: **Terminal → Run Task → ReadNest: check the deployed site + PDF report**, or in `frontend`:

```powershell
npm run test:deploy
# different addresses:  npm run test:deploy -- --api=https://... --student=https://... --owner=https://... --admin=https://...
```

It runs 21 read-only checks (health, production mode, each app, page refresh, `/api` forwarding, security headers,
https, no demo logins, admin sign-up closed, CORS) and adds a **Deployed site** part to the test-report PDF.
The rest of the after-deploy checks (TC-DPL-014 … 024 in the sheet) are done by hand.

## Admin sign-up

Admin sign-up needs the invite code. On the server it is the random `ADMIN_INVITE_CODE` that Render
generated (readnest-api → Environment). Give it only to people who should be admins.
If `ADMIN_INVITE_CODE` is ever empty or `READNEST-ADMIN-2026`, admin sign-up is closed.

## Your own domain (later)

Buy a domain (e.g. readnest.in). In Render, each static site → **Settings → Custom Domains**:
`app.readnest.in` (student), `owner.readnest.in`, `admin.readnest.in`. Add the DNS records Render shows.
Then update `VITE_*_URL` and `CORS_ORIGINS` to the new addresses and sync. HTTPS certificates are automatic.

## Backups and restore

* **(Scale) PostgreSQL**: Render makes the backups (daily, plus point-in-time recovery on paid plans).
  Restore from **readnest-db → Recovery**. Uploaded files are in the bucket (turn on R2/S3 versioning if you want undo).
* **(Pilot) SQLite** – see below.
* **(Pilot) SQLite** (owners, libraries, seats, bookings, payments): the backend saves a full copy at every start
  and every night at 03:00 India time in `/var/data/db/backups` on the Render disk (newest 14 kept).
  Render also snapshots the disk daily.
  To restore: readnest-api → **Shell** → `cp /var/data/db/backups/<file>.db /var/data/db/readnest.db` →
  **Manual Deploy → Restart service**.
* **MongoDB** (students): see the note in Step 2.

## What is different from your laptop

| | Laptop (`APP_ENV=dev`) | Server (`APP_ENV=prod`) |
|---|---|---|
| Demo accounts (`admin@readnest.local` …) | created | never created; the server refuses to start if one exists with its demo password |
| First admin | demo admin | from `ADMIN_EMAIL` / `ADMIN_PASSWORD` |
| Admin sign-up | invite code `READNEST-ADMIN-2026` | secret `ADMIN_INVITE_CODE`, closed if default |
| JWT secret | development default | must be set (Render generates it); the server refuses to start otherwise |
| Admin API | own port 8082 | one port; protected by admin login |
| Backups | off | Pilot: at start + nightly; Scale: by Render PostgreSQL |
| SQL database | SQLite file | Pilot: SQLite on the disk; Scale: PostgreSQL |
| Login token | 24 hours | 15 minutes, renewed quietly with the refresh cookie (30 days) |
| "Try the demo account" button on login | shown | hidden |
| Health check details | full | UP / DOWN only |

## Limits

* **(Pilot) One backend server.** SQLite and the uploaded photos live on one disk, so the backend cannot be
  copied to several servers, and each deploy has a short pause (about a minute). Fine for one city and a
  few thousand users. To grow, switch to the Scale Blueprint (move the data first: see HANDOFF.md, "Moving from the pilot").
* **(Pilot) Database changes** at start-up are made automatically by Hibernate (`ddl-auto=update`): it adds tables
  and columns but never deletes data. A backup is taken before every start.
* **(Scale) Database changes** are Flyway migrations in `backend/src/main/resources/db/migration/postgresql`
  (`V3__...sql` for the next one); Hibernate only checks that the tables match and refuses to start if they don't.
* **Legal:** publish a privacy policy and terms, and have a lawyer check the Aadhaar/PAN handling under
  India's DPDP Act before collecting real KYC documents.
