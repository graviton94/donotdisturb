const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { execFileSync } = require('node:child_process');
const { chromium } = require(process.env.SMOKE_PLAYWRIGHT || 'playwright-core');

const [endpoint, phase, output, appPackage] = process.argv.slice(2);
const appUrl = 'https://appassets.androidplatform.net/assets/game/index.html?auto=0';
const localUrl = 'http://127.0.0.1:8765/index.html?auto=0';
const adb = (...args) => execFileSync('adb', args, { timeout: 15_000, maxBuffer: 64 * 1024 * 1024 });  // full-screen PNGs pass 1 MB
let stage = 'CDP connection';
const checkpointStage = name => {
  stage = name;
  console.log(`${phase}: ${name}`);
};

// The shipped page puts game internals in a lexical block. Attach the QA callback at a
// paused render frame so it can use that scope without extending the shipped page API.
async function measureInRenderer(page, measure) {
  const cdp = await page.context().newCDPSession(page);
  const scripts = [];
  cdp.on('Debugger.scriptParsed', script => { if (script.url === page.url()) scripts.push(script); });
  await cdp.send('Debugger.enable');
  try {
    let location;
    for (const script of scripts) {
      const { scriptSource } = await cdp.send('Debugger.getScriptSource', { scriptId: script.scriptId });
      const lines = scriptSource.split('\n');
      const frame = lines.findIndex(line => /^function frame\(now\) \{/.test(line));
      if (frame >= 0) {
        location = { scriptId: script.scriptId, lineNumber: script.startLine + frame + 1, columnNumber: 0 };
        break;
      }
    }
    assert.ok(location, 'The frame loop script was not found in WebView');
    await new Promise((resolve, reject) => {
      const timeout = setTimeout(() => reject(new Error('No render frame reached the QA breakpoint')), 10_000);
      cdp.once('Debugger.paused', async event => {
        clearTimeout(timeout);
        try {
          const result = await cdp.send('Debugger.evaluateOnCallFrame', {
            callFrameId: event.callFrames[0].callFrameId,
            expression: `globalThis.__androidVfxReplay = (${measure.toString()}); void 0`,
          });
          if (result.exceptionDetails) throw new Error(result.exceptionDetails.exception?.description || 'Renderer setup failed');
          await cdp.send('Debugger.disable'); // resumes the frame and removes the one-time breakpoint
          resolve();
        } catch (cause) {
          reject(cause);
        }
      });
      cdp.send('Debugger.setBreakpoint', { location }).catch(error => { clearTimeout(timeout); reject(error); });
    });
    return await page.evaluate(async () => {
      try { return await globalThis.__androidVfxReplay(); }
      finally { delete globalThis.__androidVfxReplay; }
    });
  } finally {
    await cdp.detach();
  }
}

async function run() {
  const desktop = endpoint === 'desktop';
  const browser = desktop
    ? await chromium.launch({ executablePath: process.env.SMOKE_CHROMIUM || undefined, args: ['--no-sandbox', '--no-proxy-server', '--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader'] })
    : await chromium.connectOverCDP(endpoint, { noDefaults: true, timeout: 25_000 });
  checkpointStage("find WebView page");
  let page;
  if (desktop) {
    page = await browser.newPage({ viewport: { width: 390, height: 844 } });
  } else {
    const [context] = browser.contexts();
    assert.ok(context, 'Could not open the default WebView context');
    page = context.pages().find(candidate => candidate.url() === appUrl);
    if (!page) page = await context.waitForEvent('page', {
      predicate: candidate => candidate.url() === appUrl, timeout: 5_000,
    });
  }

  page.setDefaultTimeout(18_000);
  const errors = [];
  page.on('pageerror', error => errors.push(error.message));
  page.on('console', msg => {
    if (msg.type() !== 'error') return;
    const source = msg.location().url;
    // The test page has no browser-tab icon. Check every other resource and script error.
    if (source.endsWith('/favicon.ico')) return;
    errors.push(`${msg.text()} (${source})`);
  });
  if (desktop) await page.goto(localUrl);
  await page.locator('#stage').waitFor();
  // the same title tap as the device, so the desktop run starts from the board too (also after each relaunch)
  const tapTitle = async () => {
    await page.locator('#boot-go').waitFor({ state: 'visible', timeout: 15_000 });
    await page.evaluate(() => document.getElementById('boot-go').click());
  };
  const reloadDesktop = async () => { await page.reload(); await page.locator('#stage').waitFor(); await tapTitle(); };
  if (desktop) await tapTitle();
  // The app opens on the title screen and runs the first-run guide before attendance: mark the guide done,
  // reload, and tap through the title so the balance checks start from the board.
  if (!desktop) {
    if (await page.evaluate(() => {
      const key = 'onboarding-v3';
      const checkpoint = JSON.stringify({ step: 'done', left: 0, progress: null });
      if (localStorage.getItem(key) === checkpoint) return false;
      localStorage.setItem(key, checkpoint);
      return true;
    })) {
      await page.reload();
      await page.locator('#stage').waitFor();
    }
    const go = page.locator('#boot-go');
    // a page click: the remote WebView reports its buttons as off-viewport
    try { await go.waitFor({ state: 'visible', timeout: 15_000 }); await page.evaluate(() => document.getElementById('boot-go').click()); } catch (error) { if (error.name !== 'TimeoutError') throw error; }
  }
  if (!desktop) {
    await page.waitForFunction(() => document.getElementById('boot').hidden && window.__onb?.().step === 'done');
    assert.equal(await page.evaluate(() => typeof window.Game.call), 'function');
  }
  const api = (method, args = {}) => page.evaluate(async ({ method, args }) => {
    if (window.Game) return JSON.parse(window.Game.call(method, JSON.stringify(args)));
    const q = new URLSearchParams(args);
    return (await fetch('/api/' + method + '?' + q)).json();
  }, { method, args });
  const bm = () => api('bm');
  const panel = () => api('panel');
  const until = async (predicate, description) => {
    const end = Date.now() + 12_000;
    while (Date.now() < end) {
      if (await predicate()) return;
      await new Promise(resolve => setTimeout(resolve, 150));
    }
    assert.fail(description);
  };
  const attr = (name, value) => page.locator(`[${name}="${value}"]`);
  const act = name => attr('data-act', name);
  const close = async () => {
    checkpointStage('close panel');
    const scrim = page.locator('#scrim.open');
    if (await scrim.count()) await scrim.dispatchEvent('click');
    await page.locator('#scrim.open').waitFor({ state: 'detached' });
  };
  const drag = async (x, y, endX, endY) => {
    if (desktop) {
      await page.mouse.move(x, y);
      await page.mouse.down();
      await page.mouse.move(endX, endY, { steps: 6 });
      await page.mouse.up();
      return;
    }
    const size = [...adb('shell', 'wm', 'size').toString().matchAll(/(\d+)x(\d+)/g)].at(-1);
    assert.ok(size, 'Unable to read emulator display size');
    const viewport = await page.evaluate(() => ({ w: innerWidth, h: innerHeight }));
    const px = x => String(Math.round(x * Number(size[1]) / viewport.w));
    const py = y => String(Math.round(y * Number(size[2]) / viewport.h));
    adb('shell', 'input', 'swipe', px(x), py(y), px(endX), py(endY), '180');
  };
  const open = async kind => {
    checkpointStage(`open ${kind}`);
    if (['shop', 'up', 'deck'].includes(kind)) {   // these three have their own tab in the dock, not a tile in the menu
      const tab = () => page.evaluate(k => {
        document.querySelector('#ret.on #ret-ok')?.click();
        if (document.querySelector('#sheet.open')?.dataset.kind === k) return true;
        if (uiModalOpen()) { window.onBack?.(); return false; }
        if (document.querySelector('#shade.open,#sheet.open')) { closeAll(); return false; }
        document.querySelector(`#dock [data-dock="${k}"]`)?.click();
        return false;
      }, kind);
      await until(async () => { if (await tab()) return true; await page.waitForTimeout(700); return false; }, `The dock did not open ${kind}`);
      return;
    }
    await page.evaluate(() => {
      document.querySelector('#ret.on #ret-ok')?.click();
      if (document.querySelector('#sheet.open')) document.getElementById('sheet-x').click();
      else if (!document.querySelector('#shade.open')) document.getElementById('stage-footer').click();
    });
    checkpointStage(`wait for ${kind} tile`);
    // A level-up, best-record or help popup from the last chain blocks the shade: close it the way Back does, then retry.
    await until(() => page.evaluate(k => {
      if (document.querySelector(`#shade.open [data-k="${k}"]`)) return true;
      if (uiModalOpen()) { window.onBack?.(); return false; }
      if (!document.querySelector('#shade.open,#sheet.open')) document.getElementById('stage-footer').click();
      return false;
    }, kind), `Shade did not expose the ${kind} tile`);
    await press(page.locator(`#shade.open [data-k="${kind}"]`));
    await until(() => page.evaluate(k => document.querySelector('#sheet.open')?.dataset.kind === k, kind),
      `Sheet ${kind} did not open after pressing its tile`);
  };
  // The seeded billing fixture tests the actual page handlers without waiting for animations to stop.
  // The clean-install job separately sends Android touch events to verify hit targets.
  const press = async button => {
    await button.waitFor({ state: 'attached' });
    assert.equal(await button.isDisabled(), false);
    await button.evaluate(el => el.click());
  };
  const pay = async (button, text, approve = true) => {
    checkpointStage(`confirm ${text} (${approve ? 'accept' : 'cancel'})`);
    await dismissReward(600);   // the last purchase's reward card waits for its OK
    await press(button);
    await page.locator('#cf.on').waitFor();
    const confirmation = (await page.locator('#cf-p').innerText()).match(/[0-9][0-9,]*/)?.[0].replaceAll(',', '');
    assert.equal(confirmation, String(text));
    await press(page.locator(approve ? '#cf-ok' : '#cf-no'));
    await page.locator('#cf.on').waitFor({ state: 'hidden' });
  };
  // A reward card (check-in, purchases, ads) now waits for its OK; close it so the next step can reach the sheet.
  const dismissReward = async (ms = 3000) => {
    const ok = page.locator('#acquisition.on [data-aq-ok]');
    try { await ok.waitFor({ timeout: ms }); } catch (error) { if (error.name !== 'TimeoutError') throw error; return; }
    await page.waitForTimeout(400);
    await ok.evaluate(el => el.click()).catch(() => {});
    await page.locator('#acquisition.on').waitFor({ state: 'detached', timeout: 3000 }).catch(() => {});
  };
  const waitData = expected => until(async () => (await bm()).data === expected, 'Unexpected data balance');
  const shot = async name => {
    checkpointStage(name);
    if (desktop) {
      await page.screenshot({ path: path.join(output, name + '.png') });
      return;
    }
    fs.writeFileSync(path.join(output, name + '.png'), adb('exec-out', 'screencap', '-p'));
    const save = adb('exec-out', 'run-as', appPackage, 'cat', 'files/save.json');
    const written = JSON.parse(save);   // the phone writes format 2: the game plus a checksum of it
    assert.equal(written.save, 2);
    assert.match(written.sha256, /^[0-9a-f]{64}$/);
    fs.writeFileSync(path.join(output, name + '.json'), save);
  };
  const account = async () => {
    const m = await bm();
    return {
      data: m.data, firstData: m.firstData, stars: m.premium.filter(a => a.stars).map(a => [a.id, a.stars]),
      streak: m.streak, vouchers: m.vouchers, starterBought: m.starterLeftMs === 0,
    };
  };
  const progress = async () => {
    const p = await panel();
    return {
      account: await account(), wallet: p.state.wallet, level: p.state.level,
      deck: p.state.deckApps.map(a => a.id), files: p.files, resets: p.resets,
    };
  };
  const checkpoint = name => path.join(output, name + '-checkpoint.json');
  const read = name => JSON.parse(fs.readFileSync(checkpoint(name), 'utf-8'));
  const write = async name => fs.writeFileSync(checkpoint(name), JSON.stringify(await progress(), null, 2));
  // the middle of a row on screen, from the board's own layout
  const rowY = async (row, box) => {
    const g = await page.evaluate(() => window.__rowGeo());
    return box.y + (g.row0 + row * g.pitch + g.ch / 2) / g.h * box.height;
  };
  const pack = attr('data-pack', 'data_1200');
  const premium = app => act('premium').and(attr('data-id', app));

  if (phase === 'short-return') {
    checkpointStage('no return card or ad below five minutes');
    const store = await bm();
    assert.ok(store.state);
    assert.ok(!store.incomeRewards.offlineDouble);
    assert.equal(await page.locator('#ret.on, #ret-ad').count(), 0);
    await shot('short-offline-no-card');
  }

  if (phase === 'v2') {
    checkpointStage('v2 fixed battery and fever');
    const state = await api('snapshot');
    assert.equal(state.energy, 0);
    assert.equal(state.energyCap, 30);
    assert.equal(state.chargeEveryMs, 60000);
    assert.equal(state.fever.ready, true);
    assert.ok(!('autoIntervalMs' in state));
    const stageBox = await page.locator('#stage').boundingBox();
    assert.ok(stageBox);
    // Fever starts from the charge (bolt) icon, the first quick tile on the board canvas. On the software-GL emulator a
    // real tap is held past the 500 ms tap window while a frame draws, so call the tile's tap handler directly
    // (the fresh-touch job checks real touches separately).
    await page.evaluate(() => document.querySelector('#ret.on #ret-ok')?.click());
    await until(() => page.evaluate(() => !uiModalOpen()), 'A dialog stayed open over the board');
    await page.evaluate(() => tapTile('fever'));
    await until(async () => (await api('snapshot')).fever.activeMs > 0, 'The charge icon did not start fever');
    await close();
    const y = await rowY(3, stageBox);
    await drag(stageBox.x + stageBox.width * .75, y, stageBox.x + stageBox.width * .2, y);
    // the software-GL emulator sometimes drops a real drag while a frame draws: retry once before calling it a regression
    for (let i = 0; i < 20 && (await api('snapshot')).swipes === state.swipes; i++) await new Promise(r => setTimeout(r, 150));
    if ((await api('snapshot')).swipes === state.swipes) await drag(stageBox.x + stageBox.width * .75, y, stageBox.x + stageBox.width * .2, y);
    // Open the screen as the board is still replaying the chain.
    await open('up');
    const moved = await api('snapshot');
    assert.equal(moved.swipes, state.swipes + 1);
    assert.equal(moved.energy, 0);
    assert.equal(moved.fever.multPermille, 2000);
    await shot('13-fever-chain-upgrade');
    await close();

    const before = await panel();
    const candidate = before.apps.filter(a => a.canBuy).at(-1);
    assert.ok(candidate, 'v2 fixture has no purchasable app');
    const buy = await api('buy', { app: candidate.id, equip: 1 });
    assert.equal(buy.ok, true);
    assert.equal(buy.equipped, true);
    assert.ok(buy.state.deckApps.some(a => a.id === candidate.id));

    // Use the same synchronous JS-interface calls as live mode, and sample the native phases.
    for (let i = 0; i < 20; i++) {
      await api('snapshot');
      await panel();
    }
    const lines = adb('logcat', '-d', '-s', 'BridgeSlow:D').toString().split('\n')
      .map(line => line.slice(line.indexOf('phase '))).filter(line => line.startsWith('phase '));
    const timings = {};
    for (const line of lines) {
      const label = /call=(\w+)/.exec(line)?.[1] ?? 'persist';
      const group = timings[label] ??= {};
      for (const entry of line.matchAll(/(wait|reply|save|queue|encode|disk)=(\d+)/g)) {
        (group[entry[1]] ??= []).push(Number(entry[2]));
      }
    }
    const summary = Object.fromEntries(Object.entries(timings).map(([label, fields]) => [label,
      Object.fromEntries(Object.entries(fields).map(([key, samples]) => {
        samples.sort((a, b) => a - b);
        return [key, { n: samples.length, p50: samples[Math.ceil(samples.length * .5) - 1],
          p95: samples[Math.ceil(samples.length * .95) - 1], max: samples.at(-1) }];
      }))]));
    assert.ok(summary.panel?.reply?.n >= 20, 'Panel timing was not recorded');
    assert.ok(lines.some(line => line.startsWith('phase persist') && line.includes('main=false')), 'Background writes were not recorded');
    fs.writeFileSync(path.join(output, 'bridge-slow-summary.json'), JSON.stringify(summary, null, 2));
    console.log('BridgeSlow ' + JSON.stringify(summary));
  }

  if (phase === 'vfx') {
    checkpointStage('WebView 9-chain frame budget');
    if (desktop) {
      await page.goto(localUrl + '&notitle&noftue');
      await page.waitForFunction(() => document.getElementById('boot').hidden && window.__onb?.().step === 'done');
    }
    checkpointStage('WebView 9-chain: board footer');
    await page.locator('#stage-footer:not([hidden])').waitFor({ state: 'attached', timeout: 30_000 });
    checkpointStage('WebView 9-chain: replay (3 modes x 3 trials)');
    const report = await measureInRenderer(page, async () => {
      const delay = ms => new Promise(resolve => setTimeout(resolve, ms));
      document.querySelector('#ret.on #ret-ok')?.click();
      closeAll();
      await delay(500);
      closeAll();
      const stats = values => {
        const sorted = values.slice().sort((a, b) => a - b);
        const pct = q => Number(sorted[Math.max(0, Math.ceil(sorted.length * q) - 1)]?.toFixed(2));
        return { n: sorted.length, p50: pct(.5), p95: pct(.95), max: pct(1),
          over16: values.filter(value => value > 16).length };
      };
      const original = { draw, chainBolt, collapse, popBase, adaptQuality, reduce, fxLow };
      let counts, drawTimes, seenCracks;
      adaptQuality = () => {}; // hold the selected effect level for each comparison (the resolution is fixed)
      draw = function (...args) {
        const start = performance.now();
        try { return original.draw(...args); }
        finally {
          drawTimes.push(performance.now() - start);
          if (crack && !seenCracks.has(crack)) { seenCracks.add(crack); counts.cracks++; }
        }
      };
      chainBolt = (...args) => { counts.bolts++; return original.chainBolt(...args); };
      collapse = (...args) => { counts.collapses++; return original.collapse(...args); };
      popBase = (...args) => { counts.popBasePasses++; return original.popBase(...args); };
      const modes = {};
      try {
        for (const [mode, lite, reduced] of [['normal', false, false], ['fxLow', true, false], ['reduceMotion', false, true]]) {
          counts = { bolts: 0, cracks: 0, collapses: 0, popBasePasses: 0 };
          drawTimes = [];
          seenCracks = new Set();
          for (const queue of [timeline, parts, pops, tokens, lights, shards]) queue.length = 0;
          crack = null;
          stop = slow = chainGlitch = comboDim = popDim = shake = flash = 0;
          reduce = reduced;
          fxLow = lite;
          if (!board.length) throw new Error('The chain benchmark needs the game board');
          const gaps = [];
          let previous;
          let raf;
          const sample = time => {
            if (previous != null) gaps.push(time - previous);
            previous = time;
            raf = requestAnimationFrame(sample);
          };
          for (let trial = 0; trial < 3; trial++) {
            lastPop = null;
            previous = undefined;
            raf = requestAnimationFrame(sample);
            try {
              for (let chain = 1; chain <= 9; chain++) {
                const row = board[(chain - 1) % board.length];
                burstRow({ row: { id: row.id }, chips: '5', chipsShort: '5' }, chain, true);
                board.push(row); // refill this visual-only replay without a core write
                layout();
                await delay(110);
              }
              await delay(1_500);
            } finally {
              cancelAnimationFrame(raf);
            }
            await delay(450);
          }
          modes[mode] = { fxLow, reduced: reduce, rafMs: stats(gaps),
            canvasDrawMs: stats(drawTimes), effects: { ...counts } };
        }
      } finally {
        ({ draw, chainBolt, collapse, popBase, adaptQuality, reduce, fxLow } = original);
      }
      return modes;
    });
    fs.writeFileSync(path.join(output, 'vfx-chain9-frames.json'), JSON.stringify(report, null, 2));
    console.log('::notice title=VFX chain 9 frames::' + JSON.stringify(report));
    assert.ok(report.normal.effects.cracks > 0 && report.normal.effects.bolts > 0,
      'The normal chain did not reach the 9-chain renderer');
    // Only that the replay was sampled: the software-GL CI emulator stalls unpredictably (5-13 frames in 3 full-scale trials),
    // so frame counts are reported in the notice, not asserted. The effect counts above check the 9-chain renderer ran.
    assert.ok(report.normal.rafMs.n > 0 && report.normal.canvasDrawMs.n > 0, 'The 9-chain replay was not sampled');
    assert.equal(report.fxLow.fxLow, true);
    for (const key of ['bolts', 'cracks', 'collapses']) assert.equal(report.reduceMotion.effects[key], 0, key);
    assert.deepEqual(errors, [], 'JS errors while replaying the 9-chain renderer');
    if (desktop) await browser.close();
    return;
  }

  if (phase === 'purchase' || (desktop && phase !== 'vfx')) {
    checkpointStage('claim attendance');
    // The game opens the check-in sheet on launch but never claims behind the player's back: press its button.
    const attendance = page.locator('#sheet.open[data-kind="attend"]');
    try { await attendance.waitFor({ timeout: 6000 }); }
    catch (error) {
      if (error.name !== 'TimeoutError') throw error;
      await open('attend');
    }
    if (!(await bm()).claimedToday) await press(page.locator('#sheet.open [data-act="attend"]'));
    await until(async () => (await bm()).claimedToday, 'The game did not claim attendance');
    await dismissReward();
    assert.equal((await bm()).streak, 1);
    await shot('00-attendance');
    await open('data');
    const initial = (await bm()).data;
    await pay(pack, 12000, false);
    assert.equal((await bm()).data, initial);
    await pay(pack, 12000);
    await waitData(initial + 2400);
    assert.equal((await bm()).firstData, false);
    await shot('01-first-pack');
    await pay(pack, 12000);
    await waitData(initial + 3600);
    await shot('02-second-pack');
    const before = await bm();
    await pay(act('buyStarter'), 2500);
    await waitData(before.data + 500);
    const after = await bm();
    assert.ok(before.starterVouchers >= 1);
    assert.equal(after.vouchers, before.vouchers + before.starterVouchers);   // the number the offer card shows
    assert.equal(after.items.find(item => item.id === 'Boost').tickets, before.items.find(item => item.id === 'Boost').tickets + 3);
    assert.equal(after.items.find(item => item.id === 'Overclock').tickets, before.items.find(item => item.id === 'Overclock').tickets + 3);
    await shot('03-starter');

    // nothing has been earned yet, so a time jump would give nothing: it must not be for sale
    const itemButton = id => act('buyItem').and(attr('data-item', id));
    assert.equal(after.items.find(item => item.id === 'Warp').itemOffer.reason, 'no_gain');
    assert.equal(await itemButton('Warp').isDisabled(), true);
    const battery = after.items.find(item => item.id === 'Battery');
    assert.equal(battery.tickets, 0);
    await pay(itemButton('Battery'), battery.price);
    await waitData(after.data - battery.price);
    assert.equal((await bm()).items.find(item => item.id === 'Battery').left, battery.left - 1);
    await shot('04-data-item');

    await open('premium');
    const star = (app, voucher) => premium(app).and(attr('data-voucher', voucher));
    const tickets = (await bm()).vouchers, ticketCost = (await bm()).premium.find(a => a.id === 'alarm').rankPath.voucherCost;
    await pay(star('alarm', 1), ticketCost); // Voucher payment.
    await until(async () => (await bm()).premium.find(a => a.id === 'alarm').stars === 1, 'Voucher did not grant a star');
    assert.equal((await bm()).vouchers, tickets - ticketCost);
    const preStar = await bm();
    const memo = preStar.premium.find(a => a.id === 'memo');
    await pay(star('memo', 0), memo.price);
    await waitData(preStar.data - memo.price);
    assert.equal((await bm()).premium.find(a => a.id === 'memo').stars, 1);
    await shot('05-premium');

    await open('deck');
    checkpointStage('replace a deck slot using the deck pointer handler');
    const deckTap = locator => locator.evaluate(element => {
      const box = element.getBoundingClientRect();
      const event = { bubbles: true, pointerId: 1, pointerType: 'touch',
        clientX: box.x + box.width / 2, clientY: box.y + box.height / 2 };
      element.dispatchEvent(new PointerEvent('pointerdown', event));
      element.dispatchEvent(new PointerEvent('pointerup', event));
    });
    const ownRecorder = page.locator('[data-dk="own"][data-id="recorder"]');
    if (await ownRecorder.count()) {
      await deckTap(ownRecorder);
      await page.locator('.dk-slots.pick').waitFor({ state: 'attached' });
      const target = page.locator('[data-dk="empty"], [data-dk="slot"]').last();
      await deckTap(target);
    }
    checkpointStage('check recorder appeared in a deck slot');
    await page.locator('[data-dk="slot"][data-id="recorder"]').waitFor();
    await shot('06-deck');

    await close();
    await dismissReward(1500);
    checkpointStage('swipe the seeded sandwich');
    const s = await api('snapshot');
    const row = s.rows.findIndex((r, i) => r.app === 'weather' &&
      s.rows[i - 1]?.app === 'memo' && s.rows[i + 1]?.app === 'memo');
    assert.ok(row >= 0, 'The fixed seed lost its sandwich');
    const b = await page.locator('#stage').boundingBox();
    const y = await rowY(row, b);
    const x = b.x + b.width * .75;
    // Miru may have something to say after the purchases: read her lines to the end first, as a player would
    await page.waitForFunction(({ x, y }) => {
      const scene = document.querySelector('#vn:not([hidden])');
      if (scene) (scene.querySelector('.vn-box') || scene).click();
      return document.elementFromPoint(x, y)?.id === 'stage';
    }, { x, y }, { polling: 700, timeout: 20_000 })
      .catch(async error => {   // name what covers the row, so a failure says which layer is in the way
        const hit = await page.evaluate(({ x, y }) => { const e = document.elementFromPoint(x, y); return e && `${e.tagName}#${e.id}.${e.className}`; }, { x, y });
        throw new Error(`The sandwich row at ${Math.round(x)},${Math.round(y)} is covered by ${hit}: ${error.message}`);
      });
    await drag(x, y, b.x + b.width * .2, y);
    await until(async () => (await api('snapshot')).swipes === s.swipes + 1, 'Swipe was not applied');
    assert.ok((await panel()).bestChain >= 1);
    await shot('07-chain');
    await write('before-restart');
  }

  if (phase === 'reset' || desktop) {
    checkpointStage('restore purchase and progress');
    if (desktop) await reloadDesktop();
    assert.deepEqual(await progress(), read('before-restart'));
    await shot('08-relaunch');
    await open('reset');
    const pre = await progress();
    await press(act('reset'));
    // the armed label follows the device language (the CI emulator is English)
    await page.getByRole('button', { name: /^(초기화 확인|Confirm Reset)$/ }).waitFor();
    await press(act('reset'));
    await until(async () => (await panel()).resets === pre.resets + 1, 'Factory reset did not pay');
    const post = await progress();
    assert.ok(post.files > pre.files);
    assert.equal(post.level, 1);
    assert.equal(post.wallet, '0');
    assert.deepEqual(post.account, pre.account);
    await shot('09-factory-reset');
    await write('after-reset');
  }

  if (phase === 'verify' || desktop) {
    checkpointStage('restore after reset');
    if (desktop) await reloadDesktop();
    assert.deepEqual(await progress(), read('after-reset'));
    await shot('10-reset-relaunch');

    checkpointStage('read offline rewards through the game API');
    const initial = (await bm()).offlineBonus;
    assert.equal(initial.multiplierPermille, 1000);
    assert.equal(initial.rewardActive, false);
    assert.equal(initial.rewardBonusPermille, 700);
    assert.equal(initial.ultraBonusPermille, 500);
    assert.equal((await api('watchAd', { slot: 'CreditBox' })).ok, true);
    const ad = (await bm()).offlineBonus;
    assert.ok(!('adActive' in ad) && !('adLeftMs' in ad));
    assert.equal(ad.multiplierPermille, 1000);
    assert.equal(ad.rewardActive, false);
    assert.equal((await api('buyPass', { kind: 'month' })).ok, true);
    const pass = (await api('snapshot')).offlineBonus;
    assert.equal(pass.passActive, true);
    assert.ok(pass.passLeftMs > 0);
    assert.equal(pass.multiplierPermille, 1700);
    if (!desktop) {
      assert.equal(await page.evaluate(() => JSON.parse(window.Game.store()).ready), false,
        'The emulator pass scenario is for debug transactions');
    }
    await open('pass');
    const freeInterval = (await api('snapshot')).chargeEveryMs;
    assert.equal(freeInterval, 60000);
    await pay(act('buyPass').and(attr('data-kind', 'Turbo')), 33000);
    await until(async () => (await bm()).activeSpeedPass?.id === 'Turbo', 'The debug Turbo purchase was not granted');
    const turbo = (await bm()).activeSpeedPass;
    assert.equal(turbo.speedPermille, 3500);
    assert.equal(turbo.dataDaily, 60);
    assert.ok(turbo.todayData > 0 && turbo.todayData <= turbo.dataDaily);
    assert.equal((await api('snapshot')).chargeEveryMs, freeInterval);
    await shot('11-turbo-granted');
    await until(() => page.evaluate(() => !document.querySelector('#acquisition.on')), 'Turbo acquisition did not close');
    await pay(act('buyPass').and(attr('data-kind', 'Ultra')), 99000);
    await until(async () => (await bm()).activeSpeedPass?.id === 'Ultra', 'The debug Ultra purchase was not granted');
    const ultra = (await bm()).offlineBonus;
    assert.equal(ultra.ultraActive, true);
    assert.ok(ultra.ultraLeftMs > 0);
    assert.equal(ultra.multiplierPermille, 2550);
    assert.equal(ultra.multiplierPermille, initial.ultraWithPassMultiplierPermille);
    const status = (await bm()).activeSpeedPass;
    assert.equal(status.id, 'Ultra');
    assert.equal(status.speedPermille, 8000);
    assert.ok(status.leftMs > turbo.leftMs && status.leftMs <= 60 * 86_400_000);
    assert.ok(status.todayData > 0 && status.todayData <= status.dataDaily);
    assert.equal((await api('snapshot')).activeSpeedPass.id, status.id);
    assert.equal(status.activeIncomeBonusPermille, 800);
    // The active pass shows as a capsule in the footer buff strip; its sheet opens from the shade's pass tile.
    await until(() => page.evaluate(() => /\+80%/.test(document.querySelector('#stage-buffs .buff.sp')?.textContent || '')),
      'The footer did not show the active Ultra pass');
    await page.locator('#acquisition.on').waitFor({ state: 'hidden' });
    await close();
    await page.evaluate(() => { if (!document.querySelector('#shade.open')) document.getElementById('stage-footer').click(); });
    await until(() => page.evaluate(() => !!document.querySelector('#shade.open [data-k="pass"]')), 'Shade did not expose the pass tile');
    await press(page.locator('#shade.open [data-k="pass"]'));
    await until(() => page.evaluate(() => document.querySelector('#sheet.open')?.dataset.kind === 'speed'),
      'The pass tile did not open the active speed sheet');
    await page.locator('#sheet.open .speed-benefits').waitFor();
    assert.match(await page.locator('#sheet.open .speed-benefits').innerText(), /\+80%/);
    await shot('12-active-speed-benefits');
    await close();
    fs.writeFileSync(path.join(output, 'offline-bonus-api.json'),
      JSON.stringify({ initial, ad, pass, turbo, ultra }, null, 2));
  }

  if (errors.length) throw new Error(`WebView errors: ${errors.join(' | ')}`);
  console.log(`Verified balance flow: ${phase}`);
  if (desktop) await browser.close();
}

// Disconnect Playwright without issuing Browser.close to the WebView.
run().then(() => process.exit(0), error => {
  console.log(`::error::Balance fixture failed at ${stage} (${error.name})`);
  console.error(error);
  process.exit(1);
});
