// Another phone saved to the cloud first (Game.upload was refused): the page shows both saves and nothing is lost until one is picked.
// GAME_TEST_URL=http://127.0.0.1:8765 node tools/game-page/cloudtest.js
const { chromium } = require('playwright');
const URL0 = process.env.GAME_TEST_URL || 'http://127.0.0.1:8765', errors = [], ok = (c, m) => { if (!c) errors.push(m); };
(async () => {
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 360, height: 780 } }); p.on('pageerror', e => errors.push(e.message));
  await p.addInitScript(() => {
    window.__kept = [];
    window.Game = {
      clock: () => String(Date.now()), ready() {}, log() {}, buzz() {}, account: () => '{"enabled":true,"signedIn":true}', store: () => '{"ready":false}',
      miruReminderOptions: () => '{}', takeOffline: () => '', takeMiruReminderDestination: () => '', resolveSave: k => window.__kept.push(k),
      call(m, a) { const x = new XMLHttpRequest(), q = new URLSearchParams(JSON.parse(a)).toString(); x.open('GET', '/api/' + m + (q ? '?' + q : ''), false); x.send(); return x.responseText; },
    };
  });
  await p.goto(URL0 + '/index.html?notitle&noftue&noattend&auto=0&novn&lang=ko'); await p.waitForTimeout(4000);
  const two = (local, cloud) => ({ local: { level: local }, cloud: { level: cloud, savedAt: Date.now() - 6e5 } });
  const open = () => p.evaluate(() => document.getElementById('cf').classList.contains('on') && document.getElementById('cf').dataset.pick === 'save');
  const ask = async info => { await p.evaluate(i => { window.onCloudConflict(i); }, info); await p.waitForTimeout(400); };
  await ask(two(12, 40)); ok(await open(), 'the two saves are not shown');
  await ask(two(12, 40));   // the next backup is refused as well: still one question
  ok((await p.evaluate(() => window.__kept.length)) === 0, 'a save was chosen before the player answered');
  await p.click('#cf-ok'); await p.waitForTimeout(400);
  ok(JSON.stringify(await p.evaluate(() => window.__kept)) === '["cloud"]' && !await open(), 'the higher save is not the one offered first: ' + await p.evaluate(() => window.__kept.join()));
  await ask(two(40, 12)); await p.click('#cf-ok'); await p.waitForTimeout(400);
  ok(JSON.stringify(await p.evaluate(() => window.__kept)) === '["cloud","local"]', 'keeping this phone was not passed on');
  await b.close(); if (errors.length) { console.log('FAIL\n' + errors.join('\n')); process.exit(1); } console.log('cloud ok');
})();
