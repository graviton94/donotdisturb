// Sheet open cost on a slow phone: CPU x4, opens each sheet 5 times, reports median ms from open call to the next painted frame
// and the longest main-thread task. node tools/game-page/sheetperf.js [kinds]
const { chromium } = require('playwright');
const KINDS = (process.argv[2] || 'premium,deck,up,shop,pass,data').split(',');
(async () => {
  const b = await chromium.launch(); const p = await b.newPage({ viewport: { width: 360, height: 740 } });
  const errors = []; p.on('pageerror', e => errors.push(e.message));
  await p.addInitScript(() => { const g = Storage.prototype.getItem; Storage.prototype.getItem = function (k) { return /^(pt-|seen-sheet-)/.test(k) ? '1' : g.call(this, k); }; });   // first-visit guides are one-off: leave them out
  await p.goto('http://127.0.0.1:8765/index.html?novn&notitle&auto=0&lang=ko&noftue'); await p.waitForTimeout(3500);
  await p.evaluate(() => { document.querySelector('#acquisition.on [data-aq-ok]')?.click(); closeAll(); window.__vnClear?.(); });
  await p.evaluate(() => window.__load());
  const cdp = await p.context().newCDPSession(p); await cdp.send('Emulation.setCPUThrottlingRate', { rate: 4 });
  for (const k of KINDS) {
    const r = await p.evaluate(async k => {
      const ms = [], longest = [];
      for (let i = 0; i < 6; i++) {
        let lt = 0; const ob = new PerformanceObserver(l => l.getEntries().forEach(e => lt = Math.max(lt, e.duration))); ob.observe({ type: 'longtask' });
        const t = performance.now(); await window.__sheet(k);
        await new Promise(r => requestAnimationFrame(() => requestAnimationFrame(r)));
        const d = performance.now() - t; await new Promise(r => setTimeout(r, 400)); ob.disconnect();
        if (i) { ms.push(d); longest.push(lt); }   // first open warms caches
        closeAll(); await new Promise(r => setTimeout(r, 350));
      }
      const med = a => a.sort((x, y) => x - y)[a.length >> 1];
      return { open: Math.round(med(ms)), longTask: Math.round(med(longest)), nodes: 0 };
    }, k);
    const nodes = await p.evaluate(async k => { await window.__sheet(k); const n = document.querySelectorAll('#sheet-b *').length; closeAll(); return n; }, k);
    console.log(k.padEnd(8), 'open', r.open + 'ms', 'longTask', r.longTask + 'ms', 'nodes', nodes);
  }
  console.log(errors.join('\n') || 'no errors'); await b.close();
})();
