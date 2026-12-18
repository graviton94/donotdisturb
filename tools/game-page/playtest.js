// Plays the game page like a finger would and saves frames: node tools/game-page/playtest.js <outDir> [swipes]
const { chromium } = require('playwright');
const out = process.argv[2] || 'build/playtest', N = +(process.argv[3] || 8);
require('fs').mkdirSync(out, { recursive: true });
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 1, hasTouch: true });
  const errors = [];
  p.on('pageerror', e => errors.push('pageerror: ' + e.message));
  p.on('console', m => { if (m.type() === 'error') errors.push('console: ' + m.text()); });
  // skip the title, first-run guide and attendance so the swipes land on the board (the title used to swallow them all)
  await p.goto('http://127.0.0.1:8765/index.html?notitle&noftue&noattend&auto=0');
  await p.waitForTimeout(3000);
  for (let k = 0; k < 5; k++) { await p.evaluate(() => document.querySelectorAll('button').forEach(b => { if (/^\s*(OK|Got it|Skip|Close|확인|건너뛰기|닫기)/.test(b.textContent) && b.offsetParent) b.click(); })); await p.waitForTimeout(500); }
  const before = await (await p.request.get('http://127.0.0.1:8765/api/snapshot')).json();
  await p.screenshot({ path: `${out}/00-start.png` });
  // pick the hinted row (the engine's best move) and drag it left
  for (let i = 1; i <= N; i++) {
    await p.evaluate(() => document.querySelectorAll('#cer button, #acquisition.on button').forEach(b => b.offsetParent && b.click()));   // close a level-up or reward card so the next swipe reaches the board
    await p.waitForTimeout(300);
    const h = await (await p.request.get('http://127.0.0.1:8765/api/hint')).json();
    const st = await (await p.request.get('http://127.0.0.1:8765/api/snapshot')).json();
    const at = await p.evaluate(id => window.__rowAt(id), h.id) || await p.evaluate(id => window.__rowAt(id), st.rows[0].id);
    const y = at.y;   // the row's real centre: rows shrink when there are more than fit (fitRows)
    await p.mouse.move(300, y); await p.mouse.down();
    for (let s = 1; s <= 8; s++) { await p.mouse.move(300 - s * 25, y); await p.waitForTimeout(12); }
    await p.mouse.up();
    for (const [ms, tag] of [[120, 'a'], [350, 'b'], [700, 'c'], [1300, 'd']]) { await p.waitForTimeout(ms - (tag === 'a' ? 0 : 0)); await p.screenshot({ path: `${out}/${String(i).padStart(2, '0')}${tag}.png` }); }
    await p.waitForTimeout(900);
  }
  const after = await (await p.request.get('http://127.0.0.1:8765/api/snapshot')).json();
  if (after.swipes != null && before.swipes != null && after.swipes === before.swipes) errors.push('no swipe reached the board');
  if (after.swipes == null && after.runEarned === before.runEarned) errors.push('no swipe reached the board');
  console.log(errors.length ? errors.join('\n') : 'no errors');
  await b.close();
})();
