// v1.9 fixture on the local development server. Captures mobile screenshots at 2×.
const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const url = process.env.GAME_TEST_URL || 'http://127.0.0.1:8765';
const output = process.argv[2];
fs.mkdirSync(output, { recursive: true });
const api = async path => (await fetch(url + '/api/' + path)).json();
// a claimed reward leaves its card open until the player confirms it; wait for that card, press OK, wait for it to close
async function confirmReward(page) {
  const ok = page.locator('#acquisition.on .rw-card [data-aq-ok]');
  await ok.waitFor({ state: 'visible' });
  await ok.click();
  await page.locator('#acquisition.on').waitFor({ state: 'hidden' });
}

(async () => {
  const browser = await chromium.launch();
  for (const scheme of ['light', 'dark']) {
    await api('v19Fixture?level=80');
    const page = await browser.newPage({ viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, colorScheme: scheme });
    const errors = [];
    page.on('pageerror', e => errors.push(e.message));
    await page.addInitScript(() => localStorage.setItem('ftue', '9'));
    const path = name => `${output}/${scheme}-${name}.png`;
    const open = async name => {
      await page.evaluate(k => window.__dbg.open(k), name);
      await page.locator('#sheet.open').waitFor();
      await page.waitForTimeout(700);
    };
    await page.goto(url + '/index.html?novn&notitle&auto=0&lang=ko&rankv2=1' + (process.env.LEADTEST_REDUCE ? '&reduce=1' : ''));
    await page.waitForFunction(() => window.__dbg);
    await open('attend');
    const claim = page.locator('[data-act=claimGrowthMission][data-id=daily]');
    await claim.waitFor();
    assert.equal(await claim.isEnabled(), true);
    await page.screenshot({ path: path('attend') });
    // today's pay is pictured above the button, every item of it, and each mission prize sits beside its three goals
    const visit = await page.evaluate(async () => { const m = await (await fetch('/api/bm')).json(), d = m.board[(m.claimedToday ? m.streak : m.today) - 1]; return { want: (d.data ? 1 : 0) + (d.vouchers ? 1 : 0) + d.tickets.length, got: document.querySelectorAll('.at3 .now p').length, days: document.querySelectorAll('.at3>div').length, rows: [...document.querySelectorAll('.mr-row')].map(r => r.querySelectorAll('.mr').length + ':' + r.querySelectorAll('.mr-go').length) }; });
    assert.deepEqual([visit.got, visit.days, visit.rows.length], [visit.want, 3, 3]); assert.ok(visit.rows.every(r => r === '3:1'), visit.rows.join());
    await claim.click();
    await page.waitForFunction(() => !document.querySelector('[data-act=claimGrowthMission][data-id=daily]'));
    assert.equal(await page.locator('.mr-go.got').count() > 0, true);
    await page.waitForTimeout(300); await page.screenshot({ path: path('attend-got') });
    await confirmReward(page);

    // the day turns at 00:00 UTC: the inbox says it on the player's own clock, never "midnight"
    await open('inbox');
    const turn = await page.evaluate(() => new Date((Math.floor(Date.now() / 864e5) + 1) * 864e5).toLocaleTimeString('ko', { hour: 'numeric' }));
    assert.ok((await page.locator('#sheet-b').innerText()).replace(/\s+/g, ' ').includes(turn), 'inbox does not say ' + turn);
    await open('ach');
    const rank = page.locator('[data-act=claimAchievementRank]').first();
    await rank.scrollIntoViewIfNeeded();
    await page.screenshot({ path: path('ach') });
    // one row per achievement, its next rank in the same row, and the one with a prize to take on top
    assert.deepEqual(await page.evaluate(() => { const r = [...document.querySelectorAll('#sheet-b .it.ach')]; return [r.length, r.filter(x => x.querySelector('.mr-go')).length, !!r[0].querySelector('[data-act=claimAchievementRank]:enabled')]; }), [9, 9, true]);
    assert.equal(await rank.isEnabled(), true);
    await rank.click();
    await page.waitForFunction(() => document.querySelector('.it.ach.got [data-act=claimAchievementRank]'));
    await confirmReward(page);

    await open('up');
    assert.match(await page.locator('#sheet-b').innerText(), /알림마다/);
    await page.screenshot({ path: path('up') });
    await open('reset');
    await page.screenshot({ path: path('reset') });
    // shop: everything that can be bought comes before what is still locked; locked apps are small tiles, never rows
    await open('shop');
    const sh = await page.evaluate(async () => { const q = await (await fetch('/api/panel')).json(), all = [...document.querySelectorAll('#sheet-b .it [data-act=buy],#sheet-b .shut-g [data-info]')].map(x => x.dataset.id || x.dataset.info), open = new Set(q.apps.filter(a => a.open || a.owned).map(a => a.id)); return { firstShut: all.findIndex(i => !open.has(i)), lastOpen: all.reduce((m, i, k) => open.has(i) ? k : m, -1), rows: [...document.querySelectorAll('#sheet-b .it')].filter(x => x.querySelector('.lockc')).length }; });
    assert.ok(sh.firstShut < 0 || sh.firstShut > sh.lastOpen, JSON.stringify(sh)); assert.equal(sh.rows, 0);
    // upgrade: the suggested app is marked on its own row; the same one-level button never appears twice
    await open('up');
    const up = await page.evaluate(() => { const l = [...document.querySelectorAll('#sheet-b .g19-upcard')].map(x => x.querySelector('[data-act=upgradeN]').dataset.id), g = document.querySelector('#sheet-b .gbu'); return { best: document.querySelectorAll('.g19-upcard.best').length, twice: l.length - new Set(l).size, dup: !!g && g.dataset.bu === 'level' && g.dataset.n === '1' }; });
    assert.ok(up.best <= 1 && !up.twice && !up.dup, JSON.stringify(up));
    // passes: what the data is worth stands above the button, the itemised list is folded under it and opens on tap; settings: one language title, one erase button
    await open('pass');
    const pv = await page.evaluate(() => { const d = [...document.querySelectorAll('#sheet-b details.pv')], shut = d.every(x => !x.open && x.querySelector('.pv-t span').textContent.trim()); d[0].querySelector('summary').click(); return { n: d.length, shut, open: d[0].open, rows: d[0].querySelectorAll('.pv-r').length, buy: document.querySelectorAll('#sheet-b [data-act=buyPass]').length, worth: [...document.querySelectorAll('#sheet-b .pz-val')].filter(x => /\d+%/.test(x.innerText)).length }; });
    assert.ok(pv.worth === 3 && pv.n === 3 && pv.buy === 3 && pv.shut && pv.open && pv.rows >= 4, JSON.stringify(pv));
    await open('settings');
    const se = await page.evaluate(() => { const t = document.getElementById('sheet-b'), w = [...t.querySelectorAll('.st-w .m')]; return { lang: [...t.querySelectorAll('.h3,b')].filter(x => x.textContent.trim() === $t('language')).length, vol: !!t.querySelector('#vol2'), vib: !!t.querySelector('[data-sw=vib]'), wipe: t.querySelectorAll('#wipe').length, cut: w.some(x => x.scrollWidth > x.clientWidth + 1) }; });
    assert.deepEqual(se, { lang: 1, vol: true, vib: true, wipe: 1, cut: false });
    // rewards: a single gift is the banner, several are listed; never the same gift twice. collection: framed icons sit level with the plain ones
    await open('inbox');
    const ib = await page.evaluate(async () => { const st = await (await fetch('/api/snapshot')).json(), l = (st.claimables || []).filter(c => c.kind !== 'action' && c.kind !== 'ad'), b = l.filter(c => c.bulkEligible).length, rows = document.querySelectorAll('#sheet-b .ib-row:not(.ib-adrow)').length; return { want: l.length === 1 && b === 1 ? 0 : l.length, rows, btn: !!document.querySelector('#sheet-b [data-inbox-all]') === b > 0 }; });
    assert.ok(ib.rows === ib.want && ib.btn, JSON.stringify(ib));
    await open('book');
    const bk = await page.evaluate(() => { const y = [...document.querySelectorAll('#sheet-b .book-g')[0].querySelectorAll('.book-i')].slice(0, 4).map(x => { const r = x.children[0].getBoundingClientRect(), t = x.getBoundingClientRect(); return Math.round(r.top + r.height / 2 - t.top); }); return Math.max(...y) - Math.min(...y); });
    assert.ok(bk <= 2, 'collection icons off level by ' + bk);
    assert.ok(await page.evaluate(() => [...document.querySelectorAll('#sheet-b .bm-i')].every(x => { const r = x.getBoundingClientRect(); return [...x.querySelectorAll('.rw span')].every(q => { const w = q.getBoundingClientRect(); return w.left >= r.left && w.right <= r.right; }); })), 'a collection reward leaves its box');
    // the deck's empty slot leads to the shop when there is no spare app
    await open('deck');
    const spare = await page.evaluate(() => !!document.querySelector('.dk-own .dk-t'));
    if (!spare && await page.$('.dk-t.empty')) { await page.click('.dk-t.empty'); await page.waitForTimeout(500); assert.equal(await page.evaluate(() => document.getElementById('sheet').dataset.kind), 'shop'); }
    await open('reset');
    // what this reset opens is pictured, and the button is there without scrolling
    const rs = await page.evaluate(async () => { const q = await (await fetch('/api/panel')).json(), b = document.querySelector('#sheet-b [data-act=reset]').getBoundingClientRect(), s = document.getElementById('sheet-b').getBoundingClientRect(); return { want: Math.min(4, q.backupShop.filter(x => !x.open && x.minResets === (q.resets || 0) + 1).length), got: document.querySelectorAll('.rs-og>div').length, seen: b.bottom <= s.bottom }; });
    assert.deepEqual([rs.got, rs.seen], [rs.want, true]);

    await open('chal');
    assert.match(await page.locator('#sheet-b').innerText(), /[0-9]+번 밀기/);
    await page.waitForSelector('#rank-list .lg-ladder .ttl');
    await page.screenshot({ path: path('chal') });
    await page.locator('#rank-list').scrollIntoViewIfNeeded();
    await page.screenshot({ path: path('rank') });
    await page.locator('#chal-go').click();
    await page.waitForSelector('#chud.on');
    const board = await api('snapshot');
    assert.equal(board.challengeV2.rule.league, 'L1');
    await page.evaluate(() => window.__dbg.swipeHint());
    await page.waitForTimeout(1600);
    await page.evaluate(async () => { const x = document.getElementById('chud-x'); x.click(); await new Promise(r => setTimeout(r, 420)); x.click(); });
    await page.waitForSelector('#chres.on');
    assert.match(await page.locator('#chres').innerText(), /점/);
    await page.screenshot({ path: path('challenge-result') });
    await page.locator('#chres-ok').click();
    await page.waitForFunction(() => !document.querySelector('#chres.on'));
    // OK reloads the panel and then reopens the challenge sheet; let that land before switching sheets
    await page.waitForFunction(() => document.querySelector('#sheet.open #rank-list'));

    await open('cos');
    // the season shop shows tiles first; picking a tile brings up its preview card with buy and try buttons
    await page.locator('[data-sel=office_desk]').click();
    await page.locator('[data-try=office_desk]').waitFor();
    await page.screenshot({ path: path('cos') });
    await page.locator('[data-try=office_desk]').click();
    await page.waitForSelector('#tryon.on');
    assert.equal(await page.locator('#cos-live-preview').getAttribute('data-clip'), 'office_desk');
    await page.waitForFunction(() => Number(document.getElementById('cos-live-preview').dataset.chain) >= 1);
    await page.screenshot({ path: path('cos-board') });
    await page.waitForFunction(() => !document.querySelector('#tryon.on'), undefined, { timeout: 12_000 });
    await page.locator('[data-sel=firework_burst]').click();
    const card = page.locator('[data-act=buyCosmetic][data-id=firework_burst]');
    await card.waitFor();
    await card.click();
    await page.waitForSelector('#cosget.on');
    await page.screenshot({ path: path('cos-acquired') });
    await page.locator('#cg-eq').click();
    assert.equal((await api('snapshot')).cosmeticLoadout.burst, 'firework_burst');

    assert.deepEqual(errors, []);
    await page.close();
  }
  await browser.close();
  console.log('v1.9 growth, L1 challenge, 2× light/dark, preview, exchange and equip passed');
})().catch(error => { console.error(error); process.exit(1); });
