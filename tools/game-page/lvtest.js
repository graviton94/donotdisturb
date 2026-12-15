// Level-up v3: swipe a fresh game until a reply carries levelUp, then the card shows once the board is free.
// Run after /api/new?seed=5. node tools/game-page/lvtest.js <outDir> [lang]
const { chromium } = require('playwright');
const out = process.argv[2], lang = process.argv[3] || 'ko'; require('fs').mkdirSync(out, { recursive: true });
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 390, height: 844 } });
  const errors = []; p.on('pageerror', e => errors.push(e.message)); p.on('console', m => m.type() === 'error' && errors.push(m.text()));
  await p.goto(`http://127.0.0.1:8765/index.html?novn&nopace&notitle&auto=0&lang=${lang}&noftue`); await p.waitForTimeout(3500);
  await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.waitForTimeout(300);
  await p.evaluate(() => document.querySelector('#scrim')?.click()); await p.waitForTimeout(400);
  const from = +(process.argv[4] || 0); if (from) await fetch('http://127.0.0.1:8765/api/cheat?level=' + from);
  let shots = 0, mini = 0;
  for (let i = 0; i < 120 && shots < 2; i++) {
    const u = await p.evaluate(async () => { const st = await __api('snapshot'); const row = st.rows.find(x => x.kind !== 'Call') || st.rows[0]; const o = await __api('swipe', { id: row.id }); return o.levelUp ? o.levelUp.unlocks.length : -1; });
    if (u < 0) continue;
    await p.waitForSelector('#l3:not([hidden]),#l3m:not([hidden])', { timeout: 4000 }).catch(() => {});
    if (!mini && await p.$('#l3m:not([hidden])')) { await p.waitForTimeout(500); await p.screenshot({ path: `${out}/mini-${lang}.png` }); mini = 1; }
    if (await p.$('#l3:not([hidden])')) { await p.waitForTimeout(4500); await p.screenshot({ path: `${out}/lv${++shots}-${lang}.png` }); await p.waitForSelector('#cer[data-ready] .l3-ok', { timeout: 8000 }).catch(() => {}); await p.click('#cer .l3-ok'); await p.waitForTimeout(500); }
  }
  if (!shots) errors.push('no level-up card');
  console.log(errors.length ? errors.join('\n') : 'no errors', shots, mini);
  await b.close();
})();
