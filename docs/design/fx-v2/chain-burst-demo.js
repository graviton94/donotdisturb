/* 방해 금지! chain-burst VFX, designed for this game (no third-party particle assets).
   One palette structure for every particle: a 7-step ramp built from the app's concept colour
   (0 deep shadow → 3 the colour itself → 6 white-hot). Particles cool down the ramp as they age.
   Layers per burst: core flash · shock ring with lens distortion · sparks (stretched) · shards ·
   electric arcs · embers (residue). Screen layers by chain weight: glitch, RGB split, glass crack.
   Time is never linear: bursts accelerate, the climax drops into slow motion, big hits freeze. */
(function () {
  const cv = document.getElementById('burstCv'); if (!cv) return;
  const ctx = cv.getContext('2d'), W = 360, H = 620;
  const buf = document.createElement('canvas'); buf.width = W * 2; buf.height = H * 2; const b = buf.getContext('2d'); b.scale(2, 2);
  const RM = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const fit = () => { const d = devicePixelRatio || 1, w = cv.clientWidth; cv.width = w * d; cv.height = w * H / W * d; cv.style.height = (w * H / W) + 'px'; };
  fit(); new ResizeObserver(fit).observe(cv);
  const clamp = (v, a, c) => Math.max(a, Math.min(c, v));
  const outExpo = t => t >= 1 ? 1 : 1 - Math.pow(2, -10 * t), outBack = t => 1 + 2.7 * Math.pow(t - 1, 3) + 1.7 * Math.pow(t - 1, 2), inCubic = t => t * t * t, outCubic = t => 1 - Math.pow(1 - t, 3);
  let seed = 7; const rnd = () => (seed = seed * 16807 % 2147483647) / 2147483647;
  // ---- palette: one ramp structure, tinted by the app ----
  const hex = h => [1, 3, 5].map(i => parseInt(h.slice(i, i + 2), 16));
  const mix = (a, c, t) => a.map((v, i) => Math.round(v + (c[i] - v) * t));
  const RAMP = col => { const c = hex(col), K = [0, 0, 0], Wt = [255, 255, 255]; return [mix(c, K, .78), mix(c, K, .55), mix(c, K, .28), c, mix(c, Wt, .38), mix(c, Wt, .72), Wt]; };
  const rgba = (c, a) => `rgba(${c[0]},${c[1]},${c[2]},${a})`;
  const APPS = [['#3A7BFF', '메시지'], ['#22A86B', '전화'], ['#F2B705', '손전등'], ['#E0408C', '유튜'], ['#0EA5E9', '연락처'], ['#8B5CF6', '갤러리'], ['#FF6B3D', '배달'], ['#12A1A1', '지도'], ['#E8A400', '은행']];
  const fmt = v => { if (v < 1000) return String(Math.round(v)); const u = ['', 'K', 'M', 'B', 'T', 'aa', 'ab', 'ac', 'ad']; let i = 0; while (v >= 1000 && i < u.length - 1) { v /= 1000; i++; } return (v >= 100 ? v.toFixed(0) : v >= 10 ? v.toFixed(1) : v.toFixed(2)) + u[i]; };
  let S;
  function plan(N) {
    seed = 7 + N * 13;
    const rows = Array.from({ length: 9 }, (_, i) => ({ y: 168 + i * 48, app: APPS[i], gone: false, flash: 0, dark: 0 }));
    const steps = []; let t = .55, gap = .46;
    for (let k = 1; k <= N; k++) { steps.push({ k, t, row: rows[(k * 4) % 9] }); gap = Math.max(.075, gap * .8); t += gap; }
    S = { N, rows, steps, g: 0, real: 0, ts: 1, stop: 0, chips: 0, chipsShown: 0, mult: 0, multShown: 0, tags: [], heat: 0, shake: 0, zoom: 1,
      P: [], rings: [], arcs: [], pops: [], glitch: 0, rgb: 0, crack: null, shards: [], flash: 0, flashCol: [255, 255, 255], tally: null, end: t + 3.1, kick: 0, mkick: 0, last: null };
  }
  // ---- particle kinds (all use the ramp) ----
  const spark = (x, y, R, n, sp, life) => { for (let i = 0; i < n; i++) { const a = rnd() * 6.283, s = sp * (.35 + rnd() * .9); S.P.push({ k: 'spark', x, y, vx: Math.cos(a) * s, vy: Math.sin(a) * s - 40, R, t: 0, life: life * (.6 + rnd() * .6), w: 1 + rnd() * 2.2, drag: 3.2, g: 260 }); } };
  const shard = (x, y, R, n, sp) => { for (let i = 0; i < n; i++) { const a = -Math.PI / 2 + (rnd() - .5) * 3.2, s = sp * (.4 + rnd() * .8), z = [4, 7, 11][i % 5 === 0 ? 2 : i % 2]; S.P.push({ k: 'shard', x, y, vx: Math.cos(a) * s, vy: Math.sin(a) * s, R, t: 0, life: .9 + rnd() * .5, z, rot: rnd() * 6, vr: (rnd() - .5) * 14, drag: 1.6, g: 620 }); } };
  const ember = (x, y, R, n) => { for (let i = 0; i < n; i++) S.P.push({ k: 'ember', x: x + (rnd() - .5) * 90, y: y + (rnd() - .5) * 20, vx: (rnd() - .5) * 20, vy: -(20 + rnd() * 40), R, t: -rnd() * .15, life: 1.2 + rnd() * .9, drag: .8, g: -10 }); };
  const ring = (x, y, R, r1, life, lens) => S.rings.push({ x, y, R, r1, life, t: 0, lens });
  const arc = (x1, y1, x2, y2, R, life) => S.arcs.push({ x1, y1, x2, y2, R, life, t: 0, seed: rnd() * 1e5 });
  const pop = (x, y, text, R, size) => S.pops.push({ x, y, text, R, size, t: 0, rot: (rnd() - .5) * .35 });
  function burst(st) {
    const { k, row } = st, x = 180, y = row.y + 20, R = RAMP(row.app[0]), big = k >= S.N;
    row.gone = true; row.flash = 1; S.last = R;
    const v = 12 * Math.pow(2.35, k); S.chips += v; S.mult += k; S.kick = 1; S.mkick = 1;
    S.tags.push({ text: '+' + k, R, t: 0, x0: x + (rnd() - .5) * 60, y0: y });
    // weight escalates with the chain (VFX principles: light → heavy)
    ring(x, y, R, 60 + k * 9, .55 + k * .02, k >= 4);
    spark(x, y, R, 10 + k * 3, 260 + k * 22, .5);
    if (k >= 3) shard(x, y, R, 4 + k, 200 + k * 16);
    if (k >= 5) { const prev = S.steps[k - 2]?.row; if (prev) arc(180 + (rnd() - .5) * 60, prev.y + 20, x + (rnd() - .5) * 60, y, R, .22); arc(x - 140, y, x + 140, y + (rnd() - .5) * 20, R, .16); }
    ember(x, y, R, 3 + (k >> 1));
    pop(x + (rnd() - .5) * 80, y - 4, '+' + fmt(v), R, 22 + Math.min(k, 14) * 1.5);
    S.flash = Math.max(S.flash, k >= 8 ? .32 : .1); S.flashCol = R[5];
    S.shake = Math.max(S.shake, 1.5 + k * .55); S.heat = Math.min(1, S.heat + .07); S.zoom = 1 + Math.min(k, 14) * .007;
    if (k >= 6) S.glitch = Math.max(S.glitch, .18 + k * .02); if (k >= 8) S.rgb = Math.max(S.rgb, .5);
    if (k % 4 === 0 && !big) S.stop = Math.max(S.stop, .07);
    if (big) climax(x, y, R);
  }
  function climax(x, y, R) {
    S.stop = .17; S.flash = 1; S.flashCol = [255, 255, 255]; S.shake = 15; S.glitch = .9; S.rgb = 1;
    ring(x, y, R, 420, 1.1, true); spark(x, y, R, 70, 620, .9); shard(x, y, R, 34, 480);
    for (let i = 0; i < 5; i++) arc(x, y, x + Math.cos(i * 1.26) * 220, y + Math.sin(i * 1.26) * 220, R, .3 + i * .04);
    // the screen glass cracks from the blast point, then falls in shards that refract the board
    const lines = []; for (let i = 0; i < 11; i++) { const a = i / 11 * 6.283 + rnd() * .4; let px = x, py = y; const pts = [[px, py]]; for (let s = 0; s < 6; s++) { px += Math.cos(a + (rnd() - .5) * .7) * (24 + rnd() * 40); py += Math.sin(a + (rnd() - .5) * .7) * (24 + rnd() * 40); pts.push([px, py]); } lines.push(pts); }
    S.crack = { x, y, lines, t: 0 };
    S.tally = { t: -.35, total: S.chips * S.mult, shown: 0, R };
  }
  function step(dt) {
    S.real += dt;
    if (S.stop > 0) { S.stop -= dt; dt = 0; }
    const last = S.steps[S.steps.length - 1], into = last.t - S.g, slowing = S.N >= 8 && !last.done && into > 0 && into < .55;
    S.ts += ((slowing ? .28 : 1) - S.ts) * Math.min(1, dt * 12);
    if (slowing && !S.suck) { S.suck = 1; const R = RAMP(last.row.app[0]); for (let i = 0; i < 26; i++) { const a = rnd() * 6.283, r = 120 + rnd() * 80; S.P.push({ k: 'suck', x: 180 + Math.cos(a) * r, y: last.row.y + 20 + Math.sin(a) * r, tx: 180, ty: last.row.y + 20, R, t: 0, life: .5 + rnd() * .1 }); } }
    const g = dt * S.ts; S.g += g;
    for (const st of S.steps) { if (!st.done && S.g >= st.t - .07) st.row.dark = clamp(1 - (st.t - S.g) / .07, 0, 1); if (!st.done && S.g >= st.t) { st.done = true; burst(st); } }
    S.rows.forEach(r => r.flash = Math.max(0, r.flash - g * 5));
    for (const p of S.P) { p.t += g; if (p.k === 'suck') { const e = inCubic(clamp(p.t / p.life, 0, 1)); p.cx = p.x + (p.tx - p.x) * e; p.cy = p.y + (p.ty - p.y) * e; continue; } if (p.t < 0) continue; p.vx *= Math.exp(-p.drag * g); p.vy = p.vy * Math.exp(-p.drag * g) + p.g * g; p.x += p.vx * g; p.y += p.vy * g; if (p.rot !== undefined) p.rot += p.vr * g; }
    S.P = S.P.filter(p => p.t < p.life);
    [S.rings, S.arcs, S.pops, S.tags].forEach(L => L.forEach(o => o.t += g));
    S.rings = S.rings.filter(o => o.t < o.life); S.arcs = S.arcs.filter(o => o.t < o.life); S.pops = S.pops.filter(o => o.t < .95); S.tags = S.tags.filter(o => o.t < .7);
    if (S.crack) { S.crack.t += g; if (S.crack.t > .55 && !S.crack.fell) { S.crack.fell = 1; for (let i = 0; i < 16; i++) { const a = rnd() * 6.283, r = 20 + rnd() * 130, cx = S.crack.x + Math.cos(a) * r, cy = S.crack.y + Math.sin(a) * r, n = 3 + (i % 2), pts = Array.from({ length: n }, (_, j) => { const aa = j / n * 6.283 + rnd() * .6, rr = 14 + rnd() * 26; return [Math.cos(aa) * rr, Math.sin(aa) * rr]; }); S.shards.push({ x: cx, y: cy, pts, vx: (cx - S.crack.x) * 1.2, vy: -60 - rnd() * 80, rot: 0, vr: (rnd() - .5) * 5, t: 0 }); } } }
    S.shards.forEach(s => { s.t += g; s.vy += 900 * g; s.x += s.vx * g; s.y += s.vy * g; s.rot += s.vr * g; }); S.shards = S.shards.filter(s => s.t < 1.4);
    S.chipsShown += (S.chips - S.chipsShown) * Math.min(1, g * 10); S.multShown += (S.mult - S.multShown) * Math.min(1, g * 10);
    S.shake = Math.max(0, S.shake - dt * 24); S.flash = Math.max(0, S.flash - dt * 3.4); S.glitch = Math.max(0, S.glitch - dt * 1.6); S.rgb = Math.max(0, S.rgb - dt * 1.4); S.kick = Math.max(0, S.kick - dt * 5); S.mkick = Math.max(0, S.mkick - dt * 4);
    if (S.tally && S.tally.t > .25 && S.tally.t < 1.6 && rnd() < .5) S.P.push({ k: 'ember', x: 30 + rnd() * 300, y: -6, vx: (rnd() - .5) * 20, vy: 40 + rnd() * 50, R: S.tally.R, t: 0, life: 1.6, drag: .3, g: 30 });  // residue: slow embers in the app's colour
    if (S.tally) { S.tally.t += g; const e = clamp(S.tally.t / 1.3, 0, 1); S.tally.shown = e <= 0 ? 0 : Math.pow(S.tally.total, .1 + .9 * inCubic(e)); if (S.tally.t > 1.6) S.heat = Math.max(0, S.heat - dt * .6); }
    if (S.g > S.end) plan(S.N);
  }
  const noise = t => Math.sin(t * 61) * .5 + Math.sin(t * 37 + 1) * .3 + Math.sin(t * 97 + 2) * .2;
  function gtext(c, t, x, y, size, top, bot, scale = 1, rot = 0, alpha = 1) {
    c.save(); c.translate(x, y); c.rotate(rot); c.scale(scale, scale); c.globalAlpha = alpha; c.font = `${size}px "Black Han Sans","Gothic A1",sans-serif`; c.textAlign = 'center'; c.lineJoin = 'round';
    c.lineWidth = size * .24; c.strokeStyle = '#1A0E06'; c.fillStyle = '#1A0E06'; c.strokeText(t, 0, size * .1); c.fillText(t, 0, size * .1);
    const gr = c.createLinearGradient(0, -size * .8, 0, 0); gr.addColorStop(0, top); gr.addColorStop(1, bot); c.strokeText(t, 0, 0); c.fillStyle = gr; c.fillText(t, 0, 0); c.restore();
  }
  // ---- scene into the buffer (board + particles); screen effects read the buffer back ----
  function scene() {
    const c = b; c.clearRect(0, 0, W, H);
    const bg = c.createLinearGradient(0, 0, 0, H); bg.addColorStop(0, '#1C1530'); bg.addColorStop(1, '#0D0915'); c.fillStyle = bg; c.fillRect(0, 0, W, H);
    S.rows.forEach(r => { if (r.gone && r.flash <= 0) return; const s = 1 - r.dark * .08; c.save(); c.globalAlpha = r.gone ? r.flash : 1; c.translate(180, r.y + 20); c.scale(s, s);
      c.fillStyle = r.flash > 0 ? '#FFFFFF' : `rgb(${246 - r.dark * 60},${246 - r.dark * 60},${250 - r.dark * 50})`; c.beginPath(); c.roundRect(-160, -20, 320, 40, 12); c.fill();
      if (r.flash <= 0) { c.fillStyle = r.app[0]; c.beginPath(); c.roundRect(-150, -14, 28, 28, 8); c.fill(); c.fillStyle = '#1A1E2C'; c.font = '800 13px "Gothic A1",sans-serif'; c.textAlign = 'left'; c.fillText(r.app[1], -112, 5); }
      c.restore(); });
    c.globalCompositeOperation = 'lighter';
    for (const p of S.P) {
      if (p.t < 0) continue; const f = clamp(p.t / p.life, 0, 1), ri = Math.max(1, Math.round(6 - f * 5.2));  // cools down the ramp
      if (p.k === 'spark') { const sp = Math.hypot(p.vx, p.vy), len = 2 + sp * .028; c.strokeStyle = rgba(p.R[ri], 1 - f); c.lineWidth = p.w * (1 - f * .6); c.lineCap = 'round'; c.beginPath(); c.moveTo(p.x, p.y); c.lineTo(p.x - p.vx / sp * len, p.y - p.vy / sp * len); c.stroke(); }
      else if (p.k === 'ember') { c.fillStyle = rgba(p.R[Math.max(2, ri)], (1 - f) * .8); c.beginPath(); c.arc(p.x, p.y + Math.sin(p.t * 6 + p.x) * 3, 1.6, 0, 6.283); c.fill(); }
      else if (p.k === 'suck') { c.strokeStyle = rgba(p.R[5], .8); c.lineWidth = 1.5; c.beginPath(); c.moveTo(p.cx, p.cy); c.lineTo(p.cx + (p.cx - p.tx) * .08, p.cy + (p.cy - p.ty) * .08); c.stroke(); }
    }
    c.globalCompositeOperation = 'source-over';
    for (const p of S.P) if (p.k === 'shard' && p.t >= 0) { const f = p.t / p.life; c.save(); c.translate(p.x, p.y); c.rotate(p.rot); c.globalAlpha = 1 - f * f; c.fillStyle = rgba(p.R[f < .15 ? 6 : f < .4 ? 5 : 4], 1); c.strokeStyle = rgba(p.R[1], 1); c.lineWidth = 1; c.beginPath(); c.moveTo(-p.z, -p.z * .4); c.lineTo(p.z * .8, -p.z * .7); c.lineTo(p.z * .2, p.z); c.closePath(); c.fill(); c.stroke(); c.restore(); }
    c.globalCompositeOperation = 'lighter';
    for (const a of S.arcs) { const f = a.t / a.life; let sd = a.seed; const r = () => (sd = sd * 16807 % 2147483647) / 2147483647; const n = 9, pts = []; for (let i = 0; i <= n; i++) { const u = i / n, j = (i && i < n) ? (r() - .5) * 26 * Math.sin(u * Math.PI) : 0; pts.push([a.x1 + (a.x2 - a.x1) * u - (a.y2 - a.y1) / 300 * j * 10, a.y1 + (a.y2 - a.y1) * u + j]); }
      [[6, a.R[3], .35], [2.6, a.R[5], .9], [1, a.R[6], 1]].forEach(([w, col, al]) => { c.strokeStyle = rgba(col, al * (1 - f)); c.lineWidth = w; c.beginPath(); pts.forEach(([x, y], i) => i ? c.lineTo(x, y) : c.moveTo(x, y)); c.stroke(); }); }
    for (const o of S.rings) { const f = o.t / o.life, e = outExpo(f), r = 8 + o.r1 * e; c.strokeStyle = rgba(o.R[f < .2 ? 6 : 5], Math.pow(1 - f, 1.7)); c.lineWidth = 6 * (1 - f) + .6; c.beginPath(); c.arc(o.x, o.y, r, 0, 6.283); c.stroke();
      if (f < .06) { const g = c.createRadialGradient(o.x, o.y, 0, o.x, o.y, 60); g.addColorStop(0, rgba([255, 255, 255], 1 - f / .06)); g.addColorStop(.5, rgba(o.R[5], .6 * (1 - f / .06))); g.addColorStop(1, rgba(o.R[3], 0)); c.fillStyle = g; c.beginPath(); c.arc(o.x, o.y, 60, 0, 6.283); c.fill(); } }
    c.globalCompositeOperation = 'source-over';
  }
  function draw() {
    scene();
    const d = cv.width / W; ctx.setTransform(d, 0, 0, d, 0, 0); ctx.clearRect(0, 0, W, H);
    const sx = S.shake * noise(S.real), sy = S.shake * noise(S.real + 9);
    ctx.save(); ctx.translate(W / 2 + sx, H / 2 + sy); ctx.scale(S.zoom, S.zoom); ctx.translate(-W / 2, -H / 2);
    // RGB split: the board doubled in red and cyan, offset, only while the chain is hot
    if (S.rgb > .02 && !RM) { ctx.globalAlpha = .5; ctx.drawImage(buf, -3 * S.rgb, 0, W, H); ctx.globalCompositeOperation = 'multiply'; ctx.fillStyle = '#FF3040'; ctx.fillRect(0, 0, W, H); ctx.globalCompositeOperation = 'source-over'; ctx.globalAlpha = 1; }
    ctx.drawImage(buf, 0, 0, W, H);
    if (S.rgb > .02 && !RM) { ctx.globalCompositeOperation = 'screen'; ctx.globalAlpha = .35 * S.rgb; ctx.drawImage(buf, 3 * S.rgb, 0, W, H); ctx.globalAlpha = 1; ctx.globalCompositeOperation = 'source-over'; }
    // lens distortion inside heavy shock rings: the board under the ring bulges
    for (const o of S.rings) if (o.lens && !RM) { const f = o.t / o.life, r = 8 + o.r1 * outExpo(f), m = 1 + .09 * (1 - f); ctx.save(); ctx.beginPath(); ctx.arc(o.x, o.y, r, 0, 6.283); ctx.arc(o.x, o.y, Math.max(0, r - 26), 0, 6.283, true); ctx.clip(); ctx.translate(o.x, o.y); ctx.scale(m, m); ctx.translate(-o.x, -o.y); ctx.drawImage(buf, 0, 0, W, H); ctx.restore(); }
    // glitch: horizontal slices jump sideways for a few frames
    if (S.glitch > .05 && !RM) for (let i = 0; i < 7; i++) { if (rnd() > S.glitch) continue; const y = rnd() * H, h = 4 + rnd() * 22, dx = (rnd() - .5) * 40 * S.glitch; ctx.drawImage(buf, 0, y * 2, W * 2, h * 2, dx, y, W, h); if (rnd() < .4) { ctx.fillStyle = rgba(S.last ? S.last[5] : [255, 255, 255], .25); ctx.fillRect(0, y, W, 2); } }
    // glass: cracks, then refracting shards fall
    if (S.crack && !S.crack.fell) { const e = outExpo(clamp(S.crack.t / .12, 0, 1)); ctx.lineJoin = 'round'; S.crack.lines.forEach(pts => { const n = Math.max(1, Math.round(pts.length * e)); ctx.strokeStyle = 'rgba(0,0,0,.55)'; ctx.lineWidth = 3; ctx.beginPath(); pts.slice(0, n).forEach(([x, y], i) => i ? ctx.lineTo(x, y) : ctx.moveTo(x, y)); ctx.stroke(); ctx.strokeStyle = 'rgba(255,255,255,.9)'; ctx.lineWidth = 1.2; ctx.stroke(); }); }
    S.shards.forEach(s => { ctx.save(); ctx.translate(s.x, s.y); ctx.rotate(s.rot); ctx.beginPath(); s.pts.forEach(([x, y], i) => i ? ctx.lineTo(x, y) : ctx.moveTo(x, y)); ctx.closePath(); ctx.save(); ctx.clip(); ctx.rotate(-s.rot); ctx.drawImage(buf, -s.x - 6, -s.y - 4, W * 1.04, H * 1.04); ctx.restore(); ctx.strokeStyle = 'rgba(255,255,255,.85)'; ctx.lineWidth = 1.2; ctx.stroke(); ctx.restore(); });
    S.pops.forEach(p => { const e = p.t / .95, s = p.t < .07 ? outBack(p.t / .07) * 1.3 : 1.3 - .3 * clamp((p.t - .07) / .12, 0, 1); gtext(ctx, p.text, p.x, p.y - 34 * outExpo(e), p.size, '#FFFFFF', rgba(p.R[4], 1), s, p.rot, e > .72 ? 1 - (e - .72) / .28 : 1); });
    ctx.restore();
    if (S.heat > 0) { const v = ctx.createRadialGradient(W / 2, H / 2, H * .32, W / 2, H / 2, H * .78), pulse = .7 + .3 * Math.sin(S.real * 12), hc = S.last ? S.last[3] : [255, 60, 40]; v.addColorStop(0, rgba(hc, 0)); v.addColorStop(1, rgba(hc, .55 * S.heat * pulse)); ctx.fillStyle = v; ctx.fillRect(0, 0, W, H); }
    hud();
    if (S.flash > 0) { ctx.fillStyle = rgba(S.flashCol, S.flash * .5); ctx.fillRect(0, 0, W, H); }
  }
  // ---- HUD: chips and mult as two stickers joined by ×; every hit kicks them, chain tags fly into MULT ----
  function plate(x, y, w, h, top, bot, val, lab, kick, tilt) {
    ctx.save(); ctx.translate(x + w / 2, y + h / 2); ctx.rotate(tilt + kick * .06 * Math.sin(S.real * 40)); const s = 1 + outBack(clamp(1 - kick, 0, 1)) * 0 + kick * .12; ctx.scale(s, s);
    ctx.fillStyle = '#1A0E06'; ctx.beginPath(); ctx.roundRect(-w / 2 - 3, -h / 2 - 3, w + 6, h + 9, 16); ctx.fill();
    const g = ctx.createLinearGradient(0, -h / 2, 0, h / 2); g.addColorStop(0, top); g.addColorStop(1, bot); ctx.fillStyle = g; ctx.beginPath(); ctx.roundRect(-w / 2, -h / 2, w, h, 13); ctx.fill();
    ctx.fillStyle = 'rgba(255,255,255,.28)'; ctx.beginPath(); ctx.roundRect(-w / 2 + 5, -h / 2 + 4, w - 10, h * .36, 10); ctx.fill();
    ctx.font = '900 10px "Gothic A1",sans-serif'; ctx.fillStyle = 'rgba(255,255,255,.85)'; ctx.textAlign = 'center'; ctx.fillText(lab, 0, -h / 2 + 13);
    ctx.restore(); gtext(ctx, val, x + w / 2, y + h * .8, 25, '#FFFFFF', '#DDE6FF', 1 + kick * .15, tilt);
  }
  function hud() {
    plate(22, 26, 136, 58, '#62B0FF', '#1E5BD0', fmt(S.chipsShown), 'CHIPS', S.kick, -.04);
    plate(202, 26, 136, 58, '#FF7A66', '#C21F2F', Math.round(S.multShown).toString(), 'MULT', S.mkick, .04);
    gtext(ctx, '×', 180, 66, 34, '#FFFFFF', '#FFD66B', 1 + S.kick * .2);
    if (S.mult >= 10 && S.last) for (let i = 0; i < 9; i++) { const fx = 212 + i * 15, h = 8 + 10 * Math.abs(Math.sin(S.real * 10 + i * 1.9)) * Math.min(1, S.mult / 40), R = S.last; ctx.globalCompositeOperation = 'lighter'; ctx.fillStyle = rgba(R[i % 2 ? 4 : 5], .8); ctx.beginPath(); ctx.moveTo(fx - 6, 26); ctx.quadraticCurveTo(fx + Math.sin(S.real * 7 + i) * 3, 26 - h * 1.7, fx + 6, 26); ctx.fill(); ctx.globalCompositeOperation = 'source-over'; }
    S.tags.forEach(tg => { const e = inCubic(clamp(tg.t / .45, 0, 1)), x = tg.x0 + (270 - tg.x0) * e, y = tg.y0 + (55 - tg.y0) * e - Math.sin(e * Math.PI) * 40; gtext(ctx, tg.text, x, y, 20, '#FFFFFF', rgba(tg.R[4], 1), 1.2 - .4 * e, 0, e > .9 ? 1 - (e - .9) * 10 : 1); });
    if (S.tally && S.tally.t > 0) { const t = S.tally.t, e = clamp(t / .22, 0, 1), s = 2.3 - 1.3 * outBack(e), R = S.tally.R;
      ctx.save(); ctx.translate(180, 300); ctx.scale(s, s); ctx.fillStyle = '#1A0E06'; ctx.beginPath(); ctx.roundRect(-150, -42, 300, 84, 20); ctx.fill(); const g = ctx.createLinearGradient(0, -38, 0, 38); g.addColorStop(0, rgba(R[5], 1)); g.addColorStop(1, rgba(R[2], 1)); ctx.fillStyle = g; ctx.beginPath(); ctx.roundRect(-146, -38, 292, 74, 17); ctx.fill(); ctx.restore();
      gtext(ctx, fmt(S.tally.shown) + ' P', 180, 316, 42 * s, '#FFFFFF', '#FFE27A', 1, Math.sin(S.real * 22) * .02 * (1 - clamp((t - 1.3) * 2, 0, 1))); }
  }
  let last = performance.now();
  const loop = now => { const dt = clamp((now - last) / 1000, 0, .05); last = now; if (S) { step(dt); draw(); } requestAnimationFrame(loop); };
  document.querySelectorAll('[data-chain]').forEach(x => x.onclick = () => plan(+x.dataset.chain));
  plan(14); requestAnimationFrame(loop);
})();
