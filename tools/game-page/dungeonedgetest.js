// Weekly dungeon screens at the edges, on made-up answers: the very first floor, a new ten, floor 200 and beyond, numbers far past a Number, a run found again after the app restarts, and a refused start.
// serve PORT …, then: node dungeonedgetest.js PORT [OUTDIR] [lang] [width] [height]
const { chromium } = require('playwright');
const [PORT = '8765', OUT = '', LANG = 'ko', VW = '360', VH = '640'] = process.argv.slice(2);
const HUGE = '9'.repeat(75), power = f => f < 37 ? 4500 + 750 * (f - 1) : 30750 + 250 * (f - 36);
const dungeon = (id, best, pay, x = {}) => ({ dungeonId: id, unlocked: true, unlockLevel: 25, categories: ['Work', 'Daily'], entriesLeft: 3, entriesTotal: 3, bestEver: best, session: null,
  floors: Array.from({ length: 10 }, (_, i) => best - 3 + i).filter(f => f > 0).map(f => ({ floor: f, goalP: HUGE, recommendedPower: power(f), gate: f % 5 === 0, reward: { [id]: pay }, weeklyCleared: false, canSweep: false })),
  deck: { slots: 5, minSize: 3, eligibleApps: ['alarm', 'memo', 'weather', 'flash'].map((a, i) => ({ id: a, peak: 900 - i * 90, stars: 5, mutation: null, currentLevel: 1, baseCategory: i < 2 ? 'Work' : 'Daily' })), autoDeck: ['alarm', 'memo', 'weather', 'flash'], selectedIds: ['alarm', 'memo', 'weather', 'flash'], power: 71750, synergyKinds: ['Work', 'Daily'] }, ...x });
const week = () => ({ weekId: 'w', nextResetUtc: new Date(Date.now() + 2.7e8).toISOString(), revision: 3, dungeons: [dungeon('files', 0, '1'), dungeon('pieces', 10, '2'), dungeon('p', 199, HUGE), dungeon('data', 1204, '123456', { session: { sessionId: 's', floor: 1205, canResume: true, movesTotal: 10, movesLeft: 1, earnedP: '1' + '0'.repeat(74), goalP: HUGE } })] });
(async () => {
  const b = await chromium.launch(), bad = [], p = await b.newPage({ viewport: { width: +VW, height: +VH }, deviceScaleFactor: OUT ? 2 : 1 }), ok = (n, v) => { if (!v) bad.push(n); };
  p.on('pageerror', e => bad.push('error ' + e.message)); p.on('response', r => r.status() === 404 && bad.push('404 ' + r.url()));
  await p.route('**/api/meta*', async r => { const q = await r.fetch(), o = await q.json(); o.dungeon = week(); await r.fulfill({ response: q, json: o }); }); await p.addInitScript(() => localStorage.setItem('seen-dungeon', '1'));
  const boot = async () => { await p.goto(`http://127.0.0.1:${PORT}/index.html?lang=${LANG}&notitle&noftue&novn&noattend&auto=0`); await p.waitForFunction(() => window.__sheet); await p.waitForTimeout(1300); await p.evaluate(() => __sheet('dungeon')); await p.waitForTimeout(600); };
  const T = s => p.evaluate(q => document.querySelector(q)?.textContent || '', s), tap = s => p.evaluate(q => document.querySelector(q).click(), s);
  const look = async n => { await p.waitForTimeout(400); (await p.evaluate(() => [...document.querySelectorAll('#sheet.open *,#chres.on *')].filter(e => { if (![...e.childNodes].some(c => c.nodeType === 3 && c.data.trim())) return false; const r = e.getBoundingClientRect(), g = document.createRange(); if (!r.width) return false; g.selectNodeContents(e); const t = g.getBoundingClientRect(); return t.right > innerWidth - 4 || t.right > r.right + 1.5 || /NaN|undefined|Infinity|\d{16}|e\+\d/.test(e.textContent); }).map(e => (e.className || e.tagName) + ' ' + e.textContent.trim().slice(0, 60)))).forEach(t => bad.push(n + ': ' + t)); if (OUT) await p.screenshot({ path: `${OUT}/${n}.png` }); };
  const open = async (id, floor, marks) => { await tap(`[data-dg=${id}]`); await p.waitForTimeout(250); ok(id + ' opens at floor ' + floor, (await T('.dg-rm.on b')).replace(/\D/g, '') === String(floor)); const m = await p.$$eval('.dg-rl em', a => a.map(x => x.textContent.replace(/\D/g, '')).join()); ok(`${id} bar ${m}, wanted ${marks}`, m === marks); await look('e-' + id); };
  await boot(); await look('e-list'); ok('four cards', (await p.$$('.dg-card')).length === 4);
  await open('files', 1, '5,10'); ok('nothing below the first floor', !await p.$('.dg-rm.ok') && !await p.$('#dg-sweep')); await tap('.dg-back');
  await open('pieces', 11, '15,20'); await tap('.dg-back'); await open('p', 200, '195,200');
  // the core says no: nothing starts, the entry stays, the button works again
  await p.evaluate(() => { window.asked = 0; __dg(async () => { asked++; return { ok: false, reason: 'revision', dungeon: __dungeon() }; }); }); await tap('#dg-go'); await p.waitForTimeout(600);
  ok('a refused start opens no board', !await p.$('#dgh') && await p.evaluate(() => asked === 1 && __dungeon().dungeons[2].entriesLeft === 3)); ok('and can be tried again', await p.$eval('#dg-go', x => !x.disabled)); await tap('.dg-back');
  // the run is still there after a restart
  await boot(); await open('data', 1205, '1205,1210'); ok('goes on instead of starting', await p.$('#dg-drop')); await p.evaluate(() => { window.asked = []; __dg(async (op, a) => { asked.push([op, a.sessionId]); return { ok: false, reason: 'x', dungeon: __dungeon() }; }); }); await tap('#dg-go'); await p.waitForTimeout(300); ok('asks for the same run', await p.evaluate(() => asked[0].join() === 'resume,s'));
  await p.evaluate(h => __dgResult({ floor: 200, cleared: true, ratioBp: 10000, received: { p: h } }, 199), HUGE); await look('e-won'); await p.evaluate(h => __dgResult({ floor: 1205, cleared: false, ratioBp: 9999, received: { p: h } }, 1204), HUGE); await look('e-lost');
  await b.close(); console.log(bad.length ? 'FAILED\n' + bad.join('\n') : 'dungeon edges ok'); process.exit(bad.length ? 1 : 0);
})().catch(e => { console.log('FAILED ' + e.message); process.exit(1); });
