// Copy/layout sweep: opens every sheet at a small phone size, scrolls through it, saves screenshots and lists clipped or overflowing text.
// node tools/game-page/copysweep.js <outDir> ko|en [width] [height]
const { chromium } = require('playwright');
const [out, lang = 'ko', W = '360', H = '740'] = process.argv.slice(2); require('fs').mkdirSync(out, { recursive: true });
const KINDS = (process.env.KINDS || 'shop,up,deck,reset,backup,pass,premium,data,attend,inbox,ach,book,settings,speed,chal,rec').split(',');
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: +W, height: +H } });
  const errors = []; p.on('pageerror', e => errors.push(e.message));
  await p.goto(`http://127.0.0.1:8765/index.html?novn&notitle&auto=0&lang=${lang}&noftue`); await p.waitForTimeout(3500);
  await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.waitForTimeout(300);
  await p.evaluate(() => { closeAll(); window.__vnClear?.(); }); await p.waitForTimeout(300);
  await p.evaluate(() => window.__load());
  const report = [];
  for (const k of KINDS) {
    await p.evaluate(k => window.__sheet(k), k); await p.waitForTimeout(700);
    const sh = await p.evaluate(() => { const b = document.getElementById('sheet-b'); return { sh: b.scrollHeight, ch: b.clientHeight }; });
    let i = 0;
    for (let y = 0; y < sh.sh && i < 6; y += sh.ch - 60, i++) {
      await p.evaluate(y => { document.getElementById('sheet-b').scrollTop = y; }, y); await p.waitForTimeout(250);
      await p.screenshot({ path: `${out}/${lang}-${k}-${i}.png` });
    }
    const bad = await p.evaluate(() => {
      const r = [];
      document.querySelectorAll('#sheet *').forEach(e => {
        if (!e.childNodes.length || ![...e.childNodes].some(n => n.nodeType === 3 && n.textContent.trim())) return;
        const cs = getComputedStyle(e); if (cs.display === 'none' || cs.visibility === 'hidden') return;
        const t = e.textContent.trim().slice(0, 60);
        if (e.scrollWidth > e.clientWidth + 2 && cs.overflow !== 'visible') r.push('clip: ' + t);
        const rb = e.getBoundingClientRect(), sb = document.getElementById('sheet').getBoundingClientRect();
        if (rb.width && (rb.right > sb.right + 1 || rb.left < sb.left - 1)) r.push('out: ' + t);
      });
      return [...new Set(r)];
    });
    if (bad.length) report.push(k + '\n  ' + bad.join('\n  '));
    await p.evaluate(() => closeAll()); await p.waitForTimeout(300);
  }
  console.log(report.join('\n') || 'no clipped text'); console.log(errors.length ? errors.join('\n') : 'no errors');
  await b.close();
})();
