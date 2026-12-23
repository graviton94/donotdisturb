// Board reading and the battery goal, with real pointer swipes (docs/balance/api-changes.md 판 읽기 단계, 방전 뒤 구매 목표 복귀).
// Needs the core that sends chainReading / batteryRecovery.goal. Run against a fresh game:
//   node tools/game-page/dndtest.js <outDir> [port]
// 1. two swipes without a burst -> only the first row is lit -> swipe it -> only the two apps are lit -> swipe the row
//    between them -> the core says completed and the screen logged that the player had seen the cue
// 2. play on until the battery is empty -> the empty card names the kept app -> its row in the shop is lit
// 3. a short return (foreground, no settlement) -> Miru offers the goal once, not twice
const { chromium } = require('playwright');
const out = process.argv[2], port = process.argv[3] || 8765, base = `http://127.0.0.1:${port}`;
require('fs').mkdirSync(out, { recursive: true });
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 360, height: 780 } });
  const errors = []; p.on('pageerror', e => errors.push(e.message));
  const get = async m => (await p.request.get(`${base}/api/${m}`)).json();
  await p.goto(`${base}/index.html?notitle&auto=0&lang=ko&noftue&noattend`); await p.waitForTimeout(3500);
  await p.evaluate(() => { document.querySelector('#acquisition.on [data-aq-ok]')?.click(); document.querySelector('#scrim')?.click(); });
  const clear = () => p.evaluate(() => {   // level-up screens, scenes and cards that come up while playing
    document.querySelector('#l3:not([hidden]) .l3-ok')?.click(); document.querySelector('#vn:not([hidden]) .vn-skip')?.click();
    document.querySelector('#ret.on #ret-ok')?.click(); document.querySelector('#chres.on #chres-ok')?.click();
  });
  const swipe = async id => {
    await clear(); await p.waitForTimeout(250);
    const at = await p.evaluate(i => window.__rowAt(i), id);
    if (!at) return false;
    await p.mouse.move(at.x + at.w * .3, at.y); await p.mouse.down();
    for (let k = 1; k <= 6; k++) await p.mouse.move(at.x + at.w * .3 - k * 40, at.y);
    await p.mouse.up(); await p.waitForTimeout(1800); return true;
  };
  const rowsBetween = (st, ids) => { const i = st.rows.map(r => r.id); return i[i.indexOf(ids[0]) + 1]; };

  // The cue is rare on the choice board (about 1 board in 500), so the core alone looks for one; the page then opens on that board.
  let seed = 0; const seeds = [15, 25, ...Array.from({ length: 160 }, (_, i) => i + 4)];   // 15 and 25 held one on 12-23; after a rule change the search goes through the rest
  const findCue = async () => {
    for (const end = seed + 80; seed < end; seed++) {
      await get('new?seed=' + seeds[seed]);
      for (let n = 0; n < 40; n++) {
        const st = await get('snapshot'), cs = st.chainSetup; if (st.chainReading?.phase === 'first') { seed++; return st.chainReading; }
        const free = cs && st.rows.map(r => r.id).find(i => ![cs.firstId, cs.nextId, ...cs.matchIds].includes(i));
        if (!(await get('swipe?id=' + (free || (await get('hint')).id || st.rows[0].id))).ok) break;
      }
    }
    return null;
  };
  const openCue = async () => { const c = await findCue(); console.log('cue board: seed', seeds[seed - 1], JSON.stringify(c)); await p.reload(); await p.waitForTimeout(3500); await clear(); await p.evaluate(() => document.querySelector('#scrim')?.click()); return c; };
  if (!await openCue()) { console.log('no board with a cue in 80 seeds'); await b.close(); process.exit(1); }

  // ---- 1. board reading ----
  let phase = 'none', shots = 0;
  for (let n = 0; n < 60 && phase !== 'done'; n++) {
    const st = await get('snapshot'), cr = st.chainReading, cs = st.chainSetup;
    let lit = null, w = 0;   // a pointer guide or Miru's first-time lines hold the cue until they are done
    for (; w < (cr ? 80 : 2) && !lit; w++) { await p.waitForTimeout(300); lit = (await p.evaluate(() => window.__cue())).rows; }
    if (cr) console.log(cr.phase, 'cue lit after', (w * .3).toFixed(1), 's');
    if (cr && cr.phase === 'first') {
      if (JSON.stringify(lit) !== JSON.stringify([cr.firstId])) errors.push(`first cue lit ${JSON.stringify(lit)} not [${cr.firstId}]`);
      await p.screenshot({ path: `${out}/cue-first.png` }); shots++;
      phase = 'first'; await swipe(cr.firstId); continue;
    }
    if (cr && cr.phase === 'prepared') {
      if (JSON.stringify(lit) !== JSON.stringify(cr.matchIds)) errors.push(`prepared cue lit ${JSON.stringify(lit)} not ${JSON.stringify(cr.matchIds)}`);
      await p.screenshot({ path: `${out}/cue-prepared.png` }); shots++;
      await swipe(rowsBetween(st, cr.matchIds)); phase = 'done'; continue;
    }
    if (lit) errors.push(`a row is lit with no cue from the core: ${JSON.stringify(lit)}`);
    const h = (await get('hint')).id;
    const pick = cs ? st.rows.map(r => r.id).find(i => ![cs.firstId, cs.nextId, ...cs.matchIds].includes(i)) : h || st.rows[0].id;
    await swipe(pick);
  }
  const trk = await p.evaluate(() => (window.__trk || []).filter(([k]) => k.startsWith('chain_cue')));
  console.log('board reading:', phase, '| events', JSON.stringify(trk));
  if (phase !== 'done') errors.push('the two-move cue never came up');
  else if (!trk.some(([k, v]) => k === 'chain_cue_result' && v.kind === 'completed' && v.guided)) errors.push('no guided completed result');
  if (await p.evaluate(() => window.__cue().rows)) errors.push('a cue stayed lit after the chain');

  // ---- 2. battery empty -> goal on the card -> shop row ----
  for (let n = 0; n < 400; n++) {
    const st = await get('snapshot');
    if (st.energy === 0) break;
    if (st.specialStage?.activeMs > 0) { await p.waitForTimeout(st.specialStage.activeMs + 200); continue; }   // Bug Time swipes are free: wait it out
    await clear(); const h = (await get('hint')).id || st.rows[0].id;
    await p.evaluate(id => window.__api('swipe', { id }), h);   // fast: the core alone, no replay
  }
  await p.reload(); await p.waitForTimeout(3500); await clear();
  await p.evaluate(() => document.querySelector('#scrim')?.click());
  await p.evaluate(() => { if (!document.querySelector('#hud-detail .hud-help-card.be')) document.getElementById('stage-energy')?.click(); }); await p.waitForTimeout(700);
  const card = await p.evaluate(() => ({ goal: document.querySelector('[data-be-goal]')?.dataset.beGoal, text: document.querySelector('[data-be-goal]')?.innerText }));
  const kept = (await get('snapshot')).batteryRecovery?.goal;
  console.log('empty card goal:', JSON.stringify(card), '| core goal', kept && kept.appId, kept && kept.canBuy);
  await p.screenshot({ path: `${out}/empty-card.png` });
  if (!kept) errors.push('core kept no goal'); else if (card.goal !== kept.appId) errors.push('empty card does not show the kept goal');
  if (card.goal) {
    await p.click('[data-be-goal]'); await p.waitForTimeout(1500);
    const lit = await p.evaluate(() => document.querySelector('#sheet-b .goal-highlight [data-act="buy"]')?.dataset.id || document.querySelector('#sheet-b .goal-highlight')?.innerText.slice(0, 20));
    console.log('shop row lit:', lit); await p.screenshot({ path: `${out}/goal-shop.png` });
    if (!lit) errors.push('goal row not lit in the shop');
    await p.evaluate(() => document.querySelector('#scrim')?.click()); await p.waitForTimeout(600);
  }

  // ---- 3. short return: one offer, not two ----
  const back = async () => { await p.evaluate(() => document.dispatchEvent(new Event('visibilitychange'))); await p.waitForTimeout(2200); return p.evaluate(() => window.__miru().text); };
  const first = await back(); await p.screenshot({ path: `${out}/return-offer.png` });
  // her button opens the shop on the app; buying it clears the kept goal
  await p.evaluate(() => document.getElementById('miru-act')?.click()); await p.waitForTimeout(1500);
  await p.evaluate(() => document.querySelector('#sheet-b .goal-highlight [data-act="buy"]')?.click()); await p.waitForTimeout(2500);
  const afterBuy = (await get('snapshot')).batteryRecovery?.goal;
  console.log('after buying:', afterBuy ? afterBuy.appId : 'no goal');
  if (afterBuy && kept && afterBuy.appId === kept.appId) errors.push('goal still kept after buying it');
  await clear(); await p.evaluate(() => document.querySelector('#scrim')?.click()); await p.waitForTimeout(800);
  await p.waitForTimeout(4000); const again = await back();
  const goalLog = await p.evaluate(() => (window.__trk || []).filter(([k]) => k.startsWith('battery_goal')));
  console.log('return offer:', JSON.stringify(first), '| second foreground:', JSON.stringify(again), '|', JSON.stringify(goalLog));
  if (goalLog.filter(([k]) => k === 'battery_goal_cue').length !== 1) errors.push('goal offered ' + goalLog.filter(([k]) => k === 'battery_goal_cue').length + ' times on two returns');

  // ---- 4. the cue goes away for good when a sheet comes over it, and another row is a normal swipe ----
  const cue = await openCue();
  if (!cue) { console.log('no second board with a cue'); await b.close(); process.exit(1); }
  let lit = null; for (let w = 0; w < 30 && !lit; w++) { await p.waitForTimeout(300); lit = (await p.evaluate(() => window.__cue())).rows; }
  if (!lit) errors.push('second run: first cue not lit');
  await p.evaluate(() => document.querySelector('#dock [data-dock="shop"]').click()); await p.waitForTimeout(1200);
  await p.evaluate(() => document.querySelector('#scrim')?.click()); await p.waitForTimeout(1500);
  const afterSheet = (await p.evaluate(() => window.__cue())).rows;
  const other = (await get('snapshot')).rows.map(r => r.id).find(i => i !== cue.firstId);
  await swipe(other);
  const afterOther = (await p.evaluate(() => window.__cue())).rows, res = (await get('snapshot')).chainReading;
  console.log('after a sheet:', JSON.stringify(afterSheet), '| after another row:', JSON.stringify(afterOther), 'core cue', JSON.stringify(res));
  if (afterSheet) errors.push('cue came back after the sheet closed');
  if (afterOther) errors.push('cue left lit after another row');
  console.log(errors.length ? errors.join('\n') : 'no errors');
  await b.close(); if (errors.length) process.exitCode = 1;
})();
