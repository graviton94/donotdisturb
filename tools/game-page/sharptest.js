// Full illustrations stay sharp on dense phone screens: on a QHD-class phone (DPR 3.5) and an FHD one (DPR 2.625),
// the title Miru and a dialogue cut never draw more than 1.1x their own pixel size.
// Run after /api/new?seed=5 (no cheat). node tools/game-page/sharptest.js
const { chromium } = require('playwright');
const LIMIT = 1.1;
(async () => {
  const b = await chromium.launch({ executablePath: process.env.PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH });
  const errors = [];
  const scale = (p, sel) => p.evaluate(s => { const i = document.querySelector(s); if (!i || !i.naturalHeight) return null;
    return i.getBoundingClientRect().height * devicePixelRatio / i.naturalHeight; }, sel);
  for (const [w, h, dpr] of [[412, 915, 3.5], [412, 915, 2.625], [360, 780, 3]]) {
    const ctx = await b.newContext({ viewport: { width: w, height: h }, deviceScaleFactor: dpr });
    const p = await ctx.newPage(); p.on('pageerror', e => errors.push(e.message));
    await p.goto('http://127.0.0.1:8765/index.html?lang=ko'); await p.waitForSelector('.lock-mascot'); await p.waitForTimeout(800);
    const title = await scale(p, '.lock-mascot');
    await p.goto('http://127.0.0.1:8765/index.html?nopace&notitle&auto=0&lang=ko&noftue'); await p.waitForTimeout(3500);
    await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.waitForTimeout(300);
    await p.evaluate(() => document.querySelector('#scrim')?.click()); await p.waitForTimeout(400);
    await p.evaluate(() => window.__scene('milestone_25')); await p.waitForTimeout(2500);
    const cut = await scale(p, '#vn .vn-ch');
    console.log(`${w}x${h} @${dpr}: title ${title?.toFixed(2)}x, cut ${cut?.toFixed(2)}x`);
    if (title == null || title > LIMIT) errors.push(`title Miru drawn at ${title}x on DPR ${dpr}`);
    if (cut == null || cut > LIMIT) errors.push(`dialogue cut drawn at ${cut}x on DPR ${dpr}`);
    await ctx.close();
  }
  await b.close();
  if (errors.length) { console.log('FAIL\n  ' + errors.join('\n  ')); process.exit(1); }
  console.log('PASS');
})();
