// Starts the three apps side by side:  npm run dev:apps
//   students  http://localhost:5173    owners  http://localhost:5174    admin  http://localhost:5175
// Start the backend first (cd backend, mvn spring-boot:run): it listens on 8080 and on the admin port 8082.
// Press Ctrl+C once to stop all three.
import { spawn } from 'node:child_process';

const apps = [
  ['student', 'http://localhost:5173'],
  ['owner', 'http://localhost:5174'],
  ['admin', 'http://localhost:5175'],
];
const npm = process.platform === 'win32' ? 'npm.cmd' : 'npm';
const kids = apps.map(([mode]) => {
  const p = spawn(npm, ['run', `dev:${mode}`], { stdio: ['ignore', 'pipe', 'pipe'], shell: process.platform === 'win32' });
  const tag = `[${mode}]`.padEnd(10);
  p.stdout.on('data', (d) => process.stdout.write(String(d).split('\n').filter(Boolean).map((l) => `${tag}${l}\n`).join('')));
  p.stderr.on('data', (d) => process.stderr.write(String(d).split('\n').filter(Boolean).map((l) => `${tag}${l}\n`).join('')));
  return p;
});
console.log('\nReadNest apps:');
for (const [mode, url] of apps) console.log(`  ${mode.padEnd(8)} ${url}`);
console.log('  (backend: students/owners on 8080, admin API on 8082)\n');
const stop = () => { for (const k of kids) k.kill(); process.exit(0); };
process.on('SIGINT', stop);
process.on('SIGTERM', stop);
