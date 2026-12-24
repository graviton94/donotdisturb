// Weekly contest + mastery (core Contest.kt, Mastery.kt): a full 30-swipe run by touch, the score on the HUD, the result card,
// quitting early, a page reload in the middle of a run, and the main game left as it was.
// Needs a fresh dev server. GAME_TEST_URL=http://127.0.0.1:8765 node tools/game-page/contesttest.js <outDir>
const { chromium } = require('playwright'), fs = require('fs');
const out = process.argv[2], URL0 = process.env.GAME_TEST_URL || 'http://127.0.0.1:8765'; fs.mkdirSync(out, { recursive: true });
const errors = [], ok = (c, m) => { if (!c) errors.push(m); };
(async () => {
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 360, height: 780 } });
  p.on('pageerror', e => errors.push(e.message));
  const open = async () => { await p.goto(URL0 + '/index.html?notitle&noftue&noattend&crown=12&auto=0&novn&lang=ko'); await p.evaluate(() => localStorage.miruOff = '1'); await p.waitForTimeout(3500); await p.evaluate(() => document.querySelector('#acquisition.on button')?.click()); };
  const week = async () => { await p.evaluate(() => window.__sheet('chal')); await p.waitForTimeout(700); await p.evaluate(() => document.querySelector('[data-chtab=week]').click()); await p.waitForSelector('.ct-pod', { timeout: 5000 }); };
  const start = async () => { await p.evaluate(() => document.getElementById('contest-go').click()); await p.waitForFunction(() => window.__chal()?.contest, null, { timeout: 5000 }); await p.waitForTimeout(900); };
  const swipe = async () => { const h = await p.evaluate(() => window.__api('hint')), g = h.id == null ? null : await p.evaluate(id => window.__rowAt(id), h.id); if (!g) return;
    await p.mouse.move(g.x - 60, g.y); await p.mouse.down(); await p.mouse.move(g.x + 40, g.y, { steps: 3 }); await p.mouse.move(g.x + 150, g.y, { steps: 3 }); await p.mouse.up(); };
  const chal = () => p.evaluate(() => { const c = window.__chal(); return c && { points: c.points, next: c.next, left: c.left }; });
  const main = async () => { const s = await p.evaluate(() => window.__api('snapshot')); return { ids: s.rows.map(r => r.id).join(), contest: !!s.contest, energy: s.energy, wallet: s.wallet }; };
  await open(); const m0 = await main();

  await week(); const own = await p.evaluate(async () => { const m = (await window.__api('meta')).contest; return [m.power, m.kinds.length, document.querySelectorAll('.ct-apps i,.ln-apps [data-lnapp]').length, Number(document.querySelector('.gr-pw small').textContent.replace(/\D/g, ''))]; }); ok(own[0] > 0 && own[1] === 5 && own[1] === own[2] && own[0] === own[3], 'own deck and growth score are not shown: ' + own);
  { const c = await p.evaluate(async () => { const c = (await window.__api('meta')).contest; return { deck: c.lentDeck || '', theme: c.theme, tricks: (c.tricks || []).length, rows: document.querySelectorAll('.ln-key>div').length, stairs: document.querySelectorAll('.ln-st>div').length, stars: c.kinds.every(k => k.stars === 5) }; });   // every other week lends one finished deck to everybody
    ok(c.theme === 'deck' ? c.deck && c.stars && c.rows === c.tricks && c.rows > 0 && c.stairs === 5 : !c.deck && !c.rows, 'the lent deck is not shown ' + JSON.stringify(c)); }
  await p.waitForSelector('#rank-claim');   // one prize a week, whichever board gave more
  ok(await p.evaluate(async () => { const c = (await window.__api('meta')).contest, n = document.getElementById('rank-h').textContent; return c.leagueFrom <= c.power && c.power < c.leagueNext && n.includes(document.querySelector('.gr-pw b').textContent); }), 'the ladder is not my league');
  await p.evaluate(() => document.getElementById('rank-claim').click()); await p.waitForFunction(() => !document.getElementById('rank-claim'));
  await p.evaluate(() => document.querySelector('[data-chtab=day]').click()); await p.waitForSelector('#chal-go'); await p.waitForTimeout(700); ok(await p.evaluate(() => !document.getElementById('rank-claim')), 'a second prize for the same week');
  await p.evaluate(() => document.querySelector('[data-chtab=week]').click()); await p.waitForSelector('#contest-go');
  ok(await p.evaluate(() => /위/.test(document.querySelector('.ct-me')?.textContent || '')), 'no rank card'); await p.screenshot({ path: out + '/0-sheet.png' });
  ok(await p.evaluate(() => { const r = [...document.querySelectorAll('#rank-list [data-rv]')]; return r.length >= 10 && r.every(e => e.querySelector('.rk-f img')) && !/#[0-9a-f]{4}/i.test(r.map(e => e.textContent).join(' ')); }), 'a player on the ladder has no face or a bare code for a name');
  await p.evaluate(() => document.querySelector('#rank-list [data-rv="1"]').click()); ok(await p.evaluate(() => document.querySelectorAll('#appd.on .rv-card [data-rvapp]').length === 3), 'no rival card on a tap'); await p.evaluate(() => document.getElementById('appd-x').click());
  ok(await p.evaluate(() => { const k = document.querySelector('#rank-list .lg-kg'), row = document.querySelectorAll('#rank-list .rk .kg, #rank-list .ct-pod .kg'); return k && k.querySelector('.kg') && row.length === 1 && row[0].closest('[data-rv]').dataset.rv === k.dataset.rv; }), 'last week\'s champion is not crowned on the ladder');
  // pick one player to chase: marked on the ladder and my card, chased in the run, counted once passed
  await p.evaluate(() => document.querySelector('#rank-list [data-rv="10"]').click()); await p.waitForTimeout(500); await p.screenshot({ path: out + '/0-card.png' }); await p.evaluate(() => document.getElementById('rv-pick').click()); await p.waitForSelector('#rank-list .rv.pick', { timeout: 4000 }).catch(() => errors.push('the picked player is not marked'));
  ok(await p.evaluate(() => !!document.querySelector('.ct-nx.pick .pk')), 'my card does not show the picked player'); await p.waitForTimeout(400); await p.screenshot({ path: out + '/0-pick.png' });
  ok(await p.evaluate(async () => { const c = (await window.__api('meta')).contest, r = document.querySelector('#sheet .rp'); return c.payLeft === 1000 && c.payGoals.length > 0 && r && r.querySelectorAll('.g i').length === c.payGoals.length; }), 'the reward for playing is not on the sheet');
  await start(); ok(await p.evaluate(() => /[45]:\d\d/.test(document.getElementById('chud-t').textContent)), 'the five minutes are not on the clock from the start'); ok((await chal()).points === own[0], 'the run does not open at the growth score');
  ok(await p.evaluate(() => !document.getElementById('lane').hidden && document.querySelectorAll('#lane .lq .ic').length >= 2), 'no forecast lane in the contest');
  const hud = await p.evaluate(() => { const r = q => document.querySelector(q).getBoundingClientRect(), a = r('#chud'), c = r('#ct-rule'), l = r('#lane'); return [a.bottom <= c.top, c.bottom <= l.top, a.top >= 0]; });
  ok(hud.every(Boolean), 'contest HUD overlaps ' + hud);
  const t0 = Date.now(); let last = await chal(), chased = false;
  await p.evaluate(() => { window.__passed = 0; window.__crown = 0; new MutationObserver(m => m.forEach(x => x.addedNodes.forEach(n => { if (n.classList?.contains('ct-pass')) { window.__passed++; if (n.classList.contains('kg')) window.__crown++; } }))).observe(document.body, { childList: true }); });
  while (last && Date.now() - t0 < 150000) { await swipe(); await p.waitForTimeout(350); const c = await chal(); if (c) last = c; else break; if (last.left > 15 && await p.evaluate(() => !!document.querySelector('#ct-rule.pick .pk'))) chased = true; if (last.left === 15) await p.screenshot({ path: out + '/1-run.png' }); }
  ok(chased, 'the run does not chase the picked player');
  await p.waitForSelector('#chres.on', { timeout: 6000 }).catch(() => errors.push('no result card')); await p.waitForTimeout(1700);
  const shown = await p.evaluate(() => Number((document.getElementById('cr-v')?.textContent || '').replace(/\D/g, '')));
  ok(last.left === 0, 'run did not use every swipe: ' + last.left); ok(shown > 0 && shown === last.next, `result ${shown} is not the core score ${last.next}`);
  await p.waitForSelector('.cr-cells', { timeout: 4000 }).catch(() => errors.push('no rank on the result')); await p.screenshot({ path: out + '/2-result.png' });
  ok(await p.evaluate(() => !!document.querySelector('.ct-got') && localStorage.ctCaught === '1' && !localStorage.ctPick), 'passing the picked player is not counted');
  const split = await p.evaluate(() => [...document.querySelectorAll('.cr-parts b')].map(e => Number(e.textContent.replace(/\D/g, '')))); ok(split.length > 1 && split[0] === own[0] && split.reduce((a, n) => a + n, 0) === shown, 'result does not add up: ' + split);
  ok(await p.evaluate(() => (document.querySelector('#chres .cr-say')?.textContent || '').length > 3), 'Miru says nothing about the result'); ok(await p.evaluate(() => window.__passed > 0), 'no rival was passed in the run'); ok(await p.evaluate(() => window.__crown === 1), 'passing the champion is not called out once'); ok(await p.evaluate(() => !document.querySelector('#acquisition.on,.ct-pass')), 'something lies over the contest result'); ok(await p.evaluate(() => !document.querySelector('#toasts .toast')), 'an error toast at the end of the run');
  ok(await p.evaluate(() => document.querySelectorAll('#chres .rp .g i').length > 0), 'the finished goals are not on the result');
  const m1 = await main(); ok(!m1.contest && m1.ids === m0.ids && String(m1.wallet) === String(m0.wallet), 'main game changed by the run');   // no measured income yet: nothing to pay
  ok(await p.evaluate(async () => { const c = (await window.__api('meta')).contest; return c.payLeft === 1000 && !c.payGoals.length; }), 'a game with no income yet lost its reward, or a goal is still open');
  await p.evaluate(() => document.getElementById('chres-up').click()); await p.waitForSelector('#sheet.open [data-act=upgradeN]', { timeout: 5000 }); await p.evaluate(() => window.__sheet('chal')); await p.waitForSelector('#sheet.open #contest-go:not([disabled])', { timeout: 5000 });
  { const r = await p.evaluate(() => { const c = [...document.querySelectorAll('.ct-days .cd-g>div')], d = JSON.parse(localStorage.ctDays || '{"d":[]}').d, now = (Math.floor(Date.now() / 864e5) + 3) % 7; return { n: c.length, on: c.filter(e => e.classList.contains('on')).length, today: c[now]?.matches('.on.hi.now'), same: d[now] > 0 && c[now]?.querySelector('small').textContent.replace(/\D/g, '') === String(d[now]) }; });   // the day's best stands as a bar
    ok(r.n === 7 && r.on === 1 && r.today && r.same, 'the day bar is wrong ' + JSON.stringify(r)); }
  ok(await p.evaluate(() => /2번/.test(document.querySelector('.ct-left').textContent)), 'runs left did not drop');

  ok(await p.evaluate(() => document.querySelectorAll('.ct-rec>div').length === 3 && /\d+위/.test(document.querySelector('.ct-rec b').textContent)), 'my record is not on the sheet'); await p.evaluate(() => document.querySelector('.ct-rec')?.scrollIntoView({ block: 'center' })); await p.waitForTimeout(300); await p.screenshot({ path: out + '/2-record.png' });
  await start(); await swipe(); await p.waitForTimeout(400); await p.evaluate(async () => { const x = document.getElementById('chud-x'); x.click(); await new Promise(r => setTimeout(r, 420)); x.click(); });
  await p.waitForSelector('#chres.on', { timeout: 9000 }).catch(() => errors.push('quit gave no result')); await p.evaluate(() => document.getElementById('chres-ok')?.click()); await p.waitForSelector('#sheet.open #contest-go:not([disabled])', { timeout: 5000 });

  // a good run may stand at the very top: the other players grow first, so there is room to have been passed
  await p.evaluate(() => { for (const k of Object.keys(localStorage)) if (/^ctDemo\d/.test(k)) localStorage[k] = Number(localStorage[k]) + 900; window.__sheet('chal'); }); await p.waitForTimeout(900); await p.evaluate(() => document.querySelector('[data-chtab=week]').click()); await p.waitForTimeout(900);
  await p.evaluate(() => { const o = JSON.parse(localStorage.ctRank); o.r -= 2; localStorage.ctRank = JSON.stringify(o); }); await p.evaluate(() => window.__sheet('chal')); await p.waitForTimeout(900); await p.evaluate(() => document.querySelector('[data-chtab=week]').click()); await p.waitForTimeout(900);
  ok(await p.evaluate(() => /2명이/.test(document.querySelector('#ct-me')?.textContent || '')), 'being passed is not told');
  await p.evaluate(() => { const o = JSON.parse(localStorage.ctRank); o.r -= 2; o.b = [...Array(19).keys()].map(i => '#' + ((i + 3) * 1103 % 65536).toString(16).padStart(6, 'a')); localStorage.ctRank = JSON.stringify(o); }); await p.evaluate(() => window.__sheet('chal')); await p.waitForTimeout(900); await p.evaluate(() => document.querySelector('[data-chtab=week]').click()); await p.waitForTimeout(900);
  ok(await p.evaluate(() => /외\s1명이/.test(document.querySelector('.ct-lost')?.textContent || '') && !!document.querySelector('.ct-lost .rk-f img')), 'the player who went past is not named'); await p.screenshot({ path: out + '/4-lost.png' });
  await p.evaluate(() => document.getElementById('ct-back')?.click()); await p.waitForSelector('#rank-list .pick', { timeout: 4000 }).catch(() => errors.push('getting even does not pick the one who went past')); ok(await p.evaluate(() => !!localStorage.ctPick), 'no pick kept after getting even');

  await start(); await swipe(); await p.waitForTimeout(300); await open();
  const m2 = await main(); ok(!m2.contest && m2.ids === m0.ids, 'a reload left the contest board open'); ok(await p.evaluate(() => !document.body.classList.contains('contest-on')), 'contest HUD after reload');

  // a new week opens with last week's result, once: the prize is taken there and is gone from the contest sheet
  { const c = await b.newContext({ viewport: { width: 360, height: 780 } }), w = await c.newPage(); w.on('pageerror', e => errors.push('week: ' + e.message));
    const go = async () => { await w.goto(URL0 + '/index.html?notitle&noftue&noattend&crown=12&auto=0&novn&week&lang=ko'); await w.waitForTimeout(1500); await w.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); };
    await go(); await w.waitForSelector('#chres.on #wk-take', { timeout: 20000 }).catch(() => errors.push('no weekly result card')); await w.waitForTimeout(2600);
    ok(await w.evaluate(() => /^3\s*위$/.test(document.getElementById('wk-n')?.textContent.trim() || '') && document.querySelectorAll('.wk-gem img').length === 5), 'the weekly card shows the wrong place or prize'); await w.screenshot({ path: out + '/4-week.png' });
    await w.evaluate(() => document.getElementById('wk-take')?.click()); await w.waitForTimeout(900); await w.evaluate(() => document.getElementById('wk-take')?.click()); await w.waitForTimeout(1200);
    ok(await w.evaluate(() => !document.querySelector('#chres.on') && !!document.getElementById('rank-last') && !document.getElementById('rank-claim')), 'the weekly prize can be taken twice');
    await go(); await w.waitForTimeout(4500); ok(await w.evaluate(() => !document.querySelector('#chres.on')), 'the weekly card came back'); await c.close();
    const k = await b.newContext({ viewport: { width: 360, height: 780 } }), q = await k.newPage(); q.on('pageerror', e => errors.push('crown: ' + e.message)); await q.goto(URL0 + '/index.html?notitle&noftue&noattend&crown=me&auto=0&novn&week&lang=ko'); await q.waitForTimeout(1500); await q.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click());
    await q.waitForSelector('#chres.on .wk-kg', { timeout: 20000 }).catch(() => errors.push('first place of the week gets no crown')); await q.waitForTimeout(2800); ok(await q.evaluate(() => !!document.querySelector('.wk-up.kg') && document.querySelector('.wk-kg')?.style.opacity === ''), 'the crown never lands');
    await q.click('#wk-take'); await q.waitForSelector('.wk-shelf .cup.top', { timeout: 5000 }).catch(() => errors.push('the week trophy never reaches the shelf'));
    ok(await q.evaluate(() => { const c = document.querySelector('#chres .card').getBoundingClientRect(); return c.left >= 0 && c.right <= innerWidth; }), 'the week card is wider than the phone');
    await q.evaluate(() => window.__sheet('chal')); await q.waitForTimeout(700); await q.evaluate(() => document.querySelector('[data-chtab=week]').click()); await q.waitForSelector('.lg-kg.me', { timeout: 5000 }).catch(() => errors.push('my own crown is not on the ladder')); ok(await q.evaluate(() => /\d/.test(document.querySelector('.ct-bh b')?.textContent || '')), 'nobody is shown right behind me'); await k.close(); }

  // the week that ended stands on the trophy shelf, once
  { const k = await b.newContext({ viewport: { width: 360, height: 780 } }), q = await k.newPage(); q.on('pageerror', e => errors.push('cups: ' + e.message)); await q.goto(URL0 + '/index.html?notitle&noftue&noattend&crown=me&auto=0&novn&week&lang=ko'); await q.waitForTimeout(2500);
    await q.evaluate(() => { document.querySelector('#acquisition.on [data-aq-ok]')?.click(); window.__sheet('contest'); }); await q.waitForTimeout(1500); await q.evaluate(() => window.__sheet('rec')); await q.waitForTimeout(600);
    ok(await q.evaluate(() => JSON.parse(localStorage.ctCups || '[]').length === 1 && document.querySelectorAll('.cup:not(.no)').length === 1 && !!document.querySelector('.cup.top') && !document.querySelector('[data-cup-go]')), 'last week is not on the trophy shelf'); await k.close(); }
  // mastery: medals show in the achievements sheet
  await p.evaluate(() => window.__sheet('ach')); await p.waitForTimeout(700); ok(await p.evaluate(() => document.querySelectorAll('.ms-g .ms').length) === 6, 'mastery cards missing'); ok(await p.evaluate(() => document.querySelectorAll('.ms-g .ms.nx').length) === 1, 'the closest medal is not marked once');
  await p.evaluate(() => { window.__medal({ id: 'combo', tier: 3 }); }); await p.waitForTimeout(700); ok(!(await p.$('.toast.medal')), 'a medal shows over a sheet'); await p.evaluate(() => document.getElementById('sheet-x').click()); await p.waitForSelector('.toast.medal', { timeout: 26000 }).catch(() => 0); ok(await p.evaluate(() => /콤보 장인/.test(document.querySelector('.toast.medal')?.textContent || '')), 'no medal toast'); await p.screenshot({ path: out + '/3-medal.png' });
  // after a reset the strongest growth still counts: the league card says so and shows this run's own beside it. Lent apps show the way to one's own.
  { const r = await p.evaluate(async () => { await fetch('/api/cheat?level=30'); await fetch('/api/upgradeN?app=clock&n=all'); const o = await window.__api('reset'); await window.__load(); window.__sheet('contest'); await new Promise(r => setTimeout(r, 900)); const c = (await window.__api('meta')).contest; return { ok: o.ok, kept: c.kept, now: c.nowPower, p: c.power, shown: document.querySelector('.gr-now b')?.textContent, own: document.querySelectorAll('.ln-apps small').length, lent: c.lentDeck, facts: document.querySelectorAll('.ct-facts span').length }; });
    ok(r.ok && r.kept && r.now < r.p && Number((r.shown || '').replace(/\D/g, '')) === r.now, 'the growth kept over a reset is not explained: ' + JSON.stringify(r)); ok(!r.lent || r.own === 5, 'lent apps do not show my own'); }
  console.log(JSON.stringify({ score: shown, errors })); await b.close(); process.exitCode = errors.length ? 1 : 0;
})();
