// The ladder when it is not full: no answer, not signed in, nobody yet, only me, two of us; each tab's own rule picture; a league gained before the app was closed.
// Needs a fresh dev server on a growth port (8771) for the fixture. GAME_TEST_URL=http://127.0.0.1:8771 node tools/game-page/ranktest.js <outDir>
const { chromium } = require('playwright'), fs = require('fs');
const out = process.argv[2], URL0 = process.env.GAME_TEST_URL || 'http://127.0.0.1:8771'; fs.mkdirSync(out, { recursive: true });
const errors = [], ok = (c, m) => { if (!c) errors.push(m); };
(async () => {
  const b = await chromium.launch(), page = async () => { const p = await (await b.newContext({ viewport: { width: 360, height: 640 } })).newPage(); p.on('pageerror', e => errors.push(e.message)); return p; };
  const open = async (p, q = '') => { await p.goto(URL0 + '/index.html?notitle&noftue&noattend&auto=0&novn&lang=en' + q); await p.waitForFunction(() => window.__sheet); await p.waitForTimeout(900); };
  await fetch(URL0 + '/api/new?seed=5'); await fetch(URL0 + '/api/cheat?level=60');
  const want = { off: [0, 0], guest: [3, 1], first: [3, 3], solo: [3, 2], few: [3, 1] };   // steps on the podium, empty ones among them
  await Promise.all(Object.keys(want).map(async k => {
    const p = await page(); await open(p, '&rank=' + k); await p.evaluate(() => { document.querySelector('#acquisition.on button')?.click(); window.__sheet('contest'); });
    for (const tab of ['week', 'day']) {
      if (tab === 'day') { const was = await p.evaluate(() => document.querySelector('.first-sheet-help')?.textContent || ''); await p.evaluate(() => document.querySelector('[data-chtab=day]').click()); await p.waitForTimeout(150); const now = await p.evaluate(() => document.querySelector('.first-sheet-help')?.textContent || ''); ok(was && now && was !== now, `${k}: the daily tab shows the contest's rule picture`); }
      await p.waitForSelector(k === 'off' ? '.rk-off' : '.lg-ladder', { timeout: 6000 }).catch(() => errors.push(`${k} ${tab}: nothing where the ladder stands`)); await p.waitForTimeout(250);
      const r = await p.evaluate(() => ({ steps: document.querySelectorAll('#rank-list .ct-pod>div').length, seats: document.querySelectorAll('#rank-list .seat').length, prize: document.querySelectorAll('#rank-list .ct-pod .lg-pz').length, login: !!document.getElementById('rank-in'), cut: [...document.querySelectorAll('#sheet-b .gr-pw b,#rank-list .seat span,.rk-off b,.rk-off button')].filter(e => e.scrollWidth > e.clientWidth + 1 || e.getClientRects().length && getComputedStyle(e).display === 'block' && e.matches('.gr-pw b') && e.offsetHeight > 30).map(e => e.textContent) }));
      ok(r.steps === want[k][0] && r.seats === want[k][1] && r.prize === r.steps, `${k} ${tab}: podium ${JSON.stringify(r)}`); ok(r.login === (k === 'guest'), `${k} ${tab}: sign-in button`); ok(!r.cut.length, `${k} ${tab}: cut ${r.cut}`);
      await p.evaluate(() => document.getElementById('rank-list').scrollIntoView({ block: 'end' })); await p.screenshot({ path: `${out}/${k}-${tab}.png` });
    }
    if (k === 'off') { await p.click('#rank-again'); await p.waitForTimeout(400); ok(await p.evaluate(() => !!document.querySelector('#rank-again:not([disabled])')), 'try again leaves nothing to press'); }
    await p.close();
  }));
  await fetch(URL0 + '/api/growthFixture?kind=mutation'); const lg = (await (await fetch(URL0 + '/api/meta')).json()).contest.league, p = await page();
  await open(p); await p.evaluate(l => { localStorage.lgSeen = l - 1; }, lg); await open(p);
  await p.waitForSelector('#acquisition.on .lu', { timeout: 9000 }).catch(() => errors.push('the league gained before the restart is never celebrated')); await p.waitForTimeout(1800); await p.screenshot({ path: out + '/league.png' });
  await p.evaluate(() => document.querySelector('[data-lu-go]')?.click()); await p.waitForSelector('.lg-ladder', { timeout: 6000 }).catch(() => errors.push('the league card does not lead to the ladder')); ok(await p.evaluate(() => localStorage.lgSeen) === String(lg), 'the league would be celebrated again');
  console.log(errors.length ? errors.join('\n') : 'no errors'); await b.close(); process.exitCode = errors.length ? 1 : 0;
})();
