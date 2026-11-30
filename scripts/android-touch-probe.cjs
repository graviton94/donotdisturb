// A/B the Android input transport on the same visible, enabled game controls.
// Capture the click before purchase so each trial starts with the same wallet and DOM.
const assert = require('node:assert/strict');
const { execFileSync } = require('node:child_process');
const { chromium } = require(process.env.SMOKE_PLAYWRIGHT || 'playwright-core');
const adb = (...args) => execFileSync('adb', args, { encoding: 'utf8', timeout: 18_000 });
const [endpoint, night, theme] = process.argv.slice(2);
const [,, width, height] = adb('shell','wm','size').match(/(Physical|Override) size: (\d+)x(\d+)/g).at(-1).match(/(Physical|Override) size: (\d+)x(\d+)/);
const pause = ms => new Promise(resolve => setTimeout(resolve, ms));

async function run() {
  const browser = await chromium.connectOverCDP(endpoint, { noDefaults: true, timeout: 25_000 });
  console.log('probe WebView connected');
  const page = browser.contexts().flatMap(context => context.pages()).find(tab => tab.url().includes('/assets/game/index.html'));
  assert.ok(page);
  const cdp = await page.context().newCDPSession(page);
  const nativeLight = await page.evaluate(() => matchMedia('(prefers-color-scheme: light)').matches);
  await cdp.send('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-color-scheme', value: theme }] });
  const forcedLight = await page.evaluate(() => matchMedia('(prefers-color-scheme: light)').matches);
  assert.equal(nativeLight, night === 'no', 'Android baseline theme');
  assert.equal(forcedLight, theme === 'light', 'forced WebView theme');
  console.log(`::notice title=Crossed themes::Android night=${night}, WebView=${theme}, forced light=${forcedLight}`);
  await page.waitForFunction(() => !!document.querySelector('#boot.title #boot-go'), null, { timeout: 30_000 });
  await page.evaluate(() => document.getElementById('boot-go').click());
  await page.waitForFunction(() => !document.getElementById('stage-footer').hidden);
  await page.evaluate(() => {
    window.tapProbe = null;
    for (const kind of ['pointerdown', 'pointerup', 'pointercancel', 'click']) {
      document.addEventListener(kind, e => {
        const trial = window.tapProbe;
        if (!trial) return;
        const target = e.target.closest('[data-act]');
        trial.events.push({kind, time: Math.round(e.timeStamp), arrival: Math.round(performance.now()), sameNode: target === trial.target,
          connected: trial.target.isConnected, trusted: e.isTrusted});
        if (kind === 'click') e.stopImmediatePropagation();
      }, true);
    }
  });
  const groups = [
    ['shop', 'buy', '#sheet.open [data-act=buy]:not([disabled])'],
    ['up', 'upgrade', '#sheet.open [data-act=upgradeN][data-n="1"]:not([disabled])'],
    ['up', 'all', '#sheet.open [data-act=upgradeN][data-n=all]:not([disabled])'],
  ];
  let current = '';
  const summary = {};
  for (const [sheet, name, selector] of groups) {
    if (sheet !== current) {
      await page.evaluate(() => {
        if (document.querySelector('#sheet.open')) document.getElementById('sheet-x').click();
        else if (!document.querySelector('#shade.open')) document.getElementById('stage-footer').click();
      });
      await page.waitForFunction(k => !!document.querySelector(`#shade.open [data-k="${k}"]`), sheet);
      await page.evaluate(k => document.querySelector(`#shade.open [data-k="${k}"]`).click(), sheet);
      await page.waitForFunction(k => document.querySelector('#sheet.open')?.dataset.kind === k, sheet);
      current = sheet;
      console.log('probe panel', sheet);
    }
    await page.evaluate(selector => {
      const button = document.querySelector(selector);
      if (!button) throw Error('no enabled probe target: ' + selector);
      button.scrollIntoView({ block: 'center' });
    }, selector);
    await pause(600);
    for (let pair = 0; pair < 4; pair++) {
        const point = await page.evaluate(selector => {
          const target = document.querySelector(selector);
          if (!target) throw Error('probe target changed: ' + selector);
          const box = target.getBoundingClientRect();
          const x = box.left + box.width / 2, y = box.top + box.height / 2;
          if (!target.contains(document.elementFromPoint(x, y))) throw Error('probe target obstructed');
          window.tapProbe = { target, events: [] };
          return { x: x / innerWidth, y: y / innerHeight };
        }, selector);
        const x = String(Math.round(point.x * Number(width))), y = String(Math.round(point.y * Number(height)));
        adb('shell','input','tap',x,y);
        await pause(650);
        const events = await page.evaluate(() => { const { events } = window.tapProbe; window.tapProbe = null; return events; });
        const key = name;
        const group = summary[key] ||= { trials: 0, presses: 0, clicks: 0, detached: 0 };
        group.trials++;
        if (events.some(e => e.kind === 'pointerdown' && e.sameNode) && events.some(e => e.kind === 'pointerup' && e.sameNode)) group.presses++;
        if (events.some(e => e.kind === 'click' && e.sameNode && e.trusted)) group.clicks++;
        else console.log('probe missed', key, pair, JSON.stringify(events));
        if (events.some(e => !e.connected)) group.detached++;
    }
    console.log(`::notice title=${name} ${night}/${theme}::` + JSON.stringify(summary[name]));
  }
  console.log('::notice title=Tap comparison::' + JSON.stringify(summary));
}
run().then(() => process.exit(0), e => { console.error(e); process.exit(1); });
