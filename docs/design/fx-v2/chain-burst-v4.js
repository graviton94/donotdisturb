/* 방해 금지! chain VFX v3 — our own design, written from first principles (no copied effect code).
   Pipeline: Canvas2D scene (board, particles, bolts, HUD) → WebGL2 post pass (multi-shockwave refraction
   with aspect correction, analog + digital glitch, radial chromatic aberration, fBm fireballs, bright-pass
   glow, ACES-style tonemap). Colour: every effect derives an HSV ramp from the burst app's hue.
   Rhythm: hits land on a 128 BPM grid that tightens (1/4 → 1/8 → 1/16 → 1/16 triplets), accents every 4th,
   a one-beat breath (riser + slow motion) before the climax on the downbeat, then the slot reels stop on beats. */
(function () {
  const host = document.getElementById('burstCv'); if (!host) return;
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
  const APPS = [['#3A7BFF', '메시지', 'msg'], ['#22A86B', '전화', 'call'], ['#F2B705', '손전등', 'light'], ['#E0408C', '유튜', 'media'], ['#0EA5E9', '연락처', 'msg'], ['#8B5CF6', '갤러리', 'media'], ['#FF6B3D', '배달', 'light'], ['#12A1A1', '지도', 'call'], ['#E8A400', '은행', 'money']];
  const fmt = v => { if (v < 1000) return String(Math.round(v)); const u = ['', 'K', 'M', 'B', 'T', 'aa', 'ab', 'ac', 'ad']; let i = 0; while (v >= 1000 && i < u.length - 1) { v /= 1000; i++; } return (v >= 100 ? v.toFixed(0) : v >= 10 ? v.toFixed(1) : v.toFixed(2)) + u[i]; };

  // ---- sound (optional): a pluck that climbs a pentatonic scale, kicks on accents, a riser into the climax ----
  let AC = null; const sfxOn = () => AC && AC.state === 'running';
  const tone = (f, d, type = 'triangle', g = .15, slide = 0) => { if (!sfxOn()) return; const o = AC.createOscillator(), a = AC.createGain(), t = AC.currentTime; o.type = type; o.frequency.setValueAtTime(f, t); if (slide) o.frequency.exponentialRampToValueAtTime(Math.max(20, f * slide), t + d); a.gain.setValueAtTime(g, t); a.gain.exponentialRampToValueAtTime(.0001, t + d); o.connect(a).connect(AC.destination); o.start(t); o.stop(t + d); };
  const noiseHit = (d, g = .2, hp = 800) => { if (!sfxOn()) return; const n = AC.createBuffer(1, AC.sampleRate * d, AC.sampleRate), ch = n.getChannelData(0); for (let i = 0; i < ch.length; i++) ch[i] = (Math.random() * 2 - 1) * (1 - i / ch.length); const s = AC.createBufferSource(), f = AC.createBiquadFilter(), a = AC.createGain(); f.type = 'highpass'; f.frequency.value = hp; a.gain.value = g; s.buffer = n; s.connect(f).connect(a).connect(AC.destination); s.start(); };
  const PENTA = [0, 2, 4, 7, 9];
  const note = k => 220 * Math.pow(2, (PENTA[k % 5] + 12 * Math.floor(k / 5)) / 12);

  // ---- rhythm: 128 BPM; the grid tightens as the chain grows ----
  const BEAT = 60 / 128;
  function schedule(N) {
    const hits = []; let t = BEAT;
    for (let k = 1; k <= N; k++) {
      const sub = k <= 2 ? 1 : k <= 4 ? .5 : k <= 8 ? .25 : 1 / 6;   // quarter → eighth → sixteenth → sixteenth triplet
      if (k > 1) t += BEAT * sub;
      hits.push({ k, t, accent: k % 4 === 0 });
    }
    const big = N >= 8;
    const climaxT = big ? Math.ceil((t + BEAT * .5) / BEAT) * BEAT + BEAT : t;   // a full beat of breath, then the downbeat
    return { hits, climaxT, big };
  }
  let S;
  function plan(N) {
    seed = 3 + N * 17;
    const rows = Array.from({ length: 10 }, (_, i) => ({ y: 196 + i * 42, app: APPS[i % APPS.length], gone: 0, flash: 0, squash: 0 }));
    const sc = schedule(N);
    sc.hits.forEach(h => { h.row = rows[(h.k * 7) % rows.length]; h.x = 70 + rnd() * 220; });
    S = { N, rows, ...sc, g: 0, real: 0, ts: 1, stop: 0, P: [], bolts: [], waves: [], fires: [], pops: [], pips: [], chips: 0, mult: 0, total: 0, shownTotal: 0,
      reel: { spin: 0, stopAt: [], stamped: -1 }, glitchA: 0, glitchD: 0, ca: 0, flash: 0, flashCol: [1, 1, 1], heat: 0, heatCol: [1, .3, .2], shake: 0, zoom: 1, beatPulse: 0, multKick: 0, multShow: 0, last: null, end: sc.climaxT + BEAT * 9, done: false, riser: false };
  }
  const wave = (x, y, amp, speed = 1) => { S.waves.push({ x, y, t: 0, amp, speed }); if (S.waves.length > 8) S.waves.shift(); };
  const fire = (x, y, size, R) => { S.fires.push({ x, y, t: 0, size, col: R[3], hot: R[5] }); if (S.fires.length > 6) S.fires.shift(); };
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

  // ---- one hit: the vocabulary changes with the app kind and the chain weight ----
  function hit(h) {
    const { k, row, accent } = h, R = RAMP(row.app[0]), x = h.x, y = row.y + 18, kind = row.app[2];
    row.gone = 1; row.flash = 1; S.last = R; S.heatCol = R[3];
    const v = 14 * Math.pow(2.3, k); S.chips += v; S.mult += Math.ceil(k / 2); S.total = S.chips * S.mult; S.multKick = 1;
    S.pips.push({ R, t: 0 }); S.reel.spin = Math.min(1, S.reel.spin + .25);
    // core layer
    fire(x, y, 18 + k * 2 + (accent ? 14 : 0), R);
    sparks(x, y, R, 8 + k * 2, 240 + k * 18);
    // secondary layer by kind (variety)
    if (kind === 'light' || k >= 6) shards(x, y, R, 3 + k, 260 + k * 14);
    if (kind === 'media') { pixels(x, y, R, 14 + k * 2); S.glitchD = Math.max(S.glitchD, .25 + k * .02); }
    if (kind === 'msg') stars(x, y, R, 3 + (k >> 1));
    if (kind === 'call' || k >= 5) { const prev = S.hits[k - 2]; if (prev && prev.row) bolt(prev.x, prev.row.y + 18, x, y, R, .2 + (accent ? .12 : 0), accent ? 1.6 : 1); }
    if (kind === 'money' || k >= 7) coins(x, y, Math.min(9, 2 + (k >> 1)));
    smoke(x, y, R, 2 + (k >> 2)); embers(x, y, R, 2 + (k >> 2));
    // shockwaves: at the hit, and on accents also at random spots left and right
    wave(x, y, .5 + k * .04);
    if (accent) { wave(40 + rnd() * 80, 150 + rnd() * 400, .8); wave(240 + rnd() * 80, 150 + rnd() * 400, .8); S.stop = Math.max(S.stop, .06); S.glitchA = Math.max(S.glitchA, .55); S.ca = Math.max(S.ca, .7); }
    if (k >= 8) { S.ca = Math.max(S.ca, .5); S.glitchA = Math.max(S.glitchA, .3); }
    pop(x + (rnd() - .5) * 40, y - 8, '+' + fmt(v), R, 20 + Math.min(k, 14) * 1.7);
    S.flash = Math.max(S.flash, accent ? .28 : .08); S.flashCol = R[5];
    S.shake = Math.max(S.shake, (accent ? 5 : 1.5) + k * .4); S.heat = Math.min(1, S.heat + .07); S.zoom = 1 + Math.min(k, 14) * .006;
    // sound
    tone(note(k + 3), .18, 'triangle', .12); tone(note(k + 3) * 2, .08, 'square', .03);
    if (accent) { tone(90, .25, 'sine', .35, .35); noiseHit(.12, .12, 1500); }
  }
  function climax() {
    const R = S.last || RAMP('#FFB000');
    S.stop = .18; S.flash = 1; S.flashCol = [1, 1, 1]; S.shake = 16; S.glitchA = 1; S.glitchD = .9; S.ca = 1.4;
    for (let i = 0; i < 5; i++) wave(40 + rnd() * 280, 150 + rnd() * 420, 1.1 + rnd() * .4, .9 + rnd() * .4);
    wave(180, 330, 1.8, 1.1);
    fire(180, 330, 95, R); fire(70 + rnd() * 60, 220 + rnd() * 80, 45, R); fire(250 + rnd() * 60, 400 + rnd() * 80, 45, R);
    sparks(180, 330, R, 90, 700); shards(180, 330, R, 40, 560); smoke(180, 330, R, 16); embers(180, 330, R, 40); stars(180, 330, R, 16); coins(180, 330, 24);
    for (let i = 0; i < 6; i++) bolt(180, 330, 180 + Math.cos(i * 1.05 + .3) * 260, 330 + Math.sin(i * 1.05 + .3) * 260, R, .35 + i * .03, 1.8);
    // the reels stop one by one on the beat after the breath
    const n = fmt(S.total).length; S.reel.spin = 1; S.reel.stopAt = Array.from({ length: n }, (_, i) => S.g + BEAT * .5 + i * BEAT / 2); S.reel.final = fmt(S.total);
    tone(55, .9, 'sine', .55, .5); noiseHit(.6, .3, 200); tone(note(15), .6, 'sawtooth', .06);
  }
  function step(dt) {
    S.real += dt;
    if (S.stop > 0) { S.stop -= dt; dt = 0; }
    // slow motion through the breath before the climax (the riser)
    const breath = S.big && !S.done && S.g > S.hits[S.hits.length - 1].t && S.g < S.climaxT;
    S.ts += ((breath ? .35 : 1) - S.ts) * Math.min(1, dt * 10);
    if (breath && !S.riser) { S.riser = true; if (sfxOn()) { const o = AC.createOscillator(), a = AC.createGain(), t = AC.currentTime, d = (S.climaxT - S.g) / .35; o.type = 'sawtooth'; o.frequency.setValueAtTime(120, t); o.frequency.exponentialRampToValueAtTime(1200, t + d); a.gain.setValueAtTime(.001, t); a.gain.exponentialRampToValueAtTime(.08, t + d); o.connect(a).connect(AC.destination); o.start(t); o.stop(t + d); } }
    if (breath) { if (rnd() < .6) { const a = rnd() * 6.283, r = 160 + rnd() * 120; P({ k: 'suck', x: 180 + Math.cos(a) * r, y: 330 + Math.sin(a) * r, tx: 180, ty: 330, R: S.last, life: .45, drag: 0, g: 0 }); } S.glitchA = Math.max(S.glitchA, .15); }
    const g = dt * S.ts; S.g += g;
    // beat pulse: the whole board breathes on the grid
    const ph = (S.g / BEAT) % 1; S.beatPulse = Math.exp(-ph * 8) * (S.done ? .3 : 1);
    for (const h of S.hits) { if (!h.done && S.g >= h.t - .06) h.row.squash = clamp(1 - (h.t - S.g) / .06, 0, 1); if (!h.done && S.g >= h.t) { h.done = true; hit(h); } }
    if (S.big && !S.done && S.g >= S.climaxT) { S.done = true; climax(); }
    S.rows.forEach(r => r.flash = Math.max(0, r.flash - g * 5));
    for (const p of S.P) { p.t += g; if (p.t < 0) continue;
      if (p.k === 'coin') { const e = clamp(p.t / p.life, 0, 1), q = e * e; p.x = lerp(p.x0, 180, q); p.y = lerp(p.y0, 60, q) - Math.sin(e * Math.PI) * p.arcH; if (e >= 1 && !p.hit) { p.hit = 1; S.reel.spin = Math.min(1, S.reel.spin + .05); tone(1600 + rnd() * 400, .05, 'square', .02); } continue; }
      if (p.k === 'suck') { const e = inExpo(clamp(p.t / p.life, 0, 1)); p.cx = lerp(p.x, p.tx, e); p.cy = lerp(p.y, p.ty, e); continue; }
      p.vx *= Math.exp(-p.drag * g); p.vy = p.vy * Math.exp(-p.drag * g) + p.g * g; p.x += p.vx * g; p.y += p.vy * g; p.rot += p.vr * g; }
    S.P = S.P.filter(p => p.t < p.life);
    for (const b of S.bolts) { b.t += g; b.next -= dt; if (b.next <= 0) { b.next = .055; b.blank = rnd() < .18; b.path = [[b.x1, b.y1]]; b.br = []; boltPath(b.x1, b.y1, b.x2, b.y2, Math.hypot(b.x2 - b.x1, b.y2 - b.y1) * .32, 6, b.path, b.br); } }
    S.bolts = S.bolts.filter(b => b.t < b.life);
    S.waves.forEach(w => w.t += g * w.speed); S.waves = S.waves.filter(w => w.t < 1.4);
    S.fires.forEach(f => f.t += g); S.fires = S.fires.filter(f => f.t < 1.6);
    S.pops.forEach(p => p.t += g); S.pops = S.pops.filter(p => p.t < 1);
    S.pips.forEach(p => p.t += g);
    S.shownTotal += (S.total - S.shownTotal) * Math.min(1, g * 8);
    S.reel.spin = Math.max(0, S.reel.spin - dt * (S.done ? 0 : .8));
    if (S.reel.stopAt.length) { const idx = S.reel.stopAt.filter(t => S.g >= t).length - 1; if (idx > S.reel.stamped) { S.reel.stamped = idx; S.flash = Math.max(S.flash, .25); S.shake = Math.max(S.shake, 4); tone(note(10 + idx * 2), .14, 'square', .05); noiseHit(.05, .1, 3000); if (idx === S.reel.stopAt.length - 1) { S.stop = .08; S.shake = 9; tone(110, .5, 'sine', .4, .5); embers(180, 60, S.last, 30); } } }
    S.shake = Math.max(0, S.shake - dt * 26); S.flash = Math.max(0, S.flash - dt * 3.6); S.glitchA = Math.max(0, S.glitchA - dt * 1.8); S.glitchD = Math.max(0, S.glitchD - dt * 2.2); S.ca = Math.max(0, S.ca - dt * 1.6); S.multKick = Math.max(0, S.multKick - dt * 4.5);
    S.multShow += (S.mult - S.multShow) * Math.min(1, g * 10);
    if (S.done && S.g > S.climaxT + BEAT * 4) S.heat = Math.max(0, S.heat - dt * .5);
    if (S.g > S.end) plan(S.N);
  }
  const noise = t => Math.sin(t * 61) * .5 + Math.sin(t * 37 + 1) * .3 + Math.sin(t * 97 + 2) * .2;
  function gtext(t, x, y, size, top, bot, scale = 1, rot = 0, alpha = 1) {
    c.save(); c.translate(x, y); c.rotate(rot); c.scale(scale, scale); c.globalAlpha = alpha; c.font = `${size}px "Black Han Sans","Gothic A1",sans-serif`; c.textAlign = 'center'; c.lineJoin = 'round';
    c.lineWidth = size * .24; c.strokeStyle = '#140A06'; c.fillStyle = '#140A06'; c.strokeText(t, 0, size * .1); c.fillText(t, 0, size * .1);
    const gr = c.createLinearGradient(0, -size * .8, 0, 0); gr.addColorStop(0, top); gr.addColorStop(1, bot); c.strokeText(t, 0, 0); c.fillStyle = gr; c.fillText(t, 0, 0); c.restore();
  }
  // ---- scene (Canvas2D) ----
  function scene() {
    c.setTransform(SS, 0, 0, SS, 0, 0);
    const bg = c.createLinearGradient(0, 0, 0, H); bg.addColorStop(0, '#1A1330'); bg.addColorStop(1, '#0B0813'); c.fillStyle = bg; c.fillRect(0, 0, W, H);
    // faint grid that ripples with the beat
    c.strokeStyle = `rgba(140,120,255,${.05 + S.beatPulse * .05})`; c.lineWidth = 1; for (let x = 0; x <= W; x += 24) { c.beginPath(); c.moveTo(x, 150); c.lineTo(x, H); c.stroke(); } for (let y = 150; y <= H; y += 24) { c.beginPath(); c.moveTo(0, y); c.lineTo(W, y); c.stroke(); }
    const sx = S.shake * noise(S.real), sy = S.shake * noise(S.real + 9), z = S.zoom + S.beatPulse * .012;
    c.save(); c.translate(W / 2 + sx, H / 2 + sy); c.scale(z, z); c.translate(-W / 2, -H / 2);
    S.rows.forEach(r => { if (r.gone && r.flash <= 0) return; const sq = r.squash; c.save(); c.globalAlpha = r.gone ? r.flash : 1; c.translate(180, r.y + 18); c.scale(1 + sq * .05, 1 - sq * .25);
      c.fillStyle = r.flash > 0 ? '#FFFFFF' : `rgb(${240 - sq * 70},${240 - sq * 70},${248 - sq * 60})`; c.beginPath(); c.roundRect(-160, -17, 320, 34, 10); c.fill();
      if (r.flash <= 0) { c.fillStyle = r.app[0]; c.beginPath(); c.roundRect(-151, -12, 24, 24, 7); c.fill(); c.fillStyle = '#1A1E2C'; c.font = '800 12px "Gothic A1",sans-serif'; c.textAlign = 'left'; c.fillText(r.app[1], -118, 4); }
      c.restore(); });
    // particles: hot-to-cool along the ramp
    c.globalCompositeOperation = 'source-over';
    for (const p of S.P) if (p.k === 'smoke' && p.t >= 0) { const f = p.t / p.life, r = p.r0 * (1 + f * 2.4); c.fillStyle = css([p.R[0][0] * .6 + .08, p.R[0][1] * .6 + .08, p.R[0][2] * .6 + .1], .38 * (1 - f) * Math.min(1, p.t * 8)); c.beginPath(); c.arc(p.x, p.y, r, 0, 6.283); c.fill(); }
    for (const p of S.P) if (p.k === 'shard' && p.t >= 0) { const f = p.t / p.life, R = p.R; c.save(); c.translate(p.x, p.y); c.rotate(p.rot); c.globalAlpha = 1 - f * f; c.beginPath(); p.pts.forEach(([a, b], i) => i ? c.lineTo(a * p.z, b * p.z) : c.moveTo(a * p.z, b * p.z)); c.closePath(); c.fillStyle = css(R[f < .12 ? 6 : f < .35 ? 5 : 4]); c.fill(); c.strokeStyle = css(R[1]); c.lineWidth = .8; c.stroke(); c.restore(); }
    for (const p of S.P) if (p.k === 'coin' && p.t >= 0) { const s = Math.abs(Math.cos(p.t * 14 + p.spin)); c.save(); c.translate(p.x, p.y); c.scale(Math.max(.15, s), 1); c.fillStyle = '#7A4A00'; c.beginPath(); c.arc(0, 1, 6, 0, 6.283); c.fill(); c.fillStyle = '#FFC233'; c.beginPath(); c.arc(0, 0, 6, 0, 6.283); c.fill(); c.fillStyle = '#FFF2A8'; c.fillRect(-1.5, -4, 3, 8); c.restore(); }
    c.globalCompositeOperation = 'lighter';
    for (const p of S.P) { if (p.t < 0) continue; const f = clamp(p.t / p.life, 0, 1), ri = Math.max(1, Math.round(6 - f * 5.3)), R = p.R;
      if (p.k === 'spark') { const sp = Math.hypot(p.vx, p.vy) || 1, len = 1.5 + sp * .035; c.strokeStyle = css(R[ri], 1 - f); c.lineWidth = p.w * (1 - f * .5); c.lineCap = 'round'; c.beginPath(); c.moveTo(p.x, p.y); c.lineTo(p.x - p.vx / sp * len, p.y - p.vy / sp * len); c.stroke(); }
      else if (p.k === 'ember') { c.fillStyle = css(R[Math.max(3, ri)], (1 - f) * .9); c.beginPath(); c.arc(p.x + Math.sin(p.t * 5 + p.y) * 4, p.y, 1.5, 0, 6.283); c.fill(); }
      else if (p.k === 'pix') { c.fillStyle = css(R[ri], 1 - f); const z = p.z; c.fillRect(Math.round(p.x / z) * z, Math.round(p.y / z) * z, z, z); }
      else if (p.k === 'star') { const tw = Math.sin(clamp(p.t / p.life, 0, 1) * Math.PI), z = p.z * tw; c.fillStyle = css(R[5], tw); c.beginPath(); c.moveTo(p.x, p.y - z); c.lineTo(p.x + z * .18, p.y - z * .18); c.lineTo(p.x + z, p.y); c.lineTo(p.x + z * .18, p.y + z * .18); c.lineTo(p.x, p.y + z); c.lineTo(p.x - z * .18, p.y + z * .18); c.lineTo(p.x - z, p.y); c.lineTo(p.x - z * .18, p.y - z * .18); c.closePath(); c.fill(); }
      else if (p.k === 'suck') { c.strokeStyle = css(R[5], .7); c.lineWidth = 1.3; c.beginPath(); c.moveTo(p.cx, p.cy); c.lineTo(p.cx + (p.cx - p.tx) * .1, p.cy + (p.cy - p.ty) * .1); c.stroke(); } }
    for (const b of S.bolts) { if (!b.path || b.blank) continue; const f = b.t / b.life, a = f < .15 ? 1 : 1 - (f - .15) / .85; const draw = (pts, w) => { c.beginPath(); pts.forEach(([x, y], i) => i ? c.lineTo(x, y) : c.moveTo(x, y)); c.lineWidth = w; c.stroke(); };
      c.lineJoin = 'round'; c.strokeStyle = css(b.R[3], .35 * a); draw(b.path, 7 * b.w); c.strokeStyle = css(b.R[5], .85 * a); draw(b.path, 2.6 * b.w); c.strokeStyle = css(b.R[6], a); draw(b.path, 1 * b.w);
      c.strokeStyle = css(b.R[4], .6 * a); b.br.forEach(br => draw(br, 1.1 * b.w)); }
    c.globalCompositeOperation = 'source-over';
    S.pops.forEach(p => { const e = p.t, s = e < .06 ? outBack(e / .06) * 1.35 : 1.35 - .35 * clamp((e - .06) / .1, 0, 1); gtext(p.text, p.x, p.y - 36 * outExpo(e), p.size, '#FFFFFF', css(p.R[4]), s, p.rot, e > .7 ? 1 - (e - .7) / .3 : 1); });
    c.restore();
    hud();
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
    const fv = new Float32Array(24), fc = new Float32Array(18); S.fires.forEach((f, i) => { fv.set([f.x / W, f.y / H, f.t, f.size / W], i * 4); fc.set(f.col.map(v => Math.min(1.2, v)), i * 3); }); gl.uniform4fv(U.fires, fv); gl.uniform3fv(U.fireCol, fc); gl.uniform1i(U.nFires, S.fires.length);
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
  }
  let last = performance.now();
  const loop = now => { const dt = clamp((now - last) / 1000, 0, .05); last = now; if (S) { step(dt); scene(); post(); } requestAnimationFrame(loop); };
  document.querySelectorAll('[data-chain]').forEach(x => x.onclick = () => plan(+x.dataset.chain));
  const sb = document.getElementById('burstSound'); if (sb) sb.onclick = () => { try { AC = AC || new (window.AudioContext || window.webkitAudioContext)(); AC.state === 'suspended' ? AC.resume() : AC.suspend(); setTimeout(() => sb.textContent = sfxOn() ? '소리 끄기' : '소리 켜기', 50); } catch (e) {} };
  plan(14); requestAnimationFrame(loop);
})();
