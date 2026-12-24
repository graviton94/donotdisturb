// Store screenshots from the real game page, Korean and English: docs/design/brand/screens/<lang>/N-key.jpg (1080x1920).
//   node tools/brand/shots.js [port] [ko|en] [key…]      (needs playwright and a built core: gradle -p core installDist)
// Uses the dev server on that port, or starts one there and stops it afterwards. Captions and the allowed apps: shots.json.
// Only plain phone apps may be seen: other apps are taken out of every answer before the page gets it, and a shot that still
// shows another app's name or icon, or a store's name, fails the run. Open the pictures afterwards: the chain can be a beat earlier or later.
const { chromium } = require('playwright'), { spawn } = require('child_process'), path = require('path'), fs = require('fs');
const root = path.resolve(__dirname, '../..'), args = process.argv.slice(2), read = f => JSON.parse(fs.readFileSync(path.join(root, f), 'utf8'));
const port = args.find(a => /^\d+$/.test(a)) || '8765', U = `http://127.0.0.1:${port}`, D = read('tools/brand/shots.json');
const langs = ['ko', 'en'].filter(l => args.includes(l)), keys = args.filter(a => D.shots.some(s => s.key === a));
const NAME = { ko: read('tools/game-page/i18n/core-catalog.json').apps, en: read('tools/game-page/i18n/core-en.json').apps };
const OFF = [...new Set(Object.keys({ ...NAME.ko, ...NAME.en }))].filter(id => !D.apps.includes(id)), off = new Set(OFF);
const NAMES = [...Object.values(NAME).flatMap(t => OFF.map(id => t[id])).filter(n => n && n.length > 1), 'App Store', 'Google Play'];
const VW = 390, VIEW = 596, SCALE = 916 / VW;   // the picture shows 916x1400 of the phone at its own pixels
const wait = ms => new Promise(f => setTimeout(f, ms)), get = async q => (await fetch(`${U}/api/${q}`)).json();

// ---- answers without the other apps ----
const other = x => typeof x === 'string' ? off.has(x) : !!x && typeof x === 'object' && (off.has(x.id) || off.has(x.app) || Array.isArray(x.missing) && x.missing.some(other));
const plain = o => { if (Array.isArray(o)) { for (let i = o.length; i--;) if (other(o[i])) o.splice(i, 1); else plain(o[i]); } else if (o && typeof o === 'object') for (const k in o) plain(o[k]); return o; };

// ---- game states ----
const START = D.apps.slice(0, 3), DECK = D.apps.slice(0, 6);
let clock = 0;   // the save lives in the last ten minutes, one swipe every 3 s: special stages and fever run at a player's pace
const at = q => get(`${q}${q.includes('?') ? '&' : '?'}now=${clock}`);
async function next() { clock += 3000; const id = (await at('hint')).id; return { id, o: await at('swipe?id=' + id) }; }
async function play(seed, swipes = 0) {   // level 30 with every plain app; the same seed and count give the same board
  clock = Date.now() - 600000; await at('new?seed=' + seed); await at('cheat?level=30&wallet=100000&apps=62,48,55');
  for (const a of D.apps) if (!START.includes(a)) await at('buy?app=' + a);
  await at('setDeck?apps=' + DECK.join());
  for (const [i, a] of DECK.slice(3).entries()) await at(`upgradeN?app=${a}&n=${40 - i * 6}`);
  let s = await at('snapshot');
  for (let i = 0; i < swipes; i++) s = (await next()).o.state;
  return s;
}
const kept = {};
async function find(name, ...tries) {   // the board right before the first swipe that fits, outside special stages and spam; a try that finds none in 25 boards leaves it to the next
  const calm = s => !(s.specialStage?.activeMs > 0) && s.rows.every(r => r.app);
  search: for (const ok of kept[name] ? [] : tries) for (let seed = 1; seed <= 25; seed++) { let s = await play(seed);
    for (let i = 0; i < 90; i++) { const was = s, { id, o } = await next(); if (!o.beats) break;   // the battery ran out: next board
      s = o.state; if (i > 9 && calm(was) && ok({ was, row: was.rows.findIndex(r => r.id === id), chain: o.beats.filter(b => b.t === 'burst').length })) { kept[name] = { seed, i }; break search; } } }
  if (!kept[name]) throw new Error('no board found for the shot: ' + name);
  console.log(`${name}: board ${kept[name].seed}, swipe ${kept[name].i + 1}`); await play(kept[name].seed, kept[name].i);
}
const sheet = k => async p => { await p.evaluate(k => window.__sheet(k), k); await wait(1800); };
// the page clock is stopped (and the game's time with it, see now= below), so a slow computer catches the moment too
let asked = 0;   // answers the page is waiting for: the clock waits for them, step by step
const run = async (p, ms) => { for (let t = 0; t < ms; t += 20) { await p.clock.runFor(20); do await wait(4); while (asked); } };
const freeze = async p => p.clock.pauseAt(new Date(await p.evaluate(() => Date.now() + 1500)));
async function swipe(p, ms) {
  await freeze(p); const g = await p.evaluate(async () => window.__rowAt((await window.__api('hint')).id));
  await p.mouse.move(g.x - 60, g.y); await p.mouse.down(); await p.mouse.move(g.x + 40, g.y, { steps: 3 }); await run(p, 40); await p.mouse.move(g.x + 150, g.y, { steps: 3 }); await run(p, 40); await p.mouse.up();
  await wait(300); await run(p, ms);
}
// key → set: the save, go: the moment on the page, y: where the 596 px window starts, q: page options
const SHOTS = {
  chain: { set: () => find('chain', b => b.chain > 5 && b.row > 0 && b.row < 6, b => b.chain > 3), go: p => swipe(p, 1880), clock: true },
  fever: { set: () => find('fever', b => b.was.fever.ready), go: async p => { await freeze(p); await p.click('#lane .ln-fvb'); await wait(300); await run(p, 340); }, clock: true },
  deck: { set: () => play(5), go: sheet('deck') },
  reset: { set: () => play(5), go: sheet('reset') },
  // the browser's sample week carries a made-up number of players: only the league stays
  week: { set: () => play(5), q: '&crown=12&week', y: 118, go: async p => { await p.waitForSelector('#chres.on #wk-take', { timeout: 30000 }); await wait(3500); await p.evaluate(() => { const e = document.querySelector('.wk-p'); e.textContent = e.textContent.split(' · ')[0]; }); } },
  looks: { set: async () => { await play(5); await get('givePieces?n=900'); for (const c of (await get('panel')).cosmetics.items) if (!c.season) await get('buyCosmetic?id=' + c.id); }, go: sheet('cos') },
  away: { set: () => play(5, 40), go: async p => { await p.evaluate(async () => window.__ret(await window.__api('offline', { ms: 28800000 }), 28800000)); await wait(3500); } },
};

// ---- what a player could read or see in the window ----
const leaks = (p, y) => p.evaluate(({ y, h, names, ok }) => {
  const seen = r => r.width > 0 && r.bottom > y && r.top < y + h && r.right > 0 && r.left < innerWidth, out = [], w = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
  const has = (t, n) => /[a-z]/i.test(n) ? new RegExp('(^|[^A-Za-z])' + n.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '($|[^A-Za-z])').test(t) : t.includes(n);
  for (let n; (n = w.nextNode());) { if (!n.data.trim() || !n.parentElement.checkVisibility({ opacityProperty: true, visibilityProperty: true })) continue; const g = document.createRange(); g.selectNodeContents(n); if (seen(g.getBoundingClientRect())) names.forEach(x => { if (has(n.data, x)) out.push(x); }); }
  document.querySelectorAll('img').forEach(i => { const m = /icons\/(\w+)\.svg/.exec(i.src); if (m && !ok.includes(m[1]) && i.checkVisibility() && seen(i.getBoundingClientRect())) out.push('icon ' + m[1]); });
  return window.__api('snapshot').then(s => [...new Set([...out, ...s.rows.filter(r => r.app && !ok.includes(r.app)).map(r => 'row ' + r.app)])]);
}, { y, h: VIEW, names: NAMES, ok: D.apps });

(async () => {
  let server = null, browser = null; const bad = [];
  if (!await get('snapshot').catch(() => null)) {
    server = spawn(path.join(root, 'core/build/install/notification-cleaner-core/bin/notification-cleaner-core'), ['serve', port, path.join(root, 'app/src/main/assets/game')], { stdio: 'ignore', env: { ...process.env, JAVA_OPTS: '-Xmx512m' }, detached: true });
    for (let i = 0; i < 60 && !await get('snapshot').catch(() => null); i++) await wait(500);
  }
  try {
    browser = await chromium.launch(); const frame = await browser.newPage({ viewport: { width: 1080, height: 1920 } }); await frame.goto('file://' + path.join(__dirname, 'screenshot.html'));
    for (const lang of langs.length ? langs : ['ko', 'en']) for (const [n, shot] of D.shots.entries()) {
      if (keys.length && !keys.includes(shot.key)) continue;
      const S = SHOTS[shot.key], y = S.y || 0; await S.set();
      const c = await browser.newContext({ viewport: { width: VW, height: 844 }, deviceScaleFactor: SCALE }), p = await c.newPage(); p.on('pageerror', e => bad.push(`${lang} ${shot.key}: ${e.message}`));
      await p.route('**/api/**', async r => { asked++; try { const u = r.request().url(), f = await r.fetch(S.clock ? { url: `${u}${u.includes('?') ? '&' : '?'}now=${clock}` } : {}); let j; try { j = plain(await f.json()); } catch (_) { return r.fulfill({ response: f }); } await r.fulfill({ response: f, json: j }); } finally { asked--; } });
      // phones draw the board at 1.5x to stay fast; a still picture can have every pixel
      await p.route('**/index.html*', async r => { const f = await r.fetch(), t = await f.text(), sharp = t.replace('dpr = Math.min(2, d); sdpr = fxLow || QGL1 ? 1 : gl ? Math.min(1.5, d) : dpr;', 'dpr = sdpr = d;'); if (sharp === t) console.log('note: the board resolution rule in the page changed, the board will look soft'); await r.fulfill({ response: f, body: sharp }); });
      // a player who knows the game: no guide, no first-visit notes, no pointing hand
      await p.addInitScript(() => { Object.assign(localStorage, { miruOff: '1', ftue: '9', ft0: '1', 'seen-deck-drag': '1' }); addEventListener('DOMContentLoaded', () => { const s = document.createElement('style'); s.textContent = '#stage-dare,#progress-notice{display:none!important}#fever-banner.go{animation:none!important;opacity:1!important;transform:none!important}'; document.head.appendChild(s); }); });
      if (S.clock) await p.clock.install();
      await p.goto(`${U}/index.html?notitle&noftue&noattend&auto=0&novn&lang=${lang}${S.q || ''}`); await p.waitForFunction(() => window.__sheet && window.__rowAt); await wait(4500);
      await p.evaluate(() => document.querySelector('#acquisition.on button')?.click()); await wait(600);
      await S.go(p);
      const png = await p.screenshot({ clip: { x: 0, y, width: VW, height: VIEW } }), left = await leaks(p, y); left.forEach(x => bad.push(`${lang} ${shot.key}: ${x} is in the picture`));
      await c.close();
      await frame.evaluate(d => window.fill(d), { lang, brand: D.brand[lang], text: shot[lang], accent: shot.accent, img: 'data:image/png;base64,' + png.toString('base64') });
      const dir = path.join(root, 'docs/design/brand/screens', lang), out = path.join(dir, `${n + 1}-${shot.key}.jpg`); fs.mkdirSync(dir, { recursive: true });
      await frame.screenshot({ path: out, type: 'jpeg', quality: 88 }); console.log(path.relative(root, out), Math.round(fs.statSync(out).size / 1024) + ' KB', left.length ? 'NOT CLEAN' : '');
    }
  } finally { if (browser) await browser.close(); if (server) process.kill(-server.pid); }
  if (bad.length) { console.error([...new Set(bad)].join('\n')); process.exit(1); }
})().catch(e => { console.error(e.message); process.exit(1); });
