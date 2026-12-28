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
  // the phone's own save was damaged: the player is told, and only a lost one of a signed-in player looks in the cloud
  for (const [from, signed, lang, note, asks] of [['PRIMARY', true, 'ko', 0, 0], ['PREVIOUS', true, 'ko', 1, 0], ['UNREADABLE', true, 'ko', 1, 1], ['UNREADABLE', false, 'ko', 1, 0], ['UNREADABLE', false, 'en', 1, 0]]) {
    const q = await b.newPage({ viewport: { width: 360, height: 640 } }); q.on('pageerror', e => errors.push(e.message));
    await q.addInitScript(([from, signed]) => {
      window.__asked = 0;
      window.Game = {
        clock: () => String(Date.now()), ready() {}, log() {}, buzz() {}, account: () => JSON.stringify({ enabled: true, signedIn: signed }), store: () => '{"ready":false}',
        miruReminderOptions: () => '{}', takeOffline: () => '', takeMiruReminderDestination: () => '', findCloudSave() { window.__asked++; },
        call(m, a) { const x = new XMLHttpRequest(), q = new URLSearchParams(JSON.parse(a)).toString(); x.open('GET', '/api/' + m + (q ? '?' + q : ''), false); x.send(); return m === 'info' ? JSON.stringify({ ...JSON.parse(x.responseText), saveSource: from }) : x.responseText; },
      };
    }, [from, signed]);
    await q.goto(URL0 + `/index.html?notitle&noftue&noattend&auto=0&novn&lang=${lang}`);
    const seen = await q.waitForSelector('#cf.on', { timeout: 6000 }).then(() => q.locator('#cf .box').innerText(), () => ''); await q.waitForTimeout(500);
    ok(!!seen === !!note, `${from}: the notice is ${seen ? 'shown: ' + seen : 'missing'}`);
    const box = seen && await q.locator('#cf .box').boundingBox(); ok(!box || box.x >= 0 && box.x + box.width <= 360, `${from} ${lang}: the notice leaves the screen`);
    if (process.env.SHOTS && seen) await q.screenshot({ path: `${process.env.SHOTS}/save-${from}-${signed}-${lang}.png` });
    ok((await q.evaluate(() => window.__asked)) === 0, `${from}: the cloud was asked over the notice`);
    if (seen) { ok(!await q.isVisible('#cf-no'), `${from}: a second button with nothing to choose`); await q.click('#cf-ok'); await q.waitForTimeout(300); ok(!await q.$('#cf.on'), `${from}: the notice stays`); }
    await q.waitForTimeout(300); ok((await q.evaluate(() => window.__asked)) === asks, `${from}, signed in ${signed}: the cloud was asked ${await q.evaluate(() => window.__asked)} times`);
    await q.close();
  }
  await b.close(); if (errors.length) { console.log('FAIL\n' + errors.join('\n')); process.exit(1); } console.log('cloud ok');
})();
