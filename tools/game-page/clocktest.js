// The app's own clock on the page: the phone's date is three days ahead, Game.clock is right, and every countdown must follow
// Game.clock. A correction from a server (window.onClock) redraws the board.
// GAME_TEST_URL=http://127.0.0.1:8765 node tools/game-page/clocktest.js
const { chromium } = require('playwright');
const URL0 = process.env.GAME_TEST_URL || 'http://127.0.0.1:8765', errors = [], ok = (c, m) => { if (!c) errors.push(m); };
(async () => {
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 360, height: 780 } }); p.on('pageerror', e => errors.push(e.message));
  await p.addInitScript(() => {
    const D = Date, n = D.now, ahead = 3 * 864e5; window.__real = () => n.call(D); window.__calls = []; window.__ahead = 0;
    window.Date = class extends D { constructor(...a) { a.length ? super(...a) : super(n.call(D) + ahead); } static now() { return n.call(D) + ahead; } };
    window.Game = {
      clock: () => String(window.__real() + window.__ahead), ready() {}, log() {}, buzz() {}, account: () => '{"enabled":false}', store: () => '{"ready":false}',
      miruReminderOptions: () => '{}', takeOffline: () => '', takeMiruReminderDestination: () => '',
      call(m, a) { window.__calls.push(m); const x = new XMLHttpRequest(), q = new URLSearchParams(JSON.parse(a)).toString(); x.open('GET', '/api/' + m + (q ? '?' + q : ''), false); x.send(); return x.responseText; },
    };
  });
  await p.goto(URL0 + '/index.html?notitle&noftue&noattend&auto=0&novn&lang=ko'); await p.waitForTimeout(4000);
  const off = () => p.evaluate(() => Math.abs(Date.now() - window.__real() - window.__ahead));
  ok(await off() < 1500, 'the page runs on the phone date: ' + await off());
  ok(await p.evaluate(() => Math.abs(new Date() - Date.now()) < 50 && new Date() instanceof Date && new Date(0).getTime() === 0 && new Date(2020, 1, 3).getDate() === 3
    && new Date(Date.UTC(2026, 0, 2)).toISOString() === '2026-01-02T00:00:00.000Z' && typeof new Date().toLocaleTimeString() === 'string'), 'Date lost something on the way');
  await p.evaluate(() => {   // a fresh game's first swipes are free: use the battery until it charges
    for (let i = 0; i < 900; i++) {
      const h = JSON.parse(window.Game.call('hint', '{}')); if (h.id == null) break;
      const st = JSON.parse(window.Game.call('swipe', JSON.stringify({ id: h.id }))).state; if (st.energy < st.energyCap - 1) break;
    }
    return window.onClock(0);
  });
  await p.evaluate(() => document.getElementById('stage-energy').click()); await p.waitForTimeout(500);
  const wait = await p.evaluate(() => (document.querySelector('#hh-count, #be-full, #miru-full-count') || {}).textContent || '');
  const [min, sec] = wait.split(':').map(Number); ok(sec >= 0 && sec < 60 && min >= 0 && min <= 6, 'the battery countdown is off: ' + wait);
  const state = await p.evaluate(async () => { window.__ahead = -36e5; window.__calls.length = 0; const was = Date.now(); await window.onClock(-36e5); return { calls: window.__calls, by: Date.now() - was }; });
  ok(state.calls.includes('snapshot'), 'a correction does not read the board again'); ok(Math.abs(state.by + 36e5) < 3000, 'the page did not follow the correction: ' + state.by);
  await b.close(); if (errors.length) { console.log('FAIL\n' + errors.join('\n')); process.exit(1); } console.log('clock ok');
})();
