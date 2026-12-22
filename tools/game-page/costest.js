// Piece exchange: buy and equip one look of each kind the pieces allow; the core's loadout must follow.
// Run after: /api/new?seed=5, /api/cheat?level=25, /api/givePieces?n=60. node tools/game-page/costest.js <outDir>
const { chromium } = require('playwright'); const out = process.argv[2]; require('fs').mkdirSync(out, { recursive: true });
(async () => { const b = await chromium.launch(); const p = await b.newPage({ viewport: { width: 390, height: 844 } });
const err = []; p.on('pageerror', e => err.push(e.message)); p.on('console', m => m.type() === 'error' && err.push(m.text()));
await p.goto('http://127.0.0.1:8765/index.html?novn&notitle&auto=0&lang=ko&noftue'); await p.waitForTimeout(3000);
for (let i = 0; i < 6; i++) { await p.waitForTimeout(500); await p.evaluate(() => { if (document.querySelector('#sheet.open,#shade.open')) document.querySelector('#scrim').click(); }); }
await p.evaluate(() => __dbg.open('cos')); await p.waitForTimeout(1200);
await p.evaluate(() => document.querySelector('[data-cbtab="classic"]').click()); await p.waitForTimeout(800);   // basic looks live on the classic tab
for (const id of ['mint_shade', 'paper_card', 'lime_chain']) {
  await p.evaluate(id => document.querySelector(`[data-sel="${id}"]`).click(), id); await p.waitForTimeout(500);   // the shop window shows one item at a time
  await p.evaluate(id => document.querySelector(`[data-act="buyCosmetic"][data-id="${id}"]`).click(), id); await p.waitForTimeout(1200);
  await p.evaluate(id => document.querySelector(`[data-act="equipCosmetic"][data-id="${id}"]`).click(), id); await p.waitForTimeout(1200);
}
await p.screenshot({ path: out + '/cos.png' });
const snap = await (await p.request.get('http://127.0.0.1:8765/api/snapshot')).json(), lo = snap.cosmeticLoadout || {};
const theme = await p.evaluate(() => document.documentElement.dataset.cosTheme);
const ok = lo.theme === 'mint_shade' && lo.card === 'paper_card' && lo.chain === 'lime_chain' && theme === 'mint_shade';
console.log(JSON.stringify({ lo, theme }), ok ? 'ok' : 'FAIL', err.length ? err.join('\n') : 'no errors'); await b.close(); })();
