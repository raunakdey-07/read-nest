# Testing ReadNest

ReadNest has **592 test cases** (the sheet `ReadNest-Test-Cases.xlsx` in this folder).
**610 automated tests cover 543 of them** and you can run them all in VS Code. After you deploy, `npm run test:deploy`
checks 13 more cases on the live site. The other 36 (11 of them on the live site) (real phones and
browsers, camera, real Razorpay, real email, Lighthouse) are checked by hand using the steps in the sheet.

> **592 is the number of test cases (rows in the sheet), not the number of tests.** One test case can have several
> automated tests (for example a backend check and a browser check), and a few tests check two cases at once.

Every automated test is named after its test case, for example `TC-BKG-005 · Book 1 day, pay at the library`,
so a result always points to a row in the sheet. `TEST-MAP.csv` lists, for each test case, which test covers it.

> **Your real data is safe.** Backend tests start their own copy of the app with a brand-new SQLite file
> in your temp folder and a throwaway MongoDB database (`readnest_test_xxxx`) that is dropped at the end.
> Browser tests use demo mode, which never talks to the backend. Razorpay and email are switched off in tests.

## The three kinds of tests

| Kind | Where | Count | Needs | Run all |
|---|---|---|---|---|
| Backend API tests | `backend/src/test/java/com/readnest/api` | 362 | Java 17, Maven, **MongoDB running** | `cd backend` then `mvn test` |
| Backend unit tests | `backend/src/test/java/com/readnest/{booking,auth,config,...}` | 74 (3 of them only in the cloud check) | Java 17, Maven | (part of `mvn test`) |
| Frontend unit tests | `frontend/src/**/*.test.ts` | 24 | Node | `cd frontend` then `npm test` |
| Browser tests (E2E) | `frontend/e2e/*.spec.ts` | 150 | Node + Chromium for tests | `cd frontend` then `npm run test:e2e` |

The backend API test classes, in the order they appear:

| Class | Covers |
|---|---|
| `A1_RegistrationTest` | REG: sign-up rules, invite code, duplicates, password/name limits |
| `A2_LoginTest` | LOG, SES: login, wrong role, blocked account, 10-tries limit, page access |
| `A3_EmailCodeTest` | OTP, VER: email codes, wrong/expired codes, resend timer, 5 per hour, email verification |
| `A4_ProfileTest` | PRO: view and edit profile |
| `B1_ExploreTest` | EXP, LIB, SAV: nearby, search, radius, library page, offers, closures, saved |
| `B2_BookingTest` | BKG, TKT: passes, prices (full day, multiplier, peak, weekend), date rules, clashes |
| `B3_CouponTest` | CPN: valid, wrong, expired, switched off, minimum, cap, use count |
| `B4_PaymentTest` | PAY, RZP: desk, UPI QR, wallet, cashback, online off, fake payments, webhook |
| `B5_WalletCancelTest` | WAL, CAN: top-up limits, refunds 100% / 50% / 0%, started passes |
| `B6_CheckInReviewTest` | CHK, REV: desk QR + GPS, too far, too early, wrong codes, rotation, reviews |
| `B7_StudyNotifySupportTest` | STD, NOT, HLP, ASP: study sessions and goals, notifications, tickets |
| `C1_OwnerSetupTest` | KYC, OLB, MED: identity documents, library form rules, photos and 360 images |
| `C2_SeatsPricingOffersTest` | SEA, PRC, CLS, OFR: seats, pricing, closed days, coupons |
| `C3_OwnerDeskMoneyTest` | OBK, DQR, ERN, INS, ORV, OHM: desk check-in, desk QR, earnings, bank, insights, replies |
| `D1_AdminTest` | ADH, APR, USR, MNY, RSK, RNK, RPT: approvals, users, money, risk alerts, reports |
| `E1_SecurityDataTest` | SEC, DB, CON, DEP: roles, tokens, injection, CORS, headers, database rules, 20 students at once |
| `F1_MoreCoverageTest` | Extra cases: logout tokens, code expiry index, full-day / slot / weekend prices, closures with bookings, notifications, risk alerts, unpaid online bookings expiring, focus badges, database locking and repair, races, speed, 50 bookings at once |
| `G1_ProductionModeTest` | PRD: the backend started as a real server (APP_ENV=prod): no demo logins, first admin, admin sign-up closed |
| `H1_ScaleSafetyTest` | TOK, IDM, SCL: refresh tokens, do-it-once keys on money actions, encrypted PAN, exact coupon count and wallet limit under parallel requests, health probes, request id |

Backend unit tests (no MongoDB needed): `BookingRulesTest`, `OtpCodesTest`, `CheckinCodesTest`, `KycRulesTest`, `RateLimiterTest`,
`PaymentServiceTest`, `RazorpaySignatureTest`, `JwtServiceTest` (production secret checks), `WalletControllerTest`
(top-up goes through Razorpay when keys are set), `SampleDataCleanerTest` (removing demo libraries).

Browser test files: `01-welcome-intro`, `02-auth-ui`, `03-student`, `04-owner-admin`, `05-demo-and-layout`, and `06-more`
(swipes, location, filters, map, share/copy, ticket buttons, demo check-in, timer, owner screens, dark mode, slow network,
server errors, desktop and tablet widths).
`07-role-apps` checks the separate student / owner / admin apps (ports 5174, 5175 and 5176 during the tests;
Playwright starts them itself).

Scale-ready unit tests: `PostgresSupportTest` + `PostgresSchemaTest` (PostgreSQL settings, migrations match the entities),
`FieldCryptoTest` (PAN encryption), `LocalBlobStoreTest`, `RedisRateLimitStoreTest`, `S3BlobStoreCloudTest`, `JobLockTest`.
New frontend unit test: `idempotency.test.ts`.

New backend unit tests: `AdminPortFilterTest` (admin API only on its own port), `ProductionChecksTest`
(real-server safety rules), `DatabaseBackupTest` (nightly SQLite copies). New frontend unit test: `appRole.test.ts`.

## Cloud check (PostgreSQL + Redis + S3)

A normal `mvn test` uses SQLite and keeps working exactly as before. The **same** tests can also run against the
cloud services the real servers use. GitHub does this on every push (`.github/workflows/ci.yml`, job `backend-cloud`).
On your computer, with Docker Desktop:

```powershell
docker compose up -d postgres mongo redis minio minio-init
cd backend
$env:TEST_DB_URL="jdbc:postgresql://localhost:5432/readnest"; $env:TEST_DB_USER="readnest"; $env:TEST_DB_PASSWORD="readnest"
$env:TEST_REDIS_URL="redis://localhost:6379"
$env:TEST_S3_ENDPOINT="http://localhost:9000"; $env:TEST_S3_BUCKET="readnest-test"
mvn test "-Dsurefire.excludedGroups=none"
```

`-Dsurefire.excludedGroups=none` also runs the 3 tests tagged `cloud` (Redis and S3 directly). Each run uses its own
PostgreSQL schema (`rn_test_...`) and S3 prefix and removes the schema afterwards. Close the PowerShell window to forget the variables.

## One-time setup in VS Code

1. Install the VS Code extensions **Extension Pack for Java** (Microsoft) and **Playwright Test for VSCode** (Microsoft).
2. Open the **ReadNest-fullstack-week** folder in VS Code (File → Open Folder).
3. Make sure MongoDB is running (the same as when you run the app).
4. In a terminal:
   ```powershell
   cd frontend
   npm install
   npx playwright install chromium
   ```
5. Wait until the Java extension finishes "Importing Maven project" (bottom-right). The first time it downloads the test libraries.

## Run tests one by one in VS Code

**Backend (JUnit):** click the **flask icon (Testing)** in the left bar. Open `readnest-backend` → `com.readnest.api`.
You see every class (A1 … E1) and inside it every test by its name (`TC-LOG-004 · Wrong password`).
Click ▶ next to one test, a class, or the whole list. A green tick = passed, a red cross = failed;
click a failed test to see the message ("Expected HTTP 400 but got 500: …").
You can also open a test file and click ▶ in the margin next to `@Test`.

The first test in a run takes 15–30 seconds (it starts the app). The rest of that run is fast.

**Browser tests (Playwright):** in the same Testing panel, open the Playwright section (or `frontend/e2e`).
Click ▶ next to any test. Tick **Show browser** at the bottom of the panel to watch it click through the app.
Or from a terminal:
```powershell
cd frontend
npx playwright test --ui              # a window where you pick and replay tests one by one
npx playwright test -g "TC-BKG-005"   # one test by its ID
npm run test:e2e:report               # the last run's report with screenshots of failures
```

**Frontend unit tests (Vitest):** `cd frontend` then `npm test`.

## Run everything and share the results

From the project folder in PowerShell:
```powershell
.\run-tests.ps1               # all tests (about 5-8 minutes)
.\run-tests.ps1 -Backend      # backend only
.\run-tests.ps1 -Frontend     # frontend unit + browser only
.\run-tests.ps1 -Only TC-CHK  # only tests whose name contains TC-CHK
```
If Windows says scripts are disabled, run once: `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`.

The script writes **`TEST-RESULTS.md`** in the project folder: totals per suite, then every failed and
skipped test with the reason, then the full list. Share that file (or paste its text) to get help with failures.

When you run tests one by one in VS Code instead, copy the test name and the red message from the Test Results panel.

## The test report (PDF)

After running any tests from the terminal, make the report:
```powershell
cd frontend
npm run test:report
```
It reads the latest results of each suite and saves, in the project folder, **`test-report\ReadNest-Test-Report.pdf`**
(passed / failed / skipped for backend and frontend, per class, failed tests with reasons, full list), the same as
`ReadNest-Test-Report.html`, and `TEST-RESULTS.md`. Every PDF is also copied to `test-report\history\` with the date and time.
`.\run-tests.ps1` makes the report automatically at the end. Tests run from the VS Code Testing panel do not write
result files, so run them from the terminal (`mvn test`, `npm test`, `npx playwright test`) when you want them in the report.

## Marking results in the sheet

Open the sheet and set **Status** (Not run / Pass / Fail / Blocked / Skipped) for each row you tested.
The **Automated test** column says which test covers a row; rows with nothing there are tested by hand.
Write what happened in **Actual result**. For a failure, add a row to the **Bug Log** tab and put its ID in **Bug ID**.
The **Summary** tab counts everything for you.

## Tests that depend on the time of day

A few backend tests need a time slot that is open right now (check-in, same-day cancel refunds).
Between 22:00 and 05:00, or when no slot fits, they are **skipped** (not failed) with a message such as
"Skipped: no time slot is open right now". Run them again during the day.

| Test | Runs when |
|---|---|
| TC-CHK-001 … 013 (self check-in), TC-OBK-003/005/007/008/009, TC-REV-*, TC-ORV-*, TC-OHM-003 | 05:00–22:00 |
| TC-CAN-002 (50% refund) | a slot starts 2–6 hours from now |
| TC-CAN-003, TC-CAN-005, TC-CAN-008 | 06:00–22:00 |
| TC-BKG-016 (slot already over) | after 12:00 |
| TC-CHK-005 (too early, same day) | before 15:00 |

## When something goes wrong

| You see | Do this |
|---|---|
| All API tests **skipped**: "MongoDB is not running" | Start MongoDB, run again |
| `Failed to load ApplicationContext` | Scroll up to the first "Caused by" line. Usually MongoDB, or another app on the same port. |
| Browser tests: `browserType.launch: Executable doesn't exist` | `cd frontend` then `npx playwright install chromium` |
| Browser tests time out at the start | Port 5173 busy with something else: close it, or start `npm run dev` yourself first |
| `mvn clean package` now runs the tests | Fine with MongoDB running. To build without tests: `mvn clean package -DskipTests` |

## Tested by hand only

These 25 need a real person, device or outside service, so they have steps in the sheet but no automated test:

| Case | Why it is manual |
|---|---|
| OTP-016 | Needs a real email account (SMTP) |
| LIB-003 | Dragging a 360° photo needs a real 360 image and a finger/mouse |
| RZP-001, 002, 003, 005, 014, WAL-003, DEM-006 | Need Razorpay test keys and the real Razorpay checkout window |
| CHK-010 | Needs a phone camera |
| ADH-003 | Needs a brand-new empty database |
| USR-002 | There is no search box on the Users page yet |
| SEC-018 | Needs HTTPS set up on a server |
| DB-007, DB-009 | Restarting the backend / stopping MongoDB |
| ACC-003 | Needs a contrast checker (Lighthouse / axe) |
| CMP-002, 003, 004 | Real Edge/Firefox, iPhone Safari and Android phones |
| PRF-001, PRF-002 | Lighthouse and a database with 100 libraries |
| DEP-002…005 | Fresh install, running the test suites themselves, production build |

## After deploying: check the live site

`npm run test:deploy` (in `frontend`), or **Run Task → ReadNest: check the deployed site + PDF report**, runs 21 checks
against the real addresses (cases TC-DPL-001 … 013): backend up in production mode, each app opens, refreshing deep
pages works, `/api` reaches the backend, security headers, http → https, no demo logins, admin sign-up closed,
admin API needs a login, CORS only for your apps. It only reads and logs in; it never changes data.

* Other addresses: `npm run test:deploy -- --api=https://… --student=https://… --owner=https://… --admin=https://…`
* With the admin login too (TC-DPL-013), PowerShell: `$env:ADMIN_EMAIL="you@example.com"; $env:ADMIN_PASSWORD="…"; npm run test:deploy`
* Results go to `frontend/deploy-results/deploy-results.xml`; `npm run test:report` then adds a **Deployed site** part to the PDF.

TC-DPL-014 … 024 (data surviving a redeploy, backups on the server, restore, real email, Razorpay webhook, phone
camera and location, Atlas database name, …) are checked by hand with the steps in the sheet.

New backend API class `G1_ProductionModeTest` starts a second copy of the backend exactly as on a real server
(`APP_ENV=prod`, its own admin port, first admin from settings, backups on) and checks TC-PRD-008 … 012,
TC-PORT-017 … 020 and TC-BAK-004.
