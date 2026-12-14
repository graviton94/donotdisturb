// Real game captures for the store screenshots: tools/brand/shots/<lang>/<key>.png (1080x1920).
// The game is light-only, so every shot is light. chain is taken while the game plays itself (real time, several frames: chain-1..4.png; chain-2 is the big hit and is copied to chain.png).
// Needs the dev server on 8765. node tools/brand/capture-shots.js [lang…]   then   node tools/brand/render-shots.js
const { chromium } = require('playwright'); const path = require('path'), fs = require('fs');
const API = 'http://127.0.0.1:8765/api/', get = p => fetch(API + p);
const LV = { from: 14, to: 15, unlocks: [{ kind: 'card', id: 'Dnd', icon: 'card:Dnd', nameKey: 'unlock_name_card_dnd', descKey: 'unlock_desc_card_dnd' },
  { kind: 'assist', id: 'Board', icon: 'assist:Board', nameKey: 'unlock_name_assist_board', descKey: 'unlock_desc_assist_board' },
  { kind: 'feature', id: 'deck_slot', icon: 'deck', nameKey: 'unlock_name_feature_deck_slot', descKey: 'unlock_desc_feature_deck_slot' }] };
// a mid-game save: level 40, rich, most unlocked apps bought (first ones equipped), the old ones levelled
const RICH = async lv => { await get(`cheat?level=${lv}&wallet=100000000&apps=520,320,120`); const pn = await (await get('panel')).json();
  let n = 0; for (const a of pn.apps.filter(a => !a.owned && a.unlockLevel <= lv)) await get(`buy?app=${a.id}&equip=${n++ < 4 ? 1 : 0}`); };
const swipe = async (p, y) => { await p.mouse.move(300, y); await p.mouse.down(); for (let s = 1; s <= 8; s++) { await p.mouse.move(300 - s * 25, y); await p.waitForTimeout(12); } await p.mouse.up(); };
const SHOTS = [  // key, game state, how to reach the moment, wait ms
  ['chain', 40, p => swipe(p, 330), 0],
  ['upgrade', 40, p => p.evaluate(() => window.__dbg.open('up')), 1500],
  ['levelup', 14, p => p.evaluate(lv => window.__lv(lv), LV), 7000],
  ['deck', 40, p => p.evaluate(() => window.__dbg.open('deck')), 1500],
  ['book', 40, p => p.evaluate(() => window.__dbg.open('book')), 1500],
  ['chal', 40, p => p.evaluate(() => window.__dbg.open('chal')), 1500],
];
(async () => {
  const langs = process.argv.slice(2).length ? process.argv.slice(2) : ['en', 'ko'];
  const b = await chromium.launch();
  for (const lang of langs) {
    const dir = path.join(__dirname, 'shots', lang); fs.mkdirSync(dir, { recursive: true });
    for (const [key, state, go, wait] of SHOTS) {
      await get('new?seed=5'); await RICH(state);
      const p = await b.newPage({ viewport: { width: 390, height: 693 }, deviceScaleFactor: 1080 / 390 });
      const errs = []; p.on('pageerror', e => errs.push(e.message));
      // a returning player's screen: guides, first-visit notes and the early 'buy next app' chip are not part of a store shot
      await p.addInitScript(() => {
        localStorage.setItem('ftue', '9'); localStorage.setItem('ft0', '1'); localStorage.setItem('seen-shade', '1');
        for (const k of ['deck', 'deck-cards', 'up', 'chal', 'cos', 'book']) localStorage.setItem('seen-sheet-' + k, '1');
        for (const k of ['energy', 'overload', 'stack', 'spam', 'goal']) localStorage.setItem('learn-' + k, '1');
        addEventListener('DOMContentLoaded', () => { const st = document.createElement('style'); st.textContent = '#stage-goal,#ftue-next,#progress-notice{display:none!important}'; document.head.appendChild(st); });
      });
      await p.goto(`http://127.0.0.1:8765/index.html?notitle&auto=0&noftue&noattend&novn&lang=${lang}`); await p.waitForTimeout(4000);
      await go(p);
      if (key === 'chain') for (let i = 1; i <= 4; i++) { await p.waitForTimeout([250, 200, 250, 300][i - 1]); await p.screenshot({ path: path.join(dir, `chain-${i}.png`) }); }
      if (key === 'chain') fs.copyFileSync(path.join(dir, 'chain-2.png'), path.join(dir, 'chain.png'));
      else { await p.waitForTimeout(wait); await p.screenshot({ path: path.join(dir, key + '.png') }); }
      const miss = await p.evaluate(() => [...I18N.missing]);
      console.log(lang, key, errs.length ? 'errors: ' + errs.join(';') : 'ok', miss.length ? 'missing: ' + miss.join(',') : '');
      await p.close();
    }
  }
  await b.close();
})();
