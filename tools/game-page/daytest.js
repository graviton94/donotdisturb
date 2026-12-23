// Daily challenge: the board shows what the day's rule counts (never an empty amount), Miru keeps off the run and off the start button,
// and the result adds up and says the place. Needs a fresh dev server on a growth port (8771 or 8782) for the fixture. GAME_TEST_URL=http://127.0.0.1:8765 node tools/game-page/daytest.js <outDir>
const { chromium } = require('playwright'), fs = require('fs');
const out = process.argv[2], URL0 = process.env.GAME_TEST_URL || 'http://127.0.0.1:8765'; fs.mkdirSync(out, { recursive: true });
const errors = [], ok = (c, m) => { if (!c) errors.push(m); };
(async () => {
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 360, height: 780 } }); p.on('pageerror', e => errors.push(e.message));
  await fetch(URL0 + '/api/growthFixture?kind=mutation');   // one app far ahead of the rest: most bursts are too small to move the points
  await p.goto(URL0 + '/index.html?notitle&noftue&noattend&auto=0&novn&lang=ko'); await p.waitForTimeout(2600); await p.evaluate(() => document.querySelector('#acquisition.on button')?.click());
  const miru = () => p.evaluate(() => { const e = document.getElementById('miru'), m = e.getBoundingClientRect(); return m.width > 0 && m.left < innerWidth - 4 && m.right > 4 && !!e.querySelector('.ax > span').textContent && !e.getAnimations().length; });
  await p.evaluate(() => window.__sheet('chal')); await p.waitForSelector('#rank-list .me', { timeout: 6000 }).catch(() => errors.push('my row is not on the daily ladder')); await p.waitForTimeout(2300);
  ok(!(await miru()), 'Miru stands on the start button'); await p.screenshot({ path: out + '/0-sheet.png' });
  await p.evaluate(() => { window.__zero = []; window.__drawn = 0; window.__near = 999; const zero = /^\+?0(\D*)$/, at = {};
    window.__dbg.words((t, x, y) => { if (!window.__chal()) return; window.__drawn++; if (zero.test(t.trim())) window.__zero.push(t);
      const k = /^\d+\S* \S+ \S+!$/.test(t) ? 'streak' : /^\S+ \u00d7[\d.]+$/.test(t) ? 'syn' : ''; if (!k) return; at[k] = [y, performance.now()]; const a = at.streak, b = at.syn; if (a && b && Math.abs(a[1] - b[1]) < 12) window.__near = Math.min(window.__near, Math.abs(a[0] - b[0])); });
    document.getElementById('chal-go').click(); });
  await p.waitForFunction(() => !!window.__chal(), null, { timeout: 5000 }); await p.waitForTimeout(700); let seen = false;
  for (let i = 0; i < 14; i++) {
    const h = await p.evaluate(() => window.__api('hint')), g = h.id == null ? null : await p.evaluate(id => window.__rowAt(id), h.id);
    if (g) { await p.mouse.move(g.x - 60, g.y); await p.mouse.down(); await p.mouse.move(g.x + 40, g.y, { steps: 3 }); await p.mouse.move(g.x + 150, g.y, { steps: 3 }); await p.mouse.up(); }
    await p.waitForTimeout(420); if (i > 1 && await miru()) seen = true;
  }
  ok((await p.evaluate(() => window.__chal()?.left ?? 0)) < 40, 'no swipe was played'); ok(!seen, 'Miru stands on the run');
  const zero = await p.evaluate(() => window.__zero); ok(!zero.length, 'the run shows an empty amount: ' + zero.slice(0, 3)); ok(await p.evaluate(() => window.__drawn > 200), 'the test reads no words from the board'); ok(await p.evaluate(() => window.__near >= 14), 'the streak line covers the synergy tag'); await p.screenshot({ path: out + '/1-run.png' });
  await p.evaluate(() => document.getElementById('chud-x').click()); await p.waitForSelector('#chres.on .cr-parts', { timeout: 9000 }).catch(() => errors.push('no result')); await p.waitForSelector('#cr-rank .ct-up', { timeout: 5000 }).catch(() => errors.push('no place on the result')); await p.waitForTimeout(900); await p.screenshot({ path: out + '/2-result.png' });
  ok(await p.evaluate(() => { const num = e => Number(e.textContent.replace(/\D/g, '')), n = [...document.querySelectorAll('#chres .cr-parts b')].map(num); return n.length === 2 && n[0] + n[1] === num(document.getElementById('cr-v')); }), 'the result does not add up');
  ok(await p.evaluate(() => !document.querySelector('#chres .cr-tu')), 'the time ran out after a stop');
  // fever week: the pill is the switch while the bolt is full, and a run without a fever says what was left on the table
  const q = await b.newPage({ viewport: { width: 360, height: 780 } }), d = 864e5; q.on('pageerror', e => errors.push(e.message)); let at = Date.now(); while (Math.floor((Math.floor(at / d) + 3) / 7) % 3 !== 2) at += 7 * d; const off = at - Date.now();
  await q.addInitScript(o => { const D = Date, n = D.now; class X extends D { constructor(...a) { a.length ? super(...a) : super(n() + o); } static now() { return n() + o; } } window.Date = X; }, off);
  await q.route('**/api/**', r => { const u = new URL(r.request().url()); u.searchParams.set('now', String(Date.now() + off)); r.continue({ url: u.href }); });
  await fetch(URL0 + '/api/new?seed=5'); await fetch(URL0 + '/api/cheat?level=60'); await q.goto(URL0 + '/index.html?notitle&noftue&noattend&auto=0&novn&lang=ko'); await q.waitForTimeout(2300); await q.evaluate(() => document.querySelector('#acquisition.on button')?.click());
  const go = async () => { await q.evaluate(() => window.__sheet('contest')); await q.waitForSelector('#contest-go:not([disabled])', { timeout: 6000 }); await q.evaluate(() => document.getElementById('contest-go').click()); await q.waitForSelector('#ct-fv', { state: 'visible', timeout: 6000 }).catch(() => errors.push('no fever switch in the fever week')); await q.waitForTimeout(500); };
  const one = async () => { const h = await q.evaluate(() => window.__api('hint')), g = await q.evaluate(id => window.__rowAt(id), h.id); await q.mouse.move(g.x - 60, g.y); await q.mouse.down(); await q.mouse.move(g.x + 150, g.y, { steps: 5 }); await q.mouse.up(); await q.waitForTimeout(2200); };
  const end = async () => { await q.evaluate(() => document.getElementById('chud-x').click()); await q.waitForSelector('#chres.on .cr-parts', { timeout: 9000 }).catch(() => errors.push('no contest result')); };
  await go(); await q.screenshot({ path: out + '/3-fever.png' }); await one(); await end(); ok(await q.evaluate(() => !!document.querySelector('.cr-parts .fever.no')), 'the unused fever is not on the result'); await q.waitForTimeout(1800); await q.screenshot({ path: out + '/4-nofever.png' }); await q.evaluate(() => document.getElementById('chres-ok').click()); await q.waitForTimeout(700);
  await go(); { const r = await q.locator('#ct-fv').boundingBox(); await q.mouse.click(r.x + r.width / 2, r.y + r.height / 2); } await q.waitForSelector('#ct-fv', { state: 'hidden', timeout: 4000 }).catch(() => errors.push('the switch stays after the fever started')); await q.waitForTimeout(400); await q.screenshot({ path: out + '/5-on.png' }); await one(); await end(); ok(await q.evaluate(() => !!document.querySelector('.cr-parts .fever:not(.no)')), 'the fever paid nothing');
  console.log(errors.length ? errors.join('\n') : 'no errors'); await b.close(); process.exitCode = errors.length ? 1 : 0;
})();
