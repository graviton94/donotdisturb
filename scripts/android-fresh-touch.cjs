// Game actions here are Android touch/key events. CDP is used only to observe the visible UI and read core state.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { execFileSync } = require('node:child_process');
const { chromium } = require(process.env.SMOKE_PLAYWRIGHT || 'playwright-core');
const [endpoint, output, minutes = '15', mode = 'strict', theme, startupFocus] = process.argv.slice(2);
const adb = (...input) => execFileSync('adb', input, { timeout: 18_000, maxBuffer: 64 * 1024 * 1024 });
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));
const strict = mode === 'strict';
const appPackage = 'io.github.graviton94.donotdisturb';
const activity = appPackage + '/com.graviton94.notificationcleaner.MainActivity';
const launchGame = () => adb('shell', 'am', 'start', '-W', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.LAUNCHER', '-f', '0x10200000', '-n', activity);
class WindowFocusError extends Error {}
fs.mkdirSync(output, { recursive: true });
const match = [...adb('shell', 'wm', 'size').toString().matchAll(/(\d+)x(\d+)/g)].at(-1);
assert.ok(match, 'Cannot measure screen');
const w = Number(match[1]), h = Number(match[2]);

async function run() {
  const browser = await chromium.connectOverCDP(endpoint, { noDefaults: true, timeout: 25_000 });
  try {
    const page = browser.contexts().flatMap(ctx => ctx.pages()).find(p => p.url().includes('/assets/game/index.html'));
    assert.ok(page, 'Android game WebView was not found');
    if (theme) {
      // On the older emulator WebView, Android night mode alone can leave the page dark.
      const cdp = await page.context().newCDPSession(page);
      await cdp.send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: theme }] });
      assert.ok(await page.evaluate(theme => matchMedia('(prefers-color-scheme: ' + theme + ')').matches, theme),
        'WebView did not apply ' + theme);
    }
    const errors = [];
    const upgradeVisualErrors = [];
    const touchEvents = [], actionDispatches = [];
    let upgradeCompletions = 0;
    page.setDefaultTimeout(12_000);
    page.on('pageerror', e => errors.push(e.message));
    page.on('console', msg => {
      const text = msg.text();
      if (text.startsWith('fresh-input ')) touchEvents.push(text.slice(12));
      if (text.startsWith('fresh-act ')) {
        touchEvents.push((Date.now() % 100000) + ' act ' + text.slice(10));
        const [act, phase] = text.slice(10).split(' ');
        if (phase === 'start' || phase === 'busy') actionDispatches.push({ act, phase });
        if (act === 'upgradeN' && phase === 'done') upgradeCompletions++;
        if (act === 'upgradeN' && phase === 'visual-error') upgradeVisualErrors.push(text.slice(10));
        if (phase === 'error') errors.push(text.slice(10));
      }
      if (touchEvents.length > 30) touchEvents.shift();
    });
    await page.locator('#acquisition').waitFor({ state: 'attached', timeout: 60_000 });
    await page.evaluate(() => {
      // An ADB call can finish after the card's 780ms animation. Measure the DOM lifetime in the page.
      const acquisition = document.getElementById('acquisition');
      const seen = window.__freshAcquisition = { openedAt: null, elapsedMs: 0 };
      new MutationObserver(() => {
        const now = performance.now();
        if (acquisition.classList.contains('on')) {
          if (seen.openedAt === null) seen.openedAt = now;
        } else if (seen.openedAt !== null) {
          seen.elapsedMs = Math.max(seen.elapsedMs, now - seen.openedAt);
          seen.openedAt = null;
        }
      }).observe(acquisition, { attributes: true, attributeFilter: ['class'] });
      for (const name of ['pointerdown', 'pointerup', 'pointercancel']) {
        document.addEventListener(name, e => {
          const control = e.target.closest?.('[data-act]');
          const label = control ? control.dataset.act + ':' + (control.dataset.n || control.dataset.id || '') : e.target.id || e.target.tagName;
          console.debug(`fresh-input ${e.type} ${label} ${e.clientX},${e.clientY} t=${Math.round(e.timeStamp)} id=${e.pointerId} type=${e.pointerType}`);
        }, { capture: true, passive: true });
      }
      // the click that follows: which action it reached, and whether a guard stopped it on the way down
      window.addEventListener('click', e => {
        const a = e.target.closest && e.target.closest('[data-act]');
        setTimeout(() => console.debug(`fresh-input click ${a ? a.dataset.act + ':' + (a.dataset.n || a.dataset.id || '') : e.target.id || e.target.tagName} prevented=${e.defaultPrevented} trusted=${e.isTrusted} t=${Math.round(e.timeStamp)} xy=${e.clientX},${e.clientY} detail=${e.detail}`), 0);
      }, { capture: true, passive: true });
    });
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
      const onb = window.__onb?.();
      return {
        phase: onb?.step || 'loading', locked: !!onb?.locked,
        dialogue: get('#vn:not([hidden]) .vn-tx')?.innerText || '',
        guidedRow: onb?.rowId ? get('#vn.onb-swipe .vn-hole:not([hidden])')?.getBoundingClientRect().toJSON() : null,
        // the next action is offered by Miru: her bubble button or her line (the old #next-cta only shows in the guide's preview)
        next: get('#next-cta:not([hidden]):not(:disabled)')?.innerText || get('#miru-act:not([hidden])')?.innerText
          || (onb?.step === 'done' ? get('#miru .ax span')?.innerText : '') || '',
        sheet: !!get('#sheet.open'), sheetTitle: get('#sheet.open #sheet-t')?.innerText || '',
        sheetKind: get('#sheet.open')?.dataset.kind || '',
        shade: !!get('#shade.open'),
        ceremony: !!get('#cer'), card: !!get('#cer[data-ready]'),
        modal: ['ret', 'bestpop', 'cf', 'chres', 'appd', 'hud-detail', 'acquisition'].find(k => get('#'+k+'.on')) || '',
        stage: document.getElementById('stage').getBoundingClientRect().toJSON(),
        rowGeo: window.__rowGeo ? window.__rowGeo() : null,
      };
    });
    async function button(selector, verifyHit = true) {
      return page.evaluate(({ selector, verifyHit }) => {
        for (const el of document.querySelectorAll(selector)) {
          const b = el.getBoundingClientRect(), px = b.left + b.width / 2, py = b.top + b.height / 2;
          if (b.width < 4 || b.height < 4 || px < 0 || py < 0 || px >= innerWidth || py >= innerHeight) continue;
          if (verifyHit && !el.contains(document.elementFromPoint(px, py))) continue;
          return { px, py, disabled: el.disabled === true, id: el.dataset.id };
        }
        return null;
      }, { selector, verifyHit });
    }
    async function tapButton(selector) {
      const b = await button(selector);
      if (!b || b.disabled) return false;
      tap(b.px, b.py);
      return true;
    }
    async function handleCeremony(ui) {
      if (!ui.ceremony) return false;
      // A waiting or covered ceremony still blocks all gestures behind it.
      const tapped = ui.card && await tapButton('#cer[data-ready] .l3-ok, #cer[data-ready] button.go');
      log({ action: 'ceremony', ready: ui.card, tapped });
      await pause(tapped ? 650 : 300);
      return true;
    }
    const focusStatus = () => {
      const windows = adb('shell', 'dumpsys', 'window').toString();
      const focus = windows.match(/mCurrentFocus=Window\{[^}]*\s([a-zA-Z][\w.]+)\/[\w.$]+\}/)?.[1];
      const display = adb('shell', 'dumpsys', 'power').toString().match(/mWakefulness=(\w+)/)?.[1];
      return { focus: focus || 'unknown', display: display || 'unknown' };
    };
    let startupRetryUsed = startupFocus === 'retried';
    async function foregroundGame(beforePlay = false) {
      if (focusStatus().focus === appPackage) return;
      if (!beforePlay || !startupRetryUsed) {
        if (beforePlay) startupRetryUsed = true;
        console.log('::notice title=Android emulator infrastructure::Window focus missing; retrying launch once.');
        // The isolated emulator can leave the keyguard or launcher assistant in front.
        adb('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP');
        adb('shell', 'cmd', 'statusbar', 'collapse');
        adb('shell', 'wm', 'dismiss-keyguard');
        if (focusStatus().focus !== appPackage) adb('shell', 'input', 'keyevent', 'KEYCODE_BACK');
        launchGame();
      }
      const until = Date.now() + 8_000;
      let status;
      do {
        status = focusStatus();
        if (status.focus === appPackage) return;
        await pause(250);
      } while (Date.now() < until);
      const message = 'Cannot bring the game to the foreground: ' + JSON.stringify(status);
      if (beforePlay && errors.length === 0 && adb('shell', 'pidof', appPackage).toString().trim()) {
        throw new WindowFocusError(message);
      }
      assert.fail(message);
    }
    async function awaitTouchable(selector, timeout, title = false) {
      const end = Date.now() + timeout;
      while (Date.now() < end) {
        const target = await button(selector, !title);
        if (target && !target.disabled) return target;
        if (title && await page.evaluate(() => document.querySelector('#boot')?.classList.contains('title'))) {
          // The title itself supports tap-to-start. Some Android WebViews do not expose usable child bounds.
          return { px: viewport.width / 2, py: viewport.height * .53 };
        }
        await pause(250);
      }
      const diagnostic = await page.evaluate(selector => {
        const node = id => document.getElementById(id);
        const target = document.querySelector(selector) || node('boot-go');
        const bounds = target?.getBoundingClientRect();
        const hit = bounds ? document.elementFromPoint(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2) : null;
        return {
          ready: document.readyState, bridge: typeof window.Game?.call,
          loading: /^\d+%$/.test(node('boot-pct')?.textContent || '') ? node('boot-pct').textContent : '',
          title: node('boot')?.classList.contains('title') || false,
          intro: node('cf')?.classList.contains('on') || false,
          rect: [innerWidth, innerHeight], screen: [screen.width, screen.height],
          target: bounds && [bounds.x, bounds.y, bounds.width, bounds.height].map(Math.round),
          hit: hit?.id || hit?.tagName || '',
          safeArea: getComputedStyle(node('boot')).height,
          insetSupported: CSS.supports('inset', '0'),
          bootStage: window.__boot?.stage || '', bootErrors: (window.__boot?.errors || []).slice(0, 4),
        };
      }, selector);
      const js = errors.map(m => m.match(/^(?:Cannot access '\w+' before initialization|Cannot read properties of (?:null|undefined)|\w+ is not defined)/)?.[0] || 'pageerror').slice(0, 4);
      throw new Error(`Cannot touch ${selector} · ${JSON.stringify({ ...diagnostic, ...focusStatus(), js })}`);
    }
    function logTitleTouch({ px, py }) {
      console.log('::notice::Fresh touch title physical point ' + [x(px), y(py)].join(',') + ' ' + JSON.stringify(focusStatus()));
    }
    await foregroundGame(true);
    const startButton = await awaitTouchable('#boot.title #boot-go', 60_000, true);
    snap('title');
    logTitleTouch(startButton);
    const startBySwipe = ({ px, py }) => swipe(Math.max(1, px - 78), py, Math.min(viewport.width - 1, px + 82), py);
    // the guide may already have moved past its first line (greet -> world) by the time this looks; before the start it reads 'done'
    const greetReady = () => page.waitForFunction(() => document.getElementById('boot')?.hidden && !['done', undefined].includes(window.__onb?.().step), null, { timeout: 10_000 });
    // The page keeps the pointer events it got. A slide the emulator cut (no pointerup) or never delivered says nothing about the game and is
    // made again; two whole slides that do not start the game are a failure of the title.
    const slideArrived = events => events.some(e => /^up:/.test(e));
    let spot = startButton, whole = 0;
    for (let slide = 1; ; slide++) {
      await page.evaluate(() => { window.__boot.ptr = []; });
      startBySwipe(spot);
      try { await greetReady(); break; }
      catch (error) {
        if (error.name !== 'TimeoutError') throw error;
        // a second swipe over a game that did start lands on the guide and wedges it: retry only while the title is still up
        if (await page.evaluate(() => document.getElementById('boot')?.hidden)) { await greetReady(); break; }
        const why = await page.evaluate(() => ({ step: window.__onb?.().step ?? null, boot: document.getElementById('boot')?.className,
          bootHidden: document.getElementById('boot')?.hidden, vn: !document.getElementById('vn')?.hidden,
          sheet: document.querySelector('#sheet.open')?.dataset.kind || '', bootStage: window.__boot?.stage || '', bootErrors: (window.__boot?.errors || []).slice(0, 4), pointer: window.__boot?.ptr || [] }));
        if (slideArrived(why.pointer)) whole++;
        console.log('::notice::Fresh touch title slide ' + slide + (slideArrived(why.pointer) ? ' arrived but did not start: ' : ' was cut by the emulator: ') + JSON.stringify(why.pointer));
        if (whole >= 2 || slide >= 5) throw new Error('Title start did not reach the greet step · ' + JSON.stringify({ slide, whole, ...why }));
        await foregroundGame(true);
        spot = await awaitTouchable('#boot.title #boot-go', 10_000, true);
        logTitleTouch(spot);
      }
    }
    const initial = await read('snapshot');
    assert.equal(initial.level, 1, 'The probe must begin in a clean save');
    assert.equal(initial.swipes, 0);
    assert.equal(await page.evaluate(() => !!window.__dbg), false);
    console.log('::notice::Fresh touch swiped through the title to the onboarding greeting on an empty save');
    const started = Date.now(), expires = started + Number(minutes) * 60_000;
    const trace = [], failures = [], milestone = { firstApp: false, firstUpgrade: false, bulkUpgrade: false, fiveUpgrades: null, guide: false, upSwipe: null, calledOut: 0, downPull: false, footerTap: false, energyHelp: false, goalPurchase: false, followupCard: false, offlineReturn: false };
    const actionChecks = { checked: 0, missing: 0, duplicate: 0 };
    let turn = 0, frames = -1, lastPhase = null, lastStep = 0, lastBulkCheck = 0, lastMenu = 0, initialApps = null;
    const log = value => {
      const row = { seconds: Math.round((Date.now() - started) / 1000), ...value };
      trace.push(row);
      fs.appendFileSync(path.join(output, 'events.jsonl'), JSON.stringify(row) + '\n');
    };
    function check(ok, description) {
      log({ check: description, ok });
      if (!ok) failures.push(description);
      console.log(`::${ok ? 'notice' : 'error'}::Fresh touch ${description}`);
      if (!ok) {
        log({ screenFocus: focusStatus(), touchEvents: [...touchEvents] });
        console.log('::notice::Fresh touch input evidence ' + JSON.stringify(touchEvents.slice(-5)));
      }
    }
    async function checkActionDispatches(from, act, description, taps = 1) {
      if (!strict) return;
      await pause(900); // include the entire 800ms native click suppression window
      const related = actionDispatches.slice(from).filter(event => event.act === act);
      const started = related.filter(event => event.phase === 'start').length;
      actionChecks.checked += taps;
      actionChecks.missing += Math.max(0, taps - started);
      actionChecks.duplicate += Math.max(0, related.length - taps);
      log({ action: 'dispatch audit', description, events: related });
      check(related.length === taps && started === taps, description + ' dispatches once per tap');
    }
    function dragBoard(stage, fromX, fromY, toX, toY) {
      swipe(stage.x + stage.width * fromX, stage.y + stage.height * fromY,
        stage.x + stage.width * toX, stage.y + stage.height * toY);
    }
    const panelState = () => read('panel');
    const insets = await page.evaluate(() => {
      const style = document.documentElement.style;
      return {
        top: parseFloat(style.getPropertyValue('--inset-top')),
        status: parseFloat(style.getPropertyValue('--panel-top-fallback')),
      };
    });
    // system bars stay visible since 12-11 (c258ee4): the real status bar height must reach both the board and the shade
    if (strict) check(insets.status > 0 && insets.top >= insets.status, 'native status bar height reaches the board and the shade');
    const levels = p => Object.fromEntries(p.apps.filter(a => a.owned).map(a => [a.id, a.level]));
    const readyForFive = p => p.apps.filter(a => a.owned && a.active).length >= 2 &&
      p.apps.some(a => a.owned && a.active && a.maxN >= 5);
    const needsUpgrade = p => milestone.firstApp && (!milestone.firstUpgrade || !milestone.bulkUpgrade
      ? p.upgradeAll.canBuy : milestone.fiveUpgrades === null && readyForFive(p));
    let testedPull = false, testedFooter = false, testedBattery = false, goalTried = false, testedOffline = false;
    const waitFor = async (matches, ms = 4_000, interval = 200) => {
      const end = Date.now() + ms;
      while (Date.now() < end) {
        if (await matches()) return true;
        await pause(interval);
      }
      return false;
    };
    // a card that already showed what opened leads straight back to the board ('done'); one with nothing new leads to the 'first_level' line (12-24, 4bf01991)
    const guideMovedOn = async () => ['first_level', 'done'].includes((await screen()).phase);
    async function ceremonyStep(ui) {
      const first = ui.card && ui.phase === 'progress' && !milestone.followupCard;
      if (!await handleCeremony(ui)) return false;
      // the guide's own level-up card is closed here too, so what follows it is checked here (a swallowed tap leaves the card up and comes round again)
      if (first && !(await screen()).card) {
        milestone.followupCard = await waitFor(guideMovedOn, 25_000);
        check(milestone.followupCard, 'first level-up card closes and the guide moves on');
      }
      return true;
    }
    // The guide raises its level-up card the moment the board is free, and blocks the board's buttons under it on purpose.
    // Only a control tapped while that card was coming up is tried again afterwards; the milestone still has to be reached.
    const guideTookOver = async () => { const now = await screen(); return now.ceremony || now.locked; };
    async function verifyFiveUpgrades() {
      const p = await panelState();
      if (!readyForFive(p)) return;
      const selector = p.apps.filter(a => a.owned && a.active && a.maxN >= 5)
        .map(a => `#sheet-b [data-act=upgradeN][data-n="1"][data-id=${JSON.stringify(a.id)}]:not([disabled])`).join(',');
      const target = await button(selector);
      if (!target) return;
      const before = levels(p), from = actionDispatches.length, times = [];
      const completedBefore = upgradeCompletions;
      for (let i = 0; i < 5; i++) {
        const completed = upgradeCompletions;
        times.push(Date.now());
        tap(target.px, target.py);
        // Keep one point for the entire sequence. Wait only for the live action gate to reopen.
        if (!await waitFor(() => upgradeCompletions > completed, 6_000, 25)) break;
        await pause(Math.max(0, 150 - (Date.now() - times.at(-1))));
      }
      const after = levels(await panelState());
      const completed = upgradeCompletions - completedBefore;
      const expected = { ...before, [target.id]: before[target.id] + 5 };
      milestone.fiveUpgrades = times.length === 5 && completed === 5 &&
        Object.keys(expected).length === Object.keys(after).length &&
        Object.keys(expected).every(id => expected[id] === after[id]);
      log({ action: 'five upgrades at one point', id: target.id, before, after, completed,
        intervalsMs: times.slice(1).map((ms, i) => ms - times[i]) });
      console.log(`::notice::Fresh touch upgrade ×5 ${target.id}: ${before[target.id]} → ${after[target.id]}, done=${completed}`);
      check(milestone.fiveUpgrades, 'five taps at the same upgrade ×1 point raise only the same app by five');
      await checkActionDispatches(from, 'upgradeN', 'same-position five upgrades', 5);
    }
    while (Date.now() < expires) {
      const t = (Date.now() - started) / 1000;
      const ui = await screen(), now = await read('snapshot');
      const kind = ui.sheetKind || ({ '앱 상점': 'shop', 'App store': 'shop', 'App Store': 'shop', '강화':'up', 'Upgrade':'up', '배속':'pass','덱':'deck', 'Deck':'deck' }[ui.sheetTitle] || '');
      if (t < 600 && Math.floor(t / 15) > frames) { frames = Math.floor(t / 15); snap(String(frames * 15).padStart(3, '0')); }
      if (ui.phase !== lastPhase || t - lastStep >= 30) {
        log({ action: 'progress', phase: ui.phase, dialogue: ui.dialogue, next: ui.next, level: now.level, swipes: now.swipes, wallet: String(now.wallet), energy: now.energy });
        console.log('::notice::Fresh touch progress ' + JSON.stringify({ t: Math.round(t), phase: ui.phase, locked: ui.locked, modal: ui.modal, sheet: ui.sheet, dialogue: String(ui.dialogue || '').slice(0, 40), level: now.level, swipes: now.swipes, more: !!(await button('#vn:not([hidden])[data-onb-step] .vn-box.more')) }));
        lastPhase = ui.phase; lastStep = t;
      }
      if (await ceremonyStep(ui)) continue;
      if (ui.phase === 'done') milestone.guide = true;
      if (ui.next) milestone.calledOut++;
      if (ui.locked) {
        if (ui.phase === 'swipe' && ui.guidedRow) {
          const row = ui.guidedRow;
          const y = row.y + row.height / 2;
          swipe(row.x + row.width * .22, y, row.x + row.width * .79, y);
          log({ action: 'guided swipe' });
        } else if (ui.phase === 'progress') {
          const tapped = await tapButton('#cer[data-ready] .l3-ok, #l3:not([hidden]) .l3-ok');
          if (tapped) {
            // the level-up card can swallow a tap made while it is still animating in: tap once more before calling it a regression
            milestone.followupCard = await waitFor(guideMovedOn, 8_000)
              || (await tapButton('#cer[data-ready] .l3-ok, #l3:not([hidden]) .l3-ok'), await waitFor(guideMovedOn, 17_000));
            check(milestone.followupCard, 'first level-up card closes and the guide moves on');
          }
        } else if (ui.phase !== 'swipe_animating') {
          // the reminder offer first ("later" keeps the probe free of a permission dialog), then "next"
          if (!await tapButton('#vn-reminder:not([hidden]) #vn-reminder-later'))
            await tapButton('#vn:not([hidden])[data-onb-step] .vn-box.more');
        }
      } else if (ui.modal) {
        const selector = {ret:'#ret-ok',bestpop:'#bp-no',cf:'#cf-ok',chres:'#chres-ok',appd:'#appd-x',
          'hud-detail':'#hud-detail .x',acquisition:'#acquisition .x'}[ui.modal];
        if (!await tapButton(selector)) back();
      } else if (ui.sheet) {
        if (kind === 'shop' && !milestone.firstApp) {
          initialApps ||= levels(await panelState());
          const target = await button('#sheet-b .goal-highlight [data-act=buy]:not([disabled])');
          const picked = target ? '#sheet-b .goal-highlight [data-act=buy]:not([disabled])' : '#sheet-b [data-act=buy]:not([disabled])';
          const from = actionDispatches.length;
          await page.evaluate(() => { window.__freshAcquisition.elapsedMs = 0; });
          if (await tapButton(picked)) {
            const duration = () => page.evaluate(() => {
              const { openedAt, elapsedMs } = window.__freshAcquisition;
              return Math.round(Math.max(elapsedMs, openedAt === null ? 0 : performance.now() - openedAt));
            });
            if ((await screen()).modal === 'acquisition') snap('first-acquisition');
            const showed = await waitFor(async () => await duration() >= 400, 2_000);
            log({ action: 'first acquisition card', visibleMs: await duration() });
            if (strict) check(showed, 'first app shows an acquisition card for at least 400ms');
            const current = levels(await panelState());
            milestone.firstApp = Object.keys(current).length > Object.keys(initialApps).length;
            check(milestone.firstApp, 'first app trigger changes owned apps');
            await checkActionDispatches(from, 'buy', 'first app purchase');
          } else back();
        } else if (kind === 'up' && !milestone.firstUpgrade) {
          const upPanel = await panelState(), prior = levels(upPanel);
          const from = actionDispatches.length;
          const target = await button('#sheet-b [data-act=upgradeN][data-n="1"][data-id]:not([data-id=""]):not([disabled])');
          if (target) {
            const completedBefore = upgradeCompletions;
            tap(target.px, target.py);
            const finished = await waitFor(() => upgradeCompletions > completedBefore, 6_000, 25);
            const level = levels(await panelState())[target.id];
            milestone.firstUpgrade = finished && level === prior[target.id] + 1;
            log({ action: 'first upgrade completion', id: target.id, before: prior[target.id], after: level, finished });
            console.log(`::notice::Fresh touch upgrade ×1 ${target.id}: ${prior[target.id]} → ${level}, done=${finished}`);
            check(milestone.firstUpgrade, 'first upgrade finishes and raises its app by one');
            await checkActionDispatches(from, 'upgradeN', 'individual upgrade');
          } else {
            if (upPanel.upgradeAll.canBuy) log({ action: 'cannot reach an affordable upgrade', screenFocus: focusStatus(), touchEvents: [...touchEvents] });
            back();
          }
        } else if (kind === 'up' && !milestone.bulkUpgrade && t - lastBulkCheck > 5) {
          lastBulkCheck = t;
          const before = levels(await panelState());
          const target = await button('#sheet-b [data-n=all]');
          if (target && !target.disabled) {
            const from = actionDispatches.length;
            tap(target.px, target.py);
            milestone.bulkUpgrade = await waitFor(async () => {
              const after = levels(await panelState());
              return Object.keys(before).some(id => after[id] > before[id]);
            }, 6_000);
            if (!milestone.bulkUpgrade) {
              // tell a late answer from a lost tap before failing, so the report can say which one it was
              const late = await waitFor(async () => {
                const after = levels(await panelState());
                return Object.keys(before).some(id => after[id] > before[id]);
              }, 10_000);
              const slow = adb('logcat', '-d', '-s', 'BridgeSlow:D').toString().split('\n').filter(l => l.includes('BridgeSlow')).slice(-6);
              log({ action: 'upgrade all outcome', outcome: late ? 'late (>6 s)' : 'lost', bridgeSlow: slow, touchEvents: [...touchEvents] });
              console.log(`::notice::Fresh touch upgrade all ${late ? 'raised a level only after 6 s' : 'tap reached no upgrade within 16 s'} ${JSON.stringify(touchEvents.slice(-8))} ${JSON.stringify(slow)}`);
            }
            check(milestone.bulkUpgrade, 'upgrade all raises at least one app level');
            await checkActionDispatches(from, 'upgradeN', 'upgrade all');
          } else if (target && strict) {
            check(await page.locator('[data-upgrade-shortfall]').isVisible(), 'unaffordable upgrade all shows the remaining P');
            back();
          } else back();
        } else if (kind === 'up' && strict && milestone.bulkUpgrade && milestone.fiveUpgrades === null) {
          await verifyFiveUpgrades();
          back();
        } else back();
      } else if (ui.shade) {
        // the shop and the upgrades are tabs of the dock, below the menu: close the menu first
        back();
      } else if (t > 12 && milestone.upSwipe === null) {
        const footer = await button('#stage-footer');
        if (footer) swipe(footer.px, footer.py, footer.px, footer.py - 170);
        else dragBoard(ui.stage, .48, .925, .48, .62);
        await pause(650);
        const after = await screen();
        milestone.upSwipe = after.shade || after.sheet;
        check(!milestone.upSwipe, 'upward swipe from board footer must not open a menu');
      } else if (strict && t > 16 && !testedPull) {
        testedPull = true;
        dragBoard(ui.stage, .48, .16, .48, .44);
        milestone.downPull = await waitFor(async () => (await screen()).shade);
        check(milestone.downPull, 'pulling down opens the shade once onboarding allows play');
        if (milestone.downPull) { back(); await pause(400); }
      } else if (strict && t > 20 && !testedFooter && await button('#stage-footer')) {
        testedFooter = true;
        const pressed = await tapButton('#stage-footer');
        milestone.footerTap = pressed && await waitFor(async () => (await screen()).shade);
        if (!milestone.footerTap && await guideTookOver()) {
          testedFooter = false; log({ action: 'footer tap', pressed, retry: 'the guide took the screen' });
          console.log('::notice::Fresh touch the guide took the screen during the footer tap; it is tapped again afterwards');
          continue;
        }
        check(milestone.footerTap, 'tapping the footer opens the shade');
        if (milestone.footerTap) { back(); await pause(400); }
      } else if (strict && t > 25 && !testedBattery && await button('#stage-energy')) {
        testedBattery = true;
        const pressed = await tapButton('#stage-energy');
        milestone.energyHelp = pressed && await waitFor(async () => (await screen()).modal === 'hud-detail');
        if (!milestone.energyHelp && await guideTookOver()) {
          testedBattery = false; log({ action: 'battery tap', pressed, retry: 'the guide took the screen' });
          console.log('::notice::Fresh touch the guide took the screen during the battery tap; it is tapped again afterwards');
          continue;
        }
        check(milestone.energyHelp, 'tapping swipe energy explains the meter');
        if (milestone.energyHelp) {
          snap('energy-help'); back();
          check(await waitFor(async () => !(await screen()).modal), 'Android Back closes the energy card');
        }
      } else if (strict && milestone.guide && milestone.firstUpgrade && t > 170 && !testedOffline) {
        testedOffline = true;
        adb('shell', 'input', 'keyevent', 'KEYCODE_HOME');
        await waitFor(async () => focusStatus().focus !== appPackage);
        log({ action: 'left the game', ...focusStatus(), wallet: now.wallet });
        await pause(65_000);
        launchGame();
        await foregroundGame();
        await pause(3_200); // includes the native billing verification deadline before checking settlement
        const visible = (await screen()).modal === 'ret';
        const returned = await read('snapshot');
        const bridgeTrace = adb('logcat', '-d', '-s', 'OfflineReturn:D').toString().split('\n')
          .map(line => line.split('OfflineReturn: ').at(-1)).filter(line => /^(?:Settled |WebView read settlement)/.test(line));
        log({ action: 'returned after 65 seconds', ...focusStatus(), card: visible, wallet: returned.wallet, settlements: bridgeTrace });
        milestone.offlineReturn = !visible && bridgeTrace.length === 0;
        check(milestone.offlineReturn, 'real return after 65 seconds grants no offline settlement and opens no card');
        snap('short-return');
      } else if (strict && !milestone.firstApp && !goalTried && await tapButton('#stage-goal.ready')) {
        goalTried = true;
        milestone.goalPurchase = await waitFor(async () => !!await button('#sheet.open .goal-highlight [data-act=buy]:not([disabled])'));
        check(milestone.goalPurchase, 'Buy goal opens the same enabled app row and highlights it');
        if (milestone.goalPurchase) snap('goal-target');
      } else if (strict && milestone.firstApp && !milestone.firstUpgrade && t - lastMenu > 12 && (await panelState()).upgradeAll.canBuy &&
          await tapButton('#dock [data-dock=up]')) {
        lastMenu = t;
        check(await waitFor(async () => (await screen()).sheetKind === 'up'), 'the dock upgrade button opens its sheet');
      } else if (t - lastMenu > 11 && (
          strict ? needsUpgrade(await panelState())
            : Number(now.wallet) >= 400 && !milestone.firstApp || milestone.firstApp && !milestone.firstUpgrade
              || milestone.guide && !milestone.bulkUpgrade && Number(now.wallet) >= 180)) {
        lastMenu = t;
        const tab = milestone.firstApp ? 'up' : 'shop';
        await tapButton(`#dock [data-dock=${tab}]`);
        await pause(600);
        if ((await screen()).sheetKind !== tab) log({ action: 'dock tab', tab, opened: false, dialogue: ui.dialogue });
      } else if (now.energy > 0) {
        const g = ui.rowGeo || { row0: 176 + Math.round((Math.max(740, 390 * ui.stage.height / ui.stage.width) - 740) * .35), pitch: 72, ch: 60,
          h: Math.max(740, 390 * ui.stage.height / ui.stage.width) };
        const y0 = (g.row0 + [3,2,4,1,5,0,6][turn++ % 7] * g.pitch + g.ch / 2) / g.h;
        dragBoard(ui.stage, .75, y0, .15, y0);
      }
      await pause(1650);
    }
    snap('finish');
    log({ milestone, actionChecks, failures, pageErrors: errors, upgradeVisualErrors, runtimeMinutes: (Date.now() - started) / 60000 });
    assert.deepEqual(errors, []);
    if (strict) {
      console.log('::notice::Fresh touch upgrade visual errors: ' + upgradeVisualErrors.length);
      assert.deepEqual(upgradeVisualErrors, [], 'upgrade visual errors');
      console.log('::notice::Fresh touch action dispatch audit ' + JSON.stringify(actionChecks));
      console.log('::notice::Fresh touch summary ' + JSON.stringify(milestone));
      assert.ok(milestone.guide && milestone.firstApp && milestone.firstUpgrade && milestone.bulkUpgrade && milestone.fiveUpgrades &&
        milestone.goalPurchase && milestone.downPull && milestone.footerTap && milestone.upSwipe === false &&
        milestone.energyHelp && milestone.followupCard && milestone.offlineReturn, JSON.stringify(milestone));
      assert.ok(milestone.calledOut > 0, 'The first fifteen minutes showed no next action');
      assert.deepEqual(actionChecks, { checked: 8, missing: 0, duplicate: 0 });
      assert.deepEqual(failures, [], 'visible touch regressions');
    }
  } finally { await browser.close(); }
}
run().then(() => process.exit(0), error => {
  console.error(error);
  if (error instanceof WindowFocusError) return process.exit(75);
  console.log('::error::Fresh touch ' + error.message.split('\n')[0].slice(0, 380));
  process.exit(1);
});
