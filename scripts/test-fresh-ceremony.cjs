// Offline Chromium fixtures. Extract only the observer and input helpers, never start adb.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const { chromium } = require(process.env.SMOKE_PLAYWRIGHT || 'playwright-core');
const src = fs.readFileSync(require.resolve('./android-fresh-touch.cjs'), 'utf8');
const start = src.indexOf('    const screen =');
const end = src.indexOf('    const focusStatus', start);
const dispatch = src.indexOf('if (await ceremonyStep(ui)) continue;');
assert.ok(start >= 0 && end > start && dispatch > end && dispatch < src.indexOf('if (ui.locked)'));
const helpers = new Function('page', 'tap', 'log', 'pause',
  src.slice(start, end) + '\nreturn { screen, handleCeremony };');

const gate = src.slice(src.indexOf('    const readyForFive'), src.indexOf('    let testedPull'));
const eligible = new Function('milestone', 'p', gate + '\nreturn needsUpgrade(p);');
const done = { firstApp: true, firstUpgrade: true, bulkUpgrade: true, fiveUpgrades: null };
const panel = (counts, canBuy = false) => ({
  apps: counts.map(maxN => ({ owned: true, active: true, maxN })), upgradeAll: { canBuy },
});
assert.equal(eligible(done, panel([5, 1])), true);
assert.equal(eligible(done, panel([4, 4])), false);
assert.equal(eligible(done, panel([7])), false);
assert.equal(eligible({ ...done, bulkUpgrade: false }, panel([7, 1])), false);
assert.equal(eligible({ ...done, bulkUpgrade: false }, panel([7, 1], true)), true);
assert.equal(eligible({ ...done, fiveUpgrades: true }, panel([5, 1])), false);
console.log('PASS six upgrade gate cases');

const arrived = new Function(src.match(/const slideArrived = .*/)[0] + '\nreturn slideArrived;')();
assert.equal(arrived(['down:119', 'touchstart', 'cancel:119', 'touchcancel']), false);   // CI 52303916012
assert.equal(arrived([]), false);
assert.equal(arrived(['down:119s', 'touchstart', 'up:279s', 'touchend']), true);
console.log('PASS a slide the emulator cut is told from one the title ignored');

(async () => {
  const browser = await chromium.launch({ executablePath: process.env.CHROMIUM_PATH || undefined });
  try {
    const page = await browser.newPage({ viewport: { width: 320, height: 640 }, hasTouch: true });
    // the guide's first level-up card: closing it must also check that the guide moves on
    const a = src.indexOf('    const guideMovedOn'), z = src.indexOf('    async function verifyFiveUpgrades');
    assert.ok(a >= 0 && z > a);
    const step = new Function('milestone', 'screen', 'handleCeremony', 'waitFor', 'check', src.slice(a, z) + '\nreturn { ceremonyStep, guideTookOver };');
    for (const [label, ui, after, want] of [
      ['first card, guide moves on', { card: true, ceremony: true, phase: 'progress' }, { phase: 'done' }, [true]],
      ['first card, guide stuck', { card: true, ceremony: true, phase: 'progress' }, { phase: 'progress' }, [false]],
      ['tap swallowed, card still up', { card: true, ceremony: true, phase: 'progress' }, { phase: 'progress', card: true }, []],
      ['card not ready', { card: false, ceremony: true, phase: 'progress' }, { phase: 'progress' }, []],
      ['a later level-up', { card: true, ceremony: true, phase: 'done' }, { phase: 'done' }, []],
      ['no card', { card: false, ceremony: false, phase: 'done' }, { phase: 'done' }, []],
    ]) {
      const checks = [], milestone = { followupCard: false };
      const { ceremonyStep } = step(milestone, async () => after, async u => u.ceremony, async f => f(), ok => checks.push(ok));
      assert.equal(await ceremonyStep(ui), ui.ceremony, label);
      assert.deepEqual(checks, want, label);
      assert.equal(milestone.followupCard, want[0] === true, label);
      console.log('PASS', label);
    }
    for (const [label, now, want] of [['card up', { ceremony: true, locked: false }, true], ['guide talking', { ceremony: false, locked: true }, true], ['free board', { ceremony: false, locked: false }, false]]) {
      assert.equal(await step({}, async () => now).guideTookOver(), want, label);
      console.log('PASS retry only when the guide has the screen:', label);
    }
    for (const [label, html, blocked, taps] of [
      ['absent', '', false, 0],
      ['waiting', '<div id="cer"><button class="go">wait</button></div>', true, 0],
      ['level', '<div id="cer" data-ready="1"><button class="l3-ok">ok</button></div>', true, 1],
      ['go', '<div id="cer" data-ready><button class="go">go</button></div>', true, 1],
      ['disabled', '<div id="cer" data-ready><button class="go" disabled>go</button></div>', true, 0],
      ['covered', '<div id="cer" data-ready><button class="go">go</button></div><div style="position:fixed;inset:0"></div>', true, 0],
      ['unrelated', '<div id="cer" data-ready></div><button class="go">other</button>', true, 0],
    ]) {
      await page.setContent('<div id="stage"><div id="sheet" class="open"></div>' + html + '</div>');
      await page.evaluate(() => {
        window.__onb = () => ({ locked: true, step: 'progress' });
        window.count = 0;
        document.onclick = e => { window.count++; e.target.closest('#cer')?.remove(); };
      });
      const inputs = [];
      const { screen, handleCeremony } = helpers(page, (x, y) => inputs.push([x, y]), () => {}, async () => {});
      const ui = await screen();
      assert.ok(ui.locked && ui.sheet);
      assert.equal(await handleCeremony(ui), blocked, label);
      assert.equal(inputs.length, taps, label);
      for (const [x, y] of inputs) await page.touchscreen.tap(x, y);
      assert.equal(await page.evaluate(() => window.count), taps, label);
      if (taps) assert.equal(await handleCeremony(await screen()), false, label);
      console.log('PASS', label);
    }
  } finally {
    await browser.close();
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
