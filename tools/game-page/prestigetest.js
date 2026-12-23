// Prestige payoff (2026-12-11 ceremony): factory reset from the sheet, frames during the show, the result card, its button.
// Sync needs three resets first, so the sync path lives in synctest.js.
// Run after: /api/new?seed=5 and /api/cheat?level=80. node tools/game-page/prestigetest.js <outDir>
const { chromium } = require('playwright');
const out = process.argv[2]; require('fs').mkdirSync(out, { recursive: true });
const API = 'http://127.0.0.1:8765/api/';
(async () => {
  const b = await chromium.launch(); const p = await b.newPage({ viewport: { width: 390, height: 844 } });
  const errors = []; p.on('pageerror', e => errors.push(e.message));
  p.on('console', m => { if (/ceremony-error/.test(m.text())) errors.push(m.text()); });
  await p.goto('http://127.0.0.1:8765/index.html?novn&notitle&auto=0&lang=ko&noftue&noattend'); await p.waitForTimeout(3500);
  await p.evaluate(() => window.__dbg.open('reset')); await p.waitForTimeout(800);
  await p.screenshot({ path: `${out}/0-sheet.png` });
  const before = await (await p.request.get(API + 'panel')).json();
  // the reset asks twice (arm, then confirm)
  await p.click('#sheet-b [data-act="reset"]'); await p.waitForTimeout(300); await p.click('#sheet-b [data-act="reset"]');
  for (const [ms, n] of [[600, 'a'], [1400, 'b'], [2600, 'c'], [4200, 'd']]) { await p.waitForTimeout(ms - ({ a: 0, b: 600, c: 1400, d: 2600 })[n]); await p.screenshot({ path: `${out}/1-${n}.png` }); }
  const btn = await p.waitForSelector('#cer .ce-btns button', { timeout: 15000 }).catch(() => null);
  if (!btn) errors.push('no result card button');
  await p.waitForTimeout(600); await p.screenshot({ path: `${out}/2-result.png` });
  const card = await p.evaluate(() => { const c = document.querySelector('#cer .ce-card'); return c ? { title: c.querySelector('strong')?.textContent, rows: [...c.querySelectorAll('.ce-r')].map(r => r.textContent) } : null; });
  if (!card || !card.rows.length) errors.push('result card has no rows');
  // the card pictures what this very reset opened, and Miru waits: no speech bubble over its button
  const opened = await p.evaluate(async () => { const q = await (await fetch('/api/panel')).json(); return [document.querySelectorAll('#cer .rs-og>div').length, Math.min(4, q.backupShop.filter(x => x.open && x.minResets === q.resets).length), window.__miru?.()?.state === 'on']; });
  const sd = await p.evaluate(() => { const i = document.querySelector('#cer .ce-gain>img').getBoundingClientRect(), g = document.querySelector('#cer .ce-gain'), c = g.getBoundingClientRect(); return getComputedStyle(g).overflow === 'hidden' && i.top >= c.top && i.right <= c.right && i.left >= c.left; });
  if (!sd) errors.push('Miru sticks out of the gain box');
  if (opened[0] !== opened[1] || opened[2]) errors.push('opened strip or a bubble over the card: ' + opened);
  if (btn) { await btn.click(); await p.waitForTimeout(900); }
  const after = await p.evaluate(() => ({ cer: !!document.getElementById('cer'), sheet: !!document.querySelector('#sheet.open,#sheet-b .bk-hero,#sheet-b [data-act="buyBackup"]') }));
  await p.screenshot({ path: `${out}/3-after.png` });
  if (after.cer) errors.push('ceremony layer still open after the button');
  const st = await (await p.request.get(API + 'panel')).json();
  if (st.state.level !== 1) errors.push('level not back to 1');
  if (!(st.resets > (before.resets || 0))) errors.push('reset count did not rise');
  console.log(JSON.stringify({ level: st.state.level, resets: st.resets, files: st.files, card, after, errors }));
  await b.close();
  process.exitCode = errors.length ? 1 : 0;
})();
