// growth success v2 mock-ups rendered in the real game (real receipt card + real ★ sheet cards); proposal only
const { chromium } = require('playwright');
const out = process.argv[2];
const MOCK_CSS = `
#acquisition.mut .aq-icon{filter:drop-shadow(0 0 10px #A57BFF) drop-shadow(0 0 22px #A57BFF88)}#acquisition.mut .aq-stamp{background:linear-gradient(#B48CFF,#7B4DFF)!important;color:#fff!important}
#acquisition.chg .aq-stamp{background:linear-gradient(#5FD38B,#1FA463)!important;color:#fff!important}
.gs-tr{margin-top:8px;padding:10px 12px;border-radius:14px;background:linear-gradient(135deg,#F4EEFF,#E9DEFF);border:1.5px solid #B48CFF;color:#3B2275}
.gs-tr .h{display:flex;justify-content:space-between;align-items:center;font:800 13px/1.2 var(--font)}.gs-tr .h em{font-style:normal;padding:3px 8px;border-radius:99px;background:#7B4DFF;color:#fff;font-size:11px}
.gs-tr .v{margin:6px 0;font:900 16px/1.2 var(--font);color:#6C3FE0}.gs-tr .bar{height:7px;border-radius:9px;background:#fff;overflow:hidden}.gs-tr .bar i{display:block;height:100%;width:66%;background:linear-gradient(90deg,#B48CFF,#7B4DFF)}
.gs-tr .f{display:flex;justify-content:space-between;margin-top:5px;font:600 11.5px/1.2 var(--font);opacity:.8}
.it.gst.trial{border:2px solid #A57BFF!important;box-shadow:0 0 0 4px #A57BFF22}.it.gst.pick{border:2px solid #1FA463!important;box-shadow:0 0 0 4px #1FA46322}
.vban,.cban{display:flex;gap:12px;align-items:center;padding:12px 14px;border-radius:18px;margin-bottom:10px}
.vban{background:linear-gradient(135deg,#FFF3CF,#FFE3A0);border:2px solid #FFC23D;color:#3A2600}.vban img{width:48px;height:48px}.vban b{display:block;font:900 16px/1.25 var(--font)}.vban span{font:600 12px/1.3 var(--font);opacity:.75}
.cban{background:linear-gradient(135deg,#2B2466,#4A2E8F);color:#fff}.cban img{width:52px;height:52px}.cban b{display:block;font:900 15px/1.3 var(--font)}.cban span{font:600 12px/1.35 var(--font);opacity:.8}
.it.gst.off{filter:grayscale(.85);opacity:.5}
.vgo{position:sticky;bottom:0;margin-top:8px}`;
(async () => {
  const b = await chromium.launch(); const p = await b.newPage({ viewport: { width: 360, height: 740 }, deviceScaleFactor: 2 });
  await p.addInitScript(() => { const g = Storage.prototype.getItem; Storage.prototype.getItem = function (k) { return /^(pt-|seen-sheet-)/.test(k) ? '1' : g.call(this, k); }; });
  await p.goto('http://127.0.0.1:8765/index.html?novn&notitle&auto=0&lang=ko&noftue'); await p.waitForTimeout(3500);
  await p.evaluate(css => { document.querySelector('#acquisition.on [data-aq-ok]')?.click(); closeAll(); window.__vnClear?.(); const s = document.createElement('style'); s.textContent = css; document.head.appendChild(s); document.getElementById('miru').style.visibility = 'hidden'; }, MOCK_CSS);
  await p.evaluate(() => window.__load());
  const shot = async n => { await p.waitForTimeout(1600); await p.screenshot({ path: `${out}/v2-${n}.png` }); };
  const closeAq = async () => { await p.evaluate(() => { document.querySelector('#acquisition [data-aq-ok]')?.click(); document.getElementById('acquisition').classList.remove('mut', 'chg'); }); await p.waitForTimeout(700); };
  // 1 ticket charge
  await p.evaluate(() => { window.__aq('<img src="img/bm/boost-power-bank.webp" alt="">', '배터리 가득', '<em class="gs-paid">이용권 1장 사용 · 남은 이용권 0장</em>', { head: '배터리 충전', extra: '<div class="gs-cf"><div class="gs-line">배터리 <span class="gs-amt"><s>3</s><i>→</i><b>30</b></span></div><small>다음 충전부터는 데이터 30을 써요</small></div>' }, '충전!'); document.getElementById('acquisition').classList.add('chg'); });
  await shot(1); await closeAq();
  // 3 mutation research
  await p.evaluate(() => { window.__aq(window.__ico('game_blocks', 5), '노블록스', window.__stars(5) + '<em class="gs-paid">데이터 2,000 사용</em>', { head: '변이 연구 완료', extra: '<div class="gs-cf"><div class="gs-line">분류 <span class="gs-amt"><s>게임</s><i>→</i><b>게임 + 미디어</b></span></div><small>이제 컵컷·애니빵과도 세트가 돼요</small></div>' }, '변이!'); document.getElementById('acquisition').classList.add('mut'); });
  await shot(3); await closeAq();
  // 5 star recovery after sync
  await p.evaluate(() => { window.__aq('<img src="img/bm/badge-star-on.webp" alt="">', '교환권 2장', '<em class="gs-paid">회수한 ★ · 시계 ★2 · 메모 ★1</em>', { head: '동기화 ★ 회수', extra: '<div class="gs-cf"><div class="gs-line">교환권 <span class="gs-amt"><s>0</s><i>→</i><b>2</b></span>장</div><small>★ 시트에서 원하는 앱에 다시 배정해요</small></div>' }, '회수!'); });
  await shot(5); await closeAq();
  // 2 mutation trial in the ★ sheet
  await p.evaluate(() => window.__sheet('premium')); await p.waitForTimeout(800);
  await p.evaluate(() => { const c = document.querySelector('#sheet-b .it.gst'); c.classList.add('trial'); c.querySelector('.gs-n').textContent = '노블록스'; c.querySelector('.gs-top img').src = 'icons/game_blocks.svg'; c.querySelectorAll('.stars img').forEach(i => i.src = 'img/bm/badge-star-on.webp');
    c.querySelector('.gs-box').outerHTML = '<div class="gs-tr"><div class="h">변이 체험 중<em>3회 중 1회 씀</em></div><div class="v">게임 → 미디어</div><div class="bar"><i></i></div><div class="f"><span>체험 동안 미디어 세트에도 들어가요</span><span>남은 동기화 2회</span></div></div>';
    c.querySelector('.gs-bp')?.remove(); c.querySelectorAll('button,.gs-gate').forEach(x => x.remove()); c.insertAdjacentHTML('beforeend', '<button class="btn skin gold" style="width:100%;margin-top:8px">이대로 연구하기 · 데이터 2,000</button>'); });
  await shot(2);
  // 4 voucher assignment
  await p.evaluate(() => closeAll()); await p.waitForTimeout(400); await p.evaluate(() => window.__sheet('premium')); await p.waitForTimeout(800);
  await p.evaluate(() => { const b = document.getElementById('sheet-b'); b.insertAdjacentHTML('afterbegin', '<div class="vban"><img src="img/bm/badge-star-on.webp" alt=""><div><b>교환권 1장 · 어디에 쓸까요?</b><span>고른 앱의 ★이 한 칸 올라가요</span></div></div>');
    b.querySelectorAll('.it.gst').forEach((x, i) => { x.querySelectorAll('button,.gs-gate').forEach(y => y.remove()); x.insertAdjacentHTML('beforeend', i ? '<button class="btn skin" style="width:100%;margin-top:8px">이 앱 고르기</button>' : '<button class="btn big skin claim" style="width:100%;margin-top:8px">넷플러그에 교환권 쓰기</button>'); if (!i) x.classList.add('pick'); }); });
  await shot(4);
  // 6 daily challenge
  await p.evaluate(() => closeAll()); await p.waitForTimeout(400); await p.evaluate(() => window.__sheet('premium')); await p.waitForTimeout(800);
  await p.evaluate(() => { const b = document.getElementById('sheet-b'); b.insertAdjacentHTML('afterbegin', '<div class="cban"><img src="img/bm/meta-daily-challenge.webp" alt=""><div><b>일일 도전 중에는 ★·세트 효과가 쉬어요</b><span>모두 같은 조건으로 겨루려고요. 끝나면 그대로 돌아와요.</span></div></div>');
    b.querySelectorAll('.it.gst').forEach(x => { x.classList.add('off'); x.querySelectorAll('button,.gs-gate').forEach(y => y.remove()); }); });
  await shot(6);
  await b.close();
})();
