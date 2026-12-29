// Weekly dungeon screens on made-up answers in the shape of docs/balance/x7-screen-example.json (the core has no dungeon yet).
// serve PORT …, then: node dungeontest.js PORT OUTDIR [lang] [width] [height]
const { chromium } = require('playwright');
const [PORT = '8765', OUT = '', LANG = 'ko', VW = '390', VH = '844'] = process.argv.slice(2);
const CAT = { p: ['Money', 'Social'], pieces: ['Work', 'Daily'], files: ['Daily', 'Media'], data: ['Social', 'Media'] }, PAY = { p: f => ({ p: String(f) + '400000000' }), data: f => ({ data: String(Math.ceil(f * 1.5)) }), files: f => ({ files: String(f * 3) }), pieces: f => ({ pieces: String(Math.ceil(f / 5)) }) };
const POOL = { Work: ['alarm', 'memo', 'papago', 'duo', 'glints'], Daily: ['weather', 'flash', 'recorder', 'airbnb', 'ctaxi'], Money: ['calc', 'momo', 'pay', 'mall', 'paypal'], Social: ['phone', 'sms', 'contacts', 'zalo', 'reddit'], Media: ['camera', 'gallery', 'music', 'bigo', 'pin'] };
const app = (id, i, k) => ({ id, peak: 142 - i * 13, stars: [3, 2, 0, 1, 0][i], mutation: null, currentLevel: 1, baseCategory: k });
const dungeon = (id, best, left, x = {}) => {
  const eligibleApps = CAT[id].flatMap(k => POOL[k].map((a, i) => app(a, i, k))); if (id === 'pieces') eligibleApps.push({ id: 'game_monster', peak: 104, stars: 5, mutation: { grade: 1, category: 'Daily', synergyActive: true }, currentLevel: 0, baseCategory: 'Game' });
  const autoDeck = eligibleApps.slice(0, 3).concat(eligibleApps.slice(5, 7)).map(a => a.id);
  return { dungeonId: id, unlocked: true, unlockLevel: 30, categories: CAT[id], entriesLeft: left, entriesTotal: 3, bestEver: best, session: null,
    floors: Array.from({ length: 10 }, (_, i) => best - 3 + i).filter(f => f > 0).map(f => ({ floor: f, goalP: '1000000000', recommendedPower: f < 37 ? 4500 + 750 * (f - 1) : 30750 + 250 * (f - 36), gate: f % 5 === 0, reward: PAY[id](f), weeklyCleared: f === best, canSweep: f === best && left > 0 })),
    deck: { slots: 5, minSize: id === 'p' ? 3 : 4, eligibleApps, autoDeck, selectedIds: autoDeck.slice(), power: best > 100 ? 56100 : 9900, synergyKinds: CAT[id] }, ...x };
};
const week = () => ({ weekId: '2026-W53', nextResetUtc: new Date(Date.now() + 2.7e8).toISOString(), revision: 14, dungeons: [dungeon('p', 137, 1, { unlockLevel: 25 }), dungeon('files', 6, 3, { unlockLevel: 40 }), dungeon('pieces', 7, 2, { unlockLevel: 60 }), dungeon('data', 0, 3, { unlocked: false, unlockLevel: 80 })] });
(async () => {
  const b = await chromium.launch(), bad = [], p = await b.newPage({ viewport: { width: +VW, height: +VH }, deviceScaleFactor: OUT ? 2 : 1 }), ok = (n, v) => { if (!v) bad.push(n); };
  p.on('pageerror', e => bad.push('error ' + e.message)); p.on('requestfailed', r => bad.push('missing ' + r.url())); p.on('response', r => r.status() === 404 && bad.push('404 ' + r.url()));
  let has = false; await p.route('**/api/meta*', async r => { const q = await r.fetch(), o = await q.json(); if (has) o.dungeon = week(); await r.fulfill({ response: q, json: o }); });
  await p.goto(`http://127.0.0.1:${PORT}/index.html?lang=${LANG}&notitle&noftue&novn&noattend&auto=0`); await p.waitForFunction(() => window.__sheet); await p.waitForTimeout(1500);
  const shot = async n => { await p.waitForTimeout(500);
    (await p.evaluate(() => [...document.querySelectorAll('.dg-card b,.dg-card u,.dg-card p,.dg-card p span,.dg-el,.dg-rm span,.dg-rm b,.dg-box h4,.dg-box em,.dg-lv,.dg-rul b,.dg-hero b,.dg-tm,.dg-ln b,.dg-ln em,.dg-go small,.dg-vs b,.dg-vs small,.dg-lf,.dg-gf b,#sheet .dg-two .mbtn,.dg-pt h3,.dg-pt .bg,.cr-go .mbtn,.ch-tabs button,.dg-hd small')].filter(e => { const r = e.getBoundingClientRect(), g = document.createRange(); if (!r.width) return false; g.selectNodeContents(e); const t = g.getBoundingClientRect(); return t.right > r.right + 1.5 || r.right > innerWidth + 1 || e.matches('p') && t.height > 40; }).map(e => e.className + ' ' + e.textContent.trim()))).forEach(t => bad.push(n + ' cut: ' + t));
    if (OUT) await p.screenshot({ path: `${OUT}/${n}.png` }); };
  const T = s => p.evaluate(q => document.querySelector(q)?.textContent || '', s), tap = s => p.evaluate(q => document.querySelector(q).click(), s), on = () => p.evaluate(() => document.getElementById('chres').classList.contains('on'));
  await p.evaluate(() => __sheet('chal')); await p.waitForTimeout(700); ok('no tab without dungeon data', !await p.$('[data-chtab=dun]'));
  await p.evaluate(() => __sheet('dungeon')); await p.waitForTimeout(500); ok('falls back to the daily tab', await p.$('[data-chtab=day].on'));
  has = true; await p.evaluate(() => __load()); await p.evaluate(() => __sheet('dungeon')); await p.waitForTimeout(700);
  ok('first visit card', await on()); await shot('d1'); await tap('#dg-z'); ok('closes', !await on());
  ok('four cards, one locked', await p.$$eval('.dg-card', a => a.length === 4 && a.filter(x => x.matches('.lk')).length === 1)); await shot('d2');
  // the fake core: remembers what it is asked and answers in the same shape
  await p.evaluate(() => { window.asked = []; __dg(async (op, a) => { asked.push([op, a]); const w = JSON.parse(JSON.stringify(__dungeon())), d = w.dungeons.find(x => x.dungeonId === a.dungeonId); w.revision++;
    if (op === 'saveDeck') d.deck.selectedIds = a.ids.split(',').filter(Boolean); if (op === 'autoDeck') d.deck.selectedIds = d.deck.autoDeck; let result;
    if (op === 'sweep') { d.entriesLeft--; if (!d.entriesLeft) d.floors.forEach(f => f.canSweep = false); result = { floor: a.floor, cleared: true, ratioBp: 10000, received: d.floors.find(f => f.floor === a.floor).reward }; }
    if (op === 'finish') { d.session = null; d.entriesLeft--; result = { floor: 9, cleared: false, ratioBp: 7830, received: { files: '10' } }; }
    return { ok: true, dungeon: w, result }; }); });
  await tap('[data-dg=pieces]'); await p.waitForTimeout(300); ok('opens at the next floor', /8/.test(await T('.dg-rm.on b'))); await shot('d3');
  await tap('.dg-rm.far'); await p.waitForTimeout(200); ok('a floor out of reach stays shut', /8/.test(await T('.dg-rm.on b')));
  await tap('.dg-rm.ok'); await p.waitForTimeout(200); ok('a cleared floor can be picked', /7/.test(await T('.dg-rm.on b'))); await tap('[data-dgf="8"]'); await p.waitForTimeout(200);
  await tap('#dg-go'); await p.waitForTimeout(100); ok('start asks for the picked floor', await p.evaluate(() => { const [o, a] = asked[asked.length - 1]; return o === 'start' && a.floor === 8 && a.dungeonId === 'pieces' && a.revision === 14; }));
  await tap('[data-dgdeck]'); await p.waitForTimeout(300); await shot('d4');
  ok('best deck is on already', await p.$eval('#dg-auto', x => x.disabled));
  await tap('.dg-dk [data-dgapp=alarm]'); await p.waitForTimeout(200); ok('an app comes out', await p.$$eval('.dg-box:nth-of-type(2) [data-dgapp], .dg-in', a => a.length) && await p.$$eval('.dg-in', a => a.length === 4)); ok('a short deck can still start', await p.$eval('#dg-go', x => !x.disabled)); await shot('d5');
  await tap('.dg-dk .dg-in[data-dgapp]'); await p.waitForTimeout(200); ok('three apps are too few for this dungeon', await p.$eval('#dg-go', x => x.disabled)); ok('the button says how many', /4/.test(await T('#dg-go') + await p.$eval('#dg-go', x => x.dataset.why || x.title || x.parentNode.textContent))); await tap('#dg-auto'); await p.waitForTimeout(200); await tap('.dg-dk [data-dgapp=alarm]'); await p.waitForTimeout(200);
  await tap('.dg-dk [data-dgapp=game_monster]'); await p.waitForTimeout(200); ok('another goes in', await p.$$eval('.dg-in', a => a.length === 5));
  const n = await p.evaluate(() => asked.length); await tap('.dk-t:not(.dg-in):not(.syn)[data-dgapp]'); await p.waitForTimeout(200); ok('a full deck asks to take one out', await p.evaluate(() => asked.length) === n);
  for (let i = 0; i < 5; i++) { await tap('.dg-dk .dg-in[data-dgapp]'); await p.waitForTimeout(120); } ok('an empty deck cannot start', await p.$eval('#dg-go', x => x.disabled));
  await p.evaluate(() => { const d = __dungeon().dungeons.find(x => x.dungeonId === 'pieces'); window.keep = d.deck.eligibleApps; d.deck.eligibleApps = []; __sheet('dungeon'); }); await p.waitForTimeout(500); await tap('[data-dg=pieces]'); await p.waitForTimeout(200); await tap('[data-dgdeck]'); await p.waitForTimeout(200); ok('no apps: the way to the shop', await p.$('.dg-nil + #dg-shop')); await shot('d13'); await p.evaluate(() => { __dungeon().dungeons.find(x => x.dungeonId === 'pieces').deck.eligibleApps = window.keep; __sheet('dungeon'); }); await p.waitForTimeout(500); await tap('[data-dg=pieces]'); await p.waitForTimeout(200); await tap('[data-dgdeck]'); await p.waitForTimeout(200);
  await tap('#dg-auto'); await p.waitForTimeout(200); ok('best deck', await p.$('.dg-in[data-dgapp=alarm]'));
  await tap('.dg-back'); await p.waitForTimeout(200); await tap('#dg-sweep'); await p.waitForTimeout(500); ok('claimed', await on()); await shot('d6'); await tap('#dg-z'); await p.waitForTimeout(200); ok('back to the list', await p.$('.dg-card'));
  // a run left in the middle, and one that failed
  await p.evaluate(() => { const d = __dungeon().dungeons.find(x => x.dungeonId === 'files'); d.session = { sessionId: 's', floor: 9, canResume: true, movesTotal: 10, movesLeft: 3, earnedP: '78000000000', goalP: '177827941004' }; __sheet('dungeon'); }); await p.waitForTimeout(600);
  await tap('[data-dg=files]'); await p.waitForTimeout(300); await shot('d7'); await tap('#dg-go'); await p.waitForTimeout(100); ok('resume', await p.evaluate(() => asked[asked.length - 1][0] === 'resume'));
  await tap('#dg-drop'); await p.waitForTimeout(300); await shot('d12'); await tap('#cf-no'); await p.waitForTimeout(200); ok('staying asks nothing', await p.evaluate(() => asked[asked.length - 1][0] === 'resume')); await tap('#dg-drop'); await p.waitForTimeout(200); await tap('#cf-ok'); await p.waitForTimeout(500); ok('a miss pays a part and spends an entry', /10/.test(await T('.dg-gf b')) && await p.evaluate(() => __dungeon().dungeons.find(x => x.dungeonId === 'files').entriesLeft === 2)); ok('failed card', /78%/.test(await T('.dg-pt .bg'))); await shot('d8'); await tap('#dg-a'); await p.waitForTimeout(300); ok('to the deck', await p.$('#dg-auto'));
  await p.evaluate(() => { __dungeon().dungeons.forEach(d => { d.entriesLeft = 0; d.floors.forEach(f => f.canSweep = false); }); __sheet('dungeon'); }); await p.waitForTimeout(600); ok('all done', await p.$$eval('.dg-card.end', a => a.length === 3)); await shot('d9');
  await tap('[data-dg=p]'); await p.waitForTimeout(300); ok('a tower with no top: ten floors on the bar', await p.$$eval('.dg-rl em', a => a.map(x => x.textContent).join()) === '135,140'); ok('nothing left this week', await p.$eval('#dg-go', x => x.disabled)); await shot('d10');
  await tap('.dg-back'); await p.waitForTimeout(200); await tap('[data-chtab=week]'); await p.waitForTimeout(500); ok('other tabs still open', await p.$('#contest-go'));
  await p.evaluate(() => __dgResult({ floor: 8, cleared: true, ratioBp: 10000, received: { pieces: '2' }, first: { pieces: '3' } }, 7)); await shot('d11');
  await b.close(); console.log(bad.length ? 'FAILED\n' + bad.join('\n') : 'dungeon ok'); process.exit(bad.length ? 1 : 0);
})().catch(e => { console.log('FAILED ' + e.message); process.exit(1); });
