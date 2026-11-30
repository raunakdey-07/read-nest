/**
 * Cinematic background scenes, painted in code (no photos to download or license).
 *  - "dusk": a misty pine forest with a glowing library cabin (like the hideaway video)
 *  - "sky":  soft daylight sky with big clouds (like the travel screenshots)
 * Each returns a data-URI SVG you can use as a CSS background-image.
 */

function rng(seed: number) {
  let s = seed >>> 0;
  return () => {
    s = (s * 1664525 + 1013904223) >>> 0;
    return s / 4294967296;
  };
}

const enc = (svg: string) => `data:image/svg+xml;charset=utf-8,${encodeURIComponent(svg)}`;

/** A pine tree as one path: stacked triangles on a trunk. */
function pine(x: number, base: number, h: number, w: number) {
  const tiers = 5;
  let d = `M${x - w * 0.06} ${base}h${w * 0.12}v${-h * 0.12}h${-w * 0.12}z`;
  for (let i = 0; i < tiers; i++) {
    const top = base - h + (i * h * 0.17);
    const half = (w / 2) * (0.35 + (i / tiers) * 0.75);
    const bottom = top + h * 0.32;
    d += `M${x} ${top}L${x + half} ${bottom}L${x - half} ${bottom}z`;
  }
  return d;
}

function forestRow(r: () => number, y: number, count: number, hMin: number, hMax: number, width = 1600) {
  let d = '';
  for (let i = 0; i < count; i++) {
    const x = (i / count) * width + r() * (width / count);
    const h = hMin + r() * (hMax - hMin);
    d += pine(x, y + r() * 30, h, h * (0.42 + r() * 0.12));
  }
  return d;
}

function clouds(r: () => number, n: number, yMin: number, yMax: number, sMin: number, sMax: number, color = '#fff', opacity = 0.9) {
  let g = '';
  for (let i = 0; i < n; i++) {
    const cx = r() * 1700 - 50;
    const cy = yMin + r() * (yMax - yMin);
    const s = sMin + r() * (sMax - sMin);
    let puffs = '';
    for (let k = 0; k < 7; k++) {
      puffs += `<ellipse cx="${cx + (k - 3) * s * 0.42 + r() * s * 0.2}" cy="${cy - Math.sin((k / 6) * Math.PI) * s * 0.35}" rx="${s * (0.38 + r() * 0.25)}" ry="${s * (0.26 + r() * 0.16)}"/>`;
    }
    g += `<g fill="${color}" opacity="${opacity * (0.6 + r() * 0.4)}">${puffs}</g>`;
  }
  return g;
}

/** Misty forest at dusk with a warm, glowing library cabin in the middle. */
export function duskScene(seed = 7): string {
  const r = rng(seed);
  const cabin = `
  <g transform="translate(640 560)">
    <ellipse cx="160" cy="190" rx="300" ry="60" fill="#ffae5c" opacity=".18" filter="url(#b40)"/>
    <ellipse cx="170" cy="110" rx="200" ry="90" fill="#ff9a3d" opacity=".22" filter="url(#b40)"/>
    <rect x="-10" y="170" width="360" height="14" fill="#162a33"/>
    <g stroke="#162a33" stroke-width="6">${[0, 60, 120, 180, 240, 300, 340].map((x) => `<line x1="${x}" y1="184" x2="${x}" y2="215"/>`).join('')}</g>
    <rect x="0" y="62" width="340" height="110" fill="#26404c"/>
    <g stroke="#1e3540" stroke-width="2" opacity=".8">${Array.from({ length: 9 }, (_, i) => `<line x1="0" y1="${72 + i * 11}" x2="340" y2="${72 + i * 11}"/>`).join('')}</g>
    <path d="M-34 70 L170 -28 L374 70 Z" fill="#2f5363"/>
    <g stroke="#294a59" stroke-width="3">${Array.from({ length: 16 }, (_, i) => `<line x1="${-20 + i * 25}" y1="${70 - (i < 8 ? i : 15 - i) * 12}" x2="${-20 + i * 25}" y2="70"/>`).join('')}</g>
    <rect x="236" y="-6" width="18" height="40" fill="#22394a"/>
    <rect x="30" y="92" width="62" height="48" rx="3" fill="#ffb24d"/><rect x="30" y="92" width="62" height="48" rx="3" fill="url(#win)"/>
    <rect x="128" y="88" width="104" height="78" rx="3" fill="#ffb24d"/><rect x="128" y="88" width="104" height="78" rx="3" fill="url(#win)"/>
    <g stroke="#2a3f4a" stroke-width="3"><line x1="61" y1="92" x2="61" y2="140"/><line x1="180" y1="88" x2="180" y2="166"/><line x1="128" y1="122" x2="232" y2="122"/></g>
    <g fill="#c96d2a" opacity=".85">${[136, 150, 162, 196, 208, 220].map((x, i) => `<rect x="${x}" y="${128 + (i % 2) * 2}" width="${8 + (i % 3) * 2}" height="${30 - (i % 2) * 4}" rx="1"/>`).join('')}</g>
    <rect x="268" y="96" width="46" height="44" rx="3" fill="#ffb24d"/><rect x="268" y="96" width="46" height="44" rx="3" fill="url(#win)"/>
    <rect x="290" y="96" width="3" height="44" fill="#2a3f4a"/>
    <ellipse cx="180" cy="190" rx="70" ry="10" fill="#ffb24d" opacity=".35" filter="url(#b8)"/>
  </g>`;
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1600 1000" preserveAspectRatio="xMidYMid slice">
  <defs>
    <linearGradient id="sky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#8fb9cb"/><stop offset=".45" stop-color="#5d8ea3"/><stop offset="1" stop-color="#284653"/></linearGradient>
    <linearGradient id="fog" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#a9c9d6" stop-opacity="0"/><stop offset=".5" stop-color="#a9c9d6" stop-opacity=".55"/><stop offset="1" stop-color="#a9c9d6" stop-opacity="0"/></linearGradient>
    <linearGradient id="ground" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#2c4a55"/><stop offset="1" stop-color="#16262d"/></linearGradient>
    <linearGradient id="win" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ffd27a"/><stop offset="1" stop-color="#ff8a2a" stop-opacity=".7"/></linearGradient>
    <filter id="b8"><feGaussianBlur stdDeviation="8"/></filter>
    <filter id="b20"><feGaussianBlur stdDeviation="20"/></filter>
    <filter id="b40"><feGaussianBlur stdDeviation="40"/></filter>
    <filter id="b3"><feGaussianBlur stdDeviation="3"/></filter>
  </defs>
  <rect width="1600" height="1000" fill="url(#sky)"/>
  <g filter="url(#b40)">${clouds(r, 6, 60, 260, 120, 220, '#cfe2ea', 0.5)}</g>
  <path d="M0 520 L180 430 L360 500 L560 410 L760 480 L980 400 L1200 470 L1420 420 L1600 480 V700 H0Z" fill="#7aa3b4" opacity=".55" filter="url(#b8)"/>
  <path d="${forestRow(r, 600, 34, 180, 300)}" fill="#6a93a4" opacity=".55" filter="url(#b3)"/>
  <rect y="480" width="1600" height="220" fill="url(#fog)"/>
  <path d="${forestRow(r, 690, 26, 260, 420)}" fill="#46707f" opacity=".85" filter="url(#b3)"/>
  <rect y="560" width="1600" height="200" fill="url(#fog)" opacity=".8"/>
  <path d="M0 760 Q400 720 800 750 T1600 740 V1000 H0Z" fill="url(#ground)"/>
  ${cabin}
  <path d="${pine(260, 860, 620, 300)}${pine(120, 900, 520, 250)}${pine(1380, 880, 640, 310)}${pine(1530, 920, 520, 250)}${pine(1170, 840, 380, 190)}" fill="#20363f"/>
  <g fill="#b0703a" opacity=".35">${Array.from({ length: 70 }, () => `<rect x="${r() * 1600}" y="${800 + r() * 200}" width="${2 + r() * 3}" height="${8 + r() * 18}" rx="1"/>`).join('')}</g>
  <rect y="700" width="1600" height="300" fill="url(#fog)" opacity=".5"/>
  <rect width="1600" height="1000" fill="#0d1d24" opacity=".12"/>
</svg>`;
  return enc(svg);
}

/** Bright daylight sky with big soft clouds. */
export function skyScene(seed = 3): string {
  const r = rng(seed);
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1600 1000" preserveAspectRatio="xMidYMid slice">
  <defs>
    <linearGradient id="s" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#3d7fa6"/><stop offset=".55" stop-color="#7ab6d6"/><stop offset="1" stop-color="#c7e3f1"/></linearGradient>
    <radialGradient id="sun" cx=".75" cy=".18" r=".5"><stop offset="0" stop-color="#fff6d8" stop-opacity=".85"/><stop offset="1" stop-color="#fff6d8" stop-opacity="0"/></radialGradient>
    <filter id="c1"><feGaussianBlur stdDeviation="14"/></filter>
    <filter id="c2"><feGaussianBlur stdDeviation="5"/></filter>
  </defs>
  <rect width="1600" height="1000" fill="url(#s)"/>
  <rect width="1600" height="1000" fill="url(#sun)"/>
  <g filter="url(#c1)">${clouds(r, 7, 120, 420, 120, 240, '#ffffff', 0.55)}</g>
  <g opacity=".5" stroke="#fff" stroke-width="3" stroke-linecap="round">${Array.from({ length: 14 }, () => { const x = r() * 1600, y = 60 + r() * 300; return `<line x1="${x}" y1="${y}" x2="${x + 40 + r() * 90}" y2="${y - 6 - r() * 10}"/>`; }).join('')}</g>
  <g filter="url(#c2)">${clouds(r, 6, 520, 760, 160, 300, '#ffffff', 0.92)}</g>
  <g filter="url(#c1)">${clouds(r, 5, 800, 980, 220, 360, '#f3f8fb', 1)}</g>
</svg>`;
  return enc(svg);
}

/** A single fluffy cloud (for the drifting clouds over the edges). */
export function cloudPuff(seed = 1): string {
  const r = rng(seed);
  let p = '';
  for (let k = 0; k < 9; k++) p += `<ellipse cx="${120 + k * 45 + r() * 20}" cy="${150 - Math.sin((k / 8) * Math.PI) * 70 + r() * 20}" rx="${60 + r() * 50}" ry="${45 + r() * 30}"/>`;
  return enc(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 600 260"><defs><filter id="f"><feGaussianBlur stdDeviation="9"/></filter>
  <radialGradient id="g" cx=".5" cy=".3"><stop offset="0" stop-color="#fff"/><stop offset="1" stop-color="#e6eef3"/></radialGradient></defs>
  <g fill="url(#g)" filter="url(#f)">${p}<rect x="100" y="150" width="420" height="80" rx="40"/></g></svg>`);
}
