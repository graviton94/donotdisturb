// The weekly dungeon against the real core. The dungeon is off in the game, so the server must be started with DND_DUNGEON_TEST=1 and without a save path:
// DND_DUNGEON_TEST=1 … serve PORT …, then: node dungeonrealtest.js PORT [OUTDIR] [lang] [width] [height]
const { chromium } = require('playwright');
const [PORT = '8765', OUT = '', LANG = 'ko', VW = '390', VH = '844'] = process.argv.slice(2);
(async () => {
  const get = async q => (await fetch(`http://127.0.0.1:${PORT}/api/${q}`)).json(), bad = [], ok = (n, v) => { if (!v) bad.push(n); };
  await get('new?seed=5'); await get('cheat?level=24'); ok('locked at 24', !(await get('meta')).dungeon); await get('cheat?level=45');
  ok('two open, two locked', (await get('meta')).dungeon?.dungeons.map(d => +d.unlocked).join('') === '1100'); await get('growthFixture?kind=mutation');   // there the data deck is too weak for floor 1 and the P deck clears it
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: +VW, height: +VH }, deviceScaleFactor: OUT ? 2 : 1 });
  p.on('pageerror', e => bad.push('error ' + e.message)); p.on('response', r => r.status() >= 400 && bad.push(r.status() + ' ' + r.url()));
  await p.addInitScript(() => localStorage.setItem('seen-dungeon', '1'));
  await p.goto(`http://127.0.0.1:${PORT}/index.html?lang=${LANG}&notitle&noftue&novn&noattend&auto=0`); await p.waitForFunction(() => window.__sheet); await p.waitForTimeout(1500);
  const shot = async n => { if (OUT) await p.screenshot({ path: `${OUT}/${n}.png` }); }, tap = async s => { await p.waitForSelector(s, { timeout: 8000 }).catch(() => { throw Error('nothing to tap: ' + s); }); await p.evaluate(q => document.querySelector(q).click(), s); };
  const run = () => p.evaluate(() => __dgRun()), T = s => p.evaluate(q => document.querySelector(q)?.textContent || '', s), took = [];
  p.on('requestfinished', r => r.url().includes('op=move') && took.push(r.timing().responseEnd));
  const swipe = async (i = 4) => {
    await p.waitForFunction(() => !__dbg.locked() && __dbg.plate.phase === 'idle' && !document.querySelector('#cer'), null, { timeout: 15000 }); if (!await run() || (await run()).over) return;
    const y = await p.evaluate(i => { const g = __rowGeo(), r = document.querySelector('canvas').getBoundingClientRect(); return r.top + (g.row0 + g.pitch * (i + .5)) * r.height / g.h; }, i);
    await p.mouse.move(VW * .3, y); await p.mouse.down(); for (let k = 1; k < 7; k++) await p.mouse.move(VW * (.3 + k * .09), y); await p.mouse.up(); await p.waitForTimeout(350); };
  const open = async id => { await p.evaluate(() => __sheet('dungeon')); await tap(`#sheet.open [data-dg=${id}]`); await p.waitForTimeout(300); }, card = () => p.waitForSelector('#chres.on .dg-pt', { timeout: 25000 });
  const own = async () => { const s = await get('snapshot'); return { wallet: s.wallet, energy: s.energy, level: s.level, rows: JSON.stringify(s.rows.map(r => r.id)) }; };
  await p.evaluate(() => __load()); await p.waitForTimeout(1200); if (await p.$('#acquisition.on')) { await tap('#acquisition [data-aq-ok]'); await p.waitForFunction(() => !document.querySelector('#acquisition.on')); await p.waitForTimeout(700); }   // today's pass data
  const before = await own(); await open('data'); await shot('real-floor'); const left = (id = 'data') => p.evaluate(id => __dungeon().dungeons.find(d => d.dungeonId === id).entriesLeft, id); ok('three entries', await left() === 3);
  await tap('#sheet.open #dg-go'); await p.waitForSelector('#dgh'); await p.waitForTimeout(1500); ok('a full board', (await run()).ids.length > 6); ok('ten swipes', (await run()).left === 10); ok('an entry spent', await left() === 2); await shot('real-run');
  await p.evaluate(() => __load()); await p.waitForTimeout(300); ok('the panel leaves the run alone', (await run())?.left === 10);
  await swipe(); const n = (await run())?.left; ok('one swipe less', n === 9);
  {
    await tap('#dgh-x'); await p.waitForSelector('#sheet.open #dg-drop', { timeout: 12000 }); await p.waitForTimeout(400); const now = await own();
    ok('outside, the main board is as it was', now.rows === before.rows && now.energy >= before.energy && now.level === before.level);
    await tap('#sheet.open #dg-go'); await p.waitForSelector('#dgh'); await p.waitForTimeout(700); ok('goes on where it was', (await run()).left === n); ok('going on is free', await left() === 2);
  }
  for (let k = 0; k < 14 && await run() && !(await run()).over && !await p.$('#chres.on'); k++) await swipe(3 + k % 4);
  await card(); await p.waitForTimeout(600); await shot('real-miss'); ok('a miss says how far it got', /^\d+%$/.test((await T('.dg-pt .bg')).trim()) && !(await T('.dg-pt .bg')).startsWith('100')); ok('no empty gift', !(await p.$$eval('.dg-gf b', x => x.some(e => !e.textContent.trim())))); ok('no level-up came along', !await p.$('#cer'));
  // a floor that is cleared, with no P income to be paid from
  await p.evaluate(() => document.getElementById('chres').classList.remove('on')); await open('p'); await tap('#sheet.open #dg-go'); await p.waitForSelector('#dgh'); await p.waitForTimeout(900);
  for (let k = 0; k < 12 && await run() && !(await run()).over && !await p.$('#chres.on'); k++) await swipe(3 + k % 4);
  await card(); await p.waitForTimeout(600); await shot('real-clear'); ok('cleared, and it says so without a reward', (await T('.dg-pt .bg')).trim().length > 1 && !/%/.test(await T('.dg-pt .bg'))); ok('no empty gift', !(await p.$$eval('.dg-gf b', x => x.some(e => !e.textContent.trim()))));
  // giving up
  await p.evaluate(() => document.getElementById('chres').classList.remove('on')); await open('data'); await tap('#sheet.open #dg-go'); await p.waitForSelector('#dgh'); await p.waitForTimeout(900); await tap('#dgh-x'); await tap('#sheet.open #dg-drop'); await tap('#cf-ok'); await card(); ok('gave up: a card, an entry gone', /0%/.test(await T('.dg-pt .bg')) && await left() === 1);
  // the core stops playing the run behind the page's back: the board must not stay stuck
  await p.evaluate(() => document.getElementById('chres').classList.remove('on')); await open('data'); await tap('#sheet.open #dg-go'); await p.waitForSelector('#dgh'); await p.waitForTimeout(1200);
  await p.evaluate(async () => { const q = await __api('meta'), s = q.dungeon.dungeons.find(d => d.dungeonId === 'data').session; await __api('dungeon', { op: 'finish', dungeonId: 'data', revision: q.dungeon.revision, sessionId: s.sessionId }); await __load(); });
  await swipe(); await p.waitForFunction(() => !document.getElementById('dgh') && !__dgRun(), null, { timeout: 20000 }).catch(() => bad.push('stuck on a run that is gone'));
  await b.close(); console.log(`moves answered in ${took.map(x => Math.round(x)).join(' ')} ms`); console.log(bad.length ? 'FAILED\n' + bad.join('\n') : 'real dungeon ok'); process.exit(bad.length ? 1 : 0);
})().catch(e => { console.log('FAILED ' + e.message); process.exit(1); });
