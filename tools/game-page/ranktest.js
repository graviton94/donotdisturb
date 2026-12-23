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
  await p.waitForSelector('#acquisition.on .lu', { timeout: 25000 }).catch(() => errors.push('the league gained before the restart is never celebrated')); await p.evaluate(() => { window.__medal({ id: 'combo', tier: 3 }); window.__medal({ id: 'note', tier: 1 }); }); await p.waitForTimeout(1800); await p.screenshot({ path: out + '/league.png' });
  const medals = () => p.evaluate(() => document.querySelectorAll('#toasts .medal').length); ok(!(await medals()), 'a medal hides behind the league card');
  await p.evaluate(() => document.querySelector('[data-lu-go]')?.click()); await p.waitForSelector('.lg-ladder', { timeout: 6000 }).catch(() => errors.push('the league card does not lead to the ladder')); ok(await p.evaluate(() => localStorage.lgSeen) === String(lg), 'the league would be celebrated again');
  // the picked player stays the goal on the result while still ahead
  await p.waitForSelector('#rank-list [data-rv="15"]', { timeout: 6000 }).catch(() => errors.push('no 15th row')); await p.screenshot({ path: out + '/ladder.png' }); await p.evaluate(() => document.querySelector('#rank-list [data-rv="15"]').click()); await p.waitForTimeout(300); await p.evaluate(() => document.getElementById('rv-pick').click()); await p.waitForSelector('.ct-nx.pick', { timeout: 5000 }).catch(() => errors.push('the pick is not on the page'));
  ok(await p.evaluate(() => { const m = document.querySelector('.ct-nx.pick>.pk')?.getBoundingClientRect(), t = document.querySelector('.ct-nx.pick>div:last-child>span')?.getBoundingClientRect(); return m && t && m.right <= t.left + 1 ? '' : JSON.stringify([m, t]); }) === '', 'the target mark covers the name');
  await p.evaluate(() => document.getElementById('contest-go').click()); await p.waitForFunction(() => !!window.__chal(), null, { timeout: 6000 }); await p.waitForTimeout(900);
  { const h = await p.evaluate(() => window.__api('hint')), g = await p.evaluate(id => window.__rowAt(id), h.id); await p.mouse.move(g.x - 60, g.y); await p.mouse.down(); await p.mouse.move(g.x + 150, g.y, { steps: 5 }); await p.mouse.up(); await p.waitForTimeout(2400); }
  await p.evaluate(() => document.getElementById('chud-x').click()); await p.waitForSelector('#chres.on .cr-c.pick .rk-f', { timeout: 9000 }).catch(() => errors.push('the picked player is not on the result')); await p.waitForTimeout(1500); await p.screenshot({ path: out + '/pick.png' });
  ok(await p.evaluate(() => { const c = document.querySelector('.cr-c.pick'), R = c?.getBoundingClientRect().right; return !!c && [...c.querySelectorAll('.fit1')].every(e => e.getBoundingClientRect().right <= R && e.scrollWidth <= e.clientWidth + 1); }), 'the picked player does not fit on the result');
  await p.evaluate(() => { document.getElementById('chres').classList.remove('on'); window.__sheet('ach'); }); await p.waitForTimeout(500); await p.evaluate(() => document.querySelector('[data-achtab=all]')?.click()); await p.waitForTimeout(300);
  { const a = await p.evaluate(() => [...document.querySelectorAll('#sheet .ach .medal path')].map(e => e.getAttribute('d'))); ok(a.length === 9 && new Set(a).size === 9, 'achievements share a picture: ' + a.length); }
  ok(!(await medals()), 'a medal shows over a sheet'); await p.evaluate(() => document.getElementById('sheet-x').click());   // both medals waited for the board, and come one by one
  await p.waitForSelector('#toasts .medal', { timeout: 9000 }).catch(() => errors.push('the medal never came')); ok(await medals() === 1, 'medals pile up'); await p.waitForFunction(() => document.querySelector('#toasts .medal')?.classList.contains('t1'), null, { timeout: 9000 }).catch(() => errors.push('the second medal never came'));
  // the last day of the week: a running clock, a call to play while runs are left, and when the results come once they are gone
  const mon = Math.ceil((Date.now() - 4 * 864e5) / 6048e5) * 6048e5 + 4 * 864e5;
  for (const [k, before, left] of [['mid', 77, 0], ['last', 14, 3], ['done', 9, 0], ['shut', .5, 3]]) {
    const d = mon - before * 36e5 - Date.now(), q = await page();
    await q.addInitScript(([o, l]) => { const D = Date, n = D.now; class X extends D { constructor(...a) { a.length ? super(...a) : super(n() + o); } static now() { return n() + o; } } window.Date = X; localStorage.setItem('contest-left', JSON.stringify({ day: Math.floor((n() + o) / 864e5), left: l })); }, [d, left]);
    await q.route('**/api/**', r => { const u = new URL(r.request().url()); u.searchParams.set('now', String(Date.now() + d)); r.continue({ url: u.href }); });
    await open(q); await q.evaluate(() => { document.querySelector('#acquisition.on button')?.click(); window.__sheet('contest'); }); await q.waitForSelector('#ct-end b', { timeout: 6000 });
    const read = () => q.evaluate(() => ({ end: document.querySelector('#ct-end').textContent, red: !!document.querySelector('#ct-end.last'), go: document.getElementById('contest-go').textContent, line: document.getElementById('ct-lt').textContent, pips: document.querySelectorAll('.ct-pips .on').length }));
    const r1 = await read(); await q.waitForTimeout(2200); const r2 = await read(), clock = /\d\d:\d\d:\d\d/.test(r1.end);
    const runs = k === 'last' || k === 'done'; ok(r1.red === runs && clock === runs && (!runs || r1.end !== r2.end), `${k}: last-day clock ${r1.end} ${r2.end}`); ok(r1.pips === (k === 'shut' ? 0 : left), `${k}: ${r1.pips} runs lit`);
    ok(r1.go === (k === 'last' ? 'Last chance!' : 'Practice') && (k === 'mid' ? /back in/ : k === 'done' || k === 'shut' ? /Results in/ : /3 runs left/).test(r1.line), `${k}: ${r1.go} / ${r1.line}`);
    if (k === 'shut') {   // the last hour: no ranked entry on either ladder, only practice
      ok(/Counting/.test(r1.end) && await q.waitForSelector('.lg-sh .shut', { timeout: 6000 }).then(() => 1, () => 0), 'the ladder does not say it is being counted');
      await q.evaluate(() => document.getElementById('contest-go').click()); await q.waitForFunction(() => !!window.__chal(), null, { timeout: 8000 }); ok(await q.evaluate(() => window.__chal().ranked === false && JSON.parse(localStorage.getItem('contest-left')).left === 3), 'a ranked run opened after the entries closed'); await q.evaluate(() => fetch('/api/contestEnd')); } await q.close(); }
  console.log(errors.length ? errors.join('\n') : 'no errors'); await b.close(); process.exitCode = errors.length ? 1 : 0;
})();
