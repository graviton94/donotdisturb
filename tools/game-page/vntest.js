// Miru's normal-proportion scenes: core signals split by tier (full scene / SD corner line / merged receipt), a full scene
// opens once, taps page through it, a reload does not repeat it, and an old device queue keeps only full keys.
// Starts its own fresh save (/api/new?seed=5, no cheat), so it runs the same alone or after other tests. node tools/game-page/vntest.js <outDir>
const { chromium } = require('playwright');
const out = process.argv[2]; if (out) require('fs').mkdirSync(out, { recursive: true });
(async () => {
  await fetch('http://127.0.0.1:8765/api/new?seed=5');   // a used save (open scene, queued signals) changes which tier each key lands in
  const b = await chromium.launch({ executablePath: process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH });
  const p = await b.newPage({ viewport: { width: 390, height: 844 } });
  const errors = []; p.on('pageerror', e => errors.push(e.message)); p.on('console', m => m.type() === 'error' && !m.location().url.endsWith('/favicon.ico') && errors.push(m.text()));
  const boot = async () => { await p.goto('http://127.0.0.1:8765/index.html?nopace&notitle&auto=0&lang=ko&noftue'); await p.waitForTimeout(3500);
    await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.waitForTimeout(300);
    await p.evaluate(() => document.querySelector('#scrim')?.click()); await p.waitForTimeout(400); };
  await boot();
  // swipe the top rows through the page's own api() so the reply passes the scene hook
  const got = [];
  for (let i = 0; i < 40 && !got.length; i++) {
    const r = await p.evaluate(async () => { const st = await __api('snapshot'); const row = st.rows.find(x => x.kind !== 'Call') || st.rows[0]; const o = await __api('swipe', { id: row.id }); return (o.miruScenes || []).map(s => s.key); });
    got.push(...r);
  }
  console.log('signals', got.join(','));
  await p.waitForTimeout(1500);
  // merged: receipt only, no scene, no line
  await p.evaluate(() => window.__scene('unlock_pro')); await p.waitForTimeout(1600);
  if ((await p.evaluate(() => window.__vn())).open) errors.push('merged key opened a scene');
  // sd: one line from the corner sticker, never the scene
  await p.evaluate(() => window.__scene('unlock_reset'));
  const sd = await p.waitForFunction(() => { const a = document.querySelector('#miru .ab'); return /g05/.test(a?.src || '') && document.querySelector('#miru .ax span')?.textContent; }, null, { timeout: 25000 }).then(() => true).catch(() => false);
  if (out) await p.screenshot({ path: `${out}/0-sd.png` });
  if (!sd) errors.push('sd line with g05 did not show'); if ((await p.evaluate(() => window.__vn())).open) errors.push('sd key opened a scene');
  await p.waitForTimeout(4500);
  // full: the scene
  await p.evaluate(() => window.__scene('milestone_25')); await p.waitForFunction(() => window.__vn().open, null, { timeout: 15000 }).catch(() => 0); await p.waitForTimeout(600);
  const v1 = await p.evaluate(() => window.__vn());
  console.log('scene', JSON.stringify(v1));
  if (out) await p.screenshot({ path: `${out}/1-scene.png` });
  if (!v1.open) errors.push('scene did not open');
  for (let i = 0; i < 12 && (await p.evaluate(() => window.__vn().open)); i++) { await p.click('#vn .vn-box'); await p.waitForTimeout(350); }
  if (out) await p.screenshot({ path: `${out}/2-closed.png` });
  const pending = (await p.evaluate(() => window.__vn())).queue;
  await boot(); await p.waitForFunction(() => window.__vn().open, null, { timeout: 8000 }).catch(() => {});
  const v15 = await p.evaluate(() => window.__vn());
  console.log('pending before reload', pending.join(','), '-> shown after reload', v15.cur);
  if (pending.length && v15.cur !== pending[0]) errors.push('queued scene lost on reload');
  for (let i = 0; i < 40 && (await p.evaluate(() => { const v = window.__vn(); return v.open || v.queue.length; })); i++) { await p.evaluate(() => document.querySelector('#vn .vn-skip')?.click()); await p.waitForTimeout(800); }
  await boot(); await p.waitForTimeout(2500);
  const v2 = await p.evaluate(() => window.__vn());
  console.log('after reload', JSON.stringify(v2));
  if (v2.open && v1.cur === v2.cur) errors.push('scene repeated after reload');
  // an older build's device queue: only full keys survive the load
  await p.evaluate(() => localStorage.setItem('vnQ', JSON.stringify([{ id: 'x1', key: 'unlock_pro' }, { id: 'x2', key: 'unlock_deck' }, { id: 'x4', key: 'tutorial_done' }, { id: 'x3', key: 'first_down' }])));
  await p.goto('http://127.0.0.1:8765/index.html?novn&notitle&auto=0&lang=ko&noftue'); await p.waitForTimeout(2500);
  const mq = await p.evaluate(() => window.__vn().queue);
  console.log('migrated queue', mq.join(','));
  if (mq.join(',') !== 'first_down') errors.push('old queue not cleaned: ' + mq.join(','));
  console.log(errors.length ? errors.join('\n') : 'no errors');
  if (errors.length) process.exitCode = 1;
  await b.close();
})();
