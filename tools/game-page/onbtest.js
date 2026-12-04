// Browser QA for the onboarding flow. Start the core dev server before running.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const { chromium } = require('playwright');

const origin = 'http://127.0.0.1:8765';
const out = process.argv[2];
const url = (extra = '', lang = 'ko') => `${origin}/index.html?notitle&noattend&lang=${lang}${extra}`;
const state = page => page.evaluate(() => window.__onb());
const waitStep = (page, step, timeout = 12000) => page.waitForFunction(step => window.__onb?.().step === step, step, { timeout });

async function goNext(page, step) {
  await waitStep(page, step);
  const box = page.locator('#vn .vn-box');
  await box.evaluate(el => el.classList.contains('more') || el.click());
  await page.waitForFunction(() => document.querySelector('#vn .vn-box').classList.contains('more'));
  await box.click();
}

async function swipeRow(page, id) {
  const p = await page.evaluate(id => {
    const debug = window.__dbg;
    const r = document.querySelector('#stage').getBoundingClientRect();
    return { x: r.left + r.width * .28, end: r.left + r.width * .79, y: r.top + (debug.rowY(id) + debug.CH / 2) * r.width / 390 };
  }, id);
  await page.mouse.move(p.x, p.y);
  await page.mouse.down();
  await page.mouse.move(p.end, p.y, { steps: 9 });
  await page.mouse.up();
}

async function main() {
  if (out) fs.mkdirSync(out, { recursive: true });
  const browser = await chromium.launch();
  const errors = [];
  const makePage = async (colorScheme = 'dark') => {
    const page = await browser.newPage({ viewport: { width: 360, height: 800 }, colorScheme, reducedMotion: 'reduce' });
    page.on('pageerror', err => errors.push(err.message));
    return page;
  };
  try {
    await fetch(origin + '/api/new?seed=5');
    const page = await makePage();
    await page.goto(url());
    await waitStep(page, 'greet');
    for (const step of ['greet', 'world', 'hud_points', 'hud_level', 'hud_battery', 'board', 'next',
      'dock_menu', 'dock_shop', 'dock_upgrade', 'dock_deck', 'dock_reward']) {
      await waitStep(page, step);
      assert.equal((await state(page)).locked, true, step);
      if (step !== 'greet' && step !== 'world') await page.locator('#vn .vn-hole').waitFor({ state: 'visible' });
      if (step === 'next') assert.ok(await page.locator('#next-cta').isDisabled());
      await goNext(page, step);
    }

    await waitStep(page, 'swipe');
    await page.reload();
    await page.waitForFunction(() => !!window.__onb?.().rowId);
    const guide = await state(page);
    assert.equal(guide.step, 'swipe');
    assert.ok(await page.evaluate(() => document.querySelector('#dock').inert));
    if (out) await page.screenshot({ path: out + '/ko-swipe.png' });
    const wrong = await page.evaluate(id => window.__dbg.rows().find(row => row.id !== id).id, guide.rowId);
    await swipeRow(page, wrong);
    assert.equal((await state(page)).step, 'swipe');
    await swipeRow(page, guide.rowId);
    await waitStep(page, 'praise');
    await page.waitForFunction(() => document.querySelector('#vn').dataset.onbStep === 'praise');
    await goNext(page, 'praise');
    await goNext(page, 'handoff');
    await waitStep(page, 'wait');
    assert.equal((await state(page)).locked, false);
    await page.waitForFunction(() => window.__onb().leftMs < 59500);
    const left = (await state(page)).leftMs;
    await page.reload();
    await waitStep(page, 'wait');
    assert.ok((await state(page)).leftMs <= left);
    await waitStep(page, 'progress', 70000);
    await page.locator('#l3 .l3-it').first().waitFor({ state: 'visible' });
    if (out) await page.screenshot({ path: out + '/ko-progress.png' });
    await page.locator('#l3 .l3-ok').click();
    await goNext(page, 'first_unlock');
    await goNext(page, 'return');
    await waitStep(page, 'done');
    assert.equal((await state(page)).locked, false);
    assert.equal(await page.evaluate(() => Number(localStorage.getItem('vnWinN') || 0)), 0);
    assert.ok(await page.evaluate(() => Number(localStorage.getItem('paceLeft')) > 55000));
    await page.close();

    const existing = await makePage('light');
    await existing.goto(url('', 'en'));
    await existing.locator('#dock').waitFor({ state: 'visible' });
    assert.equal((await state(existing)).step, 'done');
    await existing.close();

    await fetch(origin + '/api/new?seed=5');
    const qa = await makePage('light');
    await qa.goto(url('&novn&onb=next', 'en'));
    await waitStep(qa, 'next');
    assert.ok(await qa.locator('#next-cta').isDisabled());
    await qa.locator('#vn .vn-hole').waitFor({ state: 'visible' });
    if (out) await qa.screenshot({ path: out + '/en-next.png' });
    await qa.goto(url('&novn&noftue&onb=next', 'en'));
    await qa.locator('#dock').waitFor({ state: 'visible' });
    assert.equal((await state(qa)).step, 'done');
    await qa.close();
    assert.deepEqual(errors, []);
    console.log('Onboarding: guided swipe, resume, one follow-up, pacing, existing save and QA controls passed.');
  } finally {
    await browser.close();
  }
}

main().catch(error => { console.error(error); process.exitCode = 1; });
