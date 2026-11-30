/**
 * Builds the ReadNest test report from the latest test results.
 *
 *   cd frontend
 *   npm run test:report
 *
 * Reads the result files the test tools write:
 *   backend/target/surefire-reports/TEST-*.xml   (mvn test)
 *   frontend/unit-results/unit-results.xml        (npm test)
 *   frontend/test-results/e2e-results.xml         (npx playwright test)
 *   frontend/deploy-results/deploy-results.xml    (npm run test:deploy, after deploying; optional)
 * and writes, in the project folder:
 *   test-report/ReadNest-Test-Report.pdf   <- open this
 *   test-report/ReadNest-Test-Report.html
 *   test-report/TEST-RESULTS.md
 *   test-report/history/ReadNest-Test-Report-<date-time>.pdf   (a copy of every report)
 *
 * The report is sorted the same way as the test-case sheet: by module (INT, REG, LOG, ...) and test-case ID.
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const FRONTEND = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ROOT = path.resolve(FRONTEND, '..');
const OUT = path.join(ROOT, 'test-report');
const HISTORY = path.join(OUT, 'history');

/** Modules in the order of the test-case sheet (docs/testing/ReadNest-Test-Cases.xlsx). */
const MODULES = [
  ['INT', 'Intro tour & welcome screen'], ['REG', 'Registration'], ['LOG', 'Login with password'], ['OTP', 'Login with email code'],
  ['VER', 'Email verification'], ['SES', 'Session, logout & page access'], ['PRO', 'Profile'], ['EXP', 'Explore & search libraries'],
  ['LIB', 'Library detail page'], ['SAV', 'Saved libraries'], ['BKG', 'Seat booking'], ['CPN', 'Coupons while booking'],
  ['PAY', 'Payment options'], ['RZP', 'Online payment (Razorpay)'], ['WAL', 'Wallet'], ['TKT', 'My bookings & ticket'],
  ['CAN', 'Cancel & refunds'], ['CHK', 'Self check-in (desk QR + GPS)'], ['REV', 'Reviews by students'], ['STD', 'Study mode'],
  ['NOT', 'Notifications'], ['HLP', 'Help & support tickets'], ['OHM', 'Owner home'], ['KYC', 'Owner identity check (KYC)'],
  ['OLB', 'Owner library listing'], ['MED', 'Photos & 360 images'], ['SEA', 'Seat manager'], ['PRC', 'Pricing'],
  ['CLS', 'Closures (holidays)'], ['OFR', 'Offers (coupons) by owner'], ['OBK', 'Owner bookings & desk work'], ['DQR', 'Desk check-in QR poster'],
  ['ERN', 'Earnings & bank account'], ['INS', 'Insights'], ['ORV', 'Reviews (owner)'], ['ADH', 'Admin home & analytics'],
  ['APR', 'Library approvals & KYC review'], ['USR', 'Users'], ['MNY', 'Money: commission, cashback, refunds'], ['RSK', 'Risk alerts'],
  ['RNK', 'Ranking'], ['RPT', 'Reports (CSV)'], ['ASP', 'Support (admin)'], ['DEM', 'Demo mode'], ['PRV', 'Privacy & legal'],
  ['SEC', 'Security'], ['DB', 'Database & data integrity'], ['CON', 'Concurrency (two users at once)'], ['JOB', 'Scheduled jobs'],
  ['UI', 'Look & feel'], ['CMP', 'Devices & browsers'], ['ACC', 'Accessibility'], ['PRF', 'Performance'], ['ERR', 'Errors & network problems'],
  ['DEP', 'Setup & configuration'], ['PORT', 'Separate apps & admin port'], ['PRD', 'Production safety (real server)'],
  ['BAK', 'Database backups'], ['DPL', 'Deployed site'],
  ['TOK', 'Refresh tokens (staying logged in)'], ['IDM', 'Do-it-once keys (double taps on money)'], ['SCL', 'Scale-ready backend (cloud)'],
];
const MODULE_NAME = Object.fromEntries(MODULES);
const MODULE_ORDER = Object.fromEntries(MODULES.map(([c], i) => [c, i]));

/** Test cases in the sheet (for "N of 548 test cases checked"). */
function catalogueSize() {
  const csv = path.join(ROOT, 'docs', 'testing', 'TEST-MAP.csv');
  if (!fs.existsSync(csv)) return 0;
  return fs.readFileSync(csv, 'utf8').split(/\r?\n/).filter((l) => /^"?TC-/.test(l)).length;
}

// ------------------------------------------------------------------ read JUnit XML
const decode = (s = '') => s
  .replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&apos;/g, "'")
  .replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(+n)).replace(/&#x([0-9a-f]+);/gi, (_, n) => String.fromCodePoint(parseInt(n, 16)))
  .replace(/&amp;/g, '&');
const attrs = (s) => Object.fromEntries([...s.matchAll(/([\w:-]+)="([^"]*)"/g)].map((m) => [m[1], decode(m[2])]));
// eslint-disable-next-line no-control-regex
const noAnsi = (s) => s.replace(/\u001b\[[0-9;]*m/g, '').replace(/\[(?:\d{1,2};)*\d{1,2}m/g, '');

/** The useful lines of a failure: the message, then "Expected / Received / Timeout / Error" lines, without stack traces. */
function reasonOf(message, body) {
  const lines = noAnsi(`${message || ''}\n${body || ''}`).split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
  const keep = [];
  for (const l of lines) {
    if (/^at\s|^\s*at\s|node_modules|^\d+\s*\||^>\s*\d+\s*\||^\^|^Call log:|^- /.test(l)) continue;
    if (keep.includes(l)) continue;
    if (keep.length === 0 || /Error|Expected|Received|expected|Timeout|timed out|Locator|Assertion|but was|refused|not found|Caused by/i.test(l)) keep.push(l);
    if (keep.length >= 5) break;
  }
  return keep.join('\n').slice(0, 700);
}

function readJUnit(file, suite) {
  const xml = fs.readFileSync(file, 'utf8');
  const out = [];
  for (const m of xml.matchAll(/<testcase\b([^>]*?)(?:\/>|>([\s\S]*?)<\/testcase>)/g)) {
    const a = attrs(m[1]);
    const inner = m[2] ?? '';
    let status = 'PASS';
    let message = '';
    const fail = inner.match(/<(failure|error)\b([^>]*?)(?:\/>|>([\s\S]*?)<\/\1>)/);
    const skip = inner.match(/<skipped\b([^>]*?)(?:\/>|>([\s\S]*?)<\/skipped>)/);
    if (fail) {
      status = 'FAIL';
      message = reasonOf(attrs(fail[2]).message, decode((fail[3] || '').replace(/<!\[CDATA\[|\]\]>/g, '')));
    } else if (skip) {
      status = 'SKIP';
      message = reasonOf(attrs(skip[1]).message, decode((skip[2] || '').replace(/<!\[CDATA\[|\]\]>/g, '')));
    }
    const name = a.name || '';
    const ids = [...new Set(name.match(/TC-[A-Z]+-\d{3}/g) || [])];
    const code = ids[0] ? ids[0].split('-')[1] : '';
    out.push({
      suite, status, name, ids, code,
      title: name.replace(/^.*›\s*/, '').replace(/^(?:TC-[A-Z]+-\d{3}\s*(?:\/|,)?\s*)+·?\s*/, '').trim() || name,
      group: (a.classname || '').replace(/^com\.readnest\./, ''),
      message,
      time: Number(a.time || 0),
    });
  }
  return out;
}

const sources = [];
const results = [];
function collect(suite, files) {
  const found = files.filter((f) => fs.existsSync(f));
  if (!found.length) { sources.push({ suite, files: 0, when: null }); return; }
  const when = new Date(Math.max(...found.map((f) => fs.statSync(f).mtimeMs)));
  sources.push({ suite, files: found.length, when });
  for (const f of found) results.push(...readJUnit(f, suite));
}
const sure = path.join(ROOT, 'backend', 'target', 'surefire-reports');
collect('Backend', fs.existsSync(sure) ? fs.readdirSync(sure).filter((f) => /^TEST-.*\.xml$/.test(f)).map((f) => path.join(sure, f)) : []);
const unitNew = path.join(FRONTEND, 'unit-results', 'unit-results.xml');
const unitOld = path.join(FRONTEND, 'test-results', 'unit-results.xml');   // older versions wrote here
collect('Frontend unit', [fs.existsSync(unitNew) ? unitNew : unitOld]);
collect('Frontend browser', [path.join(FRONTEND, 'test-results', 'e2e-results.xml')]);
// after deploying: npm run test:deploy checks the live site (shown only once it has been run)
const deployed = path.join(FRONTEND, 'deploy-results', 'deploy-results.xml');
if (fs.existsSync(deployed)) collect('Deployed site', [deployed]);

// ------------------------------------------------------------------ numbers
const count = (list, s) => list.filter((r) => r.status === s).length;
const total = { pass: count(results, 'PASS'), fail: count(results, 'FAIL'), skip: count(results, 'SKIP'), all: results.length };
const suites = sources.map((s) => {
  const list = results.filter((r) => r.suite === s.suite);
  return { ...s, pass: count(list, 'PASS'), fail: count(list, 'FAIL'), skip: count(list, 'SKIP'), all: list.length };
});
// any failure shows as at most 99%, so a report with failures never says 100%
const rate = (p, f) => (p + f ? (f ? Math.min(99, Math.floor((p / (p + f)) * 100)) : 100) : 0);
const now = new Date();
const stamp = now.toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' });
const pad = (n) => String(n).padStart(2, '0');
const fileStamp = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}_${pad(now.getHours())}${pad(now.getMinutes())}`;
const esc = (s) => String(s ?? '').replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
const fmtWhen = (d) => (d ? d.toLocaleString('en-IN', { dateStyle: 'medium', timeStyle: 'short' }) : 'not run yet');

const casesInSheet = catalogueSize();
const idsRun = new Set(results.flatMap((r) => r.ids));
const idsFailing = new Set(results.filter((r) => r.status === 'FAIL').flatMap((r) => r.ids));

// sorted like the sheet: module order, then test-case ID, then name
const byId = (a, b) => (MODULE_ORDER[a.code] ?? 999) - (MODULE_ORDER[b.code] ?? 999)
  || (a.ids[0] || 'ZZZ').localeCompare(b.ids[0] || 'ZZZ') || a.title.localeCompare(b.title);
const sorted = [...results].sort(byId);

const modules = MODULES.map(([code, name]) => {
  const list = sorted.filter((r) => r.code === code);
  return { code, name, list, pass: count(list, 'PASS'), fail: count(list, 'FAIL'), skip: count(list, 'SKIP'), ids: new Set(list.flatMap((r) => r.ids.filter((id) => id.split('-')[1] === code))).size };
}).filter((m) => m.list.length);
const other = sorted.filter((r) => !MODULE_NAME[r.code]);
if (other.length) modules.push({ code: '—', name: 'Other checks (no test-case ID)', list: other, pass: count(other, 'PASS'), fail: count(other, 'FAIL'), skip: count(other, 'SKIP'), ids: 0 });

const SUITE_STYLE = {
  Backend: { short: 'API', color: '#2f5fd0', what: 'Spring Boot API and rules (JUnit)' },
  'Frontend unit': { short: 'UNIT', color: '#7a4fd0', what: 'Small frontend functions (Vitest)' },
  'Frontend browser': { short: 'WEB', color: '#0f8a86', what: 'The app clicked through in Chromium (Playwright)' },
  'Deployed site': { short: 'LIVE', color: '#c26a12', what: 'Checks against the live addresses' },
};
const prettyGroup = (r) => {
  if (r.suite === 'Backend') return r.group.replace(/^[a-z]+\./, '');
  return r.group.split('/').pop();
};

// ------------------------------------------------------------------ HTML pieces
const pill = (s) => `<span class="st ${s.toLowerCase()}">${s === 'PASS' ? '✓ Pass' : s === 'FAIL' ? '✕ Fail' : '– Skip'}</span>`;
const suiteTag = (suite) => `<span class="tag" style="--c:${SUITE_STYLE[suite]?.color || '#666'}">${SUITE_STYLE[suite]?.short || suite}</span>`;
const idChips = (r) => r.ids.length ? r.ids.map((id) => `<span class="id">${id}</span>`).join('') : '<span class="id none">—</span>';
const stackBar = (p, f, s, w = '100%') => {
  const t = p + f + s || 1;
  return `<div class="sbar" style="width:${w}"><i style="width:${(p / t) * 100}%;background:var(--ok)"></i><i style="width:${(f / t) * 100}%;background:var(--bad)"></i><i style="width:${(s / t) * 100}%;background:var(--warn)"></i></div>`;
};
function donut(p, f, s) {
  const t = p + f + s;
  const R = 46, C = 2 * Math.PI * R;
  let off = 0;
  const seg = (v, color) => {
    if (!v) return '';
    const len = (v / t) * C;
    const out = `<circle r="${R}" cx="60" cy="60" fill="none" stroke="${color}" stroke-width="14" stroke-dasharray="${len} ${C - len}" stroke-dashoffset="${-off}" transform="rotate(-90 60 60)"/>`;
    off += len;
    return out;
  };
  return `<svg viewBox="0 0 120 120" width="132" height="132" aria-hidden="true">
    <circle r="${R}" cx="60" cy="60" fill="none" stroke="rgba(255,255,255,.14)" stroke-width="14"/>
    ${t ? seg(p, '#3ccf8e') + seg(f, '#ff6b5e') + seg(s, '#f2c14e') : ''}
    <text x="60" y="58" text-anchor="middle" font-size="24" font-weight="800" fill="#fff">${t ? rate(p, f) : 0}%</text>
    <text x="60" y="76" text-anchor="middle" font-size="9" fill="rgba(255,255,255,.75)">pass rate</text></svg>`;
}

const failed = sorted.filter((r) => r.status === 'FAIL');
const skipped = sorted.filter((r) => r.status === 'SKIP');
const verdict = total.all === 0 ? 'No results yet' : total.fail ? `${total.fail} test${total.fail > 1 ? 's' : ''} need${total.fail > 1 ? '' : 's'} attention` : 'All tests passed';
const issueCard = (r) => `<div class="issue ${r.status.toLowerCase()}">
  <div class="ih">${pill(r.status)} ${idChips(r)} <b>${esc(r.title)}</b></div>
  <div class="where">${suiteTag(r.suite)} ${esc(prettyGroup(r))}${r.name.includes('›') ? ` · ${esc(r.name.split('›')[0].trim())}` : ''}</div>
  ${r.message ? `<pre class="why">${esc(r.message)}</pre>` : ''}
</div>`;

const missing = suites.filter((s) => !s.all);
const hint = (s) => (s === 'Backend' ? 'run <code>mvn test</code> in the backend folder' : s === 'Frontend unit' ? 'run <code>npm test</code> in the frontend folder' : 'run <code>npx playwright test</code> in the frontend folder');

const html = `<!doctype html><html lang="en"><head><meta charset="utf-8"><title>ReadNest Test Report</title><style>
@page { size: A4; margin: 12mm 12mm 14mm; }
:root { --ink: #1d1b22; --mut: #6b6875; --line: #e7e3ec; --soft: #f7f5fa; --ok: #1f9d63; --bad: #d64534; --warn: #e2a73a; --brand: #d64a3e; --deep: #241a33; }
* { box-sizing: border-box; }
body { margin: 0; font: 9.6px/1.45 'Segoe UI', Inter, system-ui, Arial, sans-serif; color: var(--ink); -webkit-print-color-adjust: exact; print-color-adjust: exact; }
.wrap { max-width: 1000px; margin: 0 auto; }
code { font: 8.8px Consolas, 'DejaVu Sans Mono', monospace; background: var(--soft); padding: 0 3px; border-radius: 3px; }
h2 { font-size: 15px; margin: 20px 0 8px; letter-spacing: -.01em; break-after: avoid; display: flex; align-items: center; gap: 8px; }
h2 .n { font-size: 10px; font-weight: 600; color: var(--mut); background: var(--soft); border: 1px solid var(--line); padding: 1px 7px; border-radius: 99px; }
h2::before { content: ''; width: 4px; height: 15px; border-radius: 2px; background: var(--brand); }

/* header */
.hero { background: radial-gradient(120% 140% at 100% 0%, #5b2a4a 0%, #2b1d3d 45%, #1b1528 100%); color: #fff; border-radius: 14px; padding: 18px 20px; display: grid; grid-template-columns: 1fr auto; gap: 16px; align-items: center; }
.logo { font-size: 13px; font-weight: 800; letter-spacing: .02em; opacity: .9; } .logo b { color: #ff8a7a; }
.hero h1 { font-size: 26px; margin: 4px 0 2px; letter-spacing: -.02em; }
.hero .meta { color: rgba(255,255,255,.72); font-size: 10px; }
.verdict { display: inline-flex; align-items: center; gap: 6px; margin-top: 10px; padding: 5px 11px; border-radius: 99px; font-weight: 700; font-size: 11px; background: ${total.fail ? 'rgba(255,107,94,.18)' : 'rgba(60,207,142,.18)'}; color: ${total.fail ? '#ffb3aa' : '#9ff0c9'}; border: 1px solid ${total.fail ? 'rgba(255,107,94,.45)' : 'rgba(60,207,142,.45)'}; }
.legend { display: flex; gap: 12px; margin-top: 10px; font-size: 9.5px; color: rgba(255,255,255,.8); }
.legend i { display: inline-block; width: 8px; height: 8px; border-radius: 2px; margin-right: 4px; vertical-align: -1px; }

/* KPI */
.kpis { display: grid; grid-template-columns: repeat(5, 1fr); gap: 8px; margin-top: 10px; }
.kpi { border: 1px solid var(--line); border-radius: 10px; padding: 9px 11px; background: #fff; }
.kpi .v { font-size: 21px; font-weight: 800; letter-spacing: -.02em; } .kpi .l { color: var(--mut); font-size: 9px; }
.kpi.ok .v { color: var(--ok); } .kpi.bad .v { color: var(--bad); } .kpi.warn .v { color: #b37b10; }

/* suites */
.suites { display: grid; grid-template-columns: repeat(${Math.max(3, suites.length)}, 1fr); gap: 8px; }
.suite { border: 1px solid var(--line); border-radius: 10px; padding: 10px 11px; border-top: 3px solid var(--c); break-inside: avoid; }
.suite .t { display: flex; justify-content: space-between; align-items: center; font-weight: 700; font-size: 11px; }
.suite .w { color: var(--mut); font-size: 8.6px; margin: 2px 0 6px; min-height: 22px; }
.suite .nums { display: flex; gap: 10px; font-size: 9px; color: var(--mut); margin-top: 5px; } .suite .nums b { color: var(--ink); font-size: 12px; }
.suite.empty { background: var(--soft); }
.tag { display: inline-block; font: 700 7.6px Consolas, monospace; letter-spacing: .04em; padding: 1.5px 5px; border-radius: 4px; color: #fff; background: var(--c); }
.sbar { height: 6px; border-radius: 3px; background: #eceaf0; overflow: hidden; display: flex; } .sbar i { display: block; height: 100%; }

/* issues */
.issue { border: 1px solid #f1c9c3; background: #fff7f5; border-left: 4px solid var(--bad); border-radius: 8px; padding: 8px 10px; margin: 6px 0; break-inside: avoid; }
.issue.skip { border-color: #f0dfb4; background: #fffbf0; border-left-color: var(--warn); }
.issue .ih { display: flex; flex-wrap: wrap; align-items: center; gap: 5px; font-size: 10px; }
.issue .where { color: var(--mut); font-size: 8.8px; margin-top: 3px; }
pre.why { margin: 5px 0 0; white-space: pre-wrap; overflow-wrap: anywhere; font: 8.4px/1.45 Consolas, 'DejaVu Sans Mono', monospace; color: #8f2d22; background: #fff; border: 1px dashed #efc2bb; border-radius: 6px; padding: 5px 7px; }
.issue.skip pre.why { color: #7a5a12; border-color: #ecd9a6; }
.allgood { border: 1px solid #bfe6d1; background: #f0faf5; border-radius: 10px; padding: 10px 12px; color: #17734a; font-weight: 600; }
.note { background: #faf6ec; border: 1px solid #ecdcae; border-radius: 8px; padding: 7px 10px; margin: 6px 0; }

/* tables */
table { width: 100%; border-collapse: separate; border-spacing: 0; margin: 4px 0 8px; }
th { text-align: left; background: var(--soft); font-size: 8px; text-transform: uppercase; letter-spacing: .05em; color: #4a4753; padding: 5px 6px; border-bottom: 1px solid #d8d3df; }
td { padding: 4px 6px; border-bottom: 1px solid #f0edf3; vertical-align: middle; } tr { break-inside: avoid; }
td.r, th.r { text-align: right; font-variant-numeric: tabular-nums; }
tr.hasfail td { background: #fff6f4; }
.code { display: inline-block; min-width: 34px; text-align: center; font: 700 8px Consolas, monospace; padding: 2px 5px; border-radius: 4px; background: #efe9f7; color: #4b2d7f; }
.st { display: inline-block; font-weight: 700; font-size: 8px; padding: 1.5px 6px; border-radius: 99px; white-space: nowrap; }
.st.pass { background: #e3f6ec; color: #13774a; } .st.fail { background: #fde4e0; color: #b8321f; } .st.skip { background: #fdf2d9; color: #946411; }
.id { display: inline-block; font: 700 8px Consolas, monospace; padding: 1px 5px; border-radius: 4px; background: #eef1f7; color: #2d3f66; margin-right: 3px; white-space: nowrap; }
.id.none { color: #999; background: transparent; }
.mut { color: var(--mut); }

/* modules */
.mods { columns: 2; column-gap: 14px; }
.mod { break-inside: avoid; display: grid; grid-template-columns: 40px 1fr 90px 74px; gap: 6px; align-items: center; padding: 3.5px 4px; border-bottom: 1px solid #f0edf3; font-size: 9px; }
.mod.hasfail { background: #fff6f4; border-radius: 4px; }
.mod .cnt { text-align: right; color: var(--mut); font-variant-numeric: tabular-nums; } .mod .cnt b { color: var(--ink); }
.mod .cnt .f { color: var(--bad); font-weight: 700; }

/* all tests */
.mh { display: flex; align-items: center; gap: 8px; margin: 14px 0 3px; padding: 6px 8px; background: var(--soft); border-radius: 8px; break-after: avoid; }
.mh .nm { font-weight: 700; font-size: 10.5px; } .mh .sum { margin-left: auto; color: var(--mut); font-size: 9px; }
.mh .sum .f { color: var(--bad); font-weight: 700; }
table.tests td:nth-child(1) { width: 50px; } table.tests td:nth-child(2) { width: 82px; } table.tests td:nth-child(4) { width: 27%; color: var(--mut); font-size: 8.6px; }
table.tests .why { white-space: pre-wrap; color: #a33325; font: 8px Consolas, monospace; margin-top: 2px; }
.groups { columns: 2; column-gap: 14px; } .groups table { break-inside: avoid; }
</style></head><body><div class="wrap">

<div class="hero">
  <div>
    <div class="logo">Read<b>Nest</b></div>
    <h1>Test report</h1>
    <div class="meta">Made ${esc(stamp)} · from the latest results of each test suite</div>
    <div class="verdict">${total.fail ? '✕' : '✓'} ${esc(verdict)}</div>
    <div class="legend"><span><i style="background:#3ccf8e"></i>${total.pass} passed</span><span><i style="background:#ff6b5e"></i>${total.fail} failed</span><span><i style="background:#f2c14e"></i>${total.skip} skipped</span></div>
  </div>
  ${donut(total.pass, total.fail, total.skip)}
</div>

<div class="kpis">
  <div class="kpi"><div class="v">${total.all}</div><div class="l">automated tests run</div></div>
  <div class="kpi ok"><div class="v">${total.pass}</div><div class="l">passed</div></div>
  <div class="kpi bad"><div class="v">${total.fail}</div><div class="l">failed</div></div>
  <div class="kpi warn"><div class="v">${total.skip}</div><div class="l">skipped (time of day / no MongoDB)</div></div>
  <div class="kpi"><div class="v">${idsRun.size}${casesInSheet ? `<span style="font-size:11px;color:var(--mut);font-weight:600"> / ${casesInSheet}</span>` : ''}</div><div class="l">test cases checked${idsFailing.size ? ` · <b style="color:var(--bad)">${idsFailing.size} failing</b>` : ''}</div></div>
</div>

<h2>Test suites</h2>
<div class="suites">
${suites.map((s) => `<div class="suite${s.all ? '' : ' empty'}" style="--c:${SUITE_STYLE[s.suite]?.color || '#666'}">
  <div class="t"><span>${esc(s.suite)}</span>${suiteTag(s.suite)}</div>
  <div class="w">${esc(SUITE_STYLE[s.suite]?.what || '')}<br>${s.all ? `Results from ${esc(fmtWhen(s.when))}` : `No results yet: ${hint(s.suite)}`}</div>
  ${stackBar(s.pass, s.fail, s.skip)}
  <div class="nums"><span><b>${s.all}</b> tests</span><span style="color:var(--ok)"><b style="color:var(--ok)">${s.pass}</b> pass</span><span><b style="color:${s.fail ? 'var(--bad)' : 'inherit'}">${s.fail}</b> fail</span><span><b>${s.skip}</b> skip</span><span style="margin-left:auto"><b>${s.all ? rate(s.pass, s.fail) + '%' : '–'}</b></span></div>
</div>`).join('')}
</div>
${missing.map((s) => `<div class="note"><b>${esc(s.suite)}:</b> no results found, ${hint(s.suite)}.</div>`).join('')}

<h2>Needs attention <span class="n">${failed.length} failed · ${skipped.length} skipped</span></h2>
${failed.length || skipped.length ? failed.map(issueCard).join('') + skipped.map(issueCard).join('') : '<div class="allgood">✓ Nothing failed and nothing was skipped.</div>'}

<h2>Results by module <span class="n">sorted like the test-case sheet</span></h2>
<div class="mods">
${modules.map((m) => `<div class="mod${m.fail ? ' hasfail' : ''}"><span class="code">${esc(m.code)}</span><span>${esc(m.name)}</span>${stackBar(m.pass, m.fail, m.skip, '90px')}<span class="cnt"><b>${m.pass}</b>/${m.list.length}${m.fail ? ` · <span class="f">${m.fail} ✕</span>` : ''}${m.skip ? ` · ${m.skip} –` : ''}</span></div>`).join('')}
</div>

<h2>By test class / file</h2>
<div class="groups">
${suites.filter((s) => s.all).map((s) => {
  const by = new Map();
  for (const r of results.filter((x) => x.suite === s.suite)) { const g = prettyGroup(r); if (!by.has(g)) by.set(g, []); by.get(g).push(r); }
  const rows = [...by.entries()].sort((a, b) => a[0].localeCompare(b[0], 'en', { numeric: true }));
  return `<table><thead><tr><th>${suiteTag(s.suite)} ${esc(s.suite)}</th><th class="r">Tests</th><th class="r">Pass</th><th class="r">Fail</th><th class="r">Skip</th></tr></thead><tbody>
${rows.map(([g, l]) => `<tr${count(l, 'FAIL') ? ' class="hasfail"' : ''}><td>${esc(g)}</td><td class="r">${l.length}</td><td class="r">${count(l, 'PASS')}</td><td class="r">${count(l, 'FAIL') || ''}</td><td class="r">${count(l, 'SKIP') || ''}</td></tr>`).join('')}
</tbody></table>`;
}).join('')}
</div>

<h2>All tests <span class="n">${total.all} · by module and test-case ID</span></h2>
${modules.map((m) => `<div class="mh"><span class="code">${esc(m.code)}</span><span class="nm">${esc(m.name)}</span><span class="sum">${m.list.length} tests · ${m.pass} passed${m.fail ? ` · <span class="f">${m.fail} failed</span>` : ''}${m.skip ? ` · ${m.skip} skipped` : ''}</span></div>
<table class="tests"><tbody>
${m.list.map((r) => `<tr${r.status === 'FAIL' ? ' class="hasfail"' : ''}><td>${pill(r.status)}</td><td>${idChips(r)}</td><td>${esc(r.title)}${r.status === 'FAIL' && r.message ? `<div class="why">${esc(r.message.split('\n')[0])}</div>` : ''}</td><td>${suiteTag(r.suite)} ${esc(prettyGroup(r))}</td></tr>`).join('')}
</tbody></table>`).join('')}
</div></body></html>`;

// ------------------------------------------------------------------ Markdown
const cell = (s) => String(s).replace(/\|/g, '/').replace(/\n/g, ' ');
const md = [
  '# ReadNest test results', '', `Made ${stamp}`, '',
  `**${total.pass} passed · ${total.fail} failed · ${total.skip} skipped** (total ${total.all}; ${idsRun.size}${casesInSheet ? ` of ${casesInSheet}` : ''} test cases checked)`, '',
  '| Suite | Tests | Passed | Failed | Skipped | Results from |', '|---|---|---|---|---|---|',
  ...suites.map((s) => `| ${s.suite} | ${s.all} | ${s.pass} | ${s.fail} | ${s.skip} | ${fmtWhen(s.when)} |`), '',
  ...(failed.length ? ['## Failed', '', '| Test case | Test | Suite / file | Why |', '|---|---|---|---|', ...failed.map((r) => `| ${r.ids.join(' ')} | ${cell(r.title)} | ${r.suite} / ${cell(prettyGroup(r))} | ${cell(r.message)} |`), ''] : []),
  ...(skipped.length ? ['## Skipped', '', '| Test case | Test | Suite / file | Why |', '|---|---|---|---|', ...skipped.map((r) => `| ${r.ids.join(' ')} | ${cell(r.title)} | ${r.suite} / ${cell(prettyGroup(r))} | ${cell(r.message)} |`), ''] : []),
  '## By module', '', '| Module | Tests | Passed | Failed | Skipped |', '|---|---|---|---|---|',
  ...modules.map((m) => `| ${m.code} · ${m.name} | ${m.list.length} | ${m.pass} | ${m.fail} | ${m.skip} |`), '',
  '## All tests', '', '| Result | Test case | Test | Suite | Class / file |', '|---|---|---|---|---|',
  ...sorted.map((r) => `| ${r.status} | ${r.ids.join(' ')} | ${cell(r.title)} | ${r.suite} | ${cell(prettyGroup(r))} |`), '',
].join('\n');

// ------------------------------------------------------------------ write
fs.mkdirSync(HISTORY, { recursive: true });
const htmlFile = path.join(OUT, 'ReadNest-Test-Report.html');
const pdfFile = path.join(OUT, 'ReadNest-Test-Report.pdf');
fs.writeFileSync(htmlFile, html, 'utf8');
fs.writeFileSync(path.join(OUT, 'TEST-RESULTS.md'), md, 'utf8');

let pdfOk = false;
try {
  const { chromium } = await import('@playwright/test');
  const browser = await chromium.launch();
  const page = await browser.newPage();
  await page.goto('file://' + htmlFile.replace(/\\/g, '/'));
  const tmp = pdfFile.replace(/\.pdf$/, '.tmp.pdf');
  await page.pdf({
    path: tmp, format: 'A4', printBackground: true, preferCSSPageSize: true, displayHeaderFooter: true,
    headerTemplate: '<div></div>',
    footerTemplate: `<div style="width:100%;font:7.5px Segoe UI,Arial;color:#8a8794;padding:0 12mm;display:flex;justify-content:space-between"><span><b style="color:#d64a3e">ReadNest</b> test report · ${esc(stamp)} · ${total.pass} passed · ${total.fail} failed · ${total.skip} skipped</span><span><span class="pageNumber"></span> / <span class="totalPages"></span></span></div>`,
  });
  await browser.close();
  try {
    fs.copyFileSync(tmp, pdfFile);
  } catch (e) {
    if (e.code === 'EBUSY' || e.code === 'EPERM') {
      const alt = pdfFile.replace(/\.pdf$/, `-${fileStamp}.pdf`);
      fs.copyFileSync(tmp, alt);
      console.log(`\nReadNest-Test-Report.pdf is open in another program, so this report was saved as ${path.basename(alt)}.`);
      console.log('Close the PDF and run "npm run test:report" again to replace it.');
    } else throw e;
  }
  fs.copyFileSync(tmp, path.join(HISTORY, `ReadNest-Test-Report-${fileStamp}.pdf`));
  fs.rmSync(tmp, { force: true });
  pdfOk = true;
} catch (err) {
  console.log('\nCould not make the PDF (' + String(err.message || err).split('\n')[0] + ').');
  console.log('Run "npx playwright install chromium" in the frontend folder, then "npm run test:report" again. The HTML report was saved.');
}

console.log('\nReadNest test report');
for (const s of suites) console.log(`  ${s.suite.padEnd(17)} ${String(s.pass).padStart(4)} passed  ${String(s.fail).padStart(4)} failed  ${String(s.skip).padStart(4)} skipped   (${fmtWhen(s.when)})`);
console.log(`  ${'Total'.padEnd(17)} ${String(total.pass).padStart(4)} passed  ${String(total.fail).padStart(4)} failed  ${String(total.skip).padStart(4)} skipped`);
if (casesInSheet) console.log(`  Test cases checked: ${idsRun.size} of ${casesInSheet}`);
for (const r of failed) console.log(`  FAILED  ${r.ids.join(' ')}  ${r.title}`);
console.log('\nSaved in ' + OUT);
if (pdfOk) console.log('  ReadNest-Test-Report.pdf   (copy in history/)');
console.log('  ReadNest-Test-Report.html\n  TEST-RESULTS.md');
