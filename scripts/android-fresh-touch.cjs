// Game actions here are Android touch/key events. CDP is used only to observe the visible UI and read core state.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { execFileSync } = require('node:child_process');
const { chromium } = require(process.env.SMOKE_PLAYWRIGHT || 'playwright-core');
const [endpoint, output, minutes = '15', mode = 'strict'] = process.argv.slice(2);
const adb = (...input) => execFileSync('adb', input, { timeout: 18_000, maxBuffer: 64 * 1024 * 1024 });
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));
const strict = mode === 'strict';
fs.mkdirSync(output, { recursive: true });
const match = [...adb('shell', 'wm', 'size').toString().matchAll(/(\d+)x(\d+)/g)].at(-1);
assert.ok(match, 'Cannot measure screen');
const w = Number(match[1]), h = Number(match[2]);

async function run() {
  const browser = await chromium.connectOverCDP(endpoint, { noDefaults: true, timeout: 25_000 });
  try {
    const page = browser.contexts().flatMap(ctx => ctx.pages()).find(p => p.url().includes('/assets/game/index.html'));
    assert.ok(page, 'Android game WebView was not found');
    const errors = [];
    page.on('pageerror', e => errors.push(e.message));
    const viewport = await page.evaluate(() => ({ width: innerWidth, height: innerHeight }));
    const x = css => String(Math.round(css * w / viewport.width));
    const y = css => String(Math.round(css * h / viewport.height));
    const swipe = (x0, y0, x1, y1) => adb('shell', 'input', 'swipe', x(x0), y(y0), x(x1), y(y1), '185');
    const tap = (xx, yy) => adb('shell', 'input', 'tap', x(xx), y(yy));
    const back = () => adb('shell', 'input', 'keyevent', '4');
    const snap = name => fs.writeFileSync(path.join(output, name + '.png'), adb('exec-out', 'screencap', '-p'));
    const read = name => page.evaluate(name => {
      if (!['snapshot', 'panel', 'bm'].includes(name)) throw Error('observer attempted a gameplay action');
      return JSON.parse(window.Game.call(name, '{}'));
    }, name);
    const screen = () => page.evaluate(() => {
      const get = q => document.querySelector(q);
      return {
        phase: Number(localStorage.getItem('ftue') || 0),
        coach: get('#coach.on')?.innerText || '',
        next: get('#ftue-next:not([hidden])')?.innerText || '',
        sheet: !!get('#sheet.open'), sheetTitle: get('#sheet.open #sheet-t')?.innerText || '',
        sheetKind: get('#sheet.open')?.dataset.kind || '',
        shade: !!get('#shade.open'),
        modal: ['ret', 'bestpop', 'cf', 'chres', 'appd', 'hud-detail', 'acquisition'].find(k => get('#'+k+'.on')) || '',
        stage: document.getElementById('stage').getBoundingClientRect().toJSON(),
      };
    });
    async function button(selector) {
      return page.evaluate(q => {
        const el = document.querySelector(q);
        if (!el) return null;
        const b = el.getBoundingClientRect(), px = b.left + b.width / 2, py = b.top + b.height / 2;
        if (b.width < 4 || b.height < 4 || !el.contains(document.elementFromPoint(px, py))) return null;
        return { px, py, disabled: el.disabled === true };
      }, selector);
    }
    async function tapButton(selector) {
      const b = await button(selector);
      if (!b || b.disabled) return false;
      tap(b.px, b.py);
      return true;
    }
    await page.locator('#boot.title').waitFor({ timeout: 40_000 });
    snap('title');
    assert.ok(await tapButton('#boot-go'), 'Title has no touchable start button');
    await page.locator('#cf.on #cf-ok').waitFor({ timeout: 30_000 });
    assert.ok(await tapButton('#cf.on #cf-ok'), 'Guide intro button has no hit target');
    const initial = await read('snapshot');
    assert.equal(initial.level, 1, 'The probe must begin in a clean save');
    assert.equal(initial.swipes, 0);
    assert.equal(await page.evaluate(() => !!window.__dbg), false);
    const started = Date.now(), expires = started + Number(minutes) * 60_000;
    const trace = [], failures = [], milestone = { firstApp: false, firstUpgrade: false, bulkUpgrade: false, guide: false, upSwipe: null, calledOut: 0 };
    let turn = 0, frames = -1, lastPhase = -1, lastStep = 0, lastBulkCheck = 0, lastMenu = 0, initialApps = null;
    const log = value => {
      const row = { seconds: Math.round((Date.now() - started) / 1000), ...value };
      trace.push(row);
      fs.appendFileSync(path.join(output, 'events.jsonl'), JSON.stringify(row) + '\n');
    };
    function check(ok, description) {
      log({ check: description, ok });
      if (!ok) failures.push(description);
    }
    function dragBoard(stage, fromX, fromY, toX, toY) {
      swipe(stage.x + stage.width * fromX, stage.y + stage.height * fromY,
        stage.x + stage.width * toX, stage.y + stage.height * toY);
    }
    const panelState = () => read('panel');
    const levels = p => Object.fromEntries(p.apps.filter(a => a.owned).map(a => [a.id, a.level]));
    while (Date.now() < expires) {
      const t = (Date.now() - started) / 1000;
      const ui = await screen(), now = await read('snapshot');
      const kind = ui.sheetKind || ({ '앱 상점': 'shop', 'App store': 'shop', 'App Store': 'shop', '강화':'up', 'Upgrade':'up', '배속':'pass','덱':'deck', 'Deck':'deck' }[ui.sheetTitle] || '');
      if (t < 600 && Math.floor(t / 15) > frames) { frames = Math.floor(t / 15); snap(String(frames * 15).padStart(3, '0')); }
      if (ui.phase !== lastPhase || t - lastStep >= 30) {
        log({ action: 'progress', phase: ui.phase, coach: ui.coach, next: ui.next, level: now.level, swipes: now.swipes, wallet: String(now.wallet), energy: now.energy });
        lastPhase = ui.phase; lastStep = t;
      }
      if (ui.phase === 9) milestone.guide = true;
      if (ui.next) milestone.calledOut++;
      if (ui.modal) {
        const selector = {ret:'#ret-ok',bestpop:'#bp-no',cf:'#cf-ok',chres:'#chres-ok',appd:'#appd-x',
          'hud-detail':'#hud-detail .x',acquisition:'#acquisition .x'}[ui.modal];
        if (!await tapButton(selector)) back();
      } else if (ui.sheet) {
        if (kind === 'shop' && !milestone.firstApp) {
          initialApps ||= levels(await panelState());
          if (await tapButton('#sheet-b [data-act=buy]:not([disabled])')) {
            await pause(1050);
            const current = levels(await panelState());
            milestone.firstApp = Object.keys(current).length > Object.keys(initialApps).length;
            check(milestone.firstApp, 'first app trigger changes owned apps');
          } else back();
        } else if (kind === 'up' && !milestone.firstUpgrade) {
          const prior = levels(await panelState());
          if (await tapButton('#sheet-b [data-act=upgradeN][data-id]:not([data-id=""]):not([disabled])')) {
            await pause(650);
            const current = levels(await panelState());
            milestone.firstUpgrade = Object.keys(prior).some(id => current[id] > prior[id]);
            check(milestone.firstUpgrade, 'individual upgrade changes app level');
          } else back();
        } else if (kind === 'up' && !milestone.bulkUpgrade && t - lastBulkCheck > 5) {
          lastBulkCheck = t;
          const before = levels(await panelState());
          const target = await button('#sheet-b [data-n=all]');
          if (target && !target.disabled) {
            tap(target.px, target.py);
            await pause(700);
            const after = levels(await panelState());
            milestone.bulkUpgrade = Object.keys(before).some(id => after[id] > before[id]);
            check(milestone.bulkUpgrade, 'upgrade all raises at least one app level');
          } else if (target && strict) {
            check(await page.locator('[data-upgrade-shortfall]').isVisible(), 'unaffordable upgrade all shows the remaining P');
            back();
          } else back();
        } else back();
      } else if (ui.shade) {
        if (!milestone.firstApp) {
          if (!await tapButton('#shade [data-k=shop]')) back();
        } else if (!milestone.firstUpgrade || !milestone.bulkUpgrade) {
          if (!await tapButton('#shade [data-k=up]')) back();
        } else back();
      } else if (t > 28 && milestone.upSwipe === null) {
        dragBoard(ui.stage, .48, .925, .48, .62);
        await pause(650);
        const after = await screen();
        milestone.upSwipe = after.shade || after.sheet;
        check(!milestone.upSwipe, 'upward swipe from board footer must not open a menu');
      } else if (await tapButton('#ftue-next[data-action=auto],#ftue-next[data-action=offline]')) {
        log({ action: 'touch guide control' });
      } else if (ui.phase === 6 && !strict) {
        tap(ui.stage.x + ui.stage.width * .16, ui.stage.y + ui.stage.height * .12);
      } else if ((Number(now.wallet) >= 400 && !milestone.firstApp || milestone.firstApp && !milestone.firstUpgrade || milestone.guide && !milestone.bulkUpgrade && Number(now.wallet) >= 180) && t - lastMenu > 11) {
        lastMenu = t;
        dragBoard(ui.stage, .5, .17, .5, .42);
        await pause(600);
        if (!(await screen()).shade) log({ action: 'pull', opened: false, coach: ui.coach });
      } else if (now.energy > 0) {
        const y0 = (176 + Math.round((Math.max(740, 390 * ui.stage.height / ui.stage.width) - 740) * .35) + [3,2,4,1,5,0,6][turn++ % 7] * 72 + 30)
          / Math.max(740, 390 * ui.stage.height / ui.stage.width);
        dragBoard(ui.stage, .75, y0, .15, y0);
      }
      await pause(1650);
    }
    snap('finish');
    log({ milestone, failures, pageErrors: errors, runtimeMinutes: (Date.now() - started) / 60000 });
    assert.deepEqual(errors, []);
    if (strict) {
      assert.ok(milestone.guide && milestone.firstApp && milestone.firstUpgrade && milestone.bulkUpgrade, JSON.stringify(milestone));
      assert.ok(milestone.calledOut > 0, 'The first fifteen minutes showed no next action');
      assert.deepEqual(failures, [], 'visible touch regressions');
    }
  } finally { await browser.close(); }
}
run().catch(e => { console.error(e); process.exitCode = 1; });
