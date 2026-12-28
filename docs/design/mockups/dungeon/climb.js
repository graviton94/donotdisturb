// Climbing dungeon, three design ideas drawn into the running game page.
// serve PORT …, then: node docs/design/mockups/dungeon/climb.js PORT OUTDIR [width] [height]
const { chromium } = require('playwright');
const [PORT, OUT, VW = '390', VH = '844'] = process.argv.slice(2);
const M = 'img/ui/mascot/', DATA = 'img/bm/currency-data.webp', SPAM = 'img/ui/fx/spam-mark.webp';
const CSS = `
#sheet .dg-tabs button{font-size:14px;white-space:nowrap;min-width:0;padding:0 4px}
.sc{position:relative;height:396px;margin-bottom:12px;border-radius:22px;overflow:hidden;font-family:var(--font);color:#fff;isolation:isolate}
.sc::before{content:'';position:absolute;z-index:-1;inset:0;background:radial-gradient(1.5px 1.5px at 18% 9%,#fff,transparent),radial-gradient(1.500px 1.5px at 72% 6%,#fff,transparent),radial-gradient(1px 1px at 86% 17%,#fff,transparent),radial-gradient(1.5px 1.5px at 9% 24%,#fffc,transparent),radial-gradient(1px 1px at 61% 13%,#fff,transparent),linear-gradient(180deg,#0B1140 0,#1F2C86 26%,#2E7DB8 56%,#59D0B4 82%,#BDF3C9 100%)}
.sc .hd{position:absolute;left:14px;top:12px}.sc .hd small{display:block;font:800 12.5px/1.2 var(--font);opacity:.9}.sc .hd b{display:block;margin-top:3px;font:900 27px/1.05 var(--font);text-shadow:0 2px 0 #0B114080}
.sc .hd2{position:absolute;right:12px;top:14px;padding:6px 10px;border-radius:12px;background:#0B114099;font:800 12.5px/1.1 var(--font)}
.tw{position:absolute;left:0;right:0;bottom:0;display:flex;flex-direction:column;align-items:center}
.fl{position:relative;box-sizing:border-box;width:var(--w);height:46px;margin-top:5px;display:flex;align-items:center;padding:0 12px 0 10px;border-radius:14px;background:#ffffffe8;color:#1A1B21;box-shadow:0 4px 0 #0B114038}
.fl>b{flex:none;width:44px;font:900 16px/1 var(--font)}.fl>span{flex:1;min-width:0;font:700 12.5px/1.2 var(--font);color:#45464F;white-space:nowrap}.fl>i{display:flex;align-items:center;font:900 14px/1 var(--font);color:#0A6E5C}.fl>i img{width:20px;height:20px;margin-right:4px;object-fit:contain}
.fl.up{background:#C5D3EE}.fl.ok{background:#D9F5DD}.fl.ok>i{color:#12862F}.fl.now{height:56px;background:linear-gradient(180deg,#FFE27A,#FFB21E);box-shadow:0 4px 0 #B36A00,0 0 0 3px #fff8}.fl.now>b{font-size:19px}.fl.now>span{color:#5A3300}.fl.now>i{color:#5A3300}
.fl.boss{background:linear-gradient(180deg,#FF7A86,#D92C45);color:#fff}.fl.boss>span,.fl.boss>i{color:#fff}.fl.boss>em{flex:none;width:32px;height:32px;margin-right:6px}.fl.boss>em img{width:100%;height:100%;object-fit:contain}
.st-m{position:absolute;z-index:-1;width:96px;height:96px;object-fit:contain;object-position:50% 100%;bottom:calc(100% - 16px);filter:drop-shadow(0 2px 4px #0004)}
.flag{position:absolute;right:-10px;top:-9px;padding:4px 8px;border-radius:9px;background:#6A3BE8;color:#fff;font:800 11.5px/1 var(--font);white-space:nowrap}
.row2{display:grid;grid-template-columns:1fr 1fr;grid-gap:8px;margin-bottom:12px;font-family:var(--font)}.row2>div{display:flex;align-items:center;padding:11px 12px;border-radius:16px;background:var(--g-card);border:1px solid var(--g-line);color:var(--m-on-surface)}.row2 img{width:30px;height:30px;margin-right:9px;object-fit:contain}.row2 small{display:block;font:700 12.5px/1.2 var(--font);color:var(--m-on-sv)}.row2 b{display:block;margin-top:3px;font:900 16px/1.1 var(--font);white-space:nowrap}
.pw{display:flex;align-items:center;margin-bottom:12px;padding:10px 10px 10px 14px;border-radius:16px;background:linear-gradient(135deg,#E1F0FF,#CFE3FF);color:#12306B;font-family:var(--font)}.pw div{flex:1}.pw small{display:block;font:700 12.5px/1.2 var(--font)}.pw b{display:block;margin-top:3px;font:900 17px/1.15 var(--font)}#sheet .pw .mbtn{height:42px;margin:0;padding:0 16px;font-size:14px}
#sheet .goo .cta{white-space:nowrap}
body.dg-on #ct-rule,body.dg-on #chud{display:none!important}
#dgh{position:fixed;z-index:60;left:10px;right:10px;top:calc(var(--inset-top,0px) + 32px);height:96px;box-sizing:border-box;border-radius:18px;background:linear-gradient(180deg,#24409E,#0F1B57);border:2.500px solid #080F36;box-shadow:0 4px 0 #080F36,0 10px 18px #0004;color:#fff;font-family:var(--font)}
#dgh .mv{position:absolute;left:9px;top:9px;width:72px;height:73px;display:grid;align-content:center;justify-items:center;border-radius:13px;background:#080F3699}#dgh .mv small{font:700 11.500px/1 var(--font);opacity:.88;white-space:nowrap}#dgh .mv b{margin-top:5px;font:900 30px/1 var(--font)}
#dgh .c{position:absolute;left:93px;right:64px;top:10px;bottom:10px;display:grid;align-content:center}#dgh .c p{display:flex;justify-content:space-between;align-items:baseline;margin:0}#dgh .c p b{font:900 21px/1 var(--font);white-space:nowrap}#dgh .c p small{font:800 12.500px/1 var(--font);opacity:.92;white-space:nowrap}
#dgh .c .br{position:relative;height:17px;margin-top:9px;border-radius:9px;background:#ffffff2b;overflow:hidden}#dgh .c .br i{position:absolute;inset:0;width:var(--v);border-radius:9px;background:linear-gradient(180deg,#FFE27A,#FFB21E)}#dgh .c em{display:flex;align-items:center;margin-top:8px;font:800 12.500px/1 var(--font);white-space:nowrap}#dgh .c em img{width:17px;height:17px;margin:0 3px 0 0;object-fit:contain}
#dgh button{position:absolute;right:9px;top:50%;transform:translateY(-50%);width:46px;height:46px;border:0;border-radius:23px;background:#ffffff26;color:#fff;font:800 13px/1 var(--font)}
#chres .pt.cl{--p1:#A9D7FF;--p2:#3D7BE0;--p3:#24409E;--p4:#0F1B57;padding:24px 14px 16px}#chres .cl h3{margin:0;color:#fff;font:900 17px/1.25 var(--font)}#chres .cl .bg{margin-top:4px;color:#fff;font:900 50px/1.05 var(--font);text-shadow:0 3px 0 #0F1B5799}#chres .cl .nw{display:inline-block;margin-top:8px;padding:6px 13px;border-radius:13px;background:#FFD45A;color:#4A2B00;font:900 14px/1 var(--font)}
.steps{display:flex;align-items:flex-end;justify-content:center;height:84px;margin:14px 4px 0}.steps div{position:relative;flex:1;max-width:58px;height:var(--h);margin:0 2.500px;display:grid;align-content:center;justify-items:center;border-radius:11px 11px 5px 5px;background:#E3E8F5;color:#4A5478;font:900 14px/1 var(--font)}.steps .on{background:linear-gradient(180deg,#FFD95E,#FFA51E);color:#5A3300}.steps .x{background:#FFDCD8;color:#B3261E}
.gt{display:flex;align-items:center;justify-content:center;margin-top:13px;font:900 25px/1 var(--font);color:var(--m-on-surface)}.gt img{width:32px;height:32px;margin-right:7px;object-fit:contain}.gt small{margin-left:9px;font:700 13px/1.2 var(--font);color:var(--m-on-sv)}
.nd{margin:13px 0 0;padding:11px 12px;border-radius:14px;background:#EAF1FF;color:#12306B;font:800 14px/1.35 var(--font);text-align:left}.nd .br{position:relative;height:13px;margin-top:8px;border-radius:7px;background:#12306B24;overflow:hidden}.nd .br i{position:absolute;inset:0;width:var(--v);background:linear-gradient(180deg,#7FB0FF,#2F5BD3)}
.al{position:absolute;left:0;right:0;font:800 12.500px/1 var(--font)}.al::before{content:'';position:absolute;left:62px;right:14px;top:6px;border-top:2px dashed #ffffff59}.al span{position:absolute;left:12px;top:0;opacity:.95}.al u{position:absolute;right:12px;top:-8px;display:flex;align-items:center;padding:5px 9px;border-radius:11px;background:#0B1140b3;text-decoration:none;font:900 12.500px/1 var(--font)}.al u img{width:20px;height:20px;margin-right:5px;object-fit:contain}.al.me u{background:#6A3BE8}.al.hit u{background:#12862F}
.mast{position:absolute;z-index:-1;left:50%;bottom:0;width:150px;height:336px;margin-left:-92px}.mast svg{display:block;width:100%;height:100%}
.ledge{position:absolute;box-sizing:border-box;left:50%;width:148px;margin-left:-91px;height:34px;display:grid;place-items:center;border-radius:12px;background:linear-gradient(180deg,#FFE27A,#FFB21E);box-shadow:0 4px 0 #B36A00,0 0 0 3px #fff8;color:#5A3300;font:900 16px/1 var(--font)}
.nod{position:absolute;box-sizing:border-box;width:104px;height:52px;margin-left:-52px;display:flex;align-items:center;padding:0 9px;border-radius:15px;background:#ffffffeb;color:#1A1B21;box-shadow:0 4px 0 #0B114038;font:800 12.500px/1.25 var(--font)}.nod img{flex:none;width:28px;height:28px;margin-right:7px;object-fit:contain}.nod b{display:block;font:900 14px/1.15 var(--font);color:#0A6E5C}.nod.r{background:linear-gradient(180deg,#FF7A86,#D92C45);color:#fff}.nod.r b{color:#FFE9A6}.nod.y{background:linear-gradient(180deg,#FFE27A,#FFB21E);color:#5A3300}.nod.y b{color:#5A3300}.nod.far{background:#AFC3E6}.nod.far.r{background:#B9566F}.nod.pick{box-shadow:0 4px 0 #0B114038,0 0 0 3.500px #fff}
.nod.me{justify-content:center;background:linear-gradient(180deg,#FFE27A,#FFB21E);color:#5A3300;box-shadow:0 4px 0 #B36A00,0 0 0 3px #fff8;font:900 17px/1 var(--font)}
.wy{position:absolute;z-index:-1;inset:0;width:100%;height:100%}`;
const tabs = `<div class="px-tabs ch-tabs dg-tabs" role="tablist"><button>일일 도전</button><button>주간전</button><button class="on">등반</button></div>`;
const row2 = (a, b, c, d, i = 'img/bm/shop-data-2.webp', j = 'img/ui/hand/swipe2.webp') => `<div class="row2"><div><img src="${i}" alt=""><p style="margin:0"><small>${a}</small><b>${b}</b></p></div><div><img src="${j}" alt=""><p style="margin:0"><small>${c}</small><b>${d}</b></p></div></div>`;
const pw = (s, b) => `<div class="pw"><div><small>${s}</small><b>${b}</b></div><button class="mbtn green">강화하기</button></div>`;
const cta = t => `<div class="goo"><button class="mbtn gold big shine cta">${t}</button></div>`;
const fl = (n, cls, t, d, w, x = '') => `<div class="fl ${cls}" style="--w:${w}%">${x}<b>${n}층</b><span>${t}</span><i>${d}</i></div>`;
const D = n => `<img src="${DATA}" alt="">${n}`;
const lattice = (() => { let s = ''; const H = 336, w = y => 14 + (y / H) * 104; for (let y = 6; y < H; y += 34) { const a = w(y) / 2, b = w(y + 34) / 2; s += `<path d="M${75 - a} ${y}L${75 + b} ${y + 34}M${75 + a} ${y}L${75 - b} ${y + 34}M${75 - b} ${y + 34}H${75 + b}"/>`; } return `<svg viewBox="0 0 150 336"><g fill="none" stroke="#fff" stroke-opacity=".62" stroke-width="3">${s}<path stroke-width="5" stroke-opacity=".9" d="M68 6L16 336M82 6L134 336"/></g><circle cx="75" cy="7" r="7" fill="#FF5A5A"/></svg>`; })();
const S = {
  a1: tabs + `<div class="sc"><div class="hd"><small>이번 주 등반</small><b>알림 탑</b></div><div class="hd2">3일 4시간 남음</div><div class="tw">
   ${fl(17, 'up', '목표 10B', D(4), 70, '<div class="flag">지난주 최고</div>')}
   ${fl(16, 'up', '목표 3.2B', D(3), 76)}
   <div style="height:88px"></div>
   ${fl(15, 'now', '목표 1B · 밀기 10번', D(3), 84, `<img class="st-m" style="left:50%;margin-left:-48px" src="${M}b08.webp" alt="">`)}
   ${fl(14, 'ok', '올랐어요', '✓', 90)}
   <div style="height:16px"></div></div></div>`
   + pw('지금 덱이면', '17층까지 갈 만해요') + row2('이번 주 데이터', '18 / 90', '남은 등반', '2번') + cta('15층부터 오르기'),
  b1: tabs + `<div class="sc"><div class="hd"><small>이번 주 등반</small><b>신호탑</b></div><div class="hd2">3일 4시간 남음</div><div class="mast">${lattice}</div>
   <div class="al" style="top:92px"><span>1,600m</span><u><img src="${DATA}" alt="">20</u></div>
   <div class="al" style="top:140px"><span>1,450m</span><u><img src="${M}pf5.webp" alt="" style="border-radius:50%">친구 기록</u></div>
   <div class="al me" style="top:188px"><span>1,310m</span><u>지난주 내 기록</u></div>
   <div class="al hit" style="top:340px"><span>800m</span><u>✓ 15</u></div>
   <div class="ledge" style="top:288px">1,080m<img class="st-m" style="left:50%;margin-left:-48px;width:88px;height:88px" src="${M}i05.webp" alt=""></div></div>`
   + pw('덱의 힘이 10배가 되면', '+200m 더 높이') + row2('이번 주 데이터', '30 / 90', '남은 등반', '2번') + cta('다시 오르기'),
  c1: tabs + `<div class="sc"><svg class="wy" viewBox="0 0 360 396" preserveAspectRatio="none"><g fill="none" stroke="#fff" stroke-width="5" stroke-linecap="round"><path stroke-opacity=".95" d="M180 372V322"/><path stroke-opacity=".95" stroke-dasharray="2 11" d="M180 290C180 240 92 250 92 214M180 290C180 240 268 250 268 214"/><path stroke-opacity=".5" stroke-dasharray="2 11" d="M92 214V150M268 214V150M92 150C92 112 180 122 180 92M268 150C268 112 180 122 180 92"/></g></svg>
   <div class="hd"><small>이번 주 등반</small><b>갈림길 산</b></div><div class="hd2">3일 4시간 남음</div>
   <div class="nod y" style="left:50%;top:62px;width:132px;margin-left:-66px"><img src="img/bm/shop-data-4.webp" alt=""><span>10층 쉼터<b>+15</b></span></div>
   <div class="nod far" style="left:25.5%;top:126px"><img src="img/ui/fever-full.webp" alt=""><span>피버 길<b>+4</b></span></div><div class="nod far r" style="left:74.5%;top:126px"><img src="${SPAM}" alt=""><span>스팸 길<b>+8</b></span></div>
   <div class="nod pick" style="left:25.5%;top:192px"><img src="${DATA}" alt=""><span>쉬운 길<b>+3</b></span></div><div class="nod r" style="left:74.5%;top:192px"><img src="${SPAM}" alt=""><span>스팸 길<b>+6</b></span></div>
   <div class="nod me" style="left:50%;top:334px">7층<img class="st-m" style="left:50%;margin:0 0 0 -44px;width:88px;height:88px;bottom:calc(100% - 16px)" src="${M}a08.webp" alt=""></div></div>`
   + pw('지금 덱이면', '쉬운 길 12층 · 스팸 길 9층') + row2('이번 주 데이터', '18 / 90', '남은 등반', '2번') + cta('쉬운 길로 오르기') };
const HUD = {
  a2: `<div class="mv"><small>남은 밀기</small><b>6</b></div><div class="c"><p><b>15층</b><small>620M / 1B</small></p><div class="br" style="--v:62%"><i></i></div><em><img src="${DATA}" alt="">다 채우면 +3, 16층으로</em></div><button>그만</button>`,
  b2: `<div class="mv"><small>남은 밀기</small><b>8</b></div><div class="c"><p><b>1,180m</b><small>지난주 1,310m</small></p><div class="br" style="--v:58%"><i></i></div><em><img src="${DATA}" alt="">1,200m까지 20m, +5</em></div><button>그만</button>`,
  c2: `<div class="mv"><small>남은 밀기</small><b>6</b></div><div class="c"><p><b>8층 스팸 길</b><small>440M / 1B</small></p><div class="br" style="--v:44%"><i></i></div><em><img src="${SPAM}" alt="">스팸이 많아요 · 데이터 2배</em></div><button>그만</button>` };
const card = (mi, h, big, nw, body, l, r) => `<div class="card cr-fancy"><div class="cr-mi"><img class="pt-m" src="${M}${mi}.webp" alt=""></div><div class="pt pt-ch cl"><h3>${h}</h3><div class="bg">${big}</div>${nw}</div>${body}<div class="cr-go"><button class="mbtn">${l}</button><button class="mbtn gold">${r}</button></div></div>`;
const steps = (a, stop) => `<div class="steps">${a.map((n, i) => `<div class="${n < stop ? 'on' : 'x'}" style="--h:${34 + i * 12}px">${n}층</div>`).join('')}</div>`;
const RES = {
  a3: card('n02', '이번 주 등반', '18층', '<span class="nw">새 기록! 지난주 17층</span>', steps([15, 16, 17, 18, 19], 19) + `<div class="gt"><img src="${DATA}" alt="">+14<small>19층은 다음에</small></div>`, '닫기', '한 번 더'),
  a4: card('r02', '19층에서 막혔어요', '18층', '', steps([15, 16, 17, 18, 19], 19) + `<div class="nd">19층 목표의 71%까지 채웠어요<div class="br" style="--v:71%"><i></i></div></div>`, '닫기', '강화하러 가기') };
(async () => { const b = await chromium.launch(), p = await (await b.newContext({ viewport: { width: +VW, height: +VH }, deviceScaleFactor: 2 })).newPage(); p.on('pageerror', e => console.log('ERR', e.message));
  const cut = [], shot = async n => { await p.waitForTimeout(450); await p.screenshot({ path: `${OUT}/${n}.png` }); cut.push(...await p.evaluate(n => [...document.querySelectorAll('.fl span,.fl b,.nod span,.pw b,.pw small,.row2 b,.row2 small,.goo .cta,#dgh b,#dgh small,#dgh em,#chres h3,#chres .bg,#chres .mbtn,.dg-tabs button')].filter(e => e.offsetParent && e.scrollWidth > e.clientWidth + 1 && getComputedStyle(e).display !== 'inline').map(e => n + ': ' + e.textContent), n)); };
  await p.goto(`http://127.0.0.1:${PORT}/index.html?lang=ko&notitle&noftue&novn`); await p.waitForTimeout(4000);
  await p.evaluate(() => document.querySelector('#acquisition.on [data-aq-ok]')?.click()); await p.addStyleTag({ content: CSS });
  await p.evaluate(() => __sheet('contest')); await p.waitForTimeout(1100);
  for (const s in S) { await p.evaluate(h => { document.getElementById('sheet-t').textContent = '등반'; document.getElementById('sheet-b').innerHTML = h; document.getElementById('sheet-b').scrollTop = 0; }, S[s]); await shot(s); }
  await p.evaluate(() => __sheet('contest')); await p.waitForTimeout(800); await p.evaluate(() => document.querySelector('#contest-go').click()); await p.waitForTimeout(4500);
  await p.evaluate(() => { document.body.classList.add('dg-on'); const d = document.createElement('div'); d.id = 'dgh'; document.body.append(d); });
  for (const s in HUD) { await p.evaluate(h => { document.getElementById('dgh').innerHTML = h; }, HUD[s]); await shot(s); }
  await p.evaluate(h => { document.getElementById('dgh').innerHTML = h; }, HUD.a2);
  for (const s in RES) { await p.evaluate(h => { const r = document.getElementById('chres'); r.innerHTML = h; r.classList.add('on'); }, RES[s]); await shot(s); }
  console.log(VW, 'cut', cut.length, cut.join(' | ')); await b.close(); })();
