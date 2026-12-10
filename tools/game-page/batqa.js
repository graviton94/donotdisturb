// Battery-return fixtures (core /api/batteryReturnFixture, dev server only), checked in the real screen with real swipes.
//   node tools/game-page/batqa.js <outDir> [port]
// locked: Lv12 music is not shown as buyable; the card's goal button opens the shop on that app's row.
// purchase_in_one / burst / setup: a short return lights the core's row; swiping it gives what the core promised.
const { chromium } = require('playwright');
const out = process.argv[2], port = process.argv[3] || 8765, base = `http://127.0.0.1:${port}`;
require('fs').mkdirSync(out, { recursive: true });
const EXPECT = { purchase_in_one: 22, burst: 21, setup: 22 };
(async () => {
  const b = await chromium.launch();
  const errors = [], log = [];
  for (const kind of ['locked', 'purchase_in_one', 'burst', 'setup']) {
    const p = await b.newPage({ viewport: { width: 360, height: 780 } });
    const err = m => errors.push(`${kind}: ${m}`);
    p.on('pageerror', e => err(e.message));
    const get = async m => (await p.request.get(`${base}/api/${m}`)).json();
    const fx = await get(`batteryReturnFixture?kind=${kind}`);
    if (fx.ok === false) { err('fixture refused'); continue; }
    await p.goto(`${base}/index.html?notitle&auto=0&lang=ko&noftue&noattend`); await p.waitForTimeout(3500);
    await p.evaluate(() => { document.querySelector('#acquisition.on [data-aq-ok]')?.click(); document.querySelector('#scrim')?.click(); document.querySelector('#ret.on #ret-ok')?.click(); });
    await p.waitForTimeout(500);
    const swipes = [];
    p.on('response', async r => { if (r.url().includes('/api/swipe')) swipes.push(await r.json().catch(() => ({}))); });
    // a short return: the page asks the core for the kept goal and offers it once
    await p.evaluate(() => document.dispatchEvent(new Event('visibilitychange'))); await p.waitForTimeout(4000);
    const line = await p.evaluate(() => document.querySelector('#miru .ax span')?.textContent || '');
    if (kind === 'locked') {
      const goal = (await get('snapshot')).batteryRecovery?.goal;
      if (goal?.appId !== 'music' || goal.canBuy || goal.unlock?.level !== 12) err(`core goal ${JSON.stringify(goal)}`);
      await p.screenshot({ path: `${out}/locked-say.png` });
      await p.click('#miru .ax'); await p.waitForTimeout(2500);   // the line pages by sentence
      const line2 = await p.evaluate(() => document.querySelector('#miru .ax span')?.textContent || '');
      if (!(line + line2).includes('12')) err(`Miru's line does not name Lv12: "${line}" / "${line2}"`);
      log.push(`locked line page 2: "${line2}"`);
      await p.evaluate(() => showBatteryEmpty()); await p.waitForTimeout(800);
      const card = await p.evaluate(() => document.querySelector('[data-be-goal] small')?.textContent || '');
      await p.screenshot({ path: `${out}/locked-card.png` });
      const ready = await p.evaluate(() => I18N.bg_ready || '');
      if (!card || (ready && card.includes(ready)) || !card.includes('12')) err(`card status "${card}"`);
      await p.click('[data-be-goal]'); await p.waitForTimeout(1500);
      const row = await p.evaluate(() => { const r = document.querySelector('#sheet-b .goal-highlight'); if (!r) return null;
        const buy = r.querySelector('[data-act="buy"]'); const lr = r.getBoundingClientRect(), sb = document.getElementById('sheet-b').getBoundingClientRect();
        return { id: buy?.dataset.id || r.querySelector('[data-info]')?.dataset.info, buyable: !!buy && !buy.disabled, inView: lr.top >= sb.top && lr.bottom <= sb.bottom, text: r.textContent.replace(/\s+/g, ' ').trim().slice(0, 80) }; });
      await p.screenshot({ path: `${out}/locked-shop.png` });
      if (!row || row.id !== 'music') err(`shop row ${JSON.stringify(row)}`); else if (row.buyable) err('locked music has a live buy button'); else if (!row.inView) err('music row not scrolled into view');
      log.push(`locked: line "${line}" | card "${card}" | shop ${JSON.stringify(row)}`);
    } else {
      const cue = await p.evaluate(() => window.__cue());
      await p.screenshot({ path: `${out}/${kind}-cue.png` });
      if (cue.move !== kind || JSON.stringify(cue.rows) !== JSON.stringify([EXPECT[kind]])) err(`cue ${JSON.stringify(cue)}, expected row ${EXPECT[kind]}`);
      const at = await p.evaluate(i => window.__rowAt(i), EXPECT[kind]);
      await p.mouse.move(at.x + at.w * .3, at.y); await p.mouse.down();
      for (let k = 1; k <= 6; k++) await p.mouse.move(at.x + at.w * .3 - k * 40, at.y);
      await p.mouse.up(); await p.waitForTimeout(3000);
      const o = swipes[0] || {}, st = await get('snapshot'), goal = st.batteryRecovery?.goal;
      const swiped = (o.beats || []).find(x => x.t === 'swiped');
      if (!o.ok || swiped?.id !== EXPECT[kind]) err(`swipe ${JSON.stringify({ ok: o.ok, swiped: swiped?.id })}`);
      let got = '';
      if (kind === 'purchase_in_one') { got = `canBuy ${goal?.canBuy}`; if (!goal?.canBuy) err('flash not buyable after the swipe'); }
      if (kind === 'burst') { const n = (o.beats || []).filter(x => x.t === 'burst').length; got = `bursts ${n}`; if (!n) err('no burst'); }
      if (kind === 'setup') {   // the next move is ready: the core's hint row bursts at once (the screen leaves the pick to the player)
        const lit = (await p.evaluate(() => window.__cue())).rows, h = (await get('hint')).id;
        const o2 = await get(`swipe?id=${h}`), n = (o2.beats || []).filter(x => x.t === 'burst').length;
        got = `lit after ${JSON.stringify(lit)} | hint ${h} bursts ${n}`; if (!n) err('the prepared next move did not burst'); }
      const after = await p.evaluate(() => document.querySelector('#miru .ax span')?.textContent || '');
      const trk = await p.evaluate(() => (window.__trk || []).filter(([k]) => k.startsWith('battery_goal')).map(([k, v]) => k + JSON.stringify(v)));
      await p.screenshot({ path: `${out}/${kind}-after.png` });
      log.push(`${kind}: line "${line}" | ${got} | after "${after}" | ${trk.join(' ')}`);
    }
    await p.close();
  }
  await b.close();
  console.log(log.join('\n'));
  if (errors.length) { console.log('FAIL\n  ' + errors.join('\n  ')); process.exit(1); }
  console.log('PASS');
})();
