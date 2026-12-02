/* 방해 금지! chain VFX v7 (pixel engine) — on the game's own rules. Swipe one notification out; the rows above fall
   and slam down; two rows of the same app that touch merge and burst; the gap pulls everything down again
   (chain), and new notifications keep dropping in from the top. Every app brings its icon key colour,
   its category brings a signature effect, its tier brings weight. Hits are quantised to a 128 BPM grid.
   Post pass (WebGL2), particle vocabulary and the slot reels are our own code, shared with v4. */
(function () {
  const host = document.getElementById('burstCv'); if (!host || !window.FXAPPS) return;
  const W = 360, H = 640, SS = 2;
  const scn = document.createElement('canvas'); scn.width = W * SS; scn.height = H * SS; const c = scn.getContext('2d'); c.scale(SS, SS);
  const gl = host.getContext('webgl2', { premultipliedAlpha: false, antialias: false });
  const RM = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const fit = () => { const d = Math.min(2, devicePixelRatio || 1), w = host.clientWidth; host.width = w * d; host.height = w * H / W * d; host.style.height = (w * H / W) + 'px'; };
  fit(); new ResizeObserver(fit).observe(host);
  const clamp = (v, a, b) => Math.max(a, Math.min(b, v)), lerp = (a, b, t) => a + (b - a) * t;
  const outExpo = t => t >= 1 ? 1 : 1 - Math.pow(2, -10 * t), outBack = t => 1 + 2.7 * Math.pow(t - 1, 3) + 1.7 * Math.pow(t - 1, 2), inExpo = t => t <= 0 ? 0 : Math.pow(2, 10 * t - 10), outQuart = t => 1 - Math.pow(1 - t, 4);
  let seed = 3; const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647;
  // ---- colour: HSV ramp from the app hue (HDR: values above 1 bloom, the tonemap keeps them from washing out) ----
  const hsv = (h, s, v) => { const f = n => { const k = (n + h * 6) % 6; return v - v * s * Math.max(0, Math.min(k, 4 - k, 1)); }; return [f(5), f(3), f(1)]; };
  const hueOf = hex => { const [r, g, b] = [1, 3, 5].map(i => parseInt(hex.slice(i, i + 2), 16) / 255), mx = Math.max(r, g, b), mn = Math.min(r, g, b), d = mx - mn; if (!d) return 0; let h = mx === r ? ((g - b) / d) % 6 : mx === g ? (b - r) / d + 2 : (r - g) / d + 4; return ((h / 6) + 1) % 1; };
  // ramp stop i in 0..6: deep shadow → saturated → white-hot; the same 7 stops for every particle kind
  const RAMP = hex => { const h = hueOf(hex); return [[.25, .9, .18], [.18, .95, .42], [.08, .95, .75], [0, .9, 1], [-.02, .55, 1.25], [-.04, .25, 1.6], [0, 0, 2.2]].map(([dh, s, v]) => hsv((h + dh + 1) % 1, s, v)); };
  const css = (c3, a = 1) => `rgba(${Math.round(clamp(c3[0], 0, 1) * 255)},${Math.round(clamp(c3[1], 0, 1) * 255)},${Math.round(clamp(c3[2], 0, 1) * 255)},${a})`;
  const APPS = window.FXAPPS, ICON = {};
  APPS.forEach(a => { if (window.FXICONS[a.id]) { const im = new Image(); im.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(window.FXICONS[a.id]); ICON[a.id] = im; } });
  const CAT = { Social: '소통', Work: '업무', Daily: '생활', Media: '미디어', Money: '금융' };
  const fmt = v => { if (v < 1000) return String(Math.round(v)); const u = ['', 'K', 'M', 'B', 'T', 'aa', 'ab', 'ac', 'ad']; let i = 0; while (v >= 1000 && i < u.length - 1) { v /= 1000; i++; } return (v >= 100 ? v.toFixed(0) : v >= 10 ? v.toFixed(1) : v.toFixed(2)) + u[i]; };
  // ---- sound (optional): a pluck that climbs a pentatonic scale, kicks on accents, a riser into the climax ----
  let AC = null; const sfxOn = () => AC && AC.state === 'running';
  const tone = (f, d, type = 'triangle', g = .15, slide = 0) => { if (!sfxOn()) return; const o = AC.createOscillator(), a = AC.createGain(), t = AC.currentTime; o.type = type; o.frequency.setValueAtTime(f, t); if (slide) o.frequency.exponentialRampToValueAtTime(Math.max(20, f * slide), t + d); a.gain.setValueAtTime(g, t); a.gain.exponentialRampToValueAtTime(.0001, t + d); o.connect(a).connect(AC.destination); o.start(t); o.stop(t + d); };
  const noiseHit = (d, g = .2, hp = 800) => { if (!sfxOn()) return; const n = AC.createBuffer(1, AC.sampleRate * d, AC.sampleRate), ch = n.getChannelData(0); for (let i = 0; i < ch.length; i++) ch[i] = (Math.random() * 2 - 1) * (1 - i / ch.length); const s = AC.createBufferSource(), f = AC.createBiquadFilter(), a = AC.createGain(); f.type = 'highpass'; f.frequency.value = hp; a.gain.value = g; s.buffer = n; s.connect(f).connect(a).connect(AC.destination); s.start(); };
  const PENTA = [0, 2, 4, 7, 9];
  const note = k => 220 * Math.pow(2, (PENTA[k % 5] + 12 * Math.floor(k / 5)) / 12);
  // ---- the puzzle: index 0 is the bottom row. Same-app neighbours touch → merge → burst. ----
  const ROWH = 46, BOTTOM = 590, ROWS = 9;
  const yOf = i => BOTTOM - i * ROWH;
  function simulate(board, queue, swipe) {   // returns the chain events, or null
    const b = board.slice(), q = queue.slice(), ev = [{ t: 'swipe', id: b[swipe].id }]; b.splice(swipe, 1);
    for (let guard = 0; guard < 40; guard++) {
      let j = -1; for (let i = 0; i + 1 < b.length; i++) if (b[i].app === b[i + 1].app) { j = i; break; }
      if (j < 0) break;
      ev.push({ t: 'pair', lower: b[j].id, upper: b[j + 1].id, app: b[j].app, n: b[j].n + b[j + 1].n });
      b.splice(j, 2); for (let r = 0; r < 2 && q.length; r++) b.push(q.shift());
    }
    return ev;
  }
  let uid = 1;
  function search(N) {
    let best = null;
    for (let tries = 0; tries < 60000; tries++) {
      const pool = Array.from({ length: N >= 10 ? 3 : 4 }, () => APPS[(rnd() * APPS.length) | 0]);
      const mk = () => { const a = pool[(rnd() * pool.length) | 0]; return { id: uid++, app: a, n: 1 + (rnd() < .3 ? 1 : 0) }; };
      const board = Array.from({ length: ROWS }, mk); let ok = true; for (let i = 0; i + 1 < ROWS; i++) if (board[i].app === board[i + 1].app) ok = false; if (!ok) continue;
      const queue = Array.from({ length: 40 }, mk), sw = (rnd() * ROWS) | 0, ev = simulate(board, queue, sw), k = ev.length - 1;
      if (!best || Math.abs(k - N) < Math.abs(best.k - N)) best = { board, queue, sw, ev, k };
      if (k === N) break;
    }
    return best;
  }
  // ---- rhythm ----
  const BEAT = 60 / 128;
  const subOf = k => k <= 2 ? 1 : k <= 4 ? .5 : k <= 8 ? .25 : 1 / 6;
  let S;
  function plan(N) {
    seed = (Math.random() * 1e9) | 0;
    const best = search(N);
    const rows = best.board.map((r, i) => ({ ...r, y: yOf(i), vy: 0, x: 0, gone: false, sq: 0, flash: 0, slam: null }));
    S = { cam: { x: 0, v: 0 }, rot: { x: 0, v: 0 }, banner: null, sig: [], N: best.k, best, rows, queue: best.queue.slice(), ev: best.ev.slice(1), k: 0, phase: 'intro', wait: BEAT * 1.1, g: 0, real: 0, ts: 1, stop: 0, P: [], bolts: [], waves: [], fires: [], pops: [], pips: [],
      chips: 0, mult: 0, total: 0, shownTotal: 0, reel: { spin: 0, stopAt: [], stamped: -1 }, glitchA: 0, glitchD: 0, ca: 0, flash: 0, flashCol: [1, 1, 1], heat: 0, heatCol: [1, .3, .2], shake: 0, zoom: 1, beatPulse: 0, multKick: 0, multShow: 0, last: null, done: false, nextGrid: 0, endAt: 0 };
    S.swipeId = best.board[best.sw].id;
  }
  const byId = id => S.rows.find(r => r.id === id);
  function compact() { const alive = S.rows.filter(r => !r.gone).sort((a, b) => b.y - a.y); alive.forEach((r, i) => r.ty = yOf(i)); }
  function refill(n) { for (let i = 0; i < n && S.queue.length; i++) { const r = S.queue.shift(); const top = Math.min(...S.rows.filter(x => !x.gone).map(x => x.y), BOTTOM + ROWH); S.rows.push({ ...r, y: top - ROWH * (2 + i * 1.3) - 60, vy: 0, x: 0, gone: false, sq: 0, flash: 0, drop: true }); } compact(); }
  const wave = (x, y, amp, speed = 1) => { S.waves.push({ x, y, t: 0, amp, speed }); if (S.waves.length > 8) S.waves.shift(); };
  const fire = (x, y, size, R) => { S.fires.push({ x, y, t: 0, size, col: R[3], hot: R[5], R, seed: rnd() * 1e5 | 0 }); if (S.fires.length > 6) S.fires.shift(); };
  // ---- particle vocabulary (all on the same ramp) ----
  const P = o => S.P.push(Object.assign({ t: 0, drag: 2, g: 0, rot: 0, vr: 0 }, o));
  const sparks = (x, y, R, n, sp, dir = null) => { for (let i = 0; i < n; i++) { const a = dir === null ? rnd() * 6.283 : dir + (rnd() - .5) * 1.4, s = sp * (.3 + rnd() * rnd() * 1.4); P({ k: 'spark', x, y, vx: Math.cos(a) * s, vy: Math.sin(a) * s, R, life: .35 + rnd() * .45, w: .8 + rnd() * 2.4, drag: 4, g: 380 }); } };
  const shards = (x, y, R, n, sp) => { for (let i = 0; i < n; i++) { const a = -Math.PI / 2 + (rnd() - .5) * 3.4, s = sp * (.35 + rnd()), z = [3, 6, 12][i % 6 === 0 ? 2 : i % 2]; P({ k: 'shard', x, y, vx: Math.cos(a) * s, vy: Math.sin(a) * s, R, life: .8 + rnd() * .6, z, rot: rnd() * 6, vr: (rnd() - .5) * 18, drag: 1.4, g: 900, pts: [[-1, -.3 - rnd() * .3], [.6 + rnd() * .4, -.8], [.1, 1]] }); } };
  const smoke = (x, y, R, n) => { for (let i = 0; i < n; i++) P({ k: 'smoke', x: x + (rnd() - .5) * 30, y: y + (rnd() - .5) * 14, vx: (rnd() - .5) * 60, vy: -30 - rnd() * 40, R, life: 1.1 + rnd() * .8, r0: 8 + rnd() * 10, drag: 1.2, g: -20 }); };
  const embers = (x, y, R, n) => { for (let i = 0; i < n; i++) P({ k: 'ember', x: x + (rnd() - .5) * 120, y: y + (rnd() - .5) * 30, vx: (rnd() - .5) * 30, vy: -(15 + rnd() * 50), R, life: 1.4 + rnd() * 1.2, drag: .6, g: -6, t: -rnd() * .25 }); };
  const pixels = (x, y, R, n) => { for (let i = 0; i < n; i++) { const a = rnd() * 6.283, s = 80 + rnd() * 200; P({ k: 'pix', x: x + (rnd() - .5) * 120, y: y + (rnd() - .5) * 18, vx: Math.cos(a) * s * .4, vy: Math.sin(a) * s * .4 - 60, R, life: .5 + rnd() * .5, z: [2, 3, 5][i % 3], drag: 3, g: 120 }); } };
  const stars = (x, y, R, n) => { for (let i = 0; i < n; i++) P({ k: 'star', x: x + (rnd() - .5) * 200, y: y + (rnd() - .5) * 90, vx: 0, vy: -10, R, life: .4 + rnd() * .5, z: 4 + rnd() * 9, t: -rnd() * .2, drag: 0, g: 0 }); };
  const coins = (x, y, n) => { for (let i = 0; i < n; i++) P({ k: 'coin', x0: x + (rnd() - .5) * 120, y0: y, x: x, y: y, life: .6 + rnd() * .25, t: -i * .025, arcH: 40 + rnd() * 80, spin: rnd() * 6 }); };
  // lightning: recursive midpoint displacement with branches; reseeded every ~55 ms, with occasional blank frames
  function boltPath(x1, y1, x2, y2, disp, depth, out, br) {
    if (depth === 0 || disp < 2) { out.push([x2, y2]); return; }
    const mx = (x1 + x2) / 2 + (rnd() - .5) * disp, my = (y1 + y2) / 2 + (rnd() - .5) * disp;
    boltPath(x1, y1, mx, my, disp / 2, depth - 1, out, br);
    if (br && depth > 2 && rnd() < .35) { const a = Math.atan2(y2 - y1, x2 - x1) + (rnd() - .5) * 1.6, L = Math.hypot(x2 - x1, y2 - y1) * .5; const b = [[mx, my]]; boltPath(mx, my, mx + Math.cos(a) * L, my + Math.sin(a) * L, disp / 2, depth - 2, b, false); br.push(b); }
    boltPath(mx, my, x2, y2, disp / 2, depth - 1, out, br);
  }
  const bolt = (x1, y1, x2, y2, R, life, w = 1) => S.bolts.push({ x1, y1, x2, y2, R, life, t: 0, w, path: null, br: null, next: 0 });
  const pop = (x, y, text, R, size) => S.pops.push({ x, y, text, R, size, t: 0, rot: (rnd() - .5) * .4 });
  const bubbles = (x, y, R, n) => { for (let i = 0; i < n; i++) P({ k: 'bubble', x: x + (rnd() - .5) * 160, y, vx: (rnd() - .5) * 90, vy: -120 - rnd() * 120, R, life: .55 + rnd() * .35, z: 7 + rnd() * 9, drag: 2.4, g: 60 }); };
  const papers = (x, y, R, n) => { for (let i = 0; i < n; i++) { const a = -Math.PI / 2 + (rnd() - .5) * 2.6, s = 200 + rnd() * 260; P({ k: 'paper', x, y, vx: Math.cos(a) * s, vy: Math.sin(a) * s, R, life: 1 + rnd() * .5, z: 6 + rnd() * 6, rot: rnd() * 6, vr: (rnd() - .5) * 9, flip: rnd() * 6, drag: 2.6, g: 300 }); } };
  // ---- a burst: key colour × category signature × tier weight ----
  function burstPair(e, x, y) {
    const a = e.app, R = RAMP(a.key), k = ++S.k, accent = k % 4 === 0, big = k >= S.N && S.N >= 8, tw = a.tier;
    S.last = R; S.heatCol = R[3];
    const v = 18 * e.n * Math.pow(2.25, k) * (1 + tw * .15); S.chips += v; S.mult += Math.ceil(k / 2) + (tw >= 7 ? 1 : 0); S.total = S.chips * S.mult; S.multKick = 1;
    S.pips.push({ R, t: 0 }); S.reel.spin = Math.min(1, S.reel.spin + .25);
    // common core: fireball, sparks, smoke, embers, a shock wave at the hit
    fire(x, y, 26 + k * 3 + tw * 2 + (accent ? 16 : 0), R); sparks(x, y, R, 14 + k * 3, 320 + k * 22); smoke(x, y, R, 2 + (k >> 2)); embers(x, y, R, 2 + (k >> 2)); wave(x, y, .6 + k * .05);
    S.cam.v += .5 + Math.min(k, 12) * .05; S.rot.v += (rnd() - .5) * (.4 + k * .04);
    S.sig.push({ cat: a.cat, x, y, R, t: 0, life: a.cat === 'Media' ? .55 : .8, k, seed: rnd() * 1e5 });
    if (k >= 2) S.banner = { k, R, t: 0 };
    // category signature
    if (a.cat === 'Social') { bubbles(x, y, R, 5 + (k >> 1)); stars(x, y, R, 3 + (k >> 1)); const up = S.rows.find(r => !r.gone && r.y < y - 10); if (up) bolt(x, y, 60 + rnd() * 240, up.y, R, .22, 1.2); }
    else if (a.cat === 'Work') { papers(x, y, R, 6 + k); S.glitchA = Math.max(S.glitchA, .35 + k * .02); }
    else if (a.cat === 'Daily') { shards(x, y, R, 6 + k, 300 + k * 14); sparks(x, y, R, 10, 420, -Math.PI / 2); }
    else if (a.cat === 'Media') { pixels(x, y, R, 18 + k * 2); S.glitchD = Math.max(S.glitchD, .3 + k * .025); S.ca = Math.max(S.ca, .6); }
    else if (a.cat === 'Money') { coins(x, y, Math.min(10, 3 + (k >> 1))); stars(x, y, [R[0], R[1], R[2], [1, .8, .2], [1.2, 1, .4], [1.6, 1.4, .8], [2.2, 2.1, 1.8]], 4); }
    // tier weight
    if (tw >= 4) wave(40 + rnd() * 280, y - 40 - rnd() * 200, .6);
    if (tw >= 7) for (let i = 0; i < 3; i++) bolt(x, y, x + Math.cos(i * 2.1) * 140, y + Math.sin(i * 2.1) * 140, R, .18, 1);
    if (accent) { S.pocket = .14; S.cam.v -= .08; wave(30 + rnd() * 100, 160 + rnd() * 380, .8); wave(230 + rnd() * 100, 160 + rnd() * 380, .8); S.stop = Math.max(S.stop, .06); S.glitchA = Math.max(S.glitchA, .5); S.ca = Math.max(S.ca, .7); tone(90, .25, 'sine', .35, .35); noiseHit(.12, .12, 1500); }
    pop(x + (rnd() - .5) * 60, y - 10, '+' + fmt(v), R, 20 + Math.min(k, 14) * 1.7);
    S.flash = Math.max(S.flash, accent ? .26 : .07); S.flashCol = R[5]; S.shake = Math.max(S.shake, (accent ? 5 : 1.6) + k * .4); S.heat = Math.min(1, S.heat + .07); S.zoom = 1 + Math.min(k, 14) * .006;
    tone(note(k + 3), .18, 'triangle', .12); tone(note(k + 3) * 2, .08, 'square', .03);
    if (big) climax(x, y, R);
  }
  function climax(x, y, R) {
    S.stop = .18; S.flash = 1; S.flashCol = [1, 1, 1]; S.shake = 16; S.glitchA = 1; S.glitchD = .9; S.ca = 1.4;
    for (let i = 0; i < 5; i++) wave(30 + rnd() * 300, 150 + rnd() * 420, 1.1 + rnd() * .4, .9 + rnd() * .4);
    wave(x, y, 1.8, 1.1); fire(x, y, 90, R); fire(60 + rnd() * 70, 200 + rnd() * 120, 40, R); fire(240 + rnd() * 70, 300 + rnd() * 140, 40, R);
    sparks(x, y, R, 90, 700); shards(x, y, R, 36, 560); smoke(x, y, R, 14); embers(x, y, R, 40); stars(x, y, R, 14); coins(x, y, 20); bubbles(x, y, R, 10); papers(x, y, R, 12);
    for (let i = 0; i < 6; i++) bolt(x, y, x + Math.cos(i * 1.05 + .3) * 260, y + Math.sin(i * 1.05 + .3) * 260, R, .35 + i * .03, 1.8);
    const n = fmt(S.total).length; S.reel.spin = 1; S.reel.stopAt = Array.from({ length: n }, (_, i) => S.g + BEAT * .5 + i * BEAT / 2); S.reel.final = fmt(S.total);
    tone(55, .9, 'sine', .55, .5); noiseHit(.6, .3, 200); tone(note(15), .6, 'sawtooth', .06);
  }
  // ---- physics: rows fall with gravity and land with a squash, a puff of dust and a thud ----
  function land(r, v) {
    const s = clamp((v - 200) / 1600, 0, 1); r.sq = .18 + .3 * s; r.vy = -v * .12;
    for (let i = 0; i < 3 + 6 * s; i++) { const side = i % 2 ? 1 : -1; P({ k: 'smoke', x: 180 + side * (60 + rnd() * 110), y: r.y + 20, vx: side * (60 + rnd() * 120), vy: -10 - rnd() * 20, R: [[.4, .4, .45], [.5, .5, .55], [.6, .6, .65], [.7, .7, .75], [.8, .8, .85], [.9, .9, .95], [1, 1, 1]], life: .45, r0: 4 + rnd() * 5, drag: 4, g: 0 }); }
    S.shake = Math.max(S.shake, 1 + 3 * s); tone(70 + 40 * s, .09, 'sine', .12 + .15 * s, .6);
  }
  function stepRows(g) {
    let moving = false;
    for (const r of S.rows) {
      if (r.gone) { r.flash = Math.max(0, r.flash - g * 5); continue; }
      r.sq = Math.max(0, r.sq - g * 3.5);
      if (r.slam) { const m = r.slam; m.t += g; const e = clamp(m.t / m.d, 0, 1); r.y = lerp(m.y0, m.y1, e * e * e); r.stretch = e; moving = true; if (e >= 1) { r.slam = null; m.hit(); } continue; }
      if (r.ty === undefined) r.ty = r.y;
      if (r.y < r.ty - .5 || r.vy < 0) { r.vy += 3400 * g; r.y += r.vy * g; moving = true; if (r.y >= r.ty && r.vy > 0) { const v = r.vy; r.y = r.ty; if (v > 260) land(r, v); else r.vy = 0; } }
      else if (Math.abs(r.vy) < 1) { r.y = r.ty; r.vy = 0; }
      if (r.x) { r.x += r.vx * g; r.vx *= 1.06; if (Math.abs(r.x) > 500) { r.gone = true; r.flash = 0; } moving = true; }
    }
    return moving;
  }
  // ---- the director: swipe → fall → (merge slam → burst on the grid) → fall … ----
  function direct(g) {
    if (S.phase === 'intro') { S.wait -= g; if (S.wait <= 0) { const r = byId(S.swipeId); r.vx = 900; r.x = 1; S.phase = 'swiping'; S.wait = .18; for (let i = 0; i < 9; i++) P({ k: 'spark', x: 180, y: r.y + 18 + (rnd() - .5) * 26, vx: 900 + rnd() * 700, vy: (rnd() - .5) * 40, R: RAMP(r.app.key), life: .22, w: 1.5 + rnd() * 2, drag: 1, g: 0 }); tone(700, .12, 'sawtooth', .04, .3); } return; }
    if (S.phase === 'swiping') { S.wait -= g; if (S.wait <= 0) { byId(S.swipeId).gone = true; compact(); S.phase = 'falling'; } return; }
    if (S.phase === 'falling') { if (S.settled) { const e = S.ev[0]; if (!e) { S.phase = 'end'; S.endAt = S.g + (S.N >= 8 ? BEAT * 8 : BEAT * 3); return; } S.ev.shift(); const lo = byId(e.lower), up = byId(e.upper); S.phase = 'merging';
        // the upper row is thrown down onto its match (anticipation: it lifts a hair first)
        up.slam = { t: 0, d: .09, y0: up.y - 6, y1: lo.y - ROWH * .45, hit: () => { lo.sq = .35; lo.flash = .6; up.gone = true; up.flash = .8; lo.n = e.n; S.shake = Math.max(S.shake, 3); tone(320, .06, 'square', .05); wave(180, lo.y + 18, .25);
            // the burst waits for the next grid point: the chain lands on the beat
            const k = S.k + 1, last = S.ev.length === 0 && S.N >= 8; let at = S.g + (k % 4 === 0 ? .05 : .015) + rnd() * .02; if (last) at = S.g + BEAT * 1.4; S.burstAt = at; S.burstLast = last; S.pending = { e, lo }; S.phase = 'holding'; } }; }
      return; }
    if (S.phase === 'holding') { if (S.g >= S.burstAt) { const { e, lo } = S.pending; lo.gone = true; lo.flash = 1; burstPair(e, 90 + rnd() * 180, lo.y + 18); refill(2); S.phase = 'falling'; S.settled = false; } return; }
    if (S.phase === 'end' && S.g > S.endAt) go(S.wantN);
  }
  function step(dt) {
    S.real += dt;
    if (S.stop > 0) { S.stop -= dt; dt = 0; }
    const breath = S.phase === 'holding' && S.burstLast && !S.done;
    const speed = 1 + Math.min(S.k, 10) * .08, pocket = S.pocket > 0 ? .45 : 1; S.pocket = Math.max(0, (S.pocket || 0) - dt);
    S.ts += ((breath ? .3 : speed * pocket) - S.ts) * Math.min(1, dt * 14);
    if (breath && !S.riser) { S.riser = true; if (sfxOn()) { const o = AC.createOscillator(), a = AC.createGain(), t = AC.currentTime, d = Math.max(.2, (S.burstAt - S.g) / .35); o.type = 'sawtooth'; o.frequency.setValueAtTime(120, t); o.frequency.exponentialRampToValueAtTime(1200, t + d); a.gain.setValueAtTime(.001, t); a.gain.exponentialRampToValueAtTime(.08, t + d); o.connect(a).connect(AC.destination); o.start(t); o.stop(t + d); } }
    if (breath) { const lo = S.pending.lo; if (rnd() < .6) { const a = rnd() * 6.283, r = 150 + rnd() * 110; P({ k: 'suck', x: 180 + Math.cos(a) * r, y: lo.y + 18 + Math.sin(a) * r, tx: 180, ty: lo.y + 18, R: RAMP(lo.app.key), life: .45, drag: 0, g: 0 }); } S.glitchA = Math.max(S.glitchA, .15); lo.sq = .1 + .08 * Math.sin(S.real * 40); }
    if (S.burstLast && S.phase === 'falling' && !S.done) S.done = true;
    const g = dt * S.ts; S.g += g;
    S.beatPulse = Math.exp(-((S.g / BEAT) % 1) * 8) * (S.phase === 'end' ? .3 : 1);
    S.settled = !stepRows(g) && S.phase === 'falling';
    direct(g);
    for (const p of S.P) { p.t += g; if (p.t < 0) continue;
      if (p.k === 'coin') { const e = clamp(p.t / p.life, 0, 1), q = e * e; p.x = lerp(p.x0, 180, q); p.y = lerp(p.y0, 60, q) - Math.sin(e * Math.PI) * p.arcH; if (e >= 1 && !p.hit) { p.hit = 1; S.reel.spin = Math.min(1, S.reel.spin + .05); tone(1600 + rnd() * 400, .05, 'square', .02); } continue; }
      if (p.k === 'suck') { const e = inExpo(clamp(p.t / p.life, 0, 1)); p.cx = lerp(p.x, p.tx, e); p.cy = lerp(p.y, p.ty, e); continue; }
      p.vx *= Math.exp(-p.drag * g); p.vy = p.vy * Math.exp(-p.drag * g) + p.g * g; p.x += p.vx * g; p.y += p.vy * g; p.rot += p.vr * g; }
    S.P = S.P.filter(p => p.t < p.life);
    for (const b of S.bolts) { b.t += g; b.next -= dt; if (b.next <= 0) { b.next = .055; b.blank = rnd() < .18; b.path = [[b.x1, b.y1]]; b.br = []; boltPath(b.x1, b.y1, b.x2, b.y2, Math.hypot(b.x2 - b.x1, b.y2 - b.y1) * .32, 6, b.path, b.br); } }
    S.bolts = S.bolts.filter(b => b.t < b.life);
    S.waves.forEach(w => w.t += g * w.speed); S.waves = S.waves.filter(w => w.t < 1.4);
    S.fires.forEach(f => f.t += g); S.fires = S.fires.filter(f => f.t < 1.6);
    S.pops.forEach(p => p.t += g); S.pops = S.pops.filter(p => p.t < 1); S.pips.forEach(p => p.t += g);
    S.shownTotal += (S.total - S.shownTotal) * Math.min(1, g * 8);
    S.reel.spin = Math.max(0, S.reel.spin - dt * (S.reel.stopAt.length ? 0 : .8));
    if (S.reel.stopAt.length) { const idx = S.reel.stopAt.filter(t => S.g >= t).length - 1; if (idx > S.reel.stamped) { S.reel.stamped = idx; S.flash = Math.max(S.flash, .25); S.shake = Math.max(S.shake, 4); tone(note(10 + idx * 2), .14, 'square', .05); noiseHit(.05, .1, 3000); if (idx === S.reel.stopAt.length - 1) { S.stop = .08; S.shake = 9; tone(110, .5, 'sine', .4, .5); embers(180, 60, S.last, 30); } } }
    { const sp = (o, kk, d) => { o.v += (-kk * o.x - d * o.v) * dt; o.x += o.v * dt; }; sp(S.cam, 320, 14); sp(S.rot, 260, 12); }
    S.sig.forEach(q => q.t += g); S.sig = S.sig.filter(q => q.t < q.life); if (S.banner) { S.banner.t += g; if (S.banner.t > 1) S.banner = null; }
    S.shake = Math.max(0, S.shake - dt * 26); S.flash = Math.max(0, S.flash - dt * 3.6); S.glitchA = Math.max(0, S.glitchA - dt * 1.8); S.glitchD = Math.max(0, S.glitchD - dt * 2.2); S.ca = Math.max(0, S.ca - dt * 1.6); S.multKick = Math.max(0, S.multKick - dt * 4.5);
    S.multShow += (S.mult - S.multShow) * Math.min(1, g * 10);
    if (S.phase === 'end') S.heat = Math.max(0, S.heat - dt * .4);
  }
  const noise = t => Math.sin(t * 61) * .5 + Math.sin(t * 37 + 1) * .3 + Math.sin(t * 97 + 2) * .2;
  function gtext(t, x, y, size, top, bot, scale = 1, rot = 0, alpha = 1) {
    c.save(); c.translate(x, y); c.rotate(rot); c.scale(scale, scale); c.globalAlpha = alpha; c.font = `${size}px "Black Han Sans","Gothic A1",sans-serif`; c.textAlign = 'center'; c.lineJoin = 'round';
    c.lineWidth = size * .24; c.strokeStyle = '#140A06'; c.fillStyle = '#140A06'; c.strokeText(t, 0, size * .1); c.fillText(t, 0, size * .1);
    const gr = c.createLinearGradient(0, -size * .8, 0, 0); gr.addColorStop(0, top); gr.addColorStop(1, bot); c.strokeText(t, 0, 0); c.fillStyle = gr; c.fillText(t, 0, 0); c.restore();
  }
  // ===== our own pixel-art VFX engine =====
  // Everything below is drawn on a 120×214 grid and scaled ×3 with no smoothing.
  // Soft shapes (fireballs, smoke, flames, rings, bolts) write a heat value into a field; the field is cut into
  // palette bands with a 4×4 Bayer dither, gets a 1-px dark outline, and dissolves by dither (never by alpha).
  // Hard shapes (coins, paper, shards, bubbles, stars) are sprites drawn straight into the grid with outlines.
  const GP = 3, GW = W / GP | 0, GH = H / GP | 0;
  const gcv = document.createElement('canvas'); gcv.width = GW; gcv.height = GH; const gx = gcv.getContext('2d'), gimg = gx.createImageData(GW, GH), GD = gimg.data;
  const heat = new Float32Array(GW * GH), hpal = new Int16Array(GW * GH), spr = new Uint32Array(GW * GH);
  const BAYER = [0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5].map(v => (v + .5) / 16);
  const bay = (x, y) => BAYER[(y & 3) * 4 + (x & 3)];
  const ihash = (x, y, s) => { let h = (x * 374761393 + y * 668265263 + s * 2147483647) | 0; h = (h ^ (h >>> 13)) * 1274126177 | 0; return ((h ^ (h >>> 16)) >>> 0) / 4294967295; };
  const vnoise = (x, y, s) => { const xi = Math.floor(x), yi = Math.floor(y), fx = x - xi, fy = y - yi, u = fx * fx * (3 - 2 * fx), v = fy * fy * (3 - 2 * fy); return lerp(lerp(ihash(xi, yi, s), ihash(xi + 1, yi, s), u), lerp(ihash(xi, yi + 1, s), ihash(xi + 1, yi + 1, s), u), v); };
  // palettes: index → 7 RGB bytes (0 outline/shadow … 6 white-hot), built from the app hue; plus fixed smoke, gold, paper
  const PALS = []; const palId = new Map();
  const to8 = c3 => c3.map(v => Math.round(clamp(v, 0, 1) * 255));
  // pixel-art hue shifting: shadows lean toward violet, highlights lean toward warm yellow, so no ramp goes muddy
  const hueTo = (h, t, m) => { let d = ((t - h + 1.5) % 1) - .5; return (h + d * m + 1) % 1; };
  function pixRamp(R) { const [r, g, b] = R[3].map(v => clamp(v, 0, 1)), mx = Math.max(r, g, b), mn = Math.min(r, g, b); let h = 0; const d = mx - mn || 1e-6;
    h = mx === r ? ((g - b) / d) % 6 : mx === g ? (b - r) / d + 2 : (r - g) / d + 4; h = (h / 6 + 1) % 1;
    return [[hueTo(h, .74, .55), .75, .2], [hueTo(h, .74, .3), .85, .42], [hueTo(h, .74, .1), .9, .68], [h, .88, .95], [hueTo(h, .14, .25), .55, 1], [hueTo(h, .14, .5), .28, 1], [.14, .06, 1]].map(([hh, ss, vv]) => hsv(hh, ss, vv)); }
  function palOf(R, key) { if (palId.has(key)) return palId.get(key); const id = PALS.length; PALS.push(pixRamp(R).map(to8)); palId.set(key, id); return id; }
  const SMOKE = [[38, 30, 52], [70, 60, 86], [104, 94, 120], [140, 130, 156], [176, 168, 190], [210, 204, 222], [240, 238, 248]];
  const GOLD = [[74, 40, 0], [138, 82, 0], [200, 132, 10], [240, 180, 36], [255, 214, 90], [255, 240, 170], [255, 255, 240]];
  const palSmoke = (() => { const id = PALS.length; PALS.push(SMOKE); return id; })(), palGold = (() => { const id = PALS.length; PALS.push(GOLD); return id; })();
  const rgb32 = (r, g, b) => (255 << 24) | (b << 16) | (g << 8) | r;
  function paint(x, y, v, p) { x |= 0; y |= 0; if (x < 0 || y < 0 || x >= GW || y >= GH) return; const i = y * GW + x; if (v > heat[i]) { heat[i] = v; hpal[i] = p; } }
  function put(x, y, col) { x |= 0; y |= 0; if (x < 0 || y < 0 || x >= GW || y >= GH) return; spr[y * GW + x] = col; }
  const P8 = (p, i) => { const c = PALS[p][i]; return rgb32(c[0], c[1], c[2]); };
  // sprite helper: a filled shape (mask function) with a 1-px outline and a top-left highlight
  function blob(cx, cy, w, h, inside, fill, line, hi) {
    for (let y = -1; y <= h; y++) for (let x = -1; x <= w; x++) {
      const inn = inside(x, y); if (inn) { put(cx + x, cy + y, hi && inside(x - 1, y) === false && inside(x, y - 1) === false ? hi : (hi && !inside(x - 1, y - 1) && x < w / 2 && y < h / 2 ? hi : fill)); continue; }
      if (inside(x - 1, y) || inside(x + 1, y) || inside(x, y - 1) || inside(x, y + 1)) put(cx + x, cy + y, line);
    }
  }
  // ---- soft painters (heat fields) ----
  function fireball(f) {   // ragged noisy core that swells fast (outExpo), then cools and frays
    const t = f.t, life = 1.15, k = clamp(t / life, 0, 1), r = f.size * 1.5 / GP * (.35 + .9 * outExpo(clamp(t / .22, 0, 1))), cx = f.x / GP, cy = f.y / GP - t * 9, p = f.pal;
    const R0 = Math.ceil(r + 3);
    for (let y = -R0; y <= R0; y++) for (let x = -R0; x <= R0; x++) {
      const d = Math.hypot(x, y * 1.08) / r; if (d > 1.35) continue;
      const n = vnoise((cx + x) * .32, (cy + y) * .32 - t * 3, f.seed);
      let v = (1 - d) * 1.5 + (n - .5) * .9 - k * 1.25 + (t < .06 ? .8 : 0);
      if (v > 0) paint(cx + x, cy + y, v, p);
    }
  }
  function puff(p) {   // smoke/dust lump: soft body, dissolves by dither
    const k = clamp(p.t / p.life, 0, 1), r = (p.r0 * (1 + k * 1.6)) / GP, cx = p.x / GP, cy = p.y / GP, R0 = Math.ceil(r + 1);
    for (let y = -R0; y <= R0; y++) for (let x = -R0; x <= R0; x++) {
      const d = Math.hypot(x, y) / r; if (d > 1) continue; const gx_ = (cx + x) | 0, gy_ = (cy + y) | 0;
      const n = vnoise(gx_ * .35, gy_ * .35, p.seed || (p.seed = rnd() * 1e4 | 0)); if (n < k * 1.15 - .1 + d * .35) continue;   // eaten away by noise
      const lit = (-x - y) / (r * 1.4), shade = .2 + (1 - d) * .38 + lit * .28 - k * .12;
      paint(gx_, gy_, shade, p.palS);
    }
  }
  function ringPix(o) {   // broken pixel ring, thick at birth, thinning; gaps from noise
    const k = clamp(o.t / o.life, 0, 1), r = (8 + o.r1 * outExpo(k)) / GP, th = Math.max(1, Math.round(4 * (1 - k))), n = Math.ceil(r * 6.3);
    for (let i = 0; i < n; i++) { const a = i / n * 6.283; if (ihash(i >> 1, 7, o.seed) < k * .7) continue; for (let w = 0; w < th; w++) paint(o.x / GP + Math.cos(a) * (r + w), o.y / GP + Math.sin(a) * (r + w), 1.15 - k * .9, o.pal); }
  }
  function line(x0, y0, x1, y1, v, p, glow) {
    x0 = x0 / GP | 0; y0 = y0 / GP | 0; x1 = x1 / GP | 0; y1 = y1 / GP | 0; const dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1; let e = dx + dy;
    for (let g = 0; g < 400; g++) { paint(x0, y0, v, p); if (glow) { paint(x0 + 1, y0, v * .55, p); paint(x0 - 1, y0, v * .55, p); paint(x0, y0 + 1, v * .55, p); paint(x0, y0 - 1, v * .55, p); } if (x0 === x1 && y0 === y1) break; const e2 = 2 * e; if (e2 >= dy) { e += dy; x0 += sx; } if (e2 <= dx) { e += dx; y0 += sy; } }
  }
  function flamePillar(q) {   // classic pixel fire: tapering column, flicker noise, banded, dithered top
    const k = clamp(q.t / q.life, 0, 1), hgt = outExpo(clamp(q.t / .2, 0, 1)) * (90 + q.k * 4) * (1 - k * .35), w0 = (11 + q.k * .4) * (1 - k * .5), bx = q.x / GP, by = q.y / GP;
    for (let y = 0; y < hgt; y++) { const u = y / hgt, w = w0 * Math.pow(1 - u, .7) + 1; for (let x = -w - 2; x <= w + 2; x++) {
      const n = vnoise((bx + x) * .45, (by - y) * .25 + q.t * 9, q.seed), v = (1 - Math.abs(x) / w) * 1.2 * (1 - u * .85) + (n - .5) * .9 + .15 - k * .6;
      if (v > 0) paint(bx + x, by - y, v, q.pal); } }
  }
  function sparkPix(p) {   // a hot pixel with a short trail that cools down the ramp
    const k = clamp(p.t / p.life, 0, 1), sp = Math.hypot(p.vx, p.vy) || 1, len = Math.min(5, 1 + sp / 180);
    for (let i = 0; i < len; i++) paint((p.x - p.vx / sp * i * GP) / GP, (p.y - p.vy / sp * i * GP) / GP, (1.25 - k) * (1 - i / (len + 1)), p.pal);
  }
  // ---- sprites ----
  const coinFrames = [7, 5, 3, 1, 3, 5];
  function coinPix(p) { const w = coinFrames[(p.t * 18 + p.spin * 3 | 0) % 6], cx = p.x / GP - w / 2 | 0, cy = p.y / GP - 3 | 0;
    blob(cx, cy, w, 7, (x, y) => x >= 0 && x < w && y >= 0 && y < 7 && !((x === 0 || x === w - 1) && (y === 0 || y === 6) && w > 2), P8(palGold, 3), P8(palGold, 0), P8(palGold, 5)); if (w >= 5) { put(cx + (w >> 1), cy + 2, P8(palGold, 6)); put(cx + (w >> 1), cy + 3, P8(palGold, 6)); } }
  function paperPix(p) { const ph = Math.cos(p.t * 9 + p.flip), w = Math.max(1, Math.round(Math.abs(ph) * 5)), cx = p.x / GP - w / 2 | 0, cy = p.y / GP - 3 | 0, k = p.t / p.life;
    if (bay(cx, cy) < k - .2) return; blob(cx, cy, w, 6, (x, y) => x >= 0 && x < w && y >= 0 && y < 6, ph > 0 ? rgb32(248, 248, 252) : rgb32(214, 218, 232), rgb32(40, 44, 64)); if (w >= 4) { put(cx + 1, cy + 2, P8(p.pal, 3)); put(cx + 2, cy + 2, P8(p.pal, 3)); put(cx + 1, cy + 4, P8(p.pal, 3)); } }
  function shardPix(p) { const k = p.t / p.life, z = Math.max(2, p.z / GP | 0), cx = p.x / GP | 0, cy = p.y / GP | 0, c = Math.cos(p.rot), s = Math.sin(p.rot); if (bay(cx, cy) < k * k) return;
    const tri = (x, y) => { const u = (x - z / 2) * c + (y - z / 2) * s, v = -(x - z / 2) * s + (y - z / 2) * c; return v > -z * .45 && v < u * .9 + z * .3 && v < -u * .9 + z * .3 && Math.abs(u) <= z; };
    blob(cx - z / 2 | 0, cy - z / 2 | 0, z, z, (x, y) => x >= 0 && y >= 0 && x < z && y < z && tri(x, y), P8(p.pal, k < .2 ? 6 : 4), P8(p.pal, 1), P8(p.pal, 6)); }
  function starPix(p) { const k = clamp(p.t / p.life, 0, 1), s = Math.sin(k * Math.PI), cx = p.x / GP | 0, cy = p.y / GP | 0, n = s > .6 ? 2 : 1; put(cx, cy, rgb32(255, 255, 255)); for (let i = 1; i <= n; i++) { [[i, 0], [-i, 0], [0, i], [0, -i]].forEach(([a, b]) => put(cx + a, cy + b, P8(p.pal, i === n ? 4 : 5))); } }
  function pixPix(p) { const k = p.t / p.life, z = Math.max(1, p.z / GP | 0), cx = p.x / GP | 0, cy = p.y / GP | 0; if (bay(cx, cy) < k) return; for (let y = 0; y < z; y++) for (let x = 0; x < z; x++) put(cx + x, cy + y, P8(p.pal, 6 - Math.round(k * 4))); }
  function bubbleSig(q) {   // a pixel speech bubble inflates in steps, wobbles, then bursts into plus-stars
    const k = q.t / q.life, grow = k < .45 ? Math.round(outBack(k / .45) * 4) / 4 : 1, w = Math.round((16 + q.k * .6) * grow), h = Math.round(w * .62), cx = q.x / GP - w / 2 | 0, cy = q.y / GP - 14 - h | 0;
    if (k < .62) { const inside = (x, y) => { if (x < 0 || y < 0 || x >= w || y >= h) return (y >= h && y < h + 3 && x >= 3 && x < 3 + (h + 3 - y)); const r = 3; const dx = x < r ? r - x : x >= w - r ? x - (w - r - 1) : 0, dy = y < r ? r - y : y >= h - r ? y - (h - r - 1) : 0; return dx * dx + dy * dy <= r * r; };
      blob(cx, cy, w, h + 3, inside, P8(q.pal, 4), P8(q.pal, 0), P8(q.pal, 5)); for (let i = -1; i <= 1; i++) { put(cx + (w >> 1) + i * 4, cy + (h >> 1), P8(q.pal, 1)); put(cx + (w >> 1) + i * 4 + 1, cy + (h >> 1), P8(q.pal, 1)); } }
    else if (!q.popped) { q.popped = true; for (let i = 0; i < 12; i++) { const a = i / 12 * 6.283; P({ k: 'star', x: q.x + Math.cos(a) * 10, y: q.y - 40 + Math.sin(a) * 10, vx: Math.cos(a) * 160, vy: Math.sin(a) * 160, R: q.R, pal: q.pal, life: .45, drag: 3, g: 120 }); } }
  }
  function vhsSig(q) {   // a torn tracking band across the full width: offset pixel rows in app colours
    const k = q.t / q.life, by = q.y / GP - 18 + k * 50 | 0;
    for (let r = 0; r < 7; r++) { const off = Math.round(Math.sin(q.t * 60 + r * 2) * 4), y = by + r; for (let x = 0; x < GW; x++) { if (bay(x, y) < k) continue; if (ihash(x >> 2, y, q.seed | 0) > .55) put(x + off, y, P8(q.pal, r % 2 ? 5 : 3)); } }
  }
  function scanSig(q) {   // a scanning pixel bar sweeps down the screen behind the paper storm
    const k = q.t / q.life, y = 140 / GP + (GH - 140 / GP) * outQuart(k) | 0; for (let x = 0; x < GW; x++) { if (bay(x, y) < k * .8) continue; put(x, y, P8(q.pal, 6)); if ((x & 1) === 0) put(x, y + 1, P8(q.pal, 4)); }
  }
  function bubblePix(p) { const k = p.t / p.life, r = Math.max(2, p.z / GP * (k < .85 ? outBack(clamp(k / .2, 0, 1)) : 1 + (k - .85) * 3) | 0), cx = p.x / GP | 0, cy = p.y / GP | 0;
    if (k > .9) { [[r, 0], [-r, 0], [0, r], [0, -r]].forEach(([a, b]) => put(cx + a, cy + b, P8(p.pal, 5))); return; }
    blob(cx - r, cy - r, 2 * r + 1, 2 * r + 1, (x, y) => { const dx = x - r, dy = y - r; return x >= 0 && y >= 0 && x <= 2 * r && y <= 2 * r && dx * dx + dy * dy <= r * r + r; }, P8(p.pal, 4), P8(p.pal, 0), P8(p.pal, 6)); }
  // ---- compose: fields → banded, dithered, outlined pixels; sprites on top ----
  function pixDraw() {
    heat.fill(0); spr.fill(0);
    S.fires.forEach(f => { if (f.pal === undefined) f.pal = palOf(f.R, f.R[3].join()); fireball(f); });
    S.waves.forEach(w => { if (!w.pal) { w.pal = S.last ? palOf(S.last, 'w' + w.x) : palSmoke; w.seed = rnd() * 1e5 | 0; w.r1 = 60 + w.amp * 120; w.life = 1.4; } if (w.t < .6) ringPix({ x: w.x, y: w.y, t: w.t, life: .6, r1: w.r1, pal: w.pal, seed: w.seed }); });
    S.sig.forEach(q => { if (!q.pal) q.pal = palOf(q.R, q.R[3].join()); if (q.cat === 'Daily') flamePillar(q); else if (q.cat === 'Money') ringPix({ x: q.x, y: q.y, t: q.t, life: q.life, r1: 120 + q.k * 8, pal: palGold, seed: q.seed | 0 }); else if (q.cat === 'Work') ringPix({ x: q.x, y: q.y, t: q.t, life: q.life, r1: 90 + q.k * 6, pal: q.pal, seed: (q.seed | 0) + 1 }); });
    for (const p of S.P) { if (p.t < 0) continue; if (!p.pal && p.R) p.pal = palOf(p.R, p.R[3].join()); if (p.k === 'smoke') { if (p.palS === undefined) p.palS = p.dust ? palSmoke : palSmoke; puff(p); } else if (p.k === 'spark' || p.k === 'ember' || p.k === 'suck') sparkPix(p.k === 'suck' ? { x: p.cx, y: p.cy, vx: p.tx - p.cx, vy: p.ty - p.cy, t: p.t, life: p.life, pal: p.pal } : p); }
    for (const b of S.bolts) { if (!b.path || b.blank) continue; const pal = palOf(b.R, b.R[3].join()), v = 1.3 * (1 - b.t / b.life * .6); for (let i = 1; i < b.path.length; i++) line(b.path[i - 1][0], b.path[i - 1][1], b.path[i][0], b.path[i][1], v, pal, true); b.br.forEach(br => { for (let i = 1; i < br.length; i++) line(br[i - 1][0], br[i - 1][1], br[i][0], br[i][1], v * .8, pal, false); }); }
    // sprites
    S.sig.forEach(q => { if (!q.pal) q.pal = palOf(q.R, q.R[3].join()); if (q.cat === 'Social') bubbleSig(q); else if (q.cat === 'Media') vhsSig(q); else if (q.cat === 'Work') scanSig(q); });
    for (const p of S.P) { if (p.t < 0) continue; if (p.k === 'coin') coinPix(p); else if (p.k === 'paper') paperPix(p); else if (p.k === 'shard') shardPix(p); else if (p.k === 'star') starPix(p); else if (p.k === 'pix') pixPix(p); else if (p.k === 'bubble') bubblePix(p); }
    // band + dither + outline
    const BANDS = [.12, .3, .5, .72, .95, 1.15];   // heat → ramp 1..6
    for (let y = 0; y < GH; y++) for (let x = 0; x < GW; x++) {
      const i = y * GW + x, o = i * 4; let col = spr[i];
      if (!col) { const v = heat[i]; if (v > 0) { const d = v + (bay(x, y) - .5) * .16; let b = 0; while (b < 6 && d > BANDS[b]) b++; if (b > 0) col = P8(hpal[i], b); }
        if (!col) { // outline: an empty pixel touching heat
          let nb = -1; if (x > 0 && heat[i - 1] > BANDS[0]) nb = hpal[i - 1]; else if (x < GW - 1 && heat[i + 1] > BANDS[0]) nb = hpal[i + 1]; else if (y > 0 && heat[i - GW] > BANDS[0]) nb = hpal[i - GW]; else if (y < GH - 1 && heat[i + GW] > BANDS[0]) nb = hpal[i + GW];
          if (nb >= 0) col = P8(nb, 0); } }
      if (col) { GD[o] = col & 255; GD[o + 1] = (col >>> 8) & 255; GD[o + 2] = (col >>> 16) & 255; GD[o + 3] = 255; } else GD[o + 3] = 0;
    }
    gx.putImageData(gimg, 0, 0);
    c.imageSmoothingEnabled = false; c.drawImage(gcv, 0, 0, GW * GP, GH * GP); c.imageSmoothingEnabled = true;
  }

  function scene() {
    c.setTransform(SS, 0, 0, SS, 0, 0);
    const bg = c.createLinearGradient(0, 0, 0, H); bg.addColorStop(0, '#1A1330'); bg.addColorStop(1, '#0B0813'); c.fillStyle = bg; c.fillRect(0, 0, W, H);
    c.strokeStyle = `rgba(140,120,255,${.05 + S.beatPulse * .05})`; c.lineWidth = 1; for (let x = 0; x <= W; x += 24) { c.beginPath(); c.moveTo(x, 150); c.lineTo(x, H); c.stroke(); } for (let y = 150; y <= H; y += 24) { c.beginPath(); c.moveTo(0, y); c.lineTo(W, y); c.stroke(); }
    const sx = S.shake * noise(S.real), sy = S.shake * noise(S.real + 9), z = S.zoom + S.beatPulse * .012 + S.cam.x;
    c.save(); c.translate(W / 2 + sx, H / 2 + sy); c.rotate(S.rot.x); c.scale(z, z); c.translate(-W / 2, -H / 2);
    // notification rows: icon, name, category tag, stack count; squash on landing, stretch while slammed
    for (const r of S.rows) { if (r.gone && r.flash <= 0) continue; if (r.y < -60) continue;
      const sq = r.sq, st = r.slam ? r.stretch || 0 : 0; c.save(); c.globalAlpha = r.gone ? r.flash : 1; c.translate(180 + (r.x || 0), r.y + 18); c.scale(1 + sq * .06 - st * .04, 1 - sq * .3 + st * .18);
      c.fillStyle = r.flash > .3 ? '#FFFFFF' : '#F3F4FA'; c.beginPath(); c.roundRect(-162, -19, 324, 38, 11); c.fill();
      c.fillStyle = css(RAMP(r.app.key)[3], .9); c.fillRect(-162, -19, 4, 38);
      const im = ICON[r.app.id]; if (im && im.complete) c.drawImage(im, -151, -14, 28, 28); else { c.fillStyle = r.app.key; c.beginPath(); c.roundRect(-151, -14, 28, 28, 7); c.fill(); }
      c.fillStyle = '#161A26'; c.font = '800 12.5px "Gothic A1",sans-serif'; c.textAlign = 'left'; c.fillText(r.app.name, -115, 1);
      c.fillStyle = '#6B7286'; c.font = '700 10px "Gothic A1",sans-serif'; c.fillText(CAT[r.app.cat] + ' · T' + r.app.tier, -115, 13);
      if (r.n > 1) { c.fillStyle = '#1A1E2C'; c.font = '900 13px "Black Han Sans",sans-serif'; c.textAlign = 'right'; c.fillText('×' + r.n, 150, 5); }
      c.restore(); }
    pixDraw();
    S.pops.forEach(p => { const e = p.t, s = e < .06 ? outBack(e / .06) * 1.35 : 1.35 - .35 * clamp((e - .06) / .1, 0, 1); gtext(p.text, p.x, p.y - 36 * outExpo(e), p.size, '#FFFFFF', css(p.R[4]), s, p.rot, e > .7 ? 1 - (e - .7) / .3 : 1); });
    S.sig.forEach(q => { if (q.cat === 'Money') drawSig(q); });
    c.restore();
    if (S.banner) { const b = S.banner, e = b.t, s = e < .12 ? outBack(e / .12) * 1.5 : 1.5 - .5 * clamp((e - .12) / .15, 0, 1); gtext(b.k + ' 연쇄!', 180 + Math.sin(e * 30) * 3 * (1 - e), 165, 30 + Math.min(b.k, 14) * 2, '#FFFFFF', css(b.R[4]), s, -.06, e > .75 ? 1 - (e - .75) / .25 : 1); }
    hud();
  }

  // ---- category signatures, drawn big ----
  function drawSig(q) {
    const f = q.t / q.life, R = q.R; c.save();
    if (q.cat === 'Social') {   // a speech bubble inflates, wobbles, then pops into hearts and dots
      const grow = f < .45 ? outBack(f / .45) : 1, popf = clamp((f - .45) / .2, 0, 1), s = (70 + q.k * 4) * grow * (1 + .08 * Math.sin(q.t * 40) * (1 - popf));
      if (popf < 1) { c.globalAlpha = 1 - popf; c.translate(q.x, q.y - 30); c.scale(1 + popf * .6, 1 + popf * .6); c.fillStyle = '#140A06'; c.beginPath(); c.roundRect(-s / 2 - 4, -s * .36 - 4, s + 8, s * .72 + 8, s * .3); c.fill(); c.fillStyle = css(R[4]); c.beginPath(); c.roundRect(-s / 2, -s * .36, s, s * .72, s * .28); c.fill(); c.beginPath(); c.moveTo(-s * .15, s * .32); c.lineTo(-s * .32, s * .62); c.lineTo(s * .05, s * .34); c.fill(); c.fillStyle = '#140A06'; for (let i = -1; i <= 1; i++) { c.beginPath(); c.arc(i * s * .22, 0, s * .07, 0, 6.283); c.fill(); } }
      else { c.globalCompositeOperation = 'lighter'; for (let i = 0; i < 14; i++) { const a = i / 14 * 6.283, d = 40 + (f - .65) * 260; c.fillStyle = css(R[i % 2 ? 5 : 4], 1 - f); c.beginPath(); c.arc(q.x + Math.cos(a) * d, q.y - 30 + Math.sin(a) * d, 4 + (i % 3) * 2, 0, 6.283); c.fill(); } }
    } else if (q.cat === 'Work') {   // a square stamp slams down (overshoot), a square shock ring, a scan bar sweeps the screen
      const e = f < .12 ? 1 - outBack(f / .12) * 1 : 0, sc = 2.4 - 1.4 * outBack(clamp(f / .12, 0, 1)), a = f < .7 ? 1 : 1 - (f - .7) / .3;
      c.globalAlpha = a; c.translate(q.x, q.y); c.rotate(-.12); c.scale(sc, sc); c.strokeStyle = css(R[3]); c.lineWidth = 5; c.strokeRect(-46, -20, 92, 40); c.font = '900 22px "Black Han Sans",sans-serif'; c.fillStyle = css(R[3]); c.textAlign = 'center'; c.fillText('완료!', 0, 8); c.setTransform(SS, 0, 0, SS, 0, 0);
      const rr = 20 + outExpo(f) * 220; c.globalAlpha = (1 - f) * .8; c.strokeStyle = css(R[5]); c.lineWidth = 3 * (1 - f) + .5; c.strokeRect(q.x - rr, q.y - rr * .6, rr * 2, rr * 1.2);
      const by = lerp(140, H, outQuart(f)); c.globalCompositeOperation = 'lighter'; c.fillStyle = css(R[4], .35 * (1 - f)); c.fillRect(0, by, W, 10); c.fillStyle = css(R[6], .5 * (1 - f)); c.fillRect(0, by + 4, W, 2);
    } else if (q.cat === 'Daily') {   // a flame pillar shoots up from the hit and tapers
      c.globalCompositeOperation = 'lighter'; const hgt = outExpo(clamp(f / .25, 0, 1)) * (260 + q.k * 12), w = 34 * (1 - f * .7);
      for (let i = 0; i < 18; i++) { const u = i / 18, yy = q.y - hgt * u, ww = w * (1 - u) * (1 + .3 * Math.sin(q.t * 30 + i)); c.fillStyle = css(R[u < .3 ? 6 : u < .6 ? 5 : 4], (1 - f) * (1 - u) * .7); c.beginPath(); c.ellipse(q.x + Math.sin(q.t * 18 + i * .7) * 6 * u, yy, ww, 14, 0, 0, 6.283); c.fill(); }
    } else if (q.cat === 'Media') {   // VHS tear: a tracking band and a torn colour bar across the whole width
      const by = q.y - 60 + f * 160; c.globalCompositeOperation = 'lighter';
      for (let i = 0; i < 5; i++) { const yy = by + i * 9 + Math.sin(q.t * 70 + i) * 4; c.fillStyle = css([1, 0, .3], .22 * (1 - f)); c.fillRect(-10 + Math.sin(q.t * 50 + i) * 14, yy, W + 20, 3); c.fillStyle = css([0, .9, 1], .22 * (1 - f)); c.fillRect(10 - Math.sin(q.t * 50 + i) * 14, yy + 2, W + 20, 3); }
      c.globalCompositeOperation = 'source-over'; c.fillStyle = `rgba(255,255,255,${.5 * (1 - f)})`; for (let i = 0; i < 24; i++) { const xx = (i * 53 + q.seed) % W, yy = by + ((i * 29 + q.seed) % 40); c.fillRect(xx, yy, 6 + (i % 4) * 6, 2); }
    } else if (q.cat === 'Money') {   // a gold ring bursts out with ¥ $ ₩ glyph coins spraying in a fountain
      c.globalCompositeOperation = 'source-over'; for (let i = 0; i < 10; i++) { const a = -Math.PI / 2 + (i / 9 - .5) * 1.8, v = 300 + (i % 3) * 60, tt = q.t, xx = q.x + Math.cos(a) * v * tt * .9, yy = q.y + Math.sin(a) * v * tt + 900 * tt * tt * .5; if (f > .95) continue; gtext('₩$¥'[i % 3], xx, yy, 16 + (i % 3) * 4, '#FFF6C8', '#E8A400', 1, tt * 8 + i); }
    }
    c.restore();
  }
  // ---- HUD: a slot window (CloverPit) — reels spin while the chain builds and stop one by one on the beat ----
  function hud() {
    const x0 = 40, y0 = 22, w = 280, h = 74;
    c.fillStyle = '#140A06'; c.beginPath(); c.roundRect(x0 - 6, y0 - 6, w + 12, h + 16, 18); c.fill();
    const bez = c.createLinearGradient(0, y0 - 4, 0, y0 + h + 6); bez.addColorStop(0, '#FFE27A'); bez.addColorStop(.5, '#E8A400'); bez.addColorStop(1, '#8A5200'); c.fillStyle = bez; c.beginPath(); c.roundRect(x0 - 4, y0 - 4, w + 8, h + 8, 16); c.fill();
    c.fillStyle = '#0B0812'; c.beginPath(); c.roundRect(x0 + 4, y0 + 4, w - 8, h - 8, 10); c.fill();
    const text = S.reel.final && S.reel.stamped >= 0 ? S.reel.final : fmt(S.shownTotal), n = Math.max(text.length, 4), cw = (w - 20) / n;
    c.save(); c.beginPath(); c.roundRect(x0 + 6, y0 + 6, w - 12, h - 12, 9); c.clip();
    for (let i = 0; i < n; i++) {
      const ch = text[i] || ' ', cx = x0 + 10 + cw * (i + .5), stopped = S.reel.stopAt.length ? i <= S.reel.stamped : false, spinning = !stopped && (S.reel.spin > .05 || (S.reel.stopAt.length && !stopped));
      c.fillStyle = i % 2 ? '#15101F' : '#1B1428'; c.fillRect(cx - cw / 2, y0 + 6, cw, h - 12);
      if (spinning) { const off = (S.real * (18 + 30 * S.reel.spin) * cw + i * 13) % 46; for (let j = -1; j < 3; j++) { c.globalAlpha = .55; gtext(String((Math.floor(S.real * 30) + i + j) % 10), cx, y0 + 50 + (j * 46 - off), 34, '#FFFFFF', '#FFD66B', 1, 0, .5); } c.globalAlpha = 1; }
      else { const age = S.reel.stopAt.length ? S.g - S.reel.stopAt[i] : 1, bounce = age < .2 ? Math.sin(age / .2 * Math.PI) * -6 : 0; gtext(ch, cx, y0 + 50 + bounce, 34, '#FFFFFF', '#FFD66B', age < .08 ? 1.25 : 1); }
    }
    const gl_ = c.createLinearGradient(0, y0, 0, y0 + h); gl_.addColorStop(0, 'rgba(0,0,0,.7)'); gl_.addColorStop(.25, 'rgba(0,0,0,0)'); gl_.addColorStop(.75, 'rgba(0,0,0,0)'); gl_.addColorStop(1, 'rgba(0,0,0,.7)'); c.fillStyle = gl_; c.fillRect(x0, y0, w, h);
    c.restore();
    // chain pips under the slot (each the burst app's colour), and the multiplier stamp that grows
    const pn = S.pips.length; S.pips.forEach((p, i) => { const px = 180 + (i - (pn - 1) / 2) * Math.min(16, 260 / Math.max(1, pn)), py = 116, e = outBack(clamp(p.t / .2, 0, 1)), glow = S.done ? .5 + .5 * Math.sin(S.real * 12 + i) : 0; c.fillStyle = '#140A06'; c.beginPath(); c.arc(px, py + 1.5, 6 * e, 0, 6.283); c.fill(); c.fillStyle = css(p.R[glow > .5 ? 5 : 3]); c.beginPath(); c.arc(px, py, 6 * e, 0, 6.283); c.fill(); });
    if (S.mult > 0) { const k = S.multKick, size = 26 + Math.min(40, Math.sqrt(S.multShow) * 5); gtext('×' + Math.round(S.multShow), 318, 128 + size * .3, size, '#FFFFFF', css(S.last ? S.last[4] : [1, .5, .3]), 1 + k * .35, -.18 + k * .1); }
  }
  // ---- WebGL post pass ----
  let prog, tex, U = {};
  if (gl) {
    const vs = `#version 300 es
in vec2 p; out vec2 uv; void main(){ uv = p * .5 + .5; uv.y = 1. - uv.y; gl_Position = vec4(p, 0, 1); }`;
    const fs = `#version 300 es
precision highp float; in vec2 uv; out vec4 o;
uniform sampler2D T; uniform vec2 res; uniform float time, gA, gD, ca, flash, heat; uniform vec3 flashCol, heatCol;
uniform vec4 waves[8]; uniform int nWaves; uniform vec4 fires[6]; uniform vec3 fireCol[6]; uniform int nFires;
// integer hash (no sin hash) and value-noise fBm for the fireballs
uint hsh(uint x){ x ^= x >> 16; x *= 0x7feb352du; x ^= x >> 15; x *= 0x846ca68bu; x ^= x >> 16; return x; }
float h21(vec2 p){ uvec2 q = uvec2(ivec2(floor(p)) + 32768); return float(hsh(q.x * 1973u + hsh(q.y))) / 4294967295.; }
float vn(vec2 p){ vec2 i = floor(p), f = fract(p); f = f * f * (3. - 2. * f); return mix(mix(h21(i), h21(i + vec2(1, 0)), f.x), mix(h21(i + vec2(0, 1)), h21(i + vec2(1, 1)), f.x), f.y); }
float fbm(vec2 p){ float a = .5, s = 0.; for (int i = 0; i < 5; i++){ s += a * vn(p); p = p * 2.03 + 7.1; a *= .5; } return s; }
vec3 aces(vec3 x){ return clamp((x * (2.51 * x + .03)) / (x * (2.43 * x + .59) + .14), 0., 1.); }
void main(){
  vec2 q = uv, asp = vec2(res.x / res.y, 1.);
  // shockwaves: refract a thin ring, aspect corrected so it stays round
  for (int i = 0; i < 8; i++){ if (i >= nWaves) break; vec4 w = waves[i]; vec2 d = (q - w.xy) * asp; float r = length(d), R = w.z * .75, band = .045 + w.z * .02;
    float x = (r - R) / band; if (abs(x) < 1.){ float k = (1. - x * x) * sin(x * 3.14159) * w.w * (1. - clamp(w.z / 1.05, 0., 1.)); q -= normalize(d + 1e-5) / asp * k * .035; } }
  // analog glitch: scanline jitter, vertical jump, horizontal shake (skipped at 0)
  if (gA > .001){ float line = floor(q.y * res.y / 3.); float j = (h21(vec2(line, floor(time * 60.))) - .5) * step(.6, h21(vec2(line * .37, floor(time * 24.)))); q.x += j * .06 * gA; q.y = fract(q.y + gA * .02 * step(.92, h21(vec2(floor(time * 15.), 3.)))); q.x += sin(time * 90.) * .004 * gA; }
  // digital glitch: block displacement
  if (gD > .001){ vec2 blk = floor(q * vec2(9., 22.)); float on = step(1. - gD * .45, h21(blk + floor(time * 12.))); q += (vec2(h21(blk + 1.7), h21(blk + 9.3)) - .5) * .08 * on; }
  // radial chromatic aberration
  vec2 dir = (q - .5); float a = ca * .012 + gA * .004;
  vec3 col = vec3(texture(T, q + dir * a).r, texture(T, q).g, texture(T, q - dir * a).b);
  // glow: cheap bright pass from 12 taps around the pixel
  vec3 glow = vec3(0); for (int i = 0; i < 12; i++){ float an = float(i) * .5236; vec2 o2 = vec2(cos(an), sin(an)) / asp * (.012 + .01 * float(i % 3)); vec3 s = texture(T, q + o2).rgb; glow += max(s - vec3(.9), 0.) * step(.25, max(s.r, max(s.g, s.b)) - min(s.r, min(s.g, s.b))); } col += glow * .5;
  // fireballs: fBm-shaped, hot core to app colour to dark, rising and cooling
  for (int i = 0; i < 6; i++){ if (i >= nFires) break; vec4 f = fires[i]; float t = f.z; vec2 d = (uv - f.xy) * asp; d.y += t * .03; float r = length(d) / (f.w * (.3 + .7 * (1. - exp(-t * 9.))));
    float n = fbm(d * 9. / max(f.w, .02) + vec2(0, -t * 3.) + float(i) * 13.); float body = smoothstep(.95, .45, r + (n - .5) * .8); float life = exp(-t * 3.4);
    vec3 hot = mix(fireCol[i] * 1.8, vec3(2.2, 2.0, 1.7), smoothstep(.55, .0, r) * exp(-t * 8.)); col += hot * body * life * 1.3; col *= 1. - body * (1. - life) * life * .5; }
  // heat vignette in the last app's colour, and the impact flash
  float v = smoothstep(.35, .95, length((uv - .5) * asp)); col += heatCol * v * heat * .55;
  col = mix(col, flashCol * 1.2, flash * .55);
  o = vec4(aces(col * 1.05), 1.);
}`;
    const sh = (t, s) => { const x = gl.createShader(t); gl.shaderSource(x, s); gl.compileShader(x); if (!gl.getShaderParameter(x, gl.COMPILE_STATUS)) console.error(gl.getShaderInfoLog(x)); return x; };
    prog = gl.createProgram(); gl.attachShader(prog, sh(gl.VERTEX_SHADER, vs)); gl.attachShader(prog, sh(gl.FRAGMENT_SHADER, fs)); gl.linkProgram(prog); gl.useProgram(prog);
    const bufv = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, bufv); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
    const loc = gl.getAttribLocation(prog, 'p'); gl.enableVertexAttribArray(loc); gl.vertexAttribPointer(loc, 2, gl.FLOAT, false, 0, 0);
    tex = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, tex); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    ['T', 'res', 'time', 'gA', 'gD', 'ca', 'flash', 'heat', 'flashCol', 'heatCol', 'nWaves', 'nFires'].forEach(n => U[n] = gl.getUniformLocation(prog, n));
    U.waves = gl.getUniformLocation(prog, 'waves'); U.fires = gl.getUniformLocation(prog, 'fires'); U.fireCol = gl.getUniformLocation(prog, 'fireCol');
  }
  function post() {
    if (!gl) { const x = host.getContext('2d'); x.drawImage(scn, 0, 0, host.width, host.height); return; }
    gl.viewport(0, 0, host.width, host.height);
    gl.bindTexture(gl.TEXTURE_2D, tex); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, scn);
    gl.uniform1i(U.T, 0); gl.uniform2f(U.res, W, H); gl.uniform1f(U.time, S.real);
    gl.uniform1f(U.gA, RM ? 0 : S.glitchA); gl.uniform1f(U.gD, RM ? 0 : S.glitchD); gl.uniform1f(U.ca, RM ? 0 : S.ca); gl.uniform1f(U.flash, S.flash); gl.uniform1f(U.heat, S.heat * (.75 + .25 * S.beatPulse));
    gl.uniform3fv(U.flashCol, S.flashCol.map(v => Math.min(1.4, v))); gl.uniform3fv(U.heatCol, S.heatCol.map(v => Math.min(1, v)));
    const wv = new Float32Array(32); S.waves.forEach((w, i) => { wv.set([w.x / W, w.y / H, w.t, w.amp], i * 4); }); gl.uniform4fv(U.waves, wv); gl.uniform1i(U.nWaves, RM ? 0 : S.waves.length);
    const fv = new Float32Array(24), fc = new Float32Array(18); S.fires.forEach((f, i) => { fv.set([f.x / W, f.y / H, f.t, f.size / W], i * 4); fc.set(f.col.map(v => Math.min(1.2, v)), i * 3); }); gl.uniform4fv(U.fires, fv); gl.uniform3fv(U.fireCol, fc); gl.uniform1i(U.nFires, 0);
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
  }
  let last = performance.now();
  const loop = now => { const dt = clamp((now - last) / 1000, 0, .05); last = now; if (S) { step(dt); scene(); post(); } requestAnimationFrame(loop); };
  const go = n => { plan(n); S.wantN = n; };
  document.querySelectorAll('[data-chain]').forEach(x => x.onclick = () => go(+x.dataset.chain));
  const sb = document.getElementById('burstSound'); if (sb) sb.onclick = () => { try { AC = AC || new (window.AudioContext || window.webkitAudioContext)(); AC.state === 'suspended' ? AC.resume() : AC.suspend(); setTimeout(() => sb.textContent = sfxOn() ? '소리 끄기' : '소리 켜기', 50); } catch (e) {} };
  go(10); requestAnimationFrame(loop);
})();
