// The end of a week: the last day opens at the top, the closing hour has nothing to chase, Monday says when the count is in, and a week not played yet shows the place a run would open on.
// Needs a fresh dev server on a growth port of its own: the clock runs ahead of the real one. GAME_TEST_URL=http://127.0.0.1:8783 node tools/game-page/weekendtest.js <outDir>
const { chromium } = require('playwright'), fs = require('fs');
const out = process.argv[2], URL0 = process.env.GAME_TEST_URL || 'http://127.0.0.1:8783'; fs.mkdirSync(out, { recursive: true });
const errors = [], ok = (c, m) => { if (!c) errors.push(m); };
(async () => {
  const b = await chromium.launch(); await fetch(URL0 + '/api/growthFixture?kind=mutation');
  const d0 = new Date(), MON = Date.UTC(d0.getUTCFullYear(), d0.getUTCMonth(), d0.getUTCDate() + (8 - (d0.getUTCDay() || 7))), ctx = await b.newContext({ viewport: { width: 360, height: 640 } });
  const at = async (t, q = '') => { const p = await ctx.newPage(), off = t - Date.now(); p.on('pageerror', e => errors.push(e.message)); await p.route('**/api/**', r => { const u = new URL(r.request().url()); u.searchParams.set('now', String(Date.now() + off)); r.continue({ url: u.href }); });
    await p.addInitScript(o => { const D = Date, n = D.now; class X extends D { constructor(...a) { a.length ? super(...a) : super(n() + o); } static now() { return n() + o; } } window.Date = X; }, off);
    await p.goto(URL0 + '/index.html?notitle&noftue&noattend&auto=0&novn&lang=ko' + q); await p.waitForFunction(() => window.__sheet); await p.waitForTimeout(900); await p.evaluate(() => { document.querySelector('#acquisition.on [data-aq-ok]')?.click(); document.querySelector('#dock [data-dock="menu"]')?.click(); }); await p.waitForTimeout(1000); await p.evaluate(() => window.__sheet('contest')); await p.waitForSelector('.lg-ladder', { timeout: 6000 }); await p.waitForTimeout(1600); return p; };
  const see = async (p, n) => { const r = await p.evaluate(() => ({ top: document.getElementById('sheet-b').scrollTop, me: document.getElementById('ct-me').innerText.replace(/\s+/g, ' '), last: document.getElementById('rank-last').innerText.replace(/\s+/g, ' '), far: document.querySelectorAll('.lg-band em').length, cut: [...document.querySelectorAll('.ct-me :is(b,small,span)')].filter(e => e.scrollWidth > e.clientWidth + 1).map(e => e.textContent) })); await p.evaluate(() => document.getElementById('ct-me').scrollIntoView({ block: 'start' })); await p.waitForTimeout(150); await p.screenshot({ path: `${out}/end-${n}.png` }); await p.close(); ok(r.top === 0, `${n}: the sheet opens at ${r.top}`); ok(!r.cut.length, `${n}: cut ${r.cut}`); return r; };
  let r = await see(await at(MON - 14 * 36e5), 'day'); ok(/점 더/.test(r.me), 'last day: no one to chase ' + r.me);
  r = await see(await at(MON - 40 * 6e4), 'shut'); ok(/결과 발표까지/.test(r.me) && !/점 더/.test(r.me) && !r.far, 'closing hour: ' + JSON.stringify(r));
  r = await see(await at(MON + 4 * 6e4, '&rank=fresh'), 'count'); ok(/결과 발표까지/.test(r.last), 'Monday before the count: ' + r.last); ok(/지금 시작하면/.test(r.me), 'fresh week: ' + r.me);
  r = await see(await at(MON + 90 * 6e4), 'mon'); ok(/위/.test(r.last) && !/발표/.test(r.last), 'Monday after the count: ' + r.last);
  // Monday, back after a night away: the news in one line - earned, last week's place, the promotion, the check-in - and then the board
  { const p = await ctx.newPage(), off = MON + 120 * 6e4 - Date.now(), seen = []; p.on('pageerror', e => errors.push(e.message)); await p.route('**/api/**', r => { const u = new URL(r.request().url()); u.searchParams.set('now', String(Date.now() + off)); r.continue({ url: u.href }); });
    const lg = (await (await fetch(URL0 + '/api/meta')).json()).contest.league;
    await p.addInitScript(([o, l]) => { const D = Date, n = D.now; class X extends D { constructor(...a) { a.length ? super(...a) : super(n() + o); } static now() { return n() + o; } } window.Date = X; localStorage.lgSeen = l - 1; localStorage.removeItem('wkSeen'); }, [off, lg]);
    await p.goto(URL0 + '/index.html?notitle&noftue&auto=0&novn&week&lang=ko'); await p.evaluate(async () => window.onOffline(await (await fetch('/api/offline?ms=46800000')).json()));
    for (const t0 = Date.now(); Date.now() - t0 < 40000 && !seen.includes('done');) {
      const k = await p.evaluate(() => { const q = s => document.querySelector(s), tap = e => setTimeout(() => e?.click(), 250);
        if (q('#ret.on')) { tap(q('#ret-ok')); return 'away'; }
        if (q('#chres.on .wk')) { const t = q('#wk-take'); if (!t.disabled) tap(t); return 'week'; }
        if (q('#acquisition.on .lu')) { tap(q('#acquisition [data-aq-ok]')); return 'league'; }
        if (q('#acquisition.on')) { tap(q('#acquisition [data-aq-ok]')); return q('#sheet.open') ? 'gift' : 'other window'; }
        if (q('#sheet.open')) { tap(q('#sheet-b [data-act="attend"]')); return 'visit'; } return ''; });
      if (k && seen[seen.length - 1] !== k) seen.push(k); if (!k && seen.includes('gift')) seen.push('done'); await p.waitForTimeout(500); }
    ok(seen.filter((k, i) => seen.indexOf(k) === i).join() === 'away,week,league,visit,gift,done', 'coming in on Monday: ' + seen.join()); await p.close(); }
  await b.close(); console.log(errors.length ? errors.join('\n') : 'no errors'); if (errors.length) process.exitCode = 1;
})();
