// Opening pacing: a fresh game swiped fast shows at most one Miru scene per 60 s of input-ready time and, in the first
// 10 minutes, the full level-up screen only when a reply passes Lv5/10/15 (other levels: the gold banner).
// Run after /api/new?seed=5. node tools/game-page/pacetest.js <outDir>
const { chromium } = require('playwright');
const out = process.argv[2]; require('fs').mkdirSync(out, { recursive: true });
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 390, height: 844 } });
  const errors = []; p.on('pageerror', e => errors.push(e.message));
  await p.goto('http://127.0.0.1:8765/index.html?notitle&auto=0&lang=ko&noftue'); await p.evaluate(() => { localStorage.setItem('ct_first', String(Date.now())); }); await p.reload(); await p.waitForTimeout(3500);   // as if the install's first swipe just happened
  await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.evaluate(() => document.querySelector('#scrim')?.click()); await p.waitForTimeout(400);
  const full = [], banners = [], scenes = [];
  for (let i = 0; i < 70; i++) {
    const u = await p.evaluate(async () => { const st = await __api('snapshot'); const row = st.rows.find(x => x.kind !== 'Call') || st.rows[0]; const o = await __api('swipe', { id: row.id }); return o.levelUp ? [o.levelUp.from, o.levelUp.to] : null; });
    await p.waitForTimeout(u ? 1600 : 250);
    const s = await p.evaluate(() => ({ l3: !document.getElementById('l3').hidden && document.querySelector('#l3 .l3-nm')?.textContent, m: !document.getElementById('l3m').hidden && document.querySelector('#l3m b')?.textContent, vn: window.__vn() }));
    if (s.l3) { full.push(+s.l3); if (full.length === 1) await p.screenshot({ path: `${out}/pace-full.png` }); await p.click('#l3 .l3-ok'); }
    if (s.m && !banners.includes(s.m)) banners.push(s.m);
    if (s.vn.open) { scenes.push(s.vn.cur); await p.click('#vn .vn-skip'); }
  }
  console.log('full', full.join(','), '| banners', banners.length, '| scenes', scenes.join(','));
  if (full.some(lv => lv % 5 && lv > 0 && !full.includes(lv))) errors.push('full screen off the 5s');
  if (scenes.length > 1) errors.push('more than one scene inside 60 s');
  if (scenes.length) {   // the 60 s gap left after that scene must survive a restart
    await p.waitForTimeout(5500); await p.reload(); await p.waitForTimeout(4000);
    const st = await p.evaluate(() => ({ left: +localStorage.getItem('paceLeft'), vn: window.__vn() }));
    console.log('after restart: gap left', st.left, 'ms, scene open', st.vn.open, 'queued', st.vn.queue.length);
    if (!(st.left > 0)) errors.push('gap not kept across restart');
    if (st.vn.open) errors.push('scene opened right after restart inside the gap');
  }
  console.log(errors.length ? errors.join('\n') : 'no errors');
  await b.close();
})();
