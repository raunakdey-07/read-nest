// Checks the DEPLOYED site (after following DEPLOY.md). Needs only Node (no packages).
//
//   cd frontend
//   npm run test:deploy
//   npm run test:deploy -- --api=https://readnest-api.onrender.com --student=https://readnest-student.onrender.com \
//                          --owner=https://readnest-owner.onrender.com --admin=https://readnest-admin.onrender.com
//
// Optional, to also check the admin login (PowerShell):  $env:ADMIN_EMAIL="you@x.com"; $env:ADMIN_PASSWORD="..."
//
// Writes deploy-results/deploy-results.xml, so `npm run test:report` adds a "Deployed site" part to the PDF.
// It only reads and logs in; it never changes data on the server.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const OUT = path.join(HERE, '..', 'deploy-results', 'deploy-results.xml');

const arg = (name, fallback) => {
  const hit = process.argv.find((a) => a.startsWith(`--${name}=`));
  return (hit ? hit.slice(name.length + 3) : process.env[`DEPLOY_${name.toUpperCase()}_URL`] || fallback).replace(/\/+$/, '');
};
const API = arg('api', 'https://readnest-api.onrender.com');
const APPS = {
  student: arg('student', 'https://readnest-student.onrender.com'),
  owner: arg('owner', 'https://readnest-owner.onrender.com'),
  admin: arg('admin', 'https://readnest-admin.onrender.com'),
};
const TIMEOUT = Number(process.env.DEPLOY_TIMEOUT_MS || 60_000);   // a sleeping server can take a while to wake up

async function http(url, opts = {}) {
  const ctrl = new AbortController();
  const t = setTimeout(() => ctrl.abort(), TIMEOUT);
  try {
    const res = await fetch(url, { redirect: 'manual', ...opts, signal: ctrl.signal });
    const text = await res.text();
    let json = null;
    try { json = JSON.parse(text); } catch { /* not JSON */ }
    return { status: res.status, headers: res.headers, text, json };
  } finally {
    clearTimeout(t);
  }
}
const post = (url, body, extra = {}) =>
  http(url, { method: 'POST', headers: { 'Content-Type': 'application/json', ...extra }, body: JSON.stringify(body) });

const results = [];
async function check(id, name, fn) {
  const t0 = Date.now();
  try {
    const skip = await fn();
    results.push({ id, name, status: skip === 'skip' ? 'SKIP' : 'PASS', ms: Date.now() - t0 });
  } catch (e) {
    results.push({ id, name, status: 'FAIL', ms: Date.now() - t0, why: e.message || String(e) });
  }
  const r = results.at(-1);
  console.log(`${r.status === 'PASS' ? '✔' : r.status === 'SKIP' ? '–' : '✘'} ${id} · ${name}${r.why ? `\n    ${r.why}` : ''}`);
}
function expect(ok, message) {
  if (!ok) throw new Error(message);
}

console.log(`\nChecking the deployed ReadNest\n  api      ${API}\n  student  ${APPS.student}\n  owner    ${APPS.owner}\n  admin    ${APPS.admin}\n`);

await check('TC-DPL-001', 'Backend is up and both databases answer', async () => {
  const r = await http(`${API}/api/health`);
  expect(r.status === 200, `GET /api/health gave ${r.status} ${r.text.slice(0, 120)}`);
  // "sql" = SQLite (pilot) or PostgreSQL (scale); older backends only had "sqlite"
  const sql = r.json?.sql ?? r.json?.sqlite;
  expect(r.json?.status === 'UP' && String(sql).startsWith('UP') && String(r.json?.mongodb).startsWith('UP'),
    `expected status/sql/mongodb UP, got ${r.text.slice(0, 160)}`);
});

await check('TC-DPL-002', 'Backend runs in production mode (health shows no versions or database names)', async () => {
  const r = await http(`${API}/api/health`);
  expect(!/version|database /i.test(r.text), `health shows details, so APP_ENV is not prod: ${r.text.slice(0, 160)}`);
});

for (const [name, url] of Object.entries(APPS)) {
  await check(`TC-DPL-003`, `${name} app opens`, async () => {
    const r = await http(`${url}/`);
    expect(r.status === 200 && r.text.includes('id="root"'), `${url}/ gave ${r.status}`);
  });
}

const deepLinks = { student: '/c/bookings', owner: '/o/kyc', admin: '/a/approvals' };
for (const [name, url] of Object.entries(APPS)) {
  await check('TC-DPL-004', `${name} app: refreshing a page deep inside the app works (${deepLinks[name]})`, async () => {
    const r = await http(url + deepLinks[name]);
    expect(r.status === 200 && r.text.includes('id="root"'), `${url}${deepLinks[name]} gave ${r.status} (missing "/* -> /index.html" rewrite?)`);
  });
}

for (const [name, url] of Object.entries(APPS)) {
  await check('TC-DPL-005', `${name} app forwards /api to the backend`, async () => {
    const r = await http(`${url}/api/health`);
    expect(r.status === 200 && r.json?.status === 'UP', `${url}/api/health gave ${r.status} (check the "/api/*" rewrite address in render.yaml)`);
  });
}

for (const [name, url] of Object.entries(APPS)) {
  await check('TC-DPL-006', `${name} app sends security headers`, async () => {
    const r = await http(`${url}/`);
    expect((r.headers.get('x-frame-options') || '').toUpperCase() === 'DENY', 'X-Frame-Options: DENY missing');
    expect((r.headers.get('x-content-type-options') || '').toLowerCase() === 'nosniff', 'X-Content-Type-Options: nosniff missing');
  });
}

await check('TC-DPL-007', 'Plain http:// is sent to https://', async () => {
  if (!APPS.student.startsWith('https://')) return 'skip';
  const r = await http(APPS.student.replace('https://', 'http://') + '/');
  const loc = r.headers.get('location') || '';
  expect([301, 302, 307, 308].includes(r.status) && loc.startsWith('https://'), `http gave ${r.status} ${loc}`);
});

await check('TC-DPL-008', 'Demo logins do not exist on the server', async () => {
  for (const [role, email, pw] of [['ADMIN', 'admin@readnest.local', 'Admin@123'], ['LIBRARIAN', 'owner@readnest.local', 'Owner@123'], ['CONSUMER', 'student@readnest.local', 'Student@123']]) {
    const r = await post(`${API}/api/auth/login`, { role, email, password: pw });
    expect(r.status === 401, `${email} gave ${r.status}: demo accounts must not exist on a real server`);
  }
});

await check('TC-DPL-009', 'Admin sign-up with the default invite code is refused', async () => {
  const email = `smoke.${Date.now()}@example.com`;
  const r = await post(`${API}/api/auth/register`, { role: 'ADMIN', name: 'Smoke Test', email, password: 'Smoke@123456', adminCode: 'READNEST-ADMIN-2026' });
  expect(r.status === 403, `got ${r.status} ${r.json?.message ?? ''}: an admin account may have been created, delete ${email} in Users`);
});

await check('TC-DPL-010', 'Admin API refuses calls without a login', async () => {
  const r = await http(`${API}/api/admin/settings`);
  expect(r.status === 401, `GET /api/admin/settings without login gave ${r.status}`);
});

await check('TC-DPL-011', 'Another website cannot call the API from a browser (CORS)', async () => {
  const r = await http(`${API}/api/health`, { headers: { Origin: 'https://evil.example' } });
  expect(!r.headers.get('access-control-allow-origin'), `CORS allows https://evil.example`);
  const ok = await http(`${API}/api/health`, { headers: { Origin: APPS.student } });
  expect(ok.headers.get('access-control-allow-origin') === APPS.student, `CORS does not allow ${APPS.student}: check CORS_ORIGINS`);
});

await check('TC-DPL-012', 'Backend sends security headers (HSTS on HTTPS, no framing)', async () => {
  const r = await http(`${API}/api/health`);
  expect((r.headers.get('x-frame-options') || '').toUpperCase() === 'DENY', 'X-Frame-Options: DENY missing');
  if (API.startsWith('https://')) expect(!!r.headers.get('strict-transport-security'), 'Strict-Transport-Security missing');
});

await check('TC-DPL-013', 'The first admin can log in and open admin settings (needs ADMIN_EMAIL / ADMIN_PASSWORD)', async () => {
  const email = process.env.ADMIN_EMAIL, password = process.env.ADMIN_PASSWORD;
  if (!email || !password) return 'skip';
  const r = await post(`${APPS.admin}/api/auth/login`, { role: 'ADMIN', email, password });
  expect(r.status === 200 && r.json?.token, `admin login gave ${r.status} ${r.json?.message ?? ''}`);
  const s = await http(`${APPS.admin}/api/admin/settings`, { headers: { Authorization: `Bearer ${r.json.token}` } });
  expect(s.status === 200, `admin settings gave ${s.status}`);
});

// ------------------------------------------------------------------ results
const esc = (s) => String(s).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const fail = results.filter((r) => r.status === 'FAIL').length;
const skip = results.filter((r) => r.status === 'SKIP').length;
const cases = results.map((r) => {
  const inner = r.status === 'FAIL' ? `<failure message="${esc(r.why)}">${esc(r.why)}</failure>` : r.status === 'SKIP' ? '<skipped/>' : '';
  return `    <testcase classname="Deployed site" name="${esc(`${r.id} · ${r.name}`)}" time="${(r.ms / 1000).toFixed(3)}">${inner}</testcase>`;
});
fs.mkdirSync(path.dirname(OUT), { recursive: true });
fs.writeFileSync(OUT, `<?xml version="1.0" encoding="UTF-8"?>\n<testsuites>\n  <testsuite name="Deployed site" tests="${results.length}" failures="${fail}" skipped="${skip}">\n${cases.join('\n')}\n  </testsuite>\n</testsuites>\n`);
console.log(`\n${results.length - fail - skip} passed, ${fail} failed, ${skip} skipped.  Results: ${path.relative(process.cwd(), OUT)}`);
console.log('Run "npm run test:report" to add them to the PDF report.\n');
process.exitCode = fail ? 1 : 0;
