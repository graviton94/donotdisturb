// Growth edition (growthEdition=1) screen contract test. Needs the JVM dev server with --growth-v1 on 8765:
//   /opt/gradle/bin/gradle --offline -q -p core installDist
//   core/build/install/notification-cleaner-core/bin/notification-cleaner-core serve 8765 app/src/main/assets/game --growth-v1
// node tools/game-page/growthtest.js <outDir> [ko|en]
// Covers: star sheet from starDisplay/rankPath/starOffer, rankForStar (P only, own confirm), stale quotes (star / item)
// re-read without retry, ticket payment + starReceipt card, item offers in the shop, no bulk x2 copy in the up sheet.
const { chromium } = require('playwright');
const out = process.argv[2] || '/tmp/growthtest', lang = process.argv[3] || 'ko'; require('fs').mkdirSync(out, { recursive: true });
const BASE = 'http://127.0.0.1:8765';
const fails = []; const check = (ok, what) => { console.log((ok ? 'ok   ' : 'FAIL ') + what); if (!ok) fails.push(what); };
(async () => {
  const fx = await (await fetch(BASE + '/api/growthFixture?kind=first')).json();
  check(fx.growthEdition === 1, 'fixture first is growth edition');
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 360, height: 780 } });
  const errors = []; p.on('pageerror', e => errors.push(e.message)); p.on('console', m => m.type() === 'error' && errors.push(m.text()));
  await p.goto(`${BASE}/index.html?novn&notitle&auto=0&lang=${lang}&noftue`); await p.waitForTimeout(3500);
  await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.waitForTimeout(300);
  await p.evaluate(() => { closeAll(); }); await p.waitForTimeout(300);
  const shot = async n => { await p.waitForTimeout(450); await p.screenshot({ path: `${out}/${lang}-${n}.png` }); };
  const cf = async ok => { await p.waitForSelector('#cf.on', { timeout: 3000 }); const t = await p.$eval('#cf', e => e.innerText); await p.click(ok ? '#cf-ok' : '#cf-no'); await p.waitForTimeout(700); return t; };
  const bm = () => p.evaluate(() => fetch('/api/bm').then(r => r.json()));
  const toastText = () => p.evaluate(() => [...document.querySelectorAll('.toast')].map(t => t.innerText).join(' | '));
  const g = k => p.evaluate(k => $g(k), k);

  // 1. star sheet
  await p.evaluate(() => __load().then(() => __sheet('premium'))); await p.waitForTimeout(800);
  await shot('1-star-sheet');
  const sheet = await p.$eval('#sheet-b', e => e.innerText);
  check(await p.$eval('#sheet-b .pic2', e => e.offsetHeight > 0 && e.getAttribute('aria-label')) === await g('star_chance_note'), 'star sheet draws the growth note');
  check(!sheet.includes(await p.evaluate(() => $t('any_app_to_2_for'))) && !sheet.includes(await p.evaluate(() => $t('value_to', 'Q').replace('Q', ''))), 'no old fixed-x2 star copy in the growth sheet');
  check(await p.$('#sheet-b [data-star-app="alarm"] [data-act="rankForStar"]') !== null, 'alarm offers rankForStar (gate app_rank)');
  check(await p.$('#sheet-b [data-star-app="alarm"] [data-act="premium"]') === null, 'no star pay button before the qualification');
  const missing = await p.evaluate(() => [...I18N.missing].filter(k => k.startsWith('growth:') || k.startsWith('star:')));
  check(!missing.length, 'growth copy holes: ' + missing.join(','));

  // 2. rank for star: P only, own confirm, then a fresh read shows the two pay ways
  const before = await bm();
  await p.click('#sheet-b [data-star-app="alarm"] [data-act="rankForStar"]');
  const cft = await cf(true);
  check(cft.includes(await g('star_rank_only')), 'rank confirm says points only');
  await p.waitForTimeout(600);
  const mid = await bm(), alarm = mid.premium.find(a => a.id === 'alarm');
  check(alarm.rankPath.gate === 'ready' && alarm.starOffer, 'after rankForStar alarm is ready with a starOffer');
  check(mid.vouchers === before.vouchers && mid.data === before.data, 'rankForStar spent no data or tickets');
  await shot('2-star-ready');
  check(await p.$('#sheet-b [data-star-app="alarm"] [data-act="premium"][data-voucher="1"]') !== null, 'ticket pay button shown');
  check(await p.$('#sheet-b [data-star-app="alarm"] [data-act="premium"][data-voucher="0"]') !== null, 'data pay button shown');

  // 3. stale star quote: refused, re-read, nothing paid, no retry
  await p.evaluate(() => document.querySelector('#sheet-b [data-star-app="alarm"] [data-act="premium"][data-voucher="1"]').dataset.quote = 'stale');
  await p.click('#sheet-b [data-star-app="alarm"] [data-act="premium"][data-voucher="1"]:not([disabled])');
  await cf(true); await p.waitForTimeout(500);
  check((await toastText()).includes(await g('star_requote')), 'stale star quote -> star_requote toast');
  const after3 = await bm();
  check(after3.vouchers === mid.vouchers && after3.premium.find(a => a.id === 'alarm').stars === 0, 'stale quote paid nothing');

  // 4. cancel the confirm: nothing happens
  await p.click('#sheet-b [data-star-app="alarm"] [data-act="premium"][data-voucher="1"]:not([disabled])');
  await cf(false);
  check((await bm()).vouchers === mid.vouchers, 'cancelled confirm paid nothing');

  // 5. pay with tickets: receipt card, before/after lines
  await p.click('#sheet-b [data-star-app="alarm"] [data-act="premium"][data-voucher="1"]:not([disabled])');
  const cft5 = await cf(true); await p.waitForTimeout(900);
  check(/★\s*1|1/.test(cft5), 'star confirm shows the target');
  await shot('3-star-receipt');
  const aq = await p.$eval('#acquisition', e => e.classList.contains('on') ? e.innerText : '');
  check(aq.includes(await p.evaluate(() => $g('star_pay_tickets', 2))), 'receipt shows the tickets actually spent');
  const after5 = await bm();
  check(after5.premium.find(a => a.id === 'alarm').stars === 1 && after5.vouchers === mid.vouchers - 2, 'star 1 bought with 2 tickets');
  await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.waitForTimeout(400);

  // 6. shop items: the offer decides the button; stale item quote re-reads
  await p.evaluate(() => { closeAll(); __sheet('data'); }); await p.waitForTimeout(900);
  await shot('4-shop-items');
  const btns = await p.$$eval('#sheet-b [data-act="buyItem"]', l => l.map(x => ({ q: !!x.dataset.quote, d: x.disabled || x.classList.contains('dis') || x.hasAttribute('aria-disabled') })));
  check(btns.length > 0 && btns.every(x => x.q), 'every item button carries its quote');
  // with data in hand the place to spend it comes first, and every item says what it does
  const sh = await p.evaluate(async () => { const m = await (await fetch('/api/bm')).json(), q = s => document.querySelector('#sheet-b ' + s).getBoundingClientRect().top; return { can: m.items.some(i => i.itemOffer?.canUse), first: q('[data-act="buyItem"]') < q('[data-act="buyData"]'), bare: [...document.querySelectorAll('#sheet-b [data-act="buyItem"]')].filter(x => m.items.find(i => i.id === x.dataset.item).itemOffer?.amount !== '0' && !x.closest('.it').querySelector('.pg')?.textContent.trim()).length }; });
  check(sh.can === sh.first && sh.bare === 0, 'data shop order or a missing effect ' + JSON.stringify(sh));
  const any = await p.$('#sheet-b [data-act="buyItem"][data-pay="data"]');
  if (any) {
    await p.evaluate(() => { const x = document.querySelector('#sheet-b [data-act="buyItem"][data-pay="data"]'); x.dataset.quote = 'stale'; x.disabled = false; x.removeAttribute('aria-disabled'); x.classList.remove('dis'); });
    const d0 = (await bm()).data;
    await p.click('#sheet-b [data-act="buyItem"][data-pay="data"]');
    if (await p.$('#cf.on')) await cf(true);
    await p.waitForTimeout(600);
    check((await bm()).data === d0, 'stale item quote spent no data');
  }

  // 7. up sheet: cap and next qualification, no bulk x2 copy
  await p.evaluate(() => { closeAll(); __sheet('up'); }); await p.waitForTimeout(900);
  await shot('5-up');
  const up = await p.$eval('#sheet-b', e => e.innerText);
  check(!up.includes(await p.evaluate(() => $t('more_to_lv_value_2', 'X', 'Y').split('·').pop().trim())), 'no bulk value x2 line in growth up rows');
  check(up.includes('/12'), 'level cap shown');

  // 8. pass sheet
  await p.evaluate(() => { closeAll(); __sheet('pass'); }); await p.waitForTimeout(900);
  await shot('6-pass');
  check(await p.$eval('#sheet-b .pv .pv-n', e => /2,200/.test(e.textContent)) && await p.$$eval('#sheet-b .foot span', e => e.length <= 2), 'pass: the price basis sits inside the list it explains, the foot keeps two lines');

  const overflow = await p.evaluate(() => document.documentElement.scrollWidth > innerWidth);
  check(!overflow, 'no horizontal overflow at 360px');
  check(!errors.length, 'page errors: ' + errors.join(' / '));
  console.log(fails.length ? `${fails.length} failed` : 'all passed');
  await b.close(); process.exit(fails.length ? 1 : 0);
})();
