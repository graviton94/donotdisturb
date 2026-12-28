// Playing a dungeon floor. The core has no dungeon board yet, so this borrows the weekly contest's real board and only adds state.dungeonRun, moves and results in the agreed shape.
// serve PORT …, then: node dungeonruntest.js PORT [OUTDIR] [lang] [width] [height]
const { chromium } = require('playwright');
const [PORT = '8765', OUT = '', LANG = 'ko', VW = '390', VH = '844'] = process.argv.slice(2);
const floors = (id, best) => Array.from({ length: 20 }, (_, i) => ({ floor: i + 1, goalP: '1', recommendedPower: 4500 + 1350 * i, gate: (i + 1) % 5 === 0, reward: { [id]: String(3 * (i + 1)) }, weeklyCleared: i + 1 === best, canSweep: false }));
const week = () => ({ weekId: 'w', nextResetUtc: new Date(Date.now() + 2.7e8).toISOString(), revision: 1, dungeons: [['p', 9, ['Work', 'Daily']], ['files', 6, ['Daily', 'Media']]].map(([id, best, categories]) => ({ dungeonId: id, unlocked: true, unlockLevel: 25, categories, entriesLeft: 3, entriesTotal: 3, floorCount: 20, bestEver: best, session: null, floors: floors(id, best),
  deck: { slots: 5, eligibleApps: ['alarm', 'memo', 'weather', 'flash'].map((a, i) => ({ id: a, peak: 90 - i * 9, stars: 1, mutation: null, currentLevel: 1, baseCategory: i < 2 ? 'Work' : 'Daily' })), autoDeck: ['alarm', 'memo', 'weather', 'flash'], selectedIds: ['alarm', 'memo', 'weather', 'flash'], power: 14100, synergyKinds: categories } })) });
(async () => {
  await fetch(`http://127.0.0.1:${PORT}/api/cheat?level=40`);
  const b = await chromium.launch(), bad = [], p = await b.newPage({ viewport: { width: +VW, height: +VH }, deviceScaleFactor: OUT ? 2 : 1 }), ok = (n, v) => { if (!v) bad.push(n); };
  p.on('pageerror', e => bad.push('error ' + e.message)); p.on('response', r => r.status() === 404 && bad.push('404 ' + r.url()));
  let saved = week(); await p.exposeFunction('keepWeek', w => { saved = JSON.parse(w); });
  await p.route('**/api/meta*', async r => { const q = await r.fetch(), o = await q.json(); o.dungeon = saved; await r.fulfill({ response: q, json: o }); });
  await p.addInitScript(() => localStorage.setItem('seen-dungeon', '1'));
  await p.goto(`http://127.0.0.1:${PORT}/index.html?lang=${LANG}&notitle&noftue&novn&noattend&auto=0`); await p.waitForFunction(() => window.__sheet); await p.waitForTimeout(1500);
  const shot = async n => { if (OUT) await p.screenshot({ path: `${OUT}/${n}.png` }); }, tap = async s => { await p.waitForSelector(s, { timeout: 5000 }).catch(() => { throw Error('nothing to tap: ' + s); }); await p.evaluate(q => document.querySelector(q).click(), s); }, T = s => p.evaluate(q => document.querySelector(q)?.textContent || '', s);
  const cut = n => p.evaluate(() => [...document.querySelectorAll('#dgh small,#dgh b,#dgh .dg-el,#dgh button')].filter(e => { const r = e.getBoundingClientRect(), h = document.getElementById('dgh').getBoundingClientRect(), g = document.createRange(); g.selectNodeContents(e); const t = g.getBoundingClientRect(); const x = document.getElementById('dgh-x').getBoundingClientRect(), v = document.querySelector('#dgh .mv').getBoundingClientRect(); return t.height && !e.matches('.gt') && (e.matches('button') ? t.right > x.right || t.left < x.left : e.closest('.mv') ? t.right > v.right || t.left < v.left : t.right > x.left - 2 || r.right > x.left - 2 || t.left < v.right) || r.bottom > h.bottom; }).map(e => e.textContent)).then(l => l.length && bad.push(n + ' cut: ' + l.join(' | ')));
  await p.evaluate(() => {
    let run = null, last = null; window.asked = []; window.goalAt = 0;
    const dress = st => { const s = Object.assign({}, st, { dungeonRun: Object.assign({}, run) }); delete s.contest; return s; };
    __dg(async (op, a) => { asked.push([op, a]); const w = JSON.parse(JSON.stringify(__dungeon())), d = w.dungeons.find(x => x.dungeonId === a.dungeonId); w.revision++; let o, state, result;
      const settle = (cleared, bp) => { result = { sessionId: run.sessionId, dungeonId: a.dungeonId, floor: run.floor, cleared, ratioBp: bp, received: { [a.dungeonId]: cleared ? '30' : '10' } }; if (cleared) { d.bestEver = Math.max(d.bestEver, run.floor); } d.session = null; };
      if (op === 'start') { o = await __api('contestStart', { practice: 1 }); d.entriesLeft--; run = { sessionId: 's1', dungeonId: a.dungeonId, floor: a.floor, movesTotal: 10, movesLeft: window.moves || 10, earnedP: '0', goalP: window.goal, goalPShort: '1.2B' }; last = o.state; state = dress(last); }
      if (op === 'move') { if (window.weekOver) { settle(false, 1200); keepWeek(JSON.stringify(w)); await __api('contestEnd'); return { ok: false, reason: 'week', dungeon: w, result }; }
        o = await __api('swipe', { id: a.id }); if (!o.ok) return o; run.movesLeft--; run.earnedP = String(BigInt(run.earnedP) + BigInt(o.earned)); run.earnedPShort = undefined; last = o.state; state = dress(last);
        const won = BigInt(run.earnedP) >= BigInt(run.goalP); if (won || !run.movesLeft) { settle(won, won ? 10000 : 4200); await __api('contestEnd'); } }
      if (op === 'pause') { d.session = Object.assign({ canResume: true }, run); await __api('contestEnd'); }
      if (op === 'resume') { o = await __api('contestStart', { practice: 1 }); last = o.state; state = dress(last); d.session = null; }
      await keepWeek(JSON.stringify(w)); return Object.assign({}, o, { ok: true, dungeon: w, state, result }); }); });
  const run = () => p.evaluate(() => __dgRun()), idle = () => p.waitForFunction(() => !__dbg.locked() && __dbg.plate.phase === 'idle', null, { timeout: 15000 }), card = () => p.waitForSelector('#chres.on .dg-pt', { timeout: 20000 });
  const swipe = async (i = 4) => { await idle(); const ids = (await run()).ids, y = await p.evaluate(i => { const g = __rowGeo(), r = document.querySelector('canvas').getBoundingClientRect(); return r.top + (g.row0 + g.pitch * (i + .5)) * r.height / g.h; }, i), a = await p.evaluate(() => asked.length); if (ids[i] == null) throw Error('no row'); await p.mouse.move(120, y); await p.mouse.down(); await p.mouse.move(200, y, { steps: 3 }); await p.mouse.move(330, y, { steps: 3 }); await p.mouse.up(); await p.waitForFunction(n => asked.length > n, a, { timeout: 4000 }); };
  const open = async (goal, moves) => { await p.evaluate(([g, m]) => { window.goal = g; window.moves = m; __sheet('dungeon'); }, [goal, moves]); await p.waitForTimeout(500); await tap('#sheet.open [data-dg=p]'); await p.waitForTimeout(250); await tap('#sheet.open #dg-go'); await p.waitForSelector('#dgh', { timeout: 5000 }); await p.waitForTimeout(350); };
  const wallet0 = await p.evaluate(async () => (await __api('snapshot')).wallet);
  // a floor that fails after two swipes
  await open('1' + '0'.repeat(40), 3); ok('the board is a run', (await run()).left === 3 && /10/.test(await T('#dgh p b'))); await shot('r1'); await p.waitForTimeout(1300); await cut('start'); await shot('r2');
  ok('nothing of the contest shows', await p.evaluate(() => getComputedStyle(document.getElementById('chud')).display === 'none' && !document.getElementById('ct-rule')));
  ok('the lane clears the box', await p.evaluate(() => { const l = document.getElementById('lane').getBoundingClientRect(), h = document.getElementById('dgh').getBoundingClientRect(); return l.height > 10 && l.top >= h.bottom && l.top < h.bottom + 24; }));
  await swipe(); ok('a move asks the dungeon, not the main board', await p.evaluate(() => { const [o, a] = asked[asked.length - 1]; return o === 'move' && a.sessionId === 's1' && a.id != null && a.dungeonId === 'p'; })); await idle(); ok('one swipe less', /2/.test(await T('#dgh .mv b'))); await cut('after a swipe'); await shot('r3');
  // stepping out and back in
  await tap('#dgh-x'); await p.waitForSelector('#sheet.open #dg-drop', { timeout: 6000 }); await p.waitForTimeout(500); ok('out: the main board is back', !await run() && !await p.$('#dgh') && await p.evaluate(() => !document.body.className.match(/chal|dg-on|contest/))); await shot('r4');
  await tap('#sheet.open #dg-go'); await p.waitForSelector('#dgh', { timeout: 5000 }); await p.waitForTimeout(600); ok('goes on with what was left', (await run()).left === 2);
  await swipe(); await tap('#dgh-x'); await p.waitForSelector('#sheet.open #dg-drop', { timeout: 8000 }).catch(() => bad.push('leaving while the board moves is forgotten')); await p.waitForTimeout(400); await tap('#sheet.open #dg-go'); await p.waitForSelector('#dgh', { timeout: 5000 }); await p.waitForTimeout(500); ok('one swipe left after leaving in the middle', (await run()).left === 1);
  await swipe(5); await card(); await p.waitForTimeout(500); ok('a miss says how far it got', /42%/.test(await T('.dg-pt .bg')) && !await p.$('#dgh')); await shot('r5'); await tap('#dg-a'); await p.waitForTimeout(300); ok('to the deck', await p.$('#dg-auto'));
  // a floor that is cleared before the swipes run out
  await open('1', 10); let n = 0; while (!(await run())?.over && n++ < 10) { await swipe(3 + n % 4); await p.waitForTimeout(150); if (!await run()) break; }
  await p.waitForFunction(() => document.querySelector('#dgh.full') || document.querySelector('#chres.on'), null, { timeout: 15000 }); await shot('r6'); await card(); await p.waitForTimeout(500); ok('cleared, a new best', /30/.test(await T('.dg-pt .bg')) && await p.$('.dg-go .hi')); await shot('r7');
  await tap('#dg-z'); await p.waitForSelector('#dgh', { timeout: 6000 }); ok('straight on to the next floor', /11/.test(await T('#dgh p b')));
  // the week turned over in the middle
  await p.evaluate(() => { window.weekOver = true; }); await p.waitForTimeout(500); await swipe(); await card(); ok('a run cut off by Monday still ends with a card', /12%/.test(await T('.dg-pt .bg'))); await tap('#dg-a'); await p.waitForTimeout(400);
  ok('the main wallet is untouched', await p.evaluate(async w => (await __api('snapshot')).wallet === w, wallet0));
  await b.close(); console.log(bad.length ? 'FAILED\n' + bad.join('\n') : 'dungeon run ok'); process.exit(bad.length ? 1 : 0);
})().catch(e => { console.log('FAILED ' + e.message); process.exit(1); });
