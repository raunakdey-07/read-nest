// @ts-nocheck
/* Procedural library illustrations, ported 1:1 from the ReadNest APK (art.js).
   Every library gets its own palette and scenes - no image files needed.
   Used when an owner hasn't uploaded photos yet. */
const esc=s=>String(s==null?'':s).replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
function hash(s){let h=2166136261;s=String(s);for(let i=0;i<s.length;i++){h^=s.charCodeAt(i);h=Math.imul(h,16777619)}return h>>>0}
function rng(seed){let a=hash(seed);return()=>{a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}

/* Procedural illustrations: each library gets its own palette & scenes (no external images needed). */
const PALS=[
['#cbd0fb','#eef0ff','#5b63d8','#8a7bd1','#c9a97a','#ffd36b'],
['#cfe8df','#eefaf5','#00796b','#6aa89a','#b99a6b','#ffe08a'],
['#f5e8a6','#fff8dc','#c98a00','#c9b073','#a8825a','#fff1a8'],
['#f6d0ca','#fff0ed','#e4574b','#d99b92','#b88a6a','#ffd9a0'],
['#cfe1f5','#eef6ff','#2b6cb0','#7fa6cf','#b8a07c','#fff3b0'],
['#ecdcd2','#faf3ee','#a0522d','#b99882','#a5784f','#ffe3a8'],
['#d9cdf5','#f3eeff','#7b4fd1','#a591d6','#b79b78','#ffe9b0'],
['#c8ecd2','#effaf2','#2e8b57','#7db591','#b79d6e','#fff0a6']];
const BOOKC=['#e4574b','#f0b35a','#3cc7b3','#5b63d8','#f6a5a0','#7fd3a4','#2b2f55','#9fb4f2','#d9a441','#8e5fd6'];
const ART={};
function shelf(r,x,y,w,h,rows,P){
  let s=`<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="4" fill="${P[4]}"/>`;
  const rh=(h-8)/rows;
  for(let i=0;i<rows;i++){
    const ry=y+4+i*rh;s+=`<rect x="${x+4}" y="${ry}" width="${w-8}" height="${rh-3}" fill="#00000026"/>`;
    let bx=x+6;
    while(bx<x+w-12){const bw=5+r()*7,bh=(rh-8)*(.55+r()*.4);s+=`<rect x="${bx.toFixed(1)}" y="${(ry+rh-3-bh).toFixed(1)}" width="${bw.toFixed(1)}" height="${bh.toFixed(1)}" rx="1" fill="${BOOKC[Math.floor(r()*BOOKC.length)]}"/>`;bx+=bw+1;}
  }
  return s;
}
let r=Math.random;
function art(seed,v,pi){
  const key=seed+'|'+v+'|'+pi;if(ART[key])return ART[key];
  const P=PALS[pi%PALS.length];r=rng(key);
  let s=`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 400 300" preserveAspectRatio="xMidYMid slice"><defs><linearGradient id="w" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${P[0]}"/><stop offset="1" stop-color="${P[1]}"/></linearGradient><linearGradient id="sk" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#8ec5ff"/><stop offset="1" stop-color="#ffe7c2"/></linearGradient><radialGradient id="g"><stop offset="0" stop-color="${P[5]}" stop-opacity=".95"/><stop offset="1" stop-color="${P[5]}" stop-opacity="0"/></radialGradient></defs><rect width="400" height="300" fill="url(#w)"/>`;
  const floor=`<rect y="228" width="400" height="72" fill="${P[3]}"/><rect y="228" width="400" height="5" fill="#0000001f"/>`;
  const lamp=(x,y)=>`<circle cx="${x}" cy="${y}" r="38" fill="url(#g)"/><path d="M${x-12} ${y}h24l-5 -14h-14z" fill="${P[2]}"/>`;
  const plant=(x,y,sc=1)=>`<g transform="translate(${x} ${y}) scale(${sc})"><path d="M-10 0h20l-3 22h-14z" fill="#b5654a"/><ellipse cx="-8" cy="-8" rx="6" ry="16" fill="#3a9d6b" transform="rotate(-22 -8 -8)"/><ellipse cx="8" cy="-8" rx="6" ry="16" fill="#2e8b57" transform="rotate(22 8 -8)"/><ellipse cx="0" cy="-14" rx="6" ry="18" fill="#4fb783"/></g>`;
  if(v===0){ // reading hall
    s+=`<rect x="150" y="38" width="100" height="112" rx="6" fill="#fff"/><rect x="156" y="44" width="88" height="100" rx="3" fill="url(#sk)"/><circle cx="214" cy="78" r="14" fill="#fff3b0"/><path d="M156 144v-26l16-12 14 14 18-22 22 26 18-14v34z" fill="#00000022"/><path d="M200 44v100M156 94h88" stroke="#fff" stroke-width="3"/>`;
    s+=shelf(r,10,28,128,190,5,P)+shelf(r,262,28,128,190,5,P)+floor;
    s+=`<rect x="36" y="196" width="328" height="12" rx="4" fill="${P[4]}"/><rect x="48" y="208" width="8" height="30" fill="#0003"/><rect x="344" y="208" width="8" height="30" fill="#0003"/>`;
    for(let i=0;i<5;i++){const x=64+i*66;s+=`<rect x="${x}" y="176" width="26" height="20" rx="3" fill="#fff" stroke="#0002"/><rect x="${x+3}" y="180" width="20" height="12" fill="${BOOKC[Math.floor(r()*10)]}"/>`;}
    s+=lamp(120,100)+lamp(280,100)+`<path d="M120 0v86M280 0v86" stroke="#0004" stroke-width="2"/>`+plant(30,240,1.1);
  }else if(v===1){ // cubicles
    s+=floor;
    for(let i=0;i<4;i++){const x=12+i*96;
      s+=`<rect x="${x}" y="70" width="86" height="168" rx="10" fill="#fff" opacity=".85"/><rect x="${x}" y="70" width="86" height="12" rx="6" fill="${P[2]}"/><rect x="${x+8}" y="150" width="70" height="8" rx="3" fill="${P[4]}"/><rect x="${x+22}" y="112" width="42" height="30" rx="3" fill="#1c1c24"/><rect x="${x+24}" y="114" width="38" height="24" rx="2" fill="${BOOKC[i*2]}"/><rect x="${x+41}" y="142" width="4" height="8" fill="#1c1c24"/><path d="M${x+10} 150l6-24 8 4" stroke="#444" stroke-width="3" fill="none"/><circle cx="${x+18}" cy="124" r="9" fill="${P[5]}" opacity=".8"/><rect x="${x+26}" y="180" width="34" height="34" rx="14" fill="${P[2]}"/><rect x="${x+38}" y="214" width="10" height="20" fill="#333"/>`;}
    s+=`<rect x="0" y="0" width="400" height="26" fill="#0000000f"/>`+plant(380,240,.9);
  }else if(v===2){ // cafe corner
    s+=`<rect x="20" y="30" width="170" height="130" rx="8" fill="#fff"/><rect x="26" y="36" width="158" height="118" rx="4" fill="url(#sk)"/><path d="M105 36v118M26 95h158" stroke="#fff" stroke-width="4"/><circle cx="60" cy="68" r="12" fill="#fff3b0"/>`;
    s+=floor+shelf(r,230,40,150,130,3,P);
    s+=`<rect x="40" y="170" width="190" height="56" rx="22" fill="${P[2]}"/><rect x="52" y="150" width="166" height="46" rx="18" fill="${P[2]}" opacity=".9"/><rect x="62" y="176" width="40" height="24" rx="10" fill="#fff" opacity=".35"/><rect x="170" y="176" width="40" height="24" rx="10" fill="#fff" opacity=".35"/>`;
    s+=`<rect x="262" y="196" width="100" height="10" rx="4" fill="${P[4]}"/><rect x="306" y="206" width="8" height="32" fill="#0003"/><rect x="300" y="178" width="22" height="18" rx="4" fill="#fff"/><path d="M322 182h6a5 5 0 010 10h-6" stroke="#fff" stroke-width="3" fill="none"/><path d="M306 172q-4-8 0-12M314 172q-4-8 0-12" stroke="#fff" stroke-width="2" fill="none" opacity=".8"/>`+plant(370,232,1.2)+lamp(300,110);
  }else if(v===3){ // exterior
    s=s.replace('fill="url(#w)"','fill="url(#sk)"')+`<circle cx="340" cy="52" r="24" fill="#fff3b0"/><circle cx="60" cy="60" r="22" fill="#fff" opacity=".7"/><circle cx="84" cy="66" r="16" fill="#fff" opacity=".7"/>`;
    s+=`<rect y="250" width="400" height="50" fill="#7d8a93"/><rect y="250" width="400" height="6" fill="#00000022"/>`;
    s+=`<rect x="64" y="70" width="272" height="182" rx="6" fill="${P[0]}"/><rect x="64" y="70" width="272" height="16" fill="${P[2]}"/>`;
    for(let i=0;i<4;i++)for(let j=0;j<2;j++){const lit=r()>.35;s+=`<rect x="${86+i*62}" y="${100+j*58}" width="40" height="40" rx="5" fill="${lit?P[5]:'#8ec5ff'}"/><path d="M${106+i*62} 100v40M86 ${j*58+120}h0" stroke="#fff" stroke-width="3"/>`;}
    s+=`<rect x="172" y="196" width="56" height="56" rx="4" fill="#3a2f2a"/><rect x="176" y="200" width="22" height="52" fill="#8ec5ff" opacity=".7"/><rect x="202" y="200" width="22" height="52" fill="#8ec5ff" opacity=".7"/><path d="M160 196h80l-8-22h-64z" fill="${P[2]}"/>`;
    s+=`<rect x="136" y="148" width="128" height="22" rx="6" fill="#fff"/><text x="200" y="164" font-family="Georgia,serif" font-size="14" font-weight="700" text-anchor="middle" fill="${P[2]}">${esc(String(seed).slice(0,14).toUpperCase())}</text>`;
    s+=`<circle cx="34" cy="226" r="26" fill="#3a9d6b"/><rect x="31" y="240" width="6" height="14" fill="#6b4a2f"/><circle cx="372" cy="230" r="22" fill="#2e8b57"/><rect x="369" y="242" width="6" height="12" fill="#6b4a2f"/>`;
  }else{ // group table
    s+=`<rect x="90" y="40" width="220" height="110" rx="6" fill="#fff"/><path d="M110 70h70M110 90h110M110 110h50" stroke="${P[2]}" stroke-width="4" stroke-linecap="round" opacity=".7"/><circle cx="250" cy="96" r="18" fill="none" stroke="${BOOKC[3]}" stroke-width="4"/>`;
    s+=floor+`<ellipse cx="200" cy="222" rx="110" ry="26" fill="${P[4]}"/><rect x="190" y="228" width="20" height="40" fill="#0003"/>`;
    [[100,196],[300,196],[150,252],[250,252]].forEach((c,i)=>{s+=`<circle cx="${c[0]}" cy="${c[1]}" r="20" fill="${BOOKC[i*2]}"/>`;});
    s+=`<rect x="170" y="202" width="26" height="16" rx="2" fill="#1c1c24"/><rect x="206" y="206" width="22" height="14" rx="2" fill="#fff"/>`+lamp(200,90)+`<path d="M200 0v76" stroke="#0004" stroke-width="2"/>`+plant(36,240,1.1)+plant(368,240,1);
  }
  s+='</svg>';
  return ART[key]='data:image/svg+xml;utf8,'+encodeURIComponent(s);
}



/** Data-URI SVG. variant: 0 reading hall, 1 cubicles, 2 lounge, 3 building outside, 4 group table. */
export function libraryArt(seed: string, variant = 0, palette = 0): string {
  return art(seed, variant, palette);
}

/** Five pictures for a library: uploaded photos first, then illustrations. */
export function libraryImages(name: string, id: number, photos: string[] = []): string[] {
  return [0, 3, 1, 2, 4].map((v, i) => photos[i] ?? art(name, v, id));
}
