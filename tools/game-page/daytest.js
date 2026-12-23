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
  await p.evaluate(() => { window.__zero = []; const f = CanvasRenderingContext2D.prototype.fillText, zero = new RegExp('^\\+?0\\s*(' + String.fromCharCode(0xC810) + '|P)$|^\\+0$'); CanvasRenderingContext2D.prototype.fillText = function (t, ...a) { if (window.__chal() && zero.test(t)) window.__zero.push(t); return f.call(this, t, ...a); }; document.getElementById('chal-go').click(); });
  await p.waitForFunction(() => !!window.__chal(), null, { timeout: 5000 }); await p.waitForTimeout(700); let seen = false;
  for (let i = 0; i < 14; i++) {
    const h = await p.evaluate(() => window.__api('hint')), g = h.id == null ? null : await p.evaluate(id => window.__rowAt(id), h.id);
    if (g) { await p.mouse.move(g.x - 60, g.y); await p.mouse.down(); await p.mouse.move(g.x + 40, g.y, { steps: 3 }); await p.mouse.move(g.x + 150, g.y, { steps: 3 }); await p.mouse.up(); }
    await p.waitForTimeout(420); if (i > 1 && await miru()) seen = true;
  }
  ok((await p.evaluate(() => window.__chal()?.left ?? 0)) < 40, 'no swipe was played'); ok(!seen, 'Miru stands on the run');
  const zero = await p.evaluate(() => window.__zero); ok(!zero.length, 'the run shows an empty amount: ' + zero.slice(0, 3)); await p.screenshot({ path: out + '/1-run.png' });
  await p.evaluate(() => document.getElementById('chud-x').click()); await p.waitForSelector('#chres.on .cr-parts', { timeout: 9000 }).catch(() => errors.push('no result')); await p.waitForSelector('#cr-rank .ct-up', { timeout: 5000 }).catch(() => errors.push('no place on the result')); await p.waitForTimeout(900); await p.screenshot({ path: out + '/2-result.png' });
  ok(await p.evaluate(() => { const num = e => Number(e.textContent.replace(/\D/g, '')), n = [...document.querySelectorAll('#chres .cr-parts b')].map(num); return n.length === 2 && n[0] + n[1] === num(document.getElementById('cr-v')); }), 'the result does not add up');
  ok(await p.evaluate(() => !document.querySelector('#chres .cr-tu')), 'the time ran out after a stop');
  console.log(errors.length ? errors.join('\n') : 'no errors'); await b.close(); process.exitCode = errors.length ? 1 : 0;
})();
