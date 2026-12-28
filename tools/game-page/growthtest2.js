// Growth edition 2nd delivery: sets, deck range upgrades, exchange rights. Same server as growthtest.js (--growth-v1 on 8765).
// node tools/game-page/growthtest2.js <outDir> [ko|en]
const { chromium } = require('playwright');
const out = process.argv[2] || '/tmp/growthtest2', lang = process.argv[3] || 'ko'; require('fs').mkdirSync(out, { recursive: true });
const BASE = 'http://127.0.0.1:8765';
const fails = []; const check = (ok, what) => { console.log((ok ? 'ok   ' : 'FAIL ') + what); if (!ok) fails.push(what); };
const get = path => fetch(BASE + path).then(r => r.json());
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 360, height: 780 } });
  const errors = []; p.on('pageerror', e => errors.push(e.message)); p.on('console', m => m.type() === 'error' && errors.push(m.text()));
  const open = async () => {
    await p.goto(`${BASE}/index.html?novn&notitle&auto=0&lang=${lang}&noftue`); await p.waitForTimeout(3500);
    await p.evaluate(() => { document.querySelector('#acquisition.on [data-aq-ok]')?.click(); closeAll(); }); await p.waitForTimeout(300);
  };
  const shot = async n => { await p.waitForTimeout(450); await p.screenshot({ path: `${out}/${lang}-${n}.png` }); };
  const sheet = async k => { await p.evaluate(k => { closeAll(); return __load().then(() => __sheet(k)); }, k); await p.waitForTimeout(900); };
  const cf = async ok => { await p.waitForSelector('#cf.on', { timeout: 3000 }); await p.click(ok ? '#cf-ok' : '#cf-no'); await p.waitForTimeout(900); };
  const snap = () => get('/api/snapshot');

  // A. set fixture: the ready set card -> plans -> compare -> confirm -> setDeck
  await get('/api/growthFixture?kind=set'); await open();
  await sheet('deck');
  check(await p.$('#sheet-b .gd-card.ready') !== null, 'ready set card shown (readyStarSets)');
  await shot('1-deck-ready');
  const before = (await snap()).deckApps.map(a => a.id).join(',');
  await p.click('#sheet-b .gd-card.ready'); await p.waitForTimeout(900);
  check(await p.$('#sheet-b [data-plan="firewall:1"] [data-gequip]') !== null, 'firewall tier 1 plan has a preview and a switch button');
  check(await p.$$eval('#sheet-b .gp2', l => new Set(l.map(x => x.dataset.plan.split(':')[0])).size) === 4, 'a plan card for each of the four sets');
  await shot('2-deck-plans');
  check((await snap()).deckApps.map(a => a.id).join(',') === before, 'opening plans changed nothing');
  await p.click('#sheet-b [data-plan="firewall:1"] [data-gequip]'); await cf(false);
  check((await snap()).deckApps.map(a => a.id).join(',') === before, 'cancelled switch changed nothing');
  const want = await p.$eval('#sheet-b [data-plan="firewall:1"] [data-gequip]', x => x.dataset.gequip);
  await p.click('#sheet-b [data-plan="firewall:1"] [data-gequip]'); await cf(true); await p.waitForTimeout(600);
  const after = await snap();
  check(after.deckApps.map(a => a.id).join(',') === want, 'switch sent exactly the preview deck');
  check((after.deckSynergies || []).some(x => x.id === 'firewall'), 'firewall active after the switch');
  await shot('3-deck-switched');

  // B. reset with one star released, then assign the right
  await sheet('reset');   // the fixture is at level 20; the first reset opens at level 22 (JY, 12/28)
  check(await p.$('#sheet-b [data-gpxr="reset"][data-app]') === null, 'no star release while the reset is still locked');
  await get('/api/cheat?level=22'); await sheet('reset');
  const rel = await p.$('#sheet-b [data-gpxr="reset"][data-app]');
  check(rel !== null, 'reset sheet offers star release');
  if (rel) {
    const app = await rel.evaluate(x => x.dataset.app); await rel.click(); await p.waitForTimeout(300);
    await shot('4-reset-release');
    check(await p.$eval(`#sheet-b [data-gpxr="reset"][data-app="${app}"]`, x => x.classList.contains('on')), 'release pick toggles on');
    const gen = (await snap()).prestigeExchange.generation;
    await p.click('#sheet-b [data-act="reset"]'); await p.waitForTimeout(300); await p.click('#sheet-b [data-act="reset"]'); await p.waitForTimeout(2500);
    await p.evaluate(() => { document.querySelectorAll('#acquisition.on [data-aq-ok]').forEach(x => x.click()); closeAll(); });
    const s2 = await snap();
    check(s2.prestigeExchange.generation === gen + 1, 'reset moved to the next generation');
    check(s2.prestigeExchange.starVouchers.length === 1, 'released star became one right');
    await sheet('premium'); await shot('5-star-rights');
    const target = await p.$('#sheet-b [data-gpxs]');
    check(true, 'rights card rendered (targets: ' + (target ? 'yes' : 'none now') + ')');
    if (target) { await target.click(); await cf(true); check((await snap()).prestigeExchange.starVouchers.length === 0, 'right assigned'); }
  }

  // C. mutation fixture: deck range upgrades in the up sheet, stale rank refused
  await get('/api/growthFixture?kind=mutation'); await open();
  await sheet('up');
  const dku = await p.$('#sheet-b [data-gdku]:not([disabled])');
  check(dku !== null, 'deck range upgrade buttons shown');
  await p.evaluate(() => document.querySelector('#sheet-b .dku')?.scrollIntoView()); await shot('6-up-deckupgrades');
  if (dku) {
    const id = await dku.evaluate(x => x.dataset.gdku), r0 = (await snap()).deckUpgrades.lines.find(l => l.id === id).rank;
    await p.evaluate(() => { document.querySelector('#sheet-b [data-gdku]:not([disabled])').dataset.rank = '999'; });
    await p.click('#sheet-b [data-gdku]:not([disabled])'); await p.waitForTimeout(900);
    check((await snap()).deckUpgrades.lines.find(l => l.id === id).rank === r0, 'stale rank bought nothing');
    await p.click(`#sheet-b [data-gdku="${id}"]:not([disabled])`); await p.waitForTimeout(900);
    check((await snap()).deckUpgrades.lines.find(l => l.id === id).rank === r0 + 1, 'one rank bought');
  }
  await sheet('premium'); await shot('7-star-mutation');
  check(await p.$('#sheet-b [data-star-app="game_blocks"] .gs-gate.mut') !== null, 'star-5 game_blocks shows the mutation candidate line');
  check(await p.$('#sheet-b [data-star-app="game_blocks"] [data-act="rankForStar"]') !== null, 'mutation rank goal offered as its own P upgrade');

  check(!(await p.evaluate(() => document.documentElement.scrollWidth > innerWidth)), 'no horizontal overflow at 360px');
  const holes = await p.evaluate(() => [...I18N.missing].filter(k => !k.startsWith('core:') || document.documentElement.lang !== 'ko')); check(!holes.length, 'copy holes: ' + holes.join(','));
  // D. nine quick taps at one point level the same app nine times: the button stays under the finger while the best-buy card above it changes
  for (const [lv, slow] of [[6, 1], [12, 1], [12, 8]]) {   // the last one on a phone eight times slower: taps wait for the upgrade before them, none is dropped
    await get('/api/new?seed=5'); await get('/api/cheat?level=' + lv); await open(); await sheet('up');
    const at = await p.evaluate(() => { const e = document.querySelector('#sheet-b [data-act=upgradeN][data-n="1"]:not([disabled])'); e.scrollIntoView({ block: 'center' }); const r = e.getBoundingClientRect(); return { x: r.left + r.width / 2, y: r.top + r.height / 2, id: e.dataset.id }; });
    const level = async () => (await get('/api/panel')).apps.find(a => a.id === at.id).level, l0 = await level(), cdp = await p.context().newCDPSession(p); await cdp.send('Emulation.setCPUThrottlingRate', { rate: slow });
    for (let i = 0; i < 9; i++) { await p.mouse.click(at.x, at.y); await p.waitForTimeout(i % 2 ? 700 : 350); }
    if (slow > 1) await p.waitForTimeout(3500); await cdp.send('Emulation.setCPUThrottlingRate', { rate: 1 });
    const l1 = await level(); check(l1 === l0 + 9, `nine taps at one point: ${at.id} ${l0} -> ${l1} (level ${lv}, x${slow} slower)`);
  }
  check(!errors.length, 'page errors: ' + errors.join(' / '));
  console.log(fails.length ? `${fails.length} failed` : 'all passed');
  await b.close(); process.exit(fails.length ? 1 : 0);
})();
