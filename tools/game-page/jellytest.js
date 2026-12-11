// Cookie Crush reading the board (api-changes.md 앱 효과 후속 수 파일럿, JellyGuide), with real pointer swipes.
// Needs the handoff core and fixture, restarted before each mode (the fixture is the save):
//   notification-cleaner-core serve 8765 <assets> jelly-guide.json --app-effects=JellyGuide
//   node tools/game-page/jellytest.js <outDir> <follow|other|sheet|reduce> [port]
// follow: swipe 6 -> rows 1 and 3 lit (not 2) -> shown logged once -> swipe 2 -> merged + burst -> result followed/burst, cue gone
// other:  swipe 6 -> lit -> swipe 5 -> cue gone, result not followed
// sheet:  swipe 6 -> lit -> a sheet opens -> nothing lit -> sheet closed -> still nothing lit
// reduce: reduced motion -> the lit rows do not pulse (two frames apart are the same)
const { chromium } = require('playwright');
const out = process.argv[2], mode = process.argv[3] || 'follow', port = process.argv[4] || 8765, base = `http://127.0.0.1:${port}`;
require('fs').mkdirSync(out, { recursive: true });
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 360, height: 780 }, reducedMotion: mode === 'reduce' ? 'reduce' : 'no-preference' });
  const errors = []; p.on('pageerror', e => errors.push(e.message));
  await p.addInitScript(() => {
    const d = Object.getOwnPropertyDescriptor(CanvasRenderingContext2D.prototype, 'strokeStyle');
    Object.defineProperty(CanvasRenderingContext2D.prototype, 'strokeStyle', { get() { return d.get.call(this); },
      set(v) { if (window.__cueA && typeof v === 'string' && v.startsWith('rgba(255,214,107,')) window.__cueA.add(v); d.set.call(this, v); } });
  });
  await p.goto(`${base}/index.html?notitle&auto=0&lang=ko&noftue&noattend`); await p.waitForTimeout(3500);
  const clear = () => p.evaluate(() => {
    document.querySelector('#acquisition.on [data-aq-ok]')?.click(); document.querySelector('#scrim')?.click();
    document.querySelector('#l3:not([hidden]) .l3-ok')?.click(); document.querySelector('#vn:not([hidden]) .vn-skip')?.click();
  });
  await clear(); await p.waitForTimeout(600);
  let beats = [];
  await p.route('**/api/swipe**', async r => { const res = await r.fetch(); const j = await res.json(); beats = j.beats || []; await r.fulfill({ response: res, json: j }); });
  const swipe = async id => {
    await clear(); await p.waitForTimeout(250);
    const at = await p.evaluate(i => window.__rowAt(i), id);
    if (!at) { errors.push(`row ${id} not on the board`); return; }
    await p.mouse.move(at.x + at.w * .3, at.y); await p.mouse.down();
    for (let k = 1; k <= 6; k++) await p.mouse.move(at.x + at.w * .3 - k * 40, at.y);
    await p.mouse.up(); await p.waitForTimeout(2200);
  };
  const lit = async () => { for (let w = 0; w < 20; w++) { const r = (await p.evaluate(() => window.__cue())).rows; if (r) return r; await p.waitForTimeout(250); } return null; };
  const ev = () => p.evaluate(() => (window.__trk || []).filter(([k]) => k.startsWith('app_cue')));

  await swipe(6);
  const cue = beats.find(x => x.t === 'appSetup');
  console.log('swipe 6 cue beat:', JSON.stringify(cue));
  if (!cue || cue.row || cue.nextId !== 2 || JSON.stringify(cue.matchIds) !== '[1,3]') errors.push('no row-less appSetup {nextId 2, matchIds [1,3]}');
  const rows = await lit();
  console.log('lit:', JSON.stringify(rows));
  if (JSON.stringify(rows) !== '[1,3]') errors.push(`lit ${JSON.stringify(rows)} not [1,3]`);
  await p.screenshot({ path: `${out}/${mode}-lit.png` });

  if (mode === 'follow') {
    await p.waitForTimeout(1500);
    await swipe(2);
    console.log('swipe 2 beats:', beats.map(x => x.t).join(','), '| merged', JSON.stringify(beats.filter(x => x.t === 'merged').map(x => [x.from, x.into?.id])));
    // the burst rule on beats made up for chains in one swipe: only the named pair's merge and its stack count
    const J = (m, bs) => p.evaluate(([m, bs]) => window.__appCueBurst(m, bs), [m, bs]);
    const mg = (f, i) => ({ t: 'merged', from: f, into: { id: i } }), bu = i => ({ t: 'burst', row: { id: i } });
    const cases = [
      [[mg(3, 1), bu(1)], true, 'pair merged into 1, 1 burst'],
      [[mg(1, 3), bu(3)], true, 'pair merged into 3, 3 burst'],
      [[mg(3, 1)], false, 'pair merged, no burst'],
      [[mg(3, 1), bu(3)], false, 'burst on the row merged away'],
      [[mg(3, 1), mg(2, 1), bu(1)], true, 'pair then a third row, stack burst'],
      [[mg(5, 1), bu(1)], false, 'another row merged into 1'],
      [[mg(7, 8), bu(8), mg(3, 1)], false, 'another chain burst, pair merged without a burst'],
      [[mg(7, 8), bu(8)], false, 'only another chain'],
    ];
    for (const [bs, want, name] of cases) { const got = await J([1, 3], bs); if (got !== want) errors.push(`burst rule: ${name} -> ${got}`); }
    console.log('burst rule cases:', cases.length);
    if (!beats.some(x => x.t === 'merged') || !beats.some(x => x.t === 'burst')) errors.push('swipe 2 did not merge and burst');
    const e = await ev(); console.log('events:', JSON.stringify(e));
    if (e.filter(([k]) => k === 'app_cue_shown').length !== 1) errors.push('shown not logged exactly once');
    if (!e.some(([k, v]) => k === 'app_cue_shown' && v.source === 'game_jelly')) errors.push('shown without source game_jelly');
    if (!e.some(([k, v]) => k === 'app_cue_result' && v.source === 'game_jelly' && v.followed && v.burst)) errors.push('no followed+burst result');
    await p.screenshot({ path: `${out}/${mode}-after.png` });
  } else if (mode === 'other') {
    await swipe(5);
    const e = await ev(); console.log('events:', JSON.stringify(e));
    if (!e.some(([k, v]) => k === 'app_cue_result' && !v.followed && !v.burst)) errors.push('no not-followed result');
  } else if (mode === 'sheet') {
    await p.evaluate(() => document.querySelector('#dock [data-dock="shop"]')?.click()); await p.waitForTimeout(900);
    const under = (await p.evaluate(() => window.__cue())).rows;
    await p.screenshot({ path: `${out}/${mode}-open.png` });
    await p.evaluate(() => document.querySelector('#scrim')?.click()); await p.waitForTimeout(1200);
    const back = (await p.evaluate(() => window.__cue())).rows;
    console.log('under sheet:', JSON.stringify(under), '| after close:', JSON.stringify(back));
    if (under) errors.push('lit under the sheet'); if (back) errors.push('lit again after the sheet closed');
  } else if (mode === 'reduce') {   // the cue's stroke colour, recorded as it is drawn: one alpha with reduced motion
    await p.evaluate(() => { window.__cueA = new Set(); }); await p.waitForTimeout(1500);
    const alphas = await p.evaluate(() => [...window.__cueA]);
    console.log('cue stroke alphas over 1.5 s:', JSON.stringify(alphas.slice(0, 6)), alphas.length > 6 ? '…' : '');
    if (alphas.length !== 1) errors.push(`the lit rows pulse with reduced motion (${alphas.length} alphas)`);
  }
  if (mode === 'follow' || mode === 'other') {
    const left = (await p.evaluate(() => window.__cue())).rows;
    if (left) errors.push(`still lit after the next input: ${JSON.stringify(left)}`);
  }
  console.log(errors.length ? 'FAIL\n' + errors.join('\n') : 'PASS');
  await b.close(); process.exit(errors.length ? 1 : 0);
})();
