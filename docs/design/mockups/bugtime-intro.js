const { chromium } = require('playwright'); const S = process.argv[2];
const CSS = `
.btx{position:fixed;inset:0;z-index:999;display:grid;place-items:center;background:rgba(8,4,18,.7)}
.btx .c{position:relative;width:300px;padding:8px 18px 18px;color:#fff;font-family:var(--font);text-align:center;--cut:14px;clip-path:polygon(var(--cut) 0,100% 0,100% calc(100% - var(--cut)),calc(100% - var(--cut)) 100%,0 100%,0 var(--cut))}
.btx .art{position:relative;height:178px;margin:0 -18px;overflow:hidden}
.btx .art img{position:absolute;left:50%;bottom:-14px;width:200px;height:200px;margin-left:-100px}
.btx .tg{position:relative;z-index:2;display:inline-flex;align-items:center;gap:7px;margin-top:-22px;padding:6px 16px 6px 8px;font:900 21px/1.1 var(--font)}
.btx .tg i{display:grid;place-items:center;width:26px;height:26px}.btx .tg svg{width:16px;height:16px}
.btx p{margin:12px 0 14px;font:700 13.5px/1.45 var(--font)}
.btx ul{list-style:none;margin:0 0 16px;padding:0;display:grid;gap:7px;text-align:left}
.btx li{display:flex;align-items:center;gap:10px;padding:8px 10px;font:800 14px/1.3 var(--font)}
.btx li b{flex:0 0 28px;height:28px;display:grid;place-items:center}.btx li svg{width:17px;height:17px;fill:none;stroke:currentColor;stroke-width:2.2;stroke-linecap:round;stroke-linejoin:round}
.btx .go{width:100%;height:48px;border:0;font:900 16px/1 var(--font)}
.btx .top{display:flex;justify-content:space-between;font:800 10px/1 ui-monospace,monospace;letter-spacing:.12em;padding:4px 0 6px}
/* BUG: corrupted */
.bug .c{background:repeating-linear-gradient(0deg,#ffffff06 0 1px,transparent 1px 3px),linear-gradient(180deg,#160C2E,#0A0716)}
.bug .c::before{content:"";position:absolute;inset:0;pointer-events:none;clip-path:inherit;box-shadow:inset 0 0 0 1.5px #9A6BFF88,inset 0 0 26px #7A4DFF40}
.bug .top{color:#FF4D6D}.bug .top s{text-decoration:none;color:#2BF0FF99}
.bug .art{background:radial-gradient(60% 70% at 50% 75%,#7A4DFF66,transparent 70%)}
.bug .art img{filter:drop-shadow(-3px 0 0 #2BF0FFaa) drop-shadow(3px 0 0 #FF3B6Baa) drop-shadow(0 6px 10px #000a)}
.bug .art .sl{position:absolute;left:0;right:0;height:var(--h);top:var(--y);background:linear-gradient(90deg,transparent,#2BF0FF55 20%,#B05CFF77 60%,transparent);transform:translateX(var(--x));mix-blend-mode:screen}
.bug .art .px{position:absolute;width:var(--s);height:var(--s);left:var(--l);top:var(--t);background:var(--c)}
.bug .tg{background:#7A4DFF;clip-path:polygon(8px 0,100% 0,calc(100% - 8px) 100%,0 100%);text-shadow:-1.5px 0 #2BF0FF,1.5px 0 #FF3B6B}
.bug .tg i{background:#0A0716}.bug .tg svg{fill:#fff}
.bug p{color:#BFAEFF}
.bug li{background:#ffffff08;border-left:2px solid #7A4DFF;clip-path:polygon(0 0,100% 0,100% calc(100% - 6px),calc(100% - 6px) 100%,0 100%)}
.bug li b{color:#2BF0FF;background:#2BF0FF14;outline:1px solid #2BF0FF44}
.bug li.k{background:#7A4DFF2E;border-left-color:#2BF0FF}
.bug .go{color:#0A0716;background:linear-gradient(90deg,#2BF0FF,#9A6BFF);clip-path:polygon(10px 0,100% 0,calc(100% - 10px) 100%,0 100%)}
/* FEVER: empowered */
.fev .c{--cut:0px;border-radius:26px;background:radial-gradient(120% 60% at 50% 0,#FF8A3D55,transparent 60%),linear-gradient(180deg,#3A1F0C,#1E1208)}
.fev .c::before{content:"";position:absolute;inset:0;border-radius:26px;pointer-events:none;box-shadow:inset 0 0 0 1.5px #FFC85C99,inset 0 0 26px #FFB00033}
.fev .top{color:#FFD27A}.fev .top s{text-decoration:none;color:#FFD27A88}
.fev .art{background:repeating-conic-gradient(from 0deg at 50% 80%,#FFB00022 0 8deg,transparent 8deg 20deg),radial-gradient(60% 70% at 50% 75%,#FFB00066,transparent 70%)}
.fev .art img{filter:drop-shadow(0 0 10px #FFB00088) drop-shadow(0 6px 10px #000a)}
.fev .tg{border-radius:99px;background:linear-gradient(180deg,#FFDB5C,#FF9A1F);color:#3A2200;box-shadow:0 3px 0 #C96A00,0 6px 18px #FF9A1F66}
.fev .tg i{border-radius:50%;background:#3A220022}.fev .tg svg{fill:#3A2200}
.fev p{color:#FFDCA8}
.fev li{border-radius:14px;background:#ffffff0d}
.fev li b{border-radius:10px;color:#FFC85C;background:#FFC85C1f}
.fev li.k{background:#FFB0002a;box-shadow:inset 0 0 0 1px #FFC85C66}
.fev .go{border-radius:99px;color:#3A2200;background:linear-gradient(180deg,#FFDB5C,#FFB000);box-shadow:0 2px 0 #C98400,0 6px 18px rgba(255,170,0,.38)}`;
const IC = { t: '<svg viewBox="0 0 24 24"><circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2M9 2h6"/></svg>', b: '<svg viewBox="0 0 24 24"><rect x="3" y="7" width="16" height="10" rx="2"/><path d="M22 11v2M7 10v4"/><path d="M14 9l-3 3h3l-3 3"/></svg>', g: '<svg viewBox="0 0 24 24"><circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1"/></svg>', x: '<svg viewBox="0 0 24 24"><path d="M5 12h14M13 6l6 6-6 6"/></svg>', s: '<svg viewBox="0 0 24 24"><path d="M12 3l2.6 5.6 6 .7-4.5 4.1 1.2 6L12 16.5 6.7 19.4l1.2-6L3.4 9.3l6-.7z"/></svg>' };
const BOLT = '<svg viewBox="0 0 24 24"><path d="M13 2L4 14h7l-1 8 9-12h-7z"/></svg>';
(async () => { const b = await chromium.launch(); const shots = [];
 for (const kind of ['bug', 'fev']) {
  await fetch('http://localhost:8765/api/growthFixture?kind=planStage');
  const p = await b.newPage({ viewport: { width: 360, height: 780 }, deviceScaleFactor: 2 });
  await p.addInitScript(() => localStorage.setItem('learn-plan', '1'));
  await p.goto('http://localhost:8765/index.html?notitle&noftue&noattend&auto=0&novn&lang=ko'); await p.waitForTimeout(4000);
  await p.evaluate(() => window.__dbg.swipeId(2)); await p.waitForTimeout(1500);
  await p.evaluate(([CSS, IC, BOLT, kind]) => {
   document.getElementById('miru').style.visibility = 'hidden';
   const BUG = document.querySelector('#lane .mk i').innerHTML;
   const st = document.createElement('style'); st.textContent = CSS; document.head.appendChild(st);
   const d = document.createElement('div'); d.className = 'btx ' + kind;
   const sl = kind === 'bug' ? [[38, 3, -30], [62, 5, 40], [120, 2, -60], [140, 4, 20], [96, 2, 70]].map(([y, h, x]) => `<i class="sl" style="--y:${y}px;--h:${h}px;--x:${x}px"></i>`).join('') + [[30, 40, 6, '#2BF0FF'], [250, 60, 8, '#9A6BFF'], [262, 74, 4, '#FF3B6B'], [44, 120, 5, '#9A6BFF'], [236, 130, 6, '#2BF0FF']].map(([l, t, s, c]) => `<i class="px" style="--l:${l}px;--t:${t}px;--s:${s}px;--c:${c}"></i>`).join('') : '';
   d.innerHTML = kind === 'bug' ? `<div class="c"><div class="top"><span>⚠ SYSTEM ERROR</span><s>0x0B_UG</s></div><div class="art">${sl}<img src="img/ui/mascot/b04.webp"></div><span class="tg"><i>${BUG}</i>버그 타임</span>
<p>버그가 폰을 오염시키고 있어요!<br>같이 잡아요!</p><ul><li><b>${IC.t}</b>30초 동안 열려요</li><li><b>${IC.b}</b>배터리 없이 마음껏 밀어요</li><li class="k"><b>${IC.g}</b>예고 앱으로 첫 폭발을 맞히면 수입 보너스</li></ul><button class="go">잡으러 가요</button></div>`
   : `<div class="c"><div class="top"><span>★ FEVER READY</span><s>MAX</s></div><div class="art"><img src="img/ui/mascot/p01.webp"></div><span class="tg"><i>${BOLT}</i>피버 타임</span>
<p>제가 모은 힘이 가득 찼어요!<br>지금 터뜨려요!</p><ul><li><b>${IC.t}</b>잠깐 동안 열려요</li><li><b>${IC.s}</b>터질 때마다 수입이 커져요</li><li class="k"><b>${IC.x}</b>번개 버튼을 눌러 시작해요</li></ul><button class="go">시작해요</button></div>`;
   document.body.appendChild(d); }, [CSS, IC, BOLT, kind]);
  await p.waitForTimeout(600); const f = `${S}/ic-${kind}.png`; await p.screenshot({ path: f }); shots.push(f); await p.close(); }
 await b.close(); })();
