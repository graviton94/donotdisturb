// Weekly farming dungeons, one per currency, each limited to two app kinds a week. Drawn into the running game page.
// serve PORT …, then: node docs/design/mockups/dungeon/farm.js PORT OUTDIR [width] [height]
const { chromium } = require('playwright');
const CSS = require('fs').readFileSync(__dirname + '/dungeon.css', 'utf8');
const [PORT, OUT, VW = '390', VH = '844'] = process.argv.slice(2);
const M = 'img/ui/mascot/', F = 'img/ui/fx/', GM = '포크몬 고', im = (s, c = '') => `<img ${c ? `class="${c}"` : ''} src="${s}" alt="">`;
// kind → name, darkened category colour, glyph
const CAT = { w: ['업무', '#465163', 'cat-work-brief'], d: ['생활', '#B8660A', 'cat-daily-sun'], m: ['금융', '#96700A', 'cat-money-wallet'], s: ['소통', '#167A4C', 'cat-social-chat'], v: ['미디어', '#B32B6D', 'cat-media-play'] };
// dungeon → name, treasure art, currency icon
const DG = { p: ['P 금고', F + 'sym-coin.webp', 'img/bm/currency-p.webp'], b: ['백업 창고', 'img/bm/boost-backup-boost.webp', 'img/bm/currency-backup.webp'], d: ['데이터 광산', 'img/bm/shop-data-4.webp', 'img/bm/currency-data.webp'], c: ['조각 공방', F + 'tier-gem.webp', 'img/ui/piece.webp'] };
const glyph = k => im(F + CAT[k][2] + '.webp'), els = a => `<span class="dg-els">${[...a].map(k => `<span class="dg-el" style="--k:${CAT[k][1]}">${glyph(k)}${CAT[k][0]}</span>`).join('')}</span>`;
const tk = n => `<span class="dg-tk">${[0, 1, 2].map(i => `<i class="${i < n ? 'on' : ''}"></i>`).join('')}</span>`;
const tabs = `<div class="px-tabs ch-tabs dg-tabs" role="tablist"><button>일일 도전</button><button>주간전</button><button class="on">던전</button></div>`;
const hero = (m, a, b) => `<div class="pst dg-hero">${im(M + m + '.webp', 'pst-i ct-miru')}<div class="pst-t"><span>${a}</span><b>${b}</b><span class="dg-tm">3일 4시간 뒤 바뀌어요</span></div></div>`;
const row = (k, c, f, n, g) => `<div class="dg-card dg-${k} ${n ? '' : 'end'}">${im(F + CAT[c[0]][2] + '.webp', 'w')}${im(DG[k][1], 'a')}<div class="m"><b>${DG[k][0]}</b><u>${f}<small>층 / 20</small></u>${els(c)}${tk(n)}<div class="dg-bar" style="--v:${f * 5}%"><i></i>${[5, 10, 15, 20].map(x => `<em class="${x <= f ? '' : 'no'}" style="left:${x * 5}%"></em>`).join('')}</div><p><span>한 번에 ${g}</span><span>${n ? n + '번 남음' : '월요일에 다시'}</span></p></div></div>`;
const LOCK = `<div class="dg-card lk">${im(DG.c[1], 'a')}<div class="m"><b>${DG.c[0]}</b><u></u><p>공장 초기화 2번 뒤에 열려요</p></div></div>`;
const tile = (id, n, k, lv, st, x = '') => `<div class="dk-t ${/syn/.test(x) ? 'syn' : ''} ${/ in/.test(x) ? 'dg-in' : ''}" style="--c:${k === 'w' ? '#5C6B80' : '#FF9F1C'}">${/mu/.test(x) ? im('img/ui/set/mutation.webp', 'dg-mu') : ''}${im(`icons/${id}.svg`)}<b>${n}</b><span class="dg-st">${im('img/bm/badge-star-on.webp').repeat(st)}</span><span class="dg-lv">${im('img/ui/crown.webp')}Lv ${lv}</span></div>`;
const DECK = [['alarm', '시계', 'w', 142, 3, 'syn'], ['memo', '메모', 'w', 138, 2, 'syn'], ['duo', '듀오링구', 'w', 96, 0, 'syn'], ['weather', '날씨', 'd', 121, 1, 'syn'], ['game_monster', GM, 'd', 104, 5, 'syn mu']];
const tiles = l => `<div class="dg-dk">${l.map(a => tile(...a)).join('')}</div>`, el5 = k => `<h5><span class="dg-el" style="--k:${CAT[k][1]}">${glyph(k)}${CAT[k][0]}</span></h5>`;
// floor picker: f = the floor picked, ok = the deck is strong enough
const tower = (k, c, f, n, rw, ok = true) => { const R = x => im(DG[k][2]) + (k === 'p' ? x * 10 + '분치' : rw(x)), P = x => (2300 + x * 400).toLocaleString('en'), up = (x, z) => x % 5 ? `<div class="dg-rm up ${z}"><b>${x}층</b><span>덱 파워 ${P(x)}</span><i>${R(x)}</i></div>` : `<div class="dg-rm gt ${z}"><b>${x}층</b>${im(F + 'spam-mark.webp', 'sp')}<span>스팸 관문</span><i>${R(x)}</i></div>`;
  return `<div class="dg-sc dg-${k}"><div class="sk"></div>${im(F + 'god-rays.webp', 'ry')}<div class="dg-hd"><div><small>이번 주 종류</small>${els(c)}</div><div><small>남은 입장</small>${tk(n)}</div></div>
  <div class="dg-rl" style="--v:${f * 5}%"><i></i>${[5, 10, 15].map(x => `<em class="${x < f ? 'dn' : ''}" style="--v:${x * 5}%">${x}</em>`).join('')}${im(DG[k][1])}</div>
  <div class="dg-tw">${up(f + 3, 'dg-top dg-x')}${up(f + 2, 'dg-x')}${up(f + 1, '')}<div class="dg-rm on">${im(M + (ok ? 'b08' : 'r02') + '.webp', 'mi')}<div class="t"><b>${f}층</b><span>덱 파워 ${P(f)}</span><i>${R(f)}</i></div></div><div class="dg-rm ok"><b>${f - 1}층</b><span>이번 주에 깼어요</span><i>✓</i></div></div></div>`; };
const pick = (k, c, f, ok) => tower(k, c, f, 2, x => x + 1 + (x % 5 ? 0 : 3), ok) + `<div class="dg-box"><h4>던전 덱 5,820<em class="${ok ? '' : 'lo'}">${ok ? f + '층에 충분해요' : '덱 파워 80 모자라요'}</em></h4>${tiles(DECK)}</div><div class="goo"><div class="dg-two"><button class="mbtn green big">${f - 1}층 바로 받기</button><button class="mbtn gold big shine cta">${f}층 도전</button></div></div>`;
const rul = `<div class="dg-rul"><p>${im('img/ui/crown.webp')}<span>앱 레벨<b>내 최고 기록</b></span></p><p>${im('img/ui/set/ticket_star.webp')}<span>★ · 변이<b>지금 그대로</b></span></p></div>`;
const S = {
  s1: ['던전', tabs + hero('b06', '이번 주 던전', '종류에 맞는 앱으로!') + row('p', 'ms', 9, 1, '수입 90분치') + row('b', 'dv', 6, 3, '백업파일 +12') + row('d', 'wd', 7, 2, '데이터 +8') + LOCK],
  s2: ['데이터 광산', pick('d', 'wd', 8, true)],
  s3: ['던전 덱', rul + `<div class="dg-box"><h4>업무·생활 앱 5개<em>덱 파워 5,820</em></h4>${tiles(DECK)}<div class="dg-sy"><span style="--k:${CAT.w[1]}">${glyph('w')}업무 3 · +60%</span><span style="--k:${CAT.d[1]}">${glyph('d')}생활 2 · +25%</span></div></div>
   <div class="dg-box"><h4>넣을 수 있는 앱</h4>${el5('w')}${tiles([['alarm', '시계', 'w', 142, 3, ' in'], ['memo', '메모', 'w', 138, 2, ' in'], ['duo', '듀오링구', 'w', 96, 0, ' in'], ['papago', '마마고', 'w', 88, 0], ['glints', '글린츠츠', 'w', 54, 0]])}
   ${el5('d')}${tiles([['weather', '날씨', 'd', 121, 1, ' in'], ['game_monster', GM, 'd', 104, 5, 'mu in'], ['flash', '손전등', 'd', 97, 0], ['airbnb', '에어방앤방', 'd', 72, 0], ['ctaxi', '코코아T', 'd', 61, 0]])}</div>
   <div class="goo"><div class="dg-two"><button class="mbtn big">추천 덱</button><button class="mbtn gold big cta">이 덱으로 도전</button></div></div>`],
  s8: ['던전', tabs + hero('c12', '이번 주 던전', '모두 끝냈어요!') + row('p', 'ms', 9, 0, '수입 90분치') + row('b', 'dv', 7, 0, '백업파일 +14') + row('d', 'wd', 8, 0, '데이터 +9') + LOCK],
  t1: ['백업 창고', pick('b', 'dv', 9, false)], t2: ['P 금고', pick('p', 'ms', 12, true)], t3: ['조각 공방', pick('c', 'sv', 4, true)] };
const HUD = `<div class="mv"><small>남은 밀기</small><b>6</b></div><div class="c"><p><b>${im(DG.d[1])}8층</b><small>620M / 1B</small></p><div class="br" style="--v:62%"><i></i></div>${els('wd')}</div><button>그만</button>`;
const spark = im(F + 'sparkle-burst-gold.webp', 'sp l') + im(F + 'sparkle-burst-gold.webp', 'sp r');
const pop = (k, mi, h, big, body, go, x = '', s = '') => `<div class="card cr-fancy dg-${k}"><div class="cr-mi">${im(M + mi + '.webp', 'pt-m')}</div><div class="pt pt-ch dg-pt">${x}<h3>${h}</h3><div class="bg ${s}">${big}</div></div>${body}${go}</div>`;
const two = (a, b) => `<div class="cr-go"><button class="mbtn">${a}</button><button class="mbtn gold">${b}</button></div>`, left = (n, t) => `<p class="dg-lf">${tk(n)}${t}</p>`;
const go3 = (...a) => `<div class="dg-go">${a.map(([c, n, t]) => `<div class="${c}">${n}층<small>${t}</small></div>`).join('')}</div>`, ln = (i, a, b) => `<div class="dg-ln">${im(i)}<div><b>${a}</b><em>${b}</em></div></div>`;
const RES = {
  s7: pop('c', 'r01', '새로 열렸어요', '주간 던전', `<div class="dg-ar">${['p', 'b', 'd', 'c'].map(k => im(DG[k][1])).join('')}</div>${ln('img/ui/asset/asset-deck.webp', '매주 정해진 종류의 앱만', '던전마다 달라요')}${ln('img/ui/crown.webp', '내 최고 레벨로 싸워요', '초기화해도 그대로')}${ln('img/ui/gift.webp', '높은 층일수록 많이 받아요', '한 주에 3번')}`, `<div class="cr-go dg-one"><button class="mbtn gold">구경하기</button></div>`, spark, 's'),
  s5: pop('d', 'd01', '데이터 광산 8층', im(DG.d[2]) + '+9', go3(['', 7, '깼어요'], ['hi', 8, '새 기록!'], ['nx', 9, '열렸어요']) + `<div class="dg-gf">${im('img/ui/gift.webp')}<div><small>처음 깬 선물</small><b>데이터 +18</b></div></div>` + left(1, '입장 1번 남음'), two('닫기', '9층 도전'), spark),
  s6: pop('d', 'r02', '데이터 광산 9층', '78%', `<div class="dg-vs"><div><small>내 덱 파워</small><b>5,820</b></div><i>→</i><div class="nd"><small>9층은</small><b>6,300</b></div></div>` + left(1, '못 깨면 입장이 줄지 않아요'), two('덱 바꾸기', '강화하러 가기')),
  s9: pop('d', 'd02', '데이터 광산 8층', im(DG.d[2]) + '+9', left(0, '바로 받았어요 · 월요일에 다시 3번'), two('닫기', '다른 던전'), spark) };
(async () => { const b = await chromium.launch(), p = await (await b.newContext({ viewport: { width: +VW, height: +VH }, deviceScaleFactor: 2 })).newPage(); p.on('pageerror', e => console.log('ERR', e.message));
  const cut = [], shot = async n => { await p.waitForTimeout(450); await p.screenshot({ path: `${OUT}/${n}.png` }); cut.push(...await p.evaluate(n => [...document.querySelectorAll('.dg-card b,.dg-card u,.dg-card p,.dg-el,.dg-rm span,.dg-rm b,.dg-box h4,.dg-box em,.dg-dk b,.dg-lv,.dg-sy span,.dg-rul b,.dg-hero b,.dg-tm,.dg-ln b,.dg-ln em,.dg-go small,.dg-vs b,.dg-vs small,.dg-lf,.dg-gf b,.dg-two .mbtn,#dgh p,#dgh small,.dg-pt h3,.dg-pt .bg,#chres .mbtn,.dg-tabs button')].filter(e => e.offsetParent && e.scrollWidth > e.clientWidth + 1 && getComputedStyle(e).display !== 'inline').map(e => n + ': ' + e.textContent), n)); };
  // the borrowed board has a money app in it; this dungeon only takes work and daily ones
  await p.route('**/api/**', async r => { const q = await r.fetch(), t = await q.text(); await r.fulfill({ response: q, body: t.replace(/"calc"/g, '"recorder"').replace(/계산기/g, '음성 녹음').replace(/"(더치페이|공학용 계산기)[^"]*"/g, '"새 녹음 3개가 저장됐어요"') }); });
  await p.goto(`http://127.0.0.1:${PORT}/index.html?lang=ko&notitle&noftue&novn`); await p.waitForTimeout(4000);
  await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.addStyleTag({ content: CSS });
  await p.evaluate(() => __sheet('contest')); await p.waitForTimeout(1100);
  for (const s in S) { await p.evaluate(([t, h]) => { document.getElementById('sheet-t').textContent = t; document.getElementById('sheet-b').innerHTML = h; document.getElementById('sheet-b').scrollTop = 0; }, S[s]); await shot(s); }
  await p.evaluate(() => __sheet('contest')); await p.waitForTimeout(800); await p.evaluate(() => document.querySelector('#contest-go').click()); await p.waitForTimeout(4500);
  await p.evaluate(([h, v]) => { document.body.classList.add('dg-on'); const d = document.createElement('div'); d.id = 'dgh'; d.className = v; d.innerHTML = h; document.body.append(d); }, [HUD, 'dg-d']); await shot('s4');
  for (const s in RES) { await p.evaluate(h => { const r = document.getElementById('chres'); r.innerHTML = h; r.classList.add('on'); }, RES[s]); await shot(s); }
  console.log(VW, 'cut', cut.length, cut.join(' | ')); await b.close(); })();
