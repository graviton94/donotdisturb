/* Title background ambient effects, reference renderer (12/4, v2).
 * Usage: const fx = new TitleFX(canvas); fx.setScene(specFromFxJson); fx.setReduce(bool); fx.setDensity(0.5 on low-end); fx.setDebug(true) on ?fxgeo;
 * Copy this file unchanged into the game; all positions live in fx.json and are owned by the screen session.
 * The canvas must cover the same box as the background image (object-fit: cover, 1080x1920 art).
 * Every coordinate in the spec is 0..1 of the art; sizes are px at 1080 art width. */
(function () {
  const ART_W = 1080, ART_H = 1920;
  const rnd = (a, b) => a + Math.random() * (b - a);
  const pickRange = r => Array.isArray(r) ? rnd(r[0], r[1]) : r;
  const ease = k => k * k * (3 - 2 * k);

  function sprite(size, paint) { const c = document.createElement('canvas'); c.width = c.height = size; paint(c.getContext('2d'), size); return c; }
  const SPR = {
    flake: sprite(64, (g, s) => { const r = g.createRadialGradient(s / 2, s / 2, 0, s / 2, s / 2, s / 2); r.addColorStop(0, 'rgba(255,255,255,1)'); r.addColorStop(.38, 'rgba(255,255,255,.95)'); r.addColorStop(.55, 'rgba(160,178,210,.28)'); r.addColorStop(1, 'rgba(160,178,210,0)'); g.fillStyle = r; g.fillRect(0, 0, s, s); }),
    bokeh: sprite(96, (g, s) => { const c = s / 2; const r = g.createRadialGradient(c, c, 0, c, c, c); r.addColorStop(0, 'rgba(255,255,255,.55)'); r.addColorStop(.72, 'rgba(255,255,255,.42)'); r.addColorStop(.86, 'rgba(255,255,255,.6)'); r.addColorStop(1, 'rgba(255,255,255,0)'); g.fillStyle = r; g.beginPath(); g.arc(c, c, c, 0, 7); g.fill(); }),
    glint: sprite(128, (g, s) => {
      const c = s / 2; g.globalCompositeOperation = 'lighter';
      const core = g.createRadialGradient(c, c, 0, c, c, s * .16); core.addColorStop(0, 'rgba(255,255,255,1)'); core.addColorStop(1, 'rgba(255,255,255,0)'); g.fillStyle = core; g.fillRect(0, 0, s, s);
      const ray = (len, w, a) => { const lg = g.createLinearGradient(c - len, 0, c + len, 0); lg.addColorStop(0, 'rgba(255,255,255,0)'); lg.addColorStop(.5, `rgba(255,255,255,${a})`); lg.addColorStop(1, 'rgba(255,255,255,0)'); g.fillStyle = lg; g.beginPath(); g.ellipse(c, c, len, w, 0, 0, 7); g.fill(); };
      ray(s * .5, s * .022, 1); g.save(); g.translate(c, c); g.rotate(Math.PI / 2); g.translate(-c, -c); ray(s * .42, s * .02, .9); g.restore();
      g.save(); g.translate(c, c); g.rotate(Math.PI / 4); g.translate(-c, -c); ray(s * .18, s * .012, .45); g.rotate(Math.PI / 2); g.restore();
    }),
    bead: sprite(32, (g, s) => { const c = s / 2; const r = g.createRadialGradient(c - 3, c - 3, 0, c, c, c); r.addColorStop(0, 'rgba(255,255,255,1)'); r.addColorStop(.4, 'rgba(225,238,255,.75)'); r.addColorStop(1, 'rgba(200,220,245,0)'); g.fillStyle = r; g.beginPath(); g.arc(c, c, c, 0, 7); g.fill(); }),
  };

  function inPoly(x, y, poly) { let ins = false; for (let i = 0, j = poly.length - 1; i < poly.length; j = i++) { const [xi, yi] = poly[i], [xj, yj] = poly[j]; if ((yi > y) !== (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) ins = !ins; } return ins; }
  function inEllipse(x, y, p, k = 1) { const dx = (x - p.c[0]) / p.r[0], dy = (y - p.c[1]) / p.r[1]; return dx * dx + dy * dy <= k * k; }
  function samplePoly(poly) { const xs = poly.map(p => p[0]), ys = poly.map(p => p[1]); for (let i = 0; i < 40; i++) { const x = rnd(Math.min(...xs), Math.max(...xs)), y = rnd(Math.min(...ys), Math.max(...ys)); if (inPoly(x, y, poly)) return [x, y]; } return poly[0]; }
  function sampleEllipse(p, k = .75) { const a = rnd(0, 6.283), r = Math.sqrt(Math.random()) * k; return [p.c[0] + Math.cos(a) * r * p.r[0], p.c[1] + Math.sin(a) * r * p.r[1]]; }
  function pickPuddle(ps) { const w = ps.map(p => p.r[0] * p.r[1]), sum = w.reduce((a, b) => a + b, 0); let t = Math.random() * sum; for (let i = 0; i < ps.length; i++) { t -= w[i]; if (t <= 0) return ps[i]; } return ps[0]; }

  class TitleFX {
    constructor(canvas) { this.cv = canvas; this.g = canvas.getContext('2d'); this.reduce = false; this.density = 1; this.scene = null; this.L = []; this.t = 0; this.last = performance.now(); this.resize(); this.loop = this.loop.bind(this); requestAnimationFrame(this.loop); }
    resize() { const r = this.cv.getBoundingClientRect(), d = Math.min(2, devicePixelRatio || 1); this.W = r.width; this.H = r.height; this.cv.width = Math.round(r.width * d); this.cv.height = Math.round(r.height * d); this.g.setTransform(d, 0, 0, d, 0, 0); this.s = Math.max(this.W / ART_W, this.H / ART_H); this.ox = (this.W - ART_W * this.s) / 2; this.oy = (this.H - ART_H * this.s) / 2; if (this.scene) this.setScene(this.scene); }
    X(x) { return this.ox + x * ART_W * this.s; } Y(y) { return this.oy + y * ART_H * this.s; } P(px) { return px * this.s; }
    toArt(sx, sy) { return [(sx - this.ox) / (ART_W * this.s), (sy - this.oy) / (ART_H * this.s)]; }
    depth(y) { const hz = this.geo.horizon ?? .5; return Math.max(.25, Math.min(1.2, (y - hz) / (1 - hz) * 1.1 + .15)); }
    setReduce(v) { this.reduce = v; } setDebug(v) { this.debug = v; } setDensity(v) { this.density = v; if (this.scene) this.setScene(this.scene); }
    setScene(spec) { this.scene = spec; this.geo = spec?.geometry || {}; this.L = (spec?.layers || []).map(l => this.init(l)); }
    n(c) { return Math.max(0, Math.round(c * this.density)); }

    init(l) {
      const st = { l, ps: [] };
      if (l.type === 'snow') {
        for (const [k, c] of [['far', l.far], ['mid', l.mid], ['near', l.near]]) for (let i = 0; i < this.n(c || 0); i++) st.ps.push(this.flake(k, true));
      } else if (l.type === 'petals') for (let i = 0; i < this.n(l.count); i++) st.ps.push(this.petal(l, true));
      else if (l.type === 'motes') for (let i = 0; i < this.n(l.count); i++) st.ps.push(this.mote(l));
      else if (l.type === 'glint') for (let i = 0; i < this.n(l.count); i++) st.ps.push({ wait: rnd(0, 2.5) });
      else if (l.type === 'shimmer') for (let i = 0; i < l.count; i++) st.ps.push({ ph: rnd(0, 6.28), sp: rnd(.08, .16), pud: (this.geo.puddles || [])[i % (this.geo.puddles || [1]).length] });
      else if (l.type === 'drip') st.ps.push(this.drop(l));
      else if (l.type === 'railbeads') { for (let i = 0; i < l.count; i++) st.ps.push({ x: rnd(l.line[0], l.line[2]), ph: rnd(0, 6.28), fall: null, wait: pickRange(l.every) * rnd(.3, 1.5) }); }
      else if (l.type === 'ripple') st.next = pickRange(l.every) * rnd(.2, 1);
      else if (l.type === 'clump') st.next = pickRange(l.every) * rnd(.2, .8);
      return st;
    }
    flake(k, init) {
      const cfg = { far: [4.5, 7, 34, 54, 6, .8], mid: [9, 14, 64, 96, 13, .95], near: [30, 46, 130, 180, 26, .42] }[k];
      return { k, x: rnd(-.05, 1.05), y: init ? rnd(-.05, 1) : rnd(-.08, -.02), r: rnd(cfg[0], cfg[1]), v: rnd(cfg[2], cfg[3]), sw: cfg[4] * rnd(.6, 1.2), a: cfg[5] * rnd(.7, 1), ph: rnd(0, 6.28), f: rnd(.5, 1.2) };
    }
    petal(l, init) { const f = l.from; return { x: rnd(f[0], f[2]), y: init ? rnd(f[1], 1) : rnd(f[1], f[3]), r: rnd(13, 21), v: rnd(.04, .065), wx: l.wind * rnd(.6, 1.4), rot: rnd(0, 6.28), vr: rnd(-1.2, 1.2), flip: rnd(0, 6.28), vf: rnd(2.5, 4.5), ph: rnd(0, 6.28), tone: Math.random() }; }
    mote(l) { const r = l.rect; return { x: rnd(r[0], r[2]), y: rnd(r[1], r[3]), vx: rnd(-.004, .004), vy: rnd(-.006, .002), r: rnd(2.5, 4.5), ph: rnd(0, 6.28) }; }
    drop(l) { const f = l.from; return { x: rnd(f[0], f[2]), y: f[1], grow: 0, wait: pickRange(l.every) * rnd(.2, 1), v: 0, state: 'wait', splash: null }; }

    loop(now) {
      const dt = Math.min(.05, (now - this.last) / 1000); this.last = now; this.t += dt;
      const g = this.g; g.clearRect(0, 0, this.W, this.H);
      for (const st of this.L) { g.save(); this['draw_' + st.l.type]?.(st, dt); g.restore(); }
      if (this.debug && this.geo) {   // ?fxgeo: draw floor, puddles, horizon and light points so placement can be checked in the real app
        g.save(); g.lineWidth = 2; const poly = (pts, c) => { g.strokeStyle = c; g.beginPath(); pts.forEach(([x, y], i) => i ? g.lineTo(this.X(x), this.Y(y)) : g.moveTo(this.X(x), this.Y(y))); g.closePath(); g.stroke(); };
        if (this.geo.floor) poly(this.geo.floor, '#3af');
        for (const p of this.geo.puddles || []) { g.strokeStyle = '#f3a'; g.beginPath(); g.ellipse(this.X(p.c[0]), this.Y(p.c[1]), p.r[0] * ART_W * this.s, p.r[1] * ART_H * this.s, 0, 0, 7); g.stroke(); }
        if (this.geo.horizon != null) { g.strokeStyle = '#ff0'; g.setLineDash([8, 6]); g.beginPath(); g.moveTo(0, this.Y(this.geo.horizon)); g.lineTo(this.W, this.Y(this.geo.horizon)); g.stroke(); g.setLineDash([]); }
        g.strokeStyle = '#0ff'; for (const st of this.L) for (const [x, y] of st.l.points || []) { g.beginPath(); g.arc(this.X(x), this.Y(y), 5, 0, 7); g.stroke(); }
        g.restore();
      }
      requestAnimationFrame(this.loop);
    }
    pulse(l, i = 0) { return this.reduce ? l.rest : l.rest + l.amp * Math.sin(this.t * 2 * Math.PI / l.period + i * 1.9); }

    draw_glow(st) { const l = st.l, g = this.g, x = this.X(l.x), y = this.Y(l.y), r = l.r * ART_W * this.s; const gr = g.createRadialGradient(x, y, 0, x, y, r); gr.addColorStop(0, l.color); gr.addColorStop(1, l.color + '00'); g.globalCompositeOperation = 'screen'; g.globalAlpha = this.pulse(l); g.fillStyle = gr; g.fillRect(x - r, y - r, r * 2, r * 2); }
    draw_rays(st) {
      const l = st.l, g = this.g; g.translate(this.X(l.x), this.Y(l.y)); g.globalCompositeOperation = 'screen'; g.filter = `blur(${this.P(10)}px)`;
      const len = l.length * ART_H * this.s;
      for (let i = 0; i < l.count; i++) {
        const drift = this.reduce ? 0 : Math.sin(this.t * .11 + i * 2.1) * 1.6;
        const an = (l.angle - l.spread / 2 + l.spread * (i + .5) / l.count + drift) * Math.PI / 180, w = len * (.05 + .03 * ((i * 7) % 3) / 2);
        g.save(); g.rotate(an); const lg = g.createLinearGradient(0, 0, len, 0); lg.addColorStop(0, l.color); lg.addColorStop(.6, l.color + '80'); lg.addColorStop(1, l.color + '00');
        g.globalAlpha = this.pulse(l, i); g.fillStyle = lg; g.beginPath(); g.moveTo(0, -w * .15); g.lineTo(len, -w); g.lineTo(len, w); g.lineTo(0, w * .15); g.closePath(); g.fill(); g.restore();
      }
      g.filter = 'none';
    }
    draw_marquee(st) {
      const l = st.l, g = this.g, [x0, y0, x1, y1] = l.rect, X0 = this.X(x0), Y0 = this.Y(y0), w = this.X(x1) - X0, h = this.Y(y1) - Y0;
      g.beginPath(); g.rect(X0, Y0, w, h); g.clip(); g.globalCompositeOperation = 'screen';
      const p = this.reduce ? .5 : (this.t * l.speed * 10) % 1.6 - .3, bx = X0 + w * (1 - p);
      const lg = g.createLinearGradient(bx - w * .25, 0, bx + w * .25, 0); lg.addColorStop(0, l.color + '00'); lg.addColorStop(.5, l.color + 'aa'); lg.addColorStop(1, l.color + '00');
      g.globalAlpha = .55; g.fillStyle = lg; g.fillRect(X0, Y0, w, h);
    }
    draw_motes(st, dt) {
      const l = st.l, g = this.g, r = l.rect; if (this.reduce) return; g.globalCompositeOperation = 'screen'; g.fillStyle = l.color;
      for (const p of st.ps) {
        p.x += p.vx * dt; p.y += p.vy * dt; p.ph += dt;
        if (p.x < r[0] || p.x > r[2] || p.y < r[1] || p.y > r[3]) Object.assign(p, this.mote(l));
        const ex = Math.min(p.x - r[0], r[2] - p.x) / (r[2] - r[0]) * 6, ey = Math.min(p.y - r[1], r[3] - p.y) / (r[3] - r[1]) * 6;
        g.globalAlpha = Math.min(1, ex, ey) * (.55 + .4 * Math.sin(p.ph * 1.7)); g.beginPath(); g.arc(this.X(p.x), this.Y(p.y), this.P(p.r), 0, 7); g.fill();
      }
    }
    draw_snow(st, dt) {
      if (this.reduce) return; const l = st.l, g = this.g, wind = l.wind * (.6 + .4 * Math.sin(this.t * .13) + .25 * Math.sin(this.t * .41));
      for (const k of ['far', 'mid', 'near']) for (const p of st.ps) {
        if (p.k !== k) continue;
        p.ph += dt * p.f; p.y += p.v * dt / ART_H; p.x += (wind * (k === 'near' ? 1.6 : k === 'mid' ? 1 : .6)) * dt + Math.cos(p.ph) * p.sw * dt / ART_W;
        if (p.y > 1.04 || p.x > 1.08 || p.x < -.08) Object.assign(p, this.flake(k, false));
        const x = this.X(p.x) + Math.sin(p.ph) * this.P(p.sw), y = this.Y(p.y), r = this.P(p.r);
        g.globalAlpha = p.a; g.drawImage(k === 'near' ? SPR.bokeh : SPR.flake, x - r, y - r, r * 2, r * 2);
      }
    }
    draw_clump(st, dt) {
      if (this.reduce) return; const l = st.l, g = this.g;
      if (!st.c) { st.next -= dt; if (st.next <= 0) { const r = l.rect; st.c = { x: rnd(r[0], r[2]), y0: rnd(r[1], r[3]), t: 0, bits: Array.from({ length: 9 }, () => ({ dx: rnd(-1, 1), dy: rnd(-.3, .6), r: rnd(2, 4.5) })) }; st.next = pickRange(l.every); } return; }
      const c = st.c; c.t += dt; const fallT = Math.sqrt(2 * l.fall * ART_H / 900), k = Math.min(1, c.t / fallT);
      const y = c.y0 + l.fall * k * k, a = c.t < fallT ? 1 : Math.max(0, 1 - (c.t - fallT) * 2.5);
      if (a <= 0) { st.c = null; return; }
      g.globalAlpha = .9 * a;
      for (const b of c.bits) { const spread = Math.min(1, c.t * 1.4); const x = this.X(c.x) + b.dx * this.P(26) * spread, yy = this.Y(y) + b.dy * this.P(30) * spread - this.P(8) * (1 - spread); const r = this.P(b.r) * (1 + spread * .5); g.drawImage(SPR.flake, x - r * 1.6, yy - r * 1.6, r * 3.2, r * 3.2); }
    }
    draw_petals(st, dt) {
      if (this.reduce) return; const l = st.l, g = this.g;
      for (const p of st.ps) {
        p.ph += dt; p.flip += p.vf * dt; p.rot += p.vr * dt;
        p.y += p.v * dt * (.75 + .25 * Math.sin(p.ph * 1.3)); p.x += (p.wx + Math.sin(p.ph * .9) * p.wx * .8) * dt;
        if (p.y > 1.03 || p.x > 1.06) Object.assign(p, this.petal(l, false));
        const r = this.P(p.r), sx = Math.cos(p.flip);
        g.save(); g.translate(this.X(p.x), this.Y(p.y)); g.rotate(p.rot); g.scale(.35 + .65 * Math.abs(sx), 1);
        const lg = g.createLinearGradient(0, -r, 0, r); const light = sx > 0;
        lg.addColorStop(0, light ? '#FFF3F7' : '#F6C6D4'); lg.addColorStop(1, light ? '#F9BFD0' : '#EBA3B9');
        g.fillStyle = lg; g.globalAlpha = 1; g.shadowColor = 'rgba(150,60,90,.35)'; g.shadowBlur = r * .5; g.shadowOffsetY = r * .15;
        g.beginPath(); g.moveTo(0, r); g.bezierCurveTo(r * .95, r * .35, r * .7, -r * .7, r * .16, -r); g.lineTo(0, -r * .72); g.lineTo(-r * .16, -r); g.bezierCurveTo(-r * .7, -r * .7, -r * .95, r * .35, 0, r); g.fill();
        g.shadowColor = 'transparent'; g.globalAlpha = .45; g.strokeStyle = '#ffffff'; g.lineWidth = Math.max(.6, r * .08); g.beginPath(); g.moveTo(0, r * .8); g.lineTo(0, -r * .4); g.stroke();
        g.restore();
      }
    }
    draw_glint(st, dt) {
      if (this.reduce) return; const l = st.l, g = this.g; g.globalCompositeOperation = 'screen';
      for (const p of st.ps) {
        if (p.wait > 0) { p.wait -= dt; if (p.wait <= 0) { const pos = l.in === 'puddles' ? (() => { const pd = pickPuddle(this.geo.puddles); const a = rnd(Math.PI * 1.1, Math.PI * 1.9); return [pd.c[0] + Math.cos(a) * pd.r[0] * .82, pd.c[1] + Math.sin(a) * pd.r[1] * .82]; })() : samplePoly(l.area); p.x = pos[0]; p.y = pos[1]; p.age = 0; p.life = rnd(.9, 1.4); p.rot = rnd(-.25, .25); } continue; }
        p.age += dt; const k = p.age / p.life; if (k >= 1) { p.wait = rnd(1, 3.5); continue; }
        const sz = this.P(l.size) * (.6 + .5 * this.depth(p.y)) * 6.5 * Math.sin(Math.PI * k);
        g.globalAlpha = Math.sin(Math.PI * k); g.save(); g.translate(this.X(p.x), this.Y(p.y)); g.rotate(p.rot + k * .3); g.drawImage(SPR.glint, -sz / 2, -sz / 2, sz, sz); g.restore();
      }
    }
    clipPuddle(pd) { const g = this.g; g.beginPath(); g.ellipse(this.X(pd.c[0]), this.Y(pd.c[1]), pd.r[0] * ART_W * this.s, pd.r[1] * ART_H * this.s, 0, 0, 7); g.clip(); }
    draw_shimmer(st) {
      const l = st.l, g = this.g; if (!this.geo.puddles) return; g.globalCompositeOperation = 'screen';
      for (const p of st.ps) {
        const pd = p.pud; g.save(); this.clipPuddle(pd);
        const k = this.reduce ? 0 : Math.sin(this.t * p.sp * 2 * Math.PI + p.ph), cx = this.X(pd.c[0] + k * pd.r[0] * .55), cy = this.Y(pd.c[1] - pd.r[1] * .15), rx = pd.r[0] * ART_W * this.s * .35, ry = pd.r[1] * ART_H * this.s * .55;
        const gr = g.createRadialGradient(cx, cy, 0, cx, cy, rx); gr.addColorStop(0, l.color + 'aa'); gr.addColorStop(1, l.color + '00');
        g.globalAlpha = .45; g.fillStyle = gr; g.setTransform(g.getTransform().scale(1, 1)); g.beginPath(); g.ellipse(cx, cy, rx, ry, 0, 0, 7); g.fill(); g.restore();
      }
    }
    ring(pd, x, y, k, strength = 1) {
      k = Math.max(0, Math.min(1, k)); if (k >= 1) return;
      const g = this.g, dep = this.depth(y), ratio = pd ? (pd.r[1] * ART_H) / (pd.r[0] * ART_W) : .22 + .12 * dep;
      const R = this.P(70) * dep * ease(Math.min(1, k)) + this.P(2), a = Math.min(1, Math.pow(1 - k, 1.3) * 1.1 * strength);
      g.lineWidth = Math.max(1, this.P(3) * dep);
      g.strokeStyle = `rgba(255,255,255,${a})`; g.beginPath(); g.ellipse(this.X(x), this.Y(y), R, R * ratio, 0, 0, 7); g.stroke();
      g.strokeStyle = `rgba(70,80,100,${a * .35})`; g.beginPath(); g.ellipse(this.X(x), this.Y(y) + g.lineWidth, R * .96, R * ratio * .96, 0, 0, 7); g.stroke();
    }
    draw_ripple(st, dt) {
      if (this.reduce || !this.geo.puddles) return; const l = st.l; st.list = st.list || [];
      st.next -= dt; if (st.next <= 0) { const pd = pickPuddle(this.geo.puddles), [x, y] = sampleEllipse(pd, .6); st.list.push({ pd, x, y, t: 0 }); st.next = pickRange(l.every); }
      st.list = st.list.filter(r => (r.t += dt) < 1.6);
      for (const r of st.list) { this.g.save(); this.clipPuddle(r.pd); this.ring(r.pd, r.x, r.y, r.t / 1.3); if (r.t > .22) this.ring(r.pd, r.x, r.y, (r.t - .22) / 1.3, .6); this.g.restore(); }
    }
    landing(x, y) {   // what a falling drop meets at (x, y): a puddle (ripple), wet floor (splash) or nothing
      const pd = (this.geo.puddles || []).find(p => inEllipse(x, y, p, .95));
      if (pd) return { pd };
      if (this.geo.floor && inPoly(x, y, this.geo.floor)) return { floor: true };
      return null;
    }
    drawDrop(x, y, v) {
      const g = this.g, len = this.P(10) + Math.min(this.P(40), v * .03), w = this.P(3);
      const lg = g.createLinearGradient(0, y - len, 0, y); lg.addColorStop(0, 'rgba(225,238,255,0)'); lg.addColorStop(1, 'rgba(240,248,255,.9)');
      g.fillStyle = lg; g.beginPath(); g.ellipse(this.X(x), y - len / 2, w, len / 2, 0, 0, 7); g.fill();
    }
    draw_drip(st, dt) {
      if (this.reduce) return; const l = st.l, g = this.g, p = st.ps[0];
      if (p.state === 'wait') { p.wait -= dt; p.grow = Math.min(1, p.grow + dt * .8); g.globalAlpha = .75 * p.grow; const r = this.P(3.2) * p.grow; g.drawImage(SPR.bead, this.X(p.x) - r, this.Y(p.y) + r * .2 - r, r * 2, r * 2); if (p.wait <= 0) { p.state = 'fall'; p.sy = this.Y(p.y); p.v = 0; } return; }
      if (p.state === 'fall') {
        p.v += this.H * 2.4 * dt; p.sy += p.v * dt; const end = this.Y(l.stop ?? l.land);
        if (p.sy >= end) { const at = this.toArt(this.X(p.x), end); const hit = l.land != null ? this.landing(at[0], at[1]) : null; if (hit) { p.state = 'hit'; p.hit = hit; p.t = 0; p.hy = at[1]; p.bits = Array.from({ length: 3 }, () => ({ vx: rnd(-1, 1), vy: rnd(-1.4, -.7) })); } else Object.assign(p, this.drop(l)); return; }
        this.drawDrop(p.x, p.sy, p.v); return;
      }
      p.t += dt; if (p.t > 1.4) { Object.assign(p, this.drop(l)); return; }
      if (p.hit.pd) { g.save(); this.clipPuddle(p.hit.pd); this.ring(p.hit.pd, p.x, p.hy, p.t / 1.2); g.restore(); }
      else this.ring(null, p.x, p.hy, p.t / .7, .45);
      if (p.t < .35) { g.fillStyle = 'rgba(240,248,255,.85)'; for (const b of p.bits) { const k = p.t / .35, x = this.X(p.x) + b.vx * this.P(10) * k, y = this.Y(p.hy) + b.vy * this.P(14) * k + this.P(30) * k * k; g.globalAlpha = 1 - k; g.beginPath(); g.arc(x, y, this.P(1.3), 0, 7); g.fill(); } }
    }
    draw_rain(st, dt) {
      if (this.reduce) return; const l = st.l, g = this.g, hz = this.geo.horizon ?? .5;
      st.ps = st.ps || []; st.next = (st.next ?? 0) - dt;
      if (st.next <= 0 && st.ps.length < this.n(l.count)) {   // aim each drop at a real spot: puddle (ripple), floor (splash)
        const toPud = this.geo.puddles && Math.random() < (l.puddleShare ?? .55);
        const [tx, ty] = toPud ? sampleEllipse(pickPuddle(this.geo.puddles), .7) : samplePoly(this.geo.floor);
        const dep = this.depth(ty), sl = l.slant ?? .12;
        st.ps.push({ tx, ty, dep, y: ty - rnd(.25, .5), sl, t: -1 }); st.next = rnd(.04, .12) / Math.max(.3, this.density);
      }
      g.lineCap = 'round';
      st.ps = st.ps.filter(p => {
        if (p.t < 0) {
          p.y += dt * (1.15 + .6 * p.dep); const x = p.tx - (p.ty - p.y) * p.sl * .5625;
          if (p.y >= p.ty) { p.t = 0; p.hit = this.landing(p.tx, p.ty); return !!p.hit; }
          const len = this.P(34 + 40 * p.dep), X = this.X(x), Y = this.Y(p.y), dx = len * p.sl, a = .35 + .3 * p.dep;
          const lg = g.createLinearGradient(X - dx, Y - len, X, Y); lg.addColorStop(0, 'rgba(230,240,255,0)'); lg.addColorStop(1, `rgba(240,248,255,${a})`);
          g.strokeStyle = lg; g.lineWidth = Math.max(1, this.P(2 + 1.5 * p.dep)); g.beginPath(); g.moveTo(X - dx, Y - len); g.lineTo(X, Y); g.stroke();
          return true;
        }
        p.t += dt; if (p.t > 1.2) return false;
        if (p.hit.pd) { g.save(); this.clipPuddle(p.hit.pd); this.ring(p.hit.pd, p.tx, p.ty, p.t / 1.1, .85); g.restore(); }
        else if (p.t < .3) { g.fillStyle = 'rgba(240,248,255,.8)'; const k = p.t / .3; g.globalAlpha = 1 - k; for (let i = -1; i <= 1; i += 2) { g.beginPath(); g.arc(this.X(p.tx) + i * this.P(9) * k * p.dep, this.Y(p.ty) - this.P(10) * Math.sin(Math.PI * k) * p.dep, this.P(1.6), 0, 7); g.fill(); } g.globalAlpha = 1; }
        return true;
      });
    }
    draw_twinkle(st, dt) {   // string lights / tree lights: warm points that breathe out of step along polylines
      const l = st.l, g = this.g; g.globalCompositeOperation = 'screen';
      if (!st.ps && l.points) st.ps = l.points.map(([x, y]) => ({ x, y, ph: rnd(0, 6.28), sp: rnd(.6, 1.4) * (l.speed || 1) }));
      if (!st.ps) { st.pts = []; for (const line of l.lines) { const segs = []; let tot = 0; for (let i = 0; i + 3 < line.length; i += 2) { const d = Math.hypot(line[i + 2] - line[i], line[i + 3] - line[i + 1]); segs.push([line[i], line[i + 1], line[i + 2], line[i + 3], d]); tot += d; } st.pts.push({ segs, tot }); }
        st.ps = []; const per = this.n(l.count); for (let i = 0; i < per; i++) { const L = st.pts[i % st.pts.length]; let u = rnd(0, L.tot), pt; for (const sg of L.segs) { if (u <= sg[4]) { const k = u / sg[4]; pt = [sg[0] + (sg[2] - sg[0]) * k, sg[1] + (sg[3] - sg[1]) * k]; break; } u -= sg[4]; } st.ps.push({ x: pt[0], y: pt[1], ph: rnd(0, 6.28), sp: rnd(.6, 1.4) }); } }
      if (!st.spr) st.spr = sprite(64, (q, z) => { const r = q.createRadialGradient(z / 2, z / 2, 0, z / 2, z / 2, z / 2); r.addColorStop(0, '#ffffff'); r.addColorStop(.18, l.color); r.addColorStop(1, l.color + '00'); q.fillStyle = r; q.fillRect(0, 0, z, z); });
      for (const p of st.ps) {
        const k = this.reduce ? .5 : .5 + .5 * Math.sin(this.t * p.sp * 2 + p.ph), r = this.P(l.size) * (.75 + .5 * k);
        g.globalAlpha = .35 + .65 * k; g.drawImage(st.spr, this.X(p.x) - r, this.Y(p.y) - r, r * 2, r * 2);
      }
    }
    draw_railbeads(st, dt) {
      const l = st.l, g = this.g, [x0, y0, x1, y1] = l.line;
      for (const b of st.ps) {
        const y = y0 + (y1 - y0) * (b.x - x0) / (x1 - x0), sx = this.X(b.x), sy = this.Y(y) + this.P(3);
        if (b.fall) {
          b.fall.v += this.H * 2.4 * dt; b.fall.y += b.fall.v * dt;
          if (b.fall.y >= this.Y(l.stop)) { b.fall = null; b.wait = pickRange(l.every); } else { this.drawDrop(b.x, b.fall.y, b.fall.v); }
          continue;
        }
        b.ph += dt; if (!this.reduce) { b.wait -= dt; if (b.wait <= 0) { b.fall = { y: sy, v: 0 }; continue; } }
        const tw = .55 + .45 * Math.max(0, Math.sin(b.ph * 1.3)) ** 6, r = this.P(3);
        g.globalAlpha = .8; g.drawImage(SPR.bead, sx - r, sy - r, r * 2, r * 2);
        if (tw > .7) { g.globalCompositeOperation = 'screen'; g.globalAlpha = (tw - .7) * 2.5; const z = this.P(28); g.drawImage(SPR.glint, sx - z / 2, sy - z / 2, z, z); g.globalCompositeOperation = 'source-over'; }
      }
    }
  }
  window.TitleFX = TitleFX;
})();
