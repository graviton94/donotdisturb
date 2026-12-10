// Sync confirm with the quote (api-changes.md 동기화 확인 견적 · 파일을 쓰고 한 판 더). The dev server must start from one of
// the handoff saves (serve 8765 <assets> <fixture.json>); restart it before each run — this script changes the game.
//   node tools/game-page/synctest.js <outDir> <files-now|files-now-bundle|reset-now|at-ceiling|locked> [lang]
const { chromium } = require('playwright');
const [out, mode, lang = 'ko'] = process.argv.slice(2), base = 'http://127.0.0.1:8765';
require('fs').mkdirSync(out, { recursive: true });
(async () => {
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: 360, height: 780 } });
  const errors = [], log = [], calls = [];
  p.on('pageerror', e => errors.push(e.message));
  p.on('request', r => { const m = r.url().match(/\/api\/(sync\w*|reset)\b/); if (m) calls.push(m[1]); });
  const get = async m => (await p.request.get(`${base}/api/${m}`)).json();
  const wallet = async () => { const x = await get('panel'); return { gb: String(x.prestige?.gb ?? x.gb), files: String(x.prestige?.files ?? x.files), resets: x.resets, syncs: x.prestige?.syncs ?? x.syncs }; };
  await p.goto(`${base}/index.html?notitle&novn&noftue&noattend&lang=${lang}`); await p.waitForTimeout(3500);
  for (let i = 0; i < 4; i++) { await p.waitForTimeout(400); await p.evaluate(() => { document.querySelector('#acquisition.on [data-aq-ok]')?.click(); if (document.querySelector('#sheet.open,#shade.open')) document.querySelector('#scrim').click(); }); }
  const openPlan = async () => {
    await p.evaluate(() => __sync.open()); await p.waitForTimeout(600);
    const btn = await p.$('#sheet-b [data-act="sync"]');
    if (!btn || await btn.isDisabled()) return false;
    await btn.click(); await p.waitForSelector('#sheet-b [data-sp] [data-act="syncGo"]', { timeout: 5000 }); await p.waitForTimeout(300);
    const card = await p.$('#sheet-b .sync-wrap'); if (card) await card.scrollIntoViewIfNeeded();
    return true;
  };
  const text = sel => p.evaluate(s => document.querySelector(s)?.innerText.replace(/\s+/g, ' ').trim() || '', sel);
  const plan = await get('syncPlan');
  log.push(`syncPlan ok=${plan.ok} paid=${plan.paidGb} filesNow=${plan.canResetForFilesNow} ceiling=${plan.atCycleCeiling}/${plan.maxAdditionalGbThisCycle}`);

  if (mode === 'locked') {
    const opened = await openPlan();
    if (opened) errors.push('the sync button opened a plan while sync is locked');
    await p.evaluate(() => __sync.plan()); await p.waitForTimeout(1200);   // even forced, an ok:false quote never confirms
    if (await p.$('#sheet-b [data-act="syncGo"]')) errors.push('a confirm button showed for ok:false');
    await p.screenshot({ path: `${out}/locked.png` });
  } else {
    const before = await wallet();
    if (!await openPlan()) errors.push('sync plan did not open');
    const now = await text('#sheet-b .sp-card.now'), files = await text('#sheet-b .sp-card.files'), reset = await text('#sheet-b .sp-card.reset');
    await p.screenshot({ path: `${out}/${mode}-${lang}.png`, fullPage: false });
    await p.evaluate(() => document.querySelector('#sheet-b .sp-card.files')?.scrollIntoView({ block: 'center' })); await p.waitForTimeout(300);
    await p.screenshot({ path: `${out}/${mode}-${lang}-2.png` });
    log.push(`now: ${now}`, `files: ${files}`, `reset: ${reset || '(none)'}`);
    if (!now.includes(plan.paidGbShort) || !now.includes(plan.gbAfterSyncShort)) errors.push('GB numbers missing from the sync card');
    if (!files) errors.push('no files card');
    const ceilingShown = await p.$('#sheet-b .sp-card.now .sp-note') != null, ceiling = plan.atCycleCeiling === true || plan.maxAdditionalGbThisCycle === '0';
    if (ceilingShown !== ceiling) errors.push(`ceiling note ${ceilingShown} but quote says ${ceiling}`);
    if (!!reset !== (plan.canResetForFilesNow === true && !!plan.backupAlternative)) errors.push('reset card shown when it should not be (or missing)');
    if (calls.some(c => c !== 'syncPlan')) errors.push('opening the plan sent ' + calls.join(','));

    if (mode === 'reset-now') {
      if (plan.backupAlternative?.canSyncAfterReset === false && !reset.includes(lang === 'ko' ? '바로 동기화할 수 없어요' : "can't sync right after")) errors.push('reset card does not say sync is not available after');
      await p.click('#sheet-b [data-sp-reset]'); await p.waitForTimeout(1200);
      const armed = await p.evaluate(() => document.querySelector('#sheet-b [data-act="reset"]')?.textContent);
      const after = await wallet();
      log.push(`reset path: reset button "${armed}" | resets ${before.resets}→${after.resets} files ${before.files}→${after.files}`);
      if (after.resets !== before.resets || after.files !== before.files || calls.includes('reset')) errors.push('the reset path reset or spent');
    }
    if (mode === 'files-now') {
      await p.click('#sheet-b [data-sp-shop]'); await p.waitForTimeout(1200);
      const kind = await p.evaluate(() => __sync.sheet()), after = await wallet();
      log.push(`files path: sheet ${kind} | ${JSON.stringify(before)} → ${JSON.stringify(after)}`);
      if (kind !== 'backup' || JSON.stringify(after) !== JSON.stringify(before)) errors.push('the files path did not just open the backup shop');
      // a stale quote: change the game under an open plan, the first confirm must come back sync_requote
      await openPlan();
      const q1 = await p.evaluate(() => __sync.q().plan.quoteId);
      let changed = await get('upgrade?app=alarm'); if (!changed.ok) changed = await get('buyBackup?item=Value');
      if (!changed.ok) errors.push('could not change the game for the stale-quote check');
      const mid = await wallet();
      const resp = p.waitForResponse(r => r.url().includes('/api/syncConfirmed'));
      await p.click('#sheet-b [data-act="syncGo"]');
      const r1 = await (await resp).json();
      await p.waitForFunction(q => { const x = __sync.q(); return x?.plan && x.plan.quoteId !== q && !x.sending; }, q1, { timeout: 6000 }).catch(() => {}); await p.waitForTimeout(300);
      const q2 = await p.evaluate(() => __sync.q()?.plan?.quoteId), afterStale = await wallet();
      await p.screenshot({ path: `${out}/requote-${lang}.png` });
      log.push(`stale: first confirm ${r1.ok}/${r1.reason} | new quote ${q2 && q2 !== q1} | gb ${mid.gb}→${afterStale.gb} syncs ${mid.syncs}→${afterStale.syncs}`);
      if (r1.ok || r1.reason !== 'sync_requote') errors.push('a stale quote was not refused with sync_requote');
      if (!q2 || q2 === q1) errors.push('no fresh quote after sync_requote');
      if (JSON.stringify(afterStale) !== JSON.stringify(mid)) errors.push('progress moved on a refused confirm');
      const fresh = await p.evaluate(() => __sync.q().plan);
      await p.click('#sheet-b [data-act="syncGo"]'); await p.waitForTimeout(2500);
      const synced = await wallet();
      const again = await get(`syncConfirmed?quoteId=${fresh.quoteId}`), twice = await wallet();
      log.push(`fresh confirm: gb ${afterStale.gb}→${synced.gb} (quote said ${fresh.gbAfterSync}) | same quote again ok=${again.ok} gb ${twice.gb}`);
      if (synced.gb !== fresh.gbAfterSync) errors.push(`gb after sync ${synced.gb}, quote said ${fresh.gbAfterSync}`);
      if (again.ok || twice.gb !== synced.gb) errors.push('the same quote paid twice');
    }
    if (mode === 'files-now-bundle') {
      const pick = await p.evaluate(() => { const u = __sync.q().plan.cloudUpgrades.find(x => x.canBuyAfter && !x.canBuyNow); return u && { id: u.id, costGb: u.costGb }; });
      if (!pick) errors.push('no newly affordable upgrade to bundle');
      else {
        await p.click(`#sheet-b [data-sp-pick="${pick.id}"]`); await p.waitForTimeout(300);
        const label = await text('#sheet-b [data-act="syncGo"]');
        await p.screenshot({ path: `${out}/bundle-${lang}.png` });
        const resp = p.waitForResponse(r => r.url().includes('/api/syncWithUpgrade'));
        await p.click('#sheet-b [data-act="syncGo"]');
        const o = await (await resp).json(); await p.waitForTimeout(4500);
        const after = await wallet(), rc = o.prestigeReceipt || {};
        await p.screenshot({ path: `${out}/bundle-after-${lang}.png` });
        log.push(`bundle: button "${label}" | ok ${o.ok} paid ${rc.paid} upgrade ${JSON.stringify(rc.cloudUpgrade)} | wallet gb ${after.gb}`);
        if (!o.ok) errors.push('bundle refused: ' + o.reason);
        else if (rc.cloudUpgrade?.id !== pick.id || rc.cloudUpgrade.costGb !== pick.costGb || after.gb !== rc.cloudUpgrade.gbLeft
          || BigInt(plan.gbAfterSync) - BigInt(pick.costGb) !== BigInt(after.gb)) errors.push('receipt and wallet do not agree');
      }
    }
  }
  await b.close();
  console.log(log.join('\n'));
  if (errors.length) { console.log('FAIL\n  ' + errors.join('\n  ')); process.exit(1); }
  console.log('PASS');
})();
