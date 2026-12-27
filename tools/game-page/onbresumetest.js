// The first story survives a closed app: at every step the page is closed and opened again (through the title, as on a phone),
// the same step comes back with something to press, and the story still reaches its end. Needs a fresh dev server.
// GAME_TEST_URL=http://127.0.0.1:8765 node tools/game-page/onbresumetest.js [outDir]
const { chromium } = require('playwright'), fs = require('fs');
const out = process.argv[2], U = process.env.GAME_TEST_URL || 'http://127.0.0.1:8765'; if (out) fs.mkdirSync(out, { recursive: true });
const errors = [], seen = [], ok = (c, m) => { if (!c) errors.push(m); };
(async () => {
  await fetch(U + '/api/new?seed=5');
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 360, height: 800 }, reducedMotion: 'reduce' }); p.on('pageerror', e => errors.push(e.message));
  const at = () => p.evaluate(() => window.__onb?.() || {});
  const enter = async () => { await p.locator('#boot-go').waitFor({ state: 'visible', timeout: 20000 }); await p.evaluate(() => document.getElementById('boot-go').click()); await p.waitForFunction(() => document.getElementById('boot').hidden, null, { timeout: 15000 }); };
  // what the player can act on: Miru's box, the row to swipe, or the level-up card
  const shown = () => p.evaluate(() => { const v = document.querySelector('#vn'), l = document.querySelector('.l3-ok'); const up = e => e && !e.hidden && e.getClientRects().length > 0; return { box: up(v) && !!v.querySelector('.vn-tx')?.textContent.trim(), card: up(l), row: window.__onb().rowId }; });
  const again = async step => {
    await p.goto('about:blank'); await p.goto(U + '/index.html?noattend&auto=0&lang=ko'); await enter();
    let s = {}, v = {}; const t0 = Date.now();
    while (Date.now() - t0 < 9000) { s = await at(); v = await shown(); if (s.step === step && (step === 'wait' || step === 'swipe' ? step === 'wait' || v.row : v.box || v.card)) break; await p.waitForTimeout(150); }
    ok(s.step === step, `${step}: came back at ${s.step}`); ok(step === 'wait' || (step === 'swipe' ? v.row : v.box || v.card), `${step}: nothing to press after coming back ${JSON.stringify(v)}`);
    seen.push(`${step} ${Date.now() - t0}ms`); if (out) await p.screenshot({ path: `${out}/${step}.png` });
  };
  const move = async from => {   // one step on, the way a player does it
    const t0 = Date.now();
    while ((await at()).step === from && Date.now() - t0 < 15000) {
      await p.evaluate(() => { const v = document.querySelector('#vn'), l = document.querySelector('.l3-ok'); if (l) l.click(); else if (!v.hidden) v.querySelector('.vn-box').click(); });
      await p.waitForTimeout(450);
    }
    ok((await at()).step !== from, `${from}: stuck`);
  };
  const swipe = async id => { const g = await p.evaluate(id => window.__rowAt(id), id); await p.mouse.move(g.x - 60, g.y); await p.mouse.down(); await p.mouse.move(g.x + 150, g.y, { steps: 7 }); await p.mouse.up(); };
  await p.goto(U + '/index.html?noattend&auto=0&lang=ko'); await enter(); await p.waitForFunction(() => window.__onb?.().step === 'greet');
  for (let n = 0; n < 24; n++) {
    const { step } = await at(); if (!step || step === 'done') break;
    if (step === 'swipe_animating') { await again('praise'); if (errors.length) break; continue; }   // closed while the first pop plays: the swipe counts, the story goes on
    await again(step); if (errors.length) break;
    if (step === 'swipe') { const v = await shown(); await swipe(v.row); await p.waitForFunction(() => window.__onb().step !== 'swipe', null, { timeout: 8000 }).catch(() => errors.push('swipe: not taken')); await p.waitForTimeout(400); }
    else if (step === 'wait') {   // free play until the first level-up card; the minute of quiet play is counted down for the test
      await p.evaluate(() => { const s = JSON.parse(localStorage['onboarding-v3']); s.left = 1500; localStorage['onboarding-v3'] = JSON.stringify(s); }); await p.goto('about:blank'); await p.goto(U + '/index.html?noattend&auto=0&lang=ko'); await enter();
      for (let i = 0; i < 30 && (await at()).step === 'wait'; i++) { await p.waitForTimeout(500); const h = await p.evaluate(() => window.__api('hint')); if (h.id && await p.evaluate(id => window.__rowAt(id), h.id)) await swipe(h.id); await p.waitForTimeout(1800); }
      ok((await at()).step !== 'wait', 'wait: the first level-up never came');
    } else await move(step);
  }
  ok((await at()).step === 'done', `ended at ${(await at()).step}`);
  await p.goto('about:blank'); await p.goto(U + '/index.html?noattend&auto=0&lang=ko'); await enter(); await p.waitForTimeout(1500); ok(!(await shown()).box || (await at()).step !== 'greet', 'the story started over after its end');
  console.log(JSON.stringify({ seen, errors })); await b.close(); process.exitCode = errors.length ? 1 : 0;
})();
