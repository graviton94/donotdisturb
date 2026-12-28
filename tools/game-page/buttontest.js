// Buttons: one meaning a colour (docs/design/ui-style-roles.md). Opens every sheet and the common popups, checks each visible button and draws them all on one page.
// serve a fresh save, then: node buttontest.js PORT [OUTDIR] [lang] [early|mutation]   (one save each: run the two side by side on two servers)
const { chromium } = require('playwright');
const [PORT = '8765', OUT = '', LANG = 'ko', ONLY = ''] = process.argv.slice(2), U = `http://127.0.0.1:${PORT}`;
const SHEETS = ['shop', 'up', 'deck', 'inbox', 'cos', 'cos:1', 'cos:2', 'premium', 'reset', 'backup', 'data', 'settings', 'chal', 'chal:1', 'attend', 'pass', 'speed', 'ach', 'ach:1', 'book', 'album', 'me', 'note'];
const SPEND = 'buy,upgradeN,buyPro,buyEvent,buyItem,buyStarter,buyRookie,premium,rankForStar,buyBackup,buyCloud,buyCosmetic,buyPass'.split(',');
(async () => {
  const src = require('fs').readFileSync(__dirname + '/game.tpl.html', 'utf8'), stray = [];   // screens this run does not reach: the source itself
  for (const m of src.matchAll(/class=\\?"((?:\$\{[^}]*\}|[^"])*)"/g)) if (/(^|\s)m?btn(\s|$)/.test(m[1]) && !/gold|green|tonal|blue|red|\boff\b/.test(m[1])) { const at = src.slice(m.index, m.index + 160); if (!/data-look-|data-signin/.test(at)) stray.push('no meaning in the source: ' + at.slice(0, 90)); }
  for (const m of src.matchAll(/className = '([^']*)'([^;]*);/g)) if (/(^|\s)m?btn(\s|$)/.test(m[1]) && !/gold|green|tonal|blue|red/.test(m[1] + m[2])) stray.push('no meaning in the source: ' + m[0]);
  const b = await chromium.launch(), p = await b.newPage({ viewport: { width: 390, height: 844 }, deviceScaleFactor: OUT ? 2 : 1 }), bad = new Set(stray), seen = new Map();
  p.on('pageerror', e => bad.add('error ' + e.message));
  const look = async at => { const r = await p.evaluate(([at, SPEND]) => { const out = [], bad = [], ROLE = ['gold', 'green', 'tonal', 'blue', 'red', 'off'];
    const big = []; for (const e of document.querySelectorAll('.btn,.mbtn,#cf.on .row button')) { const q = e.getBoundingClientRect(); if (!q.width || !e.checkVisibility({ opacityProperty: true, visibilityProperty: true }) || e.closest('.look-preview-controls') || e.dataset.signin) continue;
      const t = e.innerText.replace(/\s+/g, ' ').trim() || e.getAttribute('aria-label') || '', c = getComputedStyle(e), cf = e.closest('#cf'); let role = ROLE.filter(k => e.classList.contains(k)); if (cf) role = [e.id === 'cf-no' ? 'tonal' : { choose: 'gold', erase: 'red' }[cf.dataset.kind] || 'green'];
      if (role.length !== 1) { bad.push(`${at}: "${t}" has ${role.length} meanings (${e.className})`); continue; } const [k] = role;
      if (c.borderTopWidth !== '0px') bad.push(`${at}: "${t}" is outlined`); if (parseFloat(c.borderTopLeftRadius) < 100) bad.push(`${at}: "${t}" is not a pill`);
      const a = e.dataset.act; if (a && SPEND.includes(a) && k !== 'green' && k !== 'off' && !(a === 'buyItem' && k === 'gold')) bad.push(`${at}: "${t}" spends but is ${k}`);
      if (/^claim|^attend$/.test(a || '') && k !== 'gold' && k !== 'off') bad.push(`${at}: "${t}" is a gift but is ${k}`); if (e.querySelector('img[src*="ui/ad."]') && k !== 'blue') bad.push(`${at}: "${t}" plays an ad but is ${k}`);
      if (k === 'gold' && e.classList.contains('big') && !e.disabled) big.push(t); out.push({ k: e.disabled ? 'off' : k, t, html: e.outerHTML.replace(/ id="[^"]*"/, '').slice(0, 1500), w: Math.round(q.width) }); }
    if (big.length > 1) bad.push(`${at}: ${big.length} big gold buttons (${big.join(', ')})`); return { out, bad }; }, [at, SPEND]);
    r.bad.forEach(x => bad.add(x)); r.out.forEach(x => { const id = x.k + x.t.replace(/[\d.,]+\w*/g, '0'); if (!seen.has(id)) seen.set(id, { ...x, at }); }); if (OUT) await p.screenshot({ path: `${OUT}/${at.replace(':', '')}.png` }); };
  for (const fx of ONLY ? [ONLY] : ['early', 'mutation']) {
    await fetch(`${U}/api/growthFixture?kind=${fx}`); await p.goto(`${U}/index.html?lang=${LANG}&notitle&noftue&noattend&auto=0&novn`); await p.waitForFunction(() => window.__sheet); await p.evaluate(() => { localStorage.miruOff = '1'; }); await p.waitForTimeout(2500); await p.evaluate(() => document.querySelector('#acquisition.on button')?.click());
    for (const k of SHEETS) { await p.evaluate(k => __sheet(k), k.split(':')[0]); await p.waitForTimeout(450); if (k.includes(':')) { await p.evaluate(i => document.querySelectorAll('#sheet-b [role=tab]')[i]?.click(), +k.split(':')[1]); await p.waitForTimeout(400); } await look(fx[0] + '-' + k); }
    await p.evaluate(() => __sheet('shop')); await p.waitForTimeout(400); await p.evaluate(() => document.querySelector('#sheet-b [data-info]')?.click()); await p.waitForTimeout(700); await look(fx[0] + '-app'); await p.evaluate(() => document.querySelector('#appd-x')?.click());
    await p.evaluate(() => __sheet('data')); await p.waitForTimeout(400); await p.evaluate(() => document.querySelector('#sheet-b [data-act=buyData]')?.click()); await p.waitForTimeout(600); await look(fx[0] + '-pay'); await p.evaluate(() => document.querySelector('#cf-no').click());
  }
  if (OUT) { p.removeAllListeners('pageerror'); const G = {}; for (const x of seen.values()) (G[x.k] = G[x.k] || []).push(x);
    await p.evaluate(G => { document.body.innerHTML = `<div id="sheet" style="position:static;transform:none;opacity:1;height:auto;max-height:none;background:#F5F2FB;padding:16px;display:block;visibility:visible"><div style="width:1000px">${Object.entries(G).map(([k, l]) => `<h3 style="margin:16px 0 8px">${k} ${l.length}</h3><div style="display:flex;flex-wrap:wrap">${l.map(x => `<div style="margin:0 12px 14px 0"><div style="display:grid;width:${Math.min(x.w, 230)}px">${x.html}</div><small style="font-size:10px">${x.at}</small></div>`).join('')}</div>`).join('')}</div></div>`; document.body.style.cssText = 'overflow:auto;height:auto'; }, G); await p.setViewportSize({ width: 1060, height: 900 }); await p.screenshot({ path: OUT + '/all.png', fullPage: true }); }
  await b.close(); console.log(bad.size ? 'FAILED\n' + [...bad].join('\n') : `buttons ok (${seen.size})`); process.exit(bad.size ? 1 : 0);
})().catch(e => { console.log('FAILED ' + e.message); process.exit(1); });
