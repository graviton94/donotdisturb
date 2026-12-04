// Closed-test telemetry: play a fresh game for a bit and list what was sent (browser keeps events in window.__trk).
// Run after /api/new?seed=5. node tools/game-page/cttest.js <outDir>
const { chromium } = require('playwright');
const out = process.argv[2]; require('fs').mkdirSync(out, { recursive: true });
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 390, height: 844 } });
  const errors = []; p.on('pageerror', e => errors.push(e.message));
  await p.goto('http://127.0.0.1:8765/index.html?novn&notitle&auto=0&lang=ko&noftue'); await p.waitForTimeout(3500);
  await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.waitForTimeout(300);
  await p.evaluate(() => document.querySelector('#scrim')?.click()); await p.waitForTimeout(400);
  for (let i = 0; i < 25; i++) {
    const h = await p.evaluate(async () => { const r = await fetch('/api/hint').then(r => r.json()); return window.__dbg.rowY(r.id); });
    const y = h > 0 ? h + 30 : 330;
    await p.mouse.move(100, y); await p.mouse.down(); for (let x = 110; x < 330; x += 30) { await p.mouse.move(x, y); await p.waitForTimeout(8); } await p.mouse.up();
    await p.waitForTimeout(900);
    await p.evaluate(() => document.querySelector('#l3:not([hidden]) .l3-ok')?.click()); await p.waitForTimeout(200);
    if (i % 6 === 5 && await p.$('#next-cta:not([hidden])')) { await p.click('#next-cta', { timeout: 3000 }).catch(() => {}); await p.waitForTimeout(900); await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.evaluate(() => document.querySelector('#sheet-x')?.click()); await p.waitForTimeout(400); }
  }
  const trk = await p.evaluate(() => window.__trk || []);
  const ct = trk.filter(([, f]) => f && f.ct_version === 1);
  const names = {}; ct.forEach(([n]) => names[n] = (names[n] || 0) + 1);
  console.log(JSON.stringify(names));
  const bad = ct.filter(([, f]) => !f.session_id || f.input_ready_elapsed_ms == null || Object.keys(f).length > 25);
  if (bad.length) errors.push('missing common fields or >25 params: ' + JSON.stringify(bad[0]));
  for (const need of ['game_session_start', 'first_swipe', 'level_up', 'ct_next_action_shown']) if (!names[need]) errors.push('no ' + need);
  console.log(JSON.stringify(ct.find(([n]) => n === 'level_up')));
  require('fs').writeFileSync(out + '/events.json', JSON.stringify(trk, null, 1));
  console.log(errors.length ? errors.join('\n') : 'no errors');
  await b.close();
})();
