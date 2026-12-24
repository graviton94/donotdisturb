// Profile, friends and feedback in the browser build: names are checked, locked pictures cannot be worn, gifts land once.
const { chromium } = require('playwright');
const BASE = process.env.GAME_TEST_URL || 'http://127.0.0.1:8765';
const api = q => fetch(`${BASE}/api/${q}`).then(r => r.json());
const ok = (v, why) => { if (!v) throw new Error(why); };
(async () => {
  await api('new?seed=5'); await api('cheat?level=45&syncs=1&wallet=9');
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 360, height: 780 } }), errs = [];
  p.on('pageerror', e => errs.push(e.message));
  await p.goto(`${BASE}/index.html?notitle&noftue&noattend&auto=0&novn&lang=ko`);
  await p.waitForFunction(() => window.__dbg?.rows?.().length); await p.waitForTimeout(800);
  await p.evaluate(() => window.__sheet('me')); await p.waitForSelector('[data-pf="app:alarm"]');
  // a locked picture shows its goal and is not worn; an open one is
  await p.click('[data-pf="miru:medal"]'); await p.waitForTimeout(400);
  ok((await api('profile')).picture !== 'miru:medal', 'a locked picture was worn');
  await p.click('[data-pf="app:alarm"]'); await p.waitForTimeout(500);
  ok((await api('profile')).picture === 'app:alarm', 'an open picture was not worn');
  // names: two to ten letters or digits
  await p.click('#pf-name');
  for (const [name, good] of [['a', 0], ['a b c', 0], ['<b>x</b>', 0], ['미루팬클럽', 1]]) {   // a refused name leaves the field open
    await p.fill('#pf-in', name); await p.click('#pf-save'); await p.waitForTimeout(500);
    ok(good ? await p.evaluate(n => document.querySelector('.pf-n b')?.textContent === n, name) : await p.$('#pf-in'), `name "${name}" was ${good ? 'refused' : 'taken'}`);
  }
  // friends: the batteries that came are taken once, sending is once a day
  await p.click('[data-me=friends]'); await p.waitForSelector('#fr-take');
  const e0 = (await api('snapshot')).energy; await p.click('#fr-take'); await p.waitForTimeout(700);
  const e1 = (await api('snapshot')).energy; ok(e1 - e0 === 6, `two gifts gave ${e1 - e0} batteries`);
  ok(!await p.$('#fr-take'), 'the same gifts can be taken twice');
  await p.click('#fr-all'); await p.waitForTimeout(500); ok(!await p.$('#fr-all') && !await p.$('[data-send]'), 'a second battery can be sent today');
  ok(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth && document.getElementById('sheet-b').scrollWidth <= document.getElementById('sheet-b').clientWidth), 'the friends screen is wider than the phone');
  // feedback: too short is refused, a real note goes out
  await p.evaluate(() => window.__sheet('note')); await p.waitForSelector('#nt-t'); await p.fill('#nt-t', '아'); ok(await p.evaluate(() => document.getElementById('nt-go').disabled), 'one letter can be sent');
  await p.fill('#nt-t', '친구 기능이 재미있어요'); await p.click('#nt-go'); await p.waitForTimeout(500); ok(!await p.$('#nt-go'), 'the note did not go out');
  ok(!errs.length, errs.join('; ')); await b.close(); console.log('ok');
})().catch(e => { console.error('FAIL', e.message); process.exit(1); });
