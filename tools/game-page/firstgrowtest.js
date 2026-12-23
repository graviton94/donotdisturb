// First growth lesson: a new player with P in hand is led to the upgrade tab, then to the button; then the same for the first new app.
// Also: a tab tapped right after a swipe opens on the current P. Needs a fresh dev server.
// GAME_TEST_URL=http://127.0.0.1:8765 node tools/game-page/firstgrowtest.js <outDir>
const { chromium } = require('playwright'), fs = require('fs');
const out = process.argv[2], U = process.env.GAME_TEST_URL || 'http://127.0.0.1:8765'; fs.mkdirSync(out, { recursive: true });
const errors = [], ok = (c, m) => { if (!c) errors.push(m); };
(async () => {
  await fetch(U + '/api/new?seed=5'); const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 360, height: 780 } }); p.on('pageerror', e => errors.push(e.message));
  await p.addInitScript(() => localStorage.setItem('onboarding-v3', JSON.stringify({ step: 'done', left: 0, progress: null })));
  await p.goto(U + '/index.html?notitle&noattend&novn&auto=0&lang=ko'); await p.waitForFunction(() => window.__dbg?.rows?.().length, null, { timeout: 15000 }); await p.waitForTimeout(2500);
  const swipe = async () => { { const c = await p.$('.l3-ok'); if (c) { await p.waitForTimeout(1200); await c.click({ timeout: 2000 }).catch(() => {}); await p.waitForTimeout(700); } await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); } const h = await p.evaluate(() => window.__api('hint')), g = h.id == null ? null : await p.evaluate(id => window.__rowAt(id), h.id); if (!g) return p.waitForTimeout(400);
    await p.mouse.move(g.x - 60, g.y); await p.mouse.down(); await p.mouse.move(g.x + 40, g.y, { steps: 3 }); await p.mouse.move(g.x + 150, g.y, { steps: 3 }); await p.mouse.up(); await p.waitForTimeout(700); };
  const spot = kind => p.evaluate(kind => { const s = document.querySelector('#spot.on'); if (!s || getComputedStyle(s).visibility === 'hidden') return null; const r = s.querySelector('.sh').getBoundingClientRect(); const x = r.left + r.width / 2, y = r.top + r.height / 2; return !kind || document.elementFromPoint(x, y)?.closest('[data-dock]')?.dataset.dock === kind ? { x, y } : null; }, kind);   // other first-visit pointers may come first
  const lesson = async (kind, n) => { let s = null; const t0 = Date.now(); for (let i = 0; (i < n || Date.now() - t0 < 60000) && i < 60 && !s; i++) { await swipe(); for (let k = 0; k < 6 && !s; k++) { s = await spot(kind); if (!s) await p.waitForTimeout(120); } } ok(s, `no ${kind} lesson`); if (!s) return p.screenshot({ path: `${out}/${kind}-none.png` });
    await p.waitForTimeout(600); await p.screenshot({ path: `${out}/${kind}-0.png` });
    await p.mouse.click(s.x, s.y); await p.waitForSelector('#sheet.open'); await p.waitForTimeout(1200); const t = await spot(); await p.screenshot({ path: `${out}/${kind}-1.png` }); ok(t, `no finger on the ${kind} button`); if (!t) return;
    const w = await p.evaluate(async () => ({ on: document.querySelector('#sheet-w').textContent, now: (await window.__api('snapshot')).walletShort })); ok(!w.now || w.on.includes(w.now), `the sheet opened on old P: ${JSON.stringify(w)}`);
    await p.mouse.click(t.x, t.y); await p.waitForTimeout(1500); await p.screenshot({ path: `${out}/${kind}-2.png` }); await p.keyboard.press('Escape'); await p.evaluate(() => { document.querySelector('#acquisition.on [data-aq-ok]')?.click(); document.querySelector('#sheet-x')?.click(); }); await p.waitForTimeout(900); };
  await lesson('up', 14); ok((await p.evaluate(async () => (await window.__api('panel')).apps.filter(a => a.owned).some(a => a.level > 1))), 'the lesson did not upgrade');
  await lesson('shop', 22); ok((await p.evaluate(async () => (await window.__api('panel')).apps.filter(a => a.owned).length)) > 3, 'the lesson did not buy');
  // a pointer never keeps the board dim while a chain plays, and Miru says nothing else while the finger is up
  await fetch(U + '/api/growthFixture?kind=mutation'); const q = await b.newPage({ viewport: { width: 360, height: 780 } }); q.on('pageerror', e => errors.push(e.message));
  await q.goto(U + '/index.html?notitle&noftue&noattend&novn&auto=0&lang=ko'); await q.waitForFunction(() => window.__dbg?.rows?.().length); const shut = () => q.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click());
  for (let i = 0; i < 40 && !await q.$('#spot.on'); i++) { await shut(); await q.waitForTimeout(250); } ok(await q.$('#spot.on'), 'no gift pointer');
  for (let i = 0; i < 10; i++) { await q.waitForTimeout(120); const w = await q.evaluate(() => document.querySelector('#spot.on') ? document.getElementById('miru').dataset.guide || 'other' : 'off'); ok(w === 'inbox' || w === 'off', `Miru talks about something else (${w}) while the finger points`); }
  const h = await q.evaluate(() => window.__api('hint')), g = await q.evaluate(id => window.__rowAt(id), h.id); await q.mouse.move(g.x - 60, g.y); await q.mouse.down(); await q.mouse.move(g.x + 150, g.y, { steps: 4 }); await q.mouse.up(); await q.waitForTimeout(250);
  for (let i = 0; i < 12; i++) { ok(!await q.$('#spot.on'), 'the board is dim while the chain plays'); await q.waitForTimeout(120); }
  // Miru on a help card or a reward popup stands inside its coloured box; the ×2 tag stays on the card
  await q.waitForTimeout(2500); await shut();
  for (const k of ['energy', 'level', 'wallet', 'goal', 'offer']) { await q.evaluate(k => { k === 'offer' ? void window.__dbg.offer(6.4) : void window.__dbg.help(k); }, k); await q.waitForTimeout(k === 'offer' ? 3000 : 700);
    const m = await q.evaluate(() => { const i = document.querySelector('#hud-detail.on .be-m,#acquisition.on .aq-miru'); if (!i) return null; const r = i.getBoundingClientRect(), c = i.parentElement, d = c.getBoundingClientRect(), s = document.querySelector('#acquisition.on .aq-stamp')?.getBoundingClientRect(), w = document.querySelector('#acquisition.on .aq-card')?.getBoundingClientRect(); return { clip: getComputedStyle(c).overflow, up: d.top - r.top, left: d.left - r.left, tag: s && w ? s.right - w.right : 0, chat: getComputedStyle(document.getElementById('miru')).visibility }; });
    ok(m && m.clip === 'hidden' && m.up < 8 && m.left < 8 && m.tag <= 0 && m.chat === 'hidden', `Miru leaves her box (${k}): ${JSON.stringify(m)}`); await q.screenshot({ path: `${out}/pop-${k}.png` }); await q.evaluate(() => (document.querySelector('#hud-detail.on .x') || document.querySelector('#acquisition.on [data-bp-no]'))?.click()); await q.waitForTimeout(500); }
  console.log(JSON.stringify({ level: (await p.evaluate(() => window.__api('snapshot'))).level, errors })); await b.close(); process.exitCode = errors.length ? 1 : 0;
})();
