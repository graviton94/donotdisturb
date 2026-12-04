// v1.9 fixture on the local development server. Captures mobile screenshots at 2×.
const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const url = process.env.GAME_TEST_URL || 'http://127.0.0.1:8765';
const output = process.argv[2];
fs.mkdirSync(output, { recursive: true });
const api = async path => (await fetch(url + '/api/' + path)).json();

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
    await page.goto(url + '/index.html?novn&notitle&auto=0&lang=ko&rankv2=1');
    await page.waitForFunction(() => window.__dbg);
    await open('attend');
    const claim = page.locator('[data-act=claimGrowthMission][data-id=daily]');
    await claim.waitFor();
    assert.equal(await claim.isEnabled(), true);
    await page.screenshot({ path: path('attend') });
    await claim.click();
    await page.waitForFunction(() => !document.querySelector('[data-act=claimGrowthMission][data-id=daily]'));

    await open('ach');
    const rank = page.locator('[data-act=claimAchievementRank]').first();
    await rank.scrollIntoViewIfNeeded();
    await page.screenshot({ path: path('ach') });
    assert.equal(await rank.isEnabled(), true);
    await rank.click();
    await page.waitForFunction(() => document.querySelector('.g19-card [data-act=claimAchievementRank]'));

    await open('up');
    assert.match(await page.locator('#sheet-b').innerText(), /알림당/);
    await page.screenshot({ path: path('up') });
    await open('reset');
    await page.screenshot({ path: path('reset') });

    await open('chal');
    assert.match(await page.locator('#sheet-b').innerText(), /밀기 [0-9]+회/);
    await page.waitForSelector('#rank-list .rk .ttl');
    await page.screenshot({ path: path('chal') });
    await page.locator('#rank-list').scrollIntoViewIfNeeded();
    await page.screenshot({ path: path('rank') });
    await page.locator('#chal-go').click();
    await page.waitForSelector('#chud.on');
    const board = await api('snapshot');
    assert.equal(board.challengeV2.rule.league, 'L1');
    await page.evaluate(() => window.__dbg.swipeHint());
    await page.waitForTimeout(1600);
    await page.locator('#chud-x').click();
    await page.waitForSelector('#chres.on');
    assert.match(await page.locator('#chres').innerText(), /점/);
    await page.screenshot({ path: path('challenge-result') });
    await page.locator('#chres-ok').click();
    await page.waitForFunction(() => !document.querySelector('#chres.on'));

    await open('cos');
    const card = page.locator('[data-act=buyCosmetic][data-id=firework_burst]');
    await card.waitFor();
    await card.scrollIntoViewIfNeeded();
    await page.screenshot({ path: path('cos') });
    await page.locator('[data-try=office_desk]').click();
    await page.waitForSelector('#tryon.on');
    assert.equal(await page.locator('#cos-live-preview').getAttribute('data-clip'), 'office_desk');
    await page.waitForFunction(() => Number(document.getElementById('cos-live-preview').dataset.chain) >= 1);
    await page.screenshot({ path: path('cos-board') });
    await page.waitForFunction(() => !document.querySelector('#tryon.on'), undefined, { timeout: 12_000 });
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
