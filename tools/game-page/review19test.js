// v1.9 QA. Run the same script against the before and after development servers.
const { chromium } = require('playwright');
const assert = require('node:assert/strict');
const fs = require('node:fs');

const base = process.env.GAME_TEST_URL || 'http://127.0.0.1:8765';
const before = process.env.REVIEW_BASELINE === '1';
const output = process.argv[2];
if (!output) throw Error('Provide an output directory');
fs.mkdirSync(output, { recursive: true });

async function api(path) {
  const response = await fetch(base + '/api/' + path);
  if (!response.ok) throw Error(`HTTP ${response.status} for ${path}`);
  return response.json();
}

async function fixture(browser, scheme, perf = false, reducedMotion = 'no-preference', hasTouch = false) {
  await api('v19Fixture?level=80');
  const page = await browser.newPage({
    viewport: { width: 390, height: 844 }, deviceScaleFactor: 2, colorScheme: scheme, reducedMotion, hasTouch,
  });
  const errors = [];
  page.on('pageerror', e => { errors.push(e.message); console.error('Browser:', e.message); });
  await page.addInitScript(() => localStorage.setItem('ftue', '9'));
  await page.goto(base + '/index.html?novn&notitle&auto=0&lang=ko&rankv2=1&noattend' + (perf ? '&cosPerf=4' : ''));
  await page.waitForFunction(() => window.__trk?.some(([event]) => event === 'game_session_start'));
  const open = async name => {
    await page.evaluate(k => window.__dbg.open(k), name);
    await page.locator('#sheet.open').waitFor();
    await page.waitForTimeout(540);
  };
  return { page, open, errors };
}

async function verifyLateClick(browser, legacyWebView = false) {
  const { page, errors } = await fixture(browser, 'light', false, 'no-preference', true);
  try {
    const goal = page.locator('[data-dock=shop]');
    await goal.waitFor();
    const { x, y, width, height } = await goal.boundingBox();
    const point = { x: x + width / 2, y: y + height / 2 };
    await page.evaluate(legacyWebView => {
      window.goalClicks = [];
      document.querySelector('[data-dock=shop]').addEventListener('click', e => window.goalClicks.push(e.isTrusted));
      if (legacyWebView) {
        // Match the old Android pointerdown while keeping the real browser touch and development API.
        window.addEventListener('pointerdown', e => {
          Object.defineProperty(e, 'pointerType', { value: '' });
          window.Game = { buzz() {} };
        }, { capture: true, once: true });
        window.addEventListener('pointerdown', () => { delete window.Game; }, { once: true });
        window.addEventListener('pointerup', e => { window.releaseTime = e.timeStamp; }, { capture: true, once: true });
      }
    }, legacyWebView);
    await page.touchscreen.tap(point.x, point.y);
    await page.waitForFunction(() => document.querySelector('#sheet.open')?.dataset.kind === 'shop');
    assert.deepEqual(await page.evaluate(() => window.goalClicks), [false]);
    assert.equal(await page.evaluate(({ x, y }) => document.elementFromPoint(x, y)?.id, point), 'scrim');
    if (legacyWebView) {
      await page.waitForTimeout(850);
      // Input generated with pointerup can be delivered after that input's 800ms window.
      await page.evaluate(() => window.addEventListener('click', e => {
        Object.defineProperty(e, 'timeStamp', { value: window.releaseTime });
      }, { capture: true, once: true }));
    }
    await page.mouse.click(point.x, point.y);
    assert.equal(await page.locator('#sheet.open').count(), 1, 'a click at the prior release point must not close the new sheet');
    if (!legacyWebView) await page.waitForTimeout(850);
    await page.mouse.click(point.x, point.y);
    assert.equal(await page.locator('#sheet.open').count(), 0, 'the same point can be clicked again after the guard expires');
    assert.deepEqual(errors, []);
  } finally { await page.close(); }
}

async function take(page, scheme, name, target) {
  if (target) {
    await page.locator(target).first().evaluate(e => e.scrollIntoView({ block: 'center' }));
    await page.waitForTimeout(200);
  }
  await page.screenshot({ path: `${output}/${scheme}-${name}.png` });
}

const gameProgress = ({ wallet, swipes, energy, rows, cosmeticLoadout }) =>
  ({ wallet, swipes, energy, rows, cosmeticLoadout });

async function exercise(browser, scheme) {
  const { page, open, errors } = await fixture(browser, scheme);

  if (!before) {
    // board explanations are Miru's corner lines now: held while a sheet is up, said once the board is back
    await open('up');
    const line = () => page.evaluate(() => { const m = window.__miru(); return m.state === 'on' ? m.pages.join() : ''; }), own = await line();   // the sheet's own first-visit line may stand there
    await page.evaluate(() => window.__dbg.refresh()); await page.waitForTimeout(1200);
    assert.ok([own, ''].includes(await line()), 'a board line must not come up over the upgrade sheet');
    await take(page, scheme, '09-notice-upgrade');
    await page.locator('#scrim').dispatchEvent('click');
    await page.waitForFunction(() => window.__miru().state === 'on' && window.__miru().text.length > 0, null, { timeout: 8000 });
    await take(page, scheme, '09-notice-resumed');
  }

  await open('ach');
  await take(page, scheme, '01-achievement-footer', '[data-act=claimAchievementRank]');
  await take(page, scheme, '03-achievement-progress', '[data-act=claimAchievementRank]');
  const ach = await page.locator('#sheet-b').innerText();
  assert.equal(ach.includes('칭호는 보여 주기용이에요'), before);
  assert.equal(ach.includes('준비 중'), before);
  assert.match(ach, before ? /6\s*\/\s*2/ : /2\s*\/\s*2/);

  await open('chal');
  const claim = page.locator('#rank-claim');
  await take(page, scheme, '04-weekly-claim', '#rank-last');
  if (!before) {
    assert.equal(await page.locator('#rank-last .rk.last > .mbtn.green').count(), 1);
    assert.equal(await page.locator('#sheet-b .mbtn.gold.big').count(), 1);
    await claim.click();
    await page.locator('.gainpop').first().waitFor();
    await page.screenshot({ path: `${output}/${scheme}-04-weekly-pop.png` });
    assert.equal(await claim.count(), 0);
  }
  await page.locator('#chal-go').click();
  await page.locator('#chud.on').waitFor();
  await page.evaluate(() => window.__dbg.swipeHint());
  await page.waitForTimeout(1500);
  await page.evaluate(async () => { const x = document.getElementById('chud-x'); x.click(); await new Promise(r => setTimeout(r, 420)); x.click(); });
  const card = page.locator('#chres.on');
  await card.waitFor();
  if (!before) {
    assert.match(await card.innerText(), /직접 밀어서 번 P만 · [\d.]+ P/);
    assert.match(await card.innerText(), /4B P당 1,000점/);
    assert.match(await card.innerText(), /보유 조각 \d+$/m);
  }
  await page.waitForTimeout(220);
  await take(page, scheme, '02-challenge-result');
  await page.locator('#chres-ok').click();
  await page.waitForFunction(() => !document.querySelector('#chres.on'));
  // OK reloads the panel, then reopens the challenge sheet; wait for it to settle before the next sheet.
  await page.locator('#sheet.open #chal-go').waitFor();
  await page.waitForTimeout(540);

  await open('up');
  await take(page, scheme, '05-upgrade');
  if (!before) {
    assert.match(await page.locator('[data-n=all]').innerText(), /모두 강화 \(낮은 등급부터\)/);
    const quotes = await page.locator('.g19-upgrade').evaluateAll(nodes => nodes.map(e => {
      const r = document.createRange(); r.selectNodeContents(e);
      return { text: e.textContent, boxes: r.getClientRects().length, fits: e.scrollWidth <= e.clientWidth + 1 };
    }));
    assert.ok(quotes.some(row => /as P/.test(row.text)));
    assert.ok(quotes.every(row => row.boxes === 1 && row.fits), JSON.stringify(quotes));
  }

  await open('cos');
  await take(page, scheme, '08-exchange-header');
  await take(page, scheme, '06-exchange-scenes', '.px-shelf');
  await page.locator('[data-sel=firework_burst]').click();   // the shop window shows the picked item
  const snapshot = gameProgress(await api('snapshot'));
  await page.locator('[data-try=firework_burst]').click();
  await page.locator('#tryon.on').waitFor();
  if (!before) {
    const canvas = page.locator('#cos-live-preview');
    await page.waitForFunction(() => document.getElementById('cos-live-preview').dataset.chain === '3', undefined, { timeout: 2000 });
    assert.equal(await canvas.getAttribute('data-phase'), 'burst');
  }
  await take(page, scheme, '06-full-burst');
  if (!before) {
    await page.waitForFunction(() => document.getElementById('cos-live-preview').dataset.phase === 'coins');
    await take(page, scheme, '06-full-coins');
    assert.deepEqual(gameProgress(await api('snapshot')), snapshot);
  }
  await page.waitForFunction(() => !document.querySelector('#tryon.on'), undefined, { timeout: 10_000 });

  await page.locator('[data-act=buyCosmetic][data-id=firework_burst]').click();
  await page.locator('#cosget.on').waitFor();
  await page.waitForTimeout(420);
  await take(page, scheme, '07-acquisition');
  if (!before) {
    const overflow = await page.locator('#cosget .cb19-flecks').evaluate(e => {
      const clip = e.getBoundingClientRect(), title = document.querySelector('#cosget .cg > b').getBoundingClientRect();
      return getComputedStyle(e).overflow !== 'hidden' || clip.bottom > title.top;
    });
    assert.equal(overflow, false);
  }
  await page.locator('#cg-no').click();

  if (!before) {
    await page.locator('[data-sel=type_keys]').click();
    await page.locator('[data-try=type_keys]').click();
    await page.waitForFunction(() => document.getElementById('cos-live-preview').dataset.audioBursts === '1');
    await page.locator('#tryon-close').click();
    await page.locator('#sheet.open').waitFor();
  }
  assert.deepEqual(errors, []);
  await page.close();
}

async function measure(browser, scheme) {
  const { page, open, errors } = await fixture(browser, scheme, true);
  await open('cos');
  await page.locator('[data-sel=firework_burst]').click();
  await page.waitForFunction(() => window.__dbg.previewStats().filter(v => v.visible && v.frames > 50).length === 1);
  const sample = await page.evaluate(() => new Promise(resolve => {
    const start = performance.now(), atStart = window.__dbg.previewStats();
    const intervals = [], burst = new Map(atStart.map(x => [x.id, x.chain]));
    let last = start;
    function frame(now) {
      intervals.push(now - last); last = now;
      const current = window.__dbg.previewStats();
      for (const v of current) burst.set(v.id, Math.max(burst.get(v.id), v.chain));
      if (now - start < 6_000) { requestAnimationFrame(frame); return; }
      const seconds = (now - start) / 1000;
      const frameTimes = intervals.slice(1).sort((a, b) => a - b);
      resolve({
        seconds, rafFps: intervals.length / seconds, p95Ms: frameTimes[Math.floor(frameTimes.length * .95)],
        over25Ms: frameTimes.filter(t => t > 25).length,
        previews: current.map((v, i) => ({ id: v.id, fps: (v.frames - atStart[i].frames) / seconds, chain: burst.get(v.id) })),
      });
    }
    requestAnimationFrame(frame);
  }));
  assert.ok(sample.previews.length === 1 && sample.previews.every(v => v.chain >= 2));
  assert.ok(sample.previews.find(v => v.id === 'firework_burst').chain === 3);
  assert.deepEqual(errors, []);
  await page.close();
  return sample;
}

async function verifyDefaultBudget(browser) {
  for (const mode of ['no-preference', 'reduce']) {
    const { page, open } = await fixture(browser, 'light', false, mode);
    await open('cos');
    await page.locator('[data-sel=firework_burst]').click();
    await page.waitForFunction(() => window.__dbg.previewStats().filter(v => v.visible && v.frames > 0).length === 1);
    if (mode !== 'reduce') {
      await page.waitForFunction(() => window.__dbg.previewStats().filter(v => v.frames > 10).length === 1);
    }
    const a = await page.evaluate(() => window.__dbg.previewStats().map(v => v.frames));
    await page.waitForTimeout(500);
    const b = await page.evaluate(() => window.__dbg.previewStats().map(v => v.frames));
    assert.equal(b.filter((v, i) => v > a[i]).length, mode === 'reduce' ? 0 : 1);
    if (mode === 'reduce') {
      await page.locator('[data-try=firework_burst]').click();
      assert.equal(await page.locator('#cos-live-preview').getAttribute('data-chain'), '0');
      await page.locator('#tryon-close').click();
    }
    await page.close();
  }
}

(async () => {
  const browser = await chromium.launch();
  try {
    if (process.env.REVIEW_PERF !== '1') {
      if (!before) {
        await verifyLateClick(browser);
        await verifyLateClick(browser, true);
      }
      for (const scheme of ['light', 'dark']) await exercise(browser, scheme);
    }
    if (!before && process.env.REVIEW_SHOTS_ONLY !== '1') {
      const metrics = {};
      for (const scheme of ['light', 'dark']) {
        metrics[scheme] = await measure(browser, scheme);
        console.log(scheme, JSON.stringify(metrics[scheme]));
      }
      await verifyDefaultBudget(browser);
      fs.writeFileSync(`${output}/fps.json`, JSON.stringify(metrics, null, 2) + '\n');
      console.log(JSON.stringify(metrics));
    }
    console.log('v1.9 QA verified');
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error); process.exit(1); });
