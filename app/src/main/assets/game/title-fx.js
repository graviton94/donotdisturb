// The background image and particles share the 1080 × 1920 cover transform.
function mountTitleFx(canvas, layers, { reduced, low }) {
  const ctx = canvas.getContext('2d');
  if (!ctx || !layers.length) return () => {};
  const iw = 1080, ih = 1920;
  const rand = (lo, hi) => lo + Math.random() * (hi - lo);
  const pick = range => rand(range[0], range[1]);
  const motionLayers = new Set(['fall', 'rise', 'drift', 'float', 'glint', 'drip', 'ripple']);
  let raf = 0, last = 0, elapsed = 0, frame = null, records = [], reducedNow, liteNow;
  const rangePoint = area => [rand(area[0], area[2]) * iw, rand(area[1], area[3]) * ih];
  function pointInSpots(spots) {
    const [x, y, w, h] = spots[Math.floor(rand(0, spots.length))];
    return [(x + rand(-w, w)) * iw, (y + rand(-h, h)) * ih];
  }
  function particle(layer) {
    let [x, y] = [0, 0];
    let period = layer.life || 3;
    if (layer.type === 'fall') [x, y] = rangePoint(layer.clip || [0, 0, 1, 1]);
    if (layer.type === 'drift') [x, y] = rangePoint(layer.from);
    if (layer.type === 'float') [x, y] = rangePoint(layer.area);
    if (layer.type === 'rise') { x = (layer.x + rand(-layer.spread, layer.spread)) * iw; y = layer.y * ih; }
    if (layer.type === 'glint') [x, y] = layer.spots ? pointInSpots(layer.spots) : rangePoint(layer.area);
    if (layer.type === 'ripple') [x, y] = pointInSpots(layer.spots);
    if (layer.type === 'drip') {
      const [x0, y0, x1, y1] = layer.edge, p = Math.random();
      x = (x0 + (x1 - x0) * p) * iw;
      y = (y0 + (y1 - y0) * p) * ih;
      period = pick(layer.every) + layer.fall + (layer.ripple ? .48 : 0);
    }
    if (layer.type === 'ripple') period = pick(layer.every) + 1;
    return { x, y, size: layer.size ? pick(layer.size) : 0, speed: layer.speed ? pick(layer.speed) : 0,
      alpha: layer.alpha ? pick(layer.alpha) : 1, phase: rand(0, Math.PI * 2), offset: rand(0, period), period };
  }
  function configure() {
    reducedNow = reduced();
    liteNow = low();
    const density = Math.min(1, frame.width / 540) * (liteNow ? .5 : 1);
    records = layers.map(layer => {
      const base = layer.count || layer.spots?.length || 0;
      const count = Math.round(base * density);
      const moving = motionLayers.has(layer.type);
      return { layer, count, particles: moving && (!reducedNow || layer.type === 'glint')
        ? Array.from({ length: count }, () => particle(layer)) : [] };
    });
    canvas.dataset.particles = String(records.reduce((n, row) => n + row.particles.length, 0));
    canvas.dataset.motion = reducedNow ? 'still' : liteNow ? 'lite' : 'full';
  }
  function size() {
    const { width, height } = canvas.getBoundingClientRect();
    if (!width || !height) return;
    const dpr = Math.min(low() ? 1 : 2, devicePixelRatio || 1);
    const cover = Math.max(width / iw, height / ih);
    frame = { width, height, dpr, cover, x: (width - cover * iw) / 2, y: (height - cover * ih) / 2 };
    canvas.width = Math.round(width * dpr);
    canvas.height = Math.round(height * dpr);
    configure();
    draw();
  }
  function disc(x, y, r) {
    ctx.beginPath();
    ctx.arc(x, y, r, 0, Math.PI * 2);
    ctx.fill();
  }
  function ring(x, y, progress) {
    ctx.globalAlpha = .32 * (1 - progress);
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.ellipse(x, y, 2 + progress * 31, 1 + progress * 8, 0, 0, Math.PI * 2);
    ctx.stroke();
  }
  const fold = (value, limit) => (value % limit + limit) % limit;
  function drawParticle(layer, p) {
    const time = reducedNow ? 0 : elapsed;
    const step = (time + p.offset) % p.period;
    const f = step / p.period;
    ctx.globalAlpha = p.alpha;
    ctx.fillStyle = ctx.strokeStyle = layer.color || '#FFFFFF';
    switch (layer.type) {
      case 'fall': {
        const c = layer.clip || [0, 0, 1, 1];
        const y = c[1] * ih + fold(p.y - c[1] * ih + time * p.speed, (c[3] - c[1]) * ih);
        disc(p.x + Math.sin(p.phase + time) * layer.sway, y, p.size);
        break;
      }
      case 'rise': {
        const [lo, hi] = layer.alpha;
        ctx.globalAlpha = lo + (hi - lo) * Math.sin(Math.PI * f);
        disc(p.x + Math.sin(p.phase + f * 3) * 10, p.y - step * p.speed, p.size * (.6 + f));
        break;
      }
      case 'drift': {
        const x = fold(p.x + time * layer.wind, iw), y = fold(p.y + time * p.speed, ih);
        ctx.save(); ctx.translate(x, y); ctx.rotate(p.phase + (layer.spin ? time * .8 : 0));
        ctx.lineWidth = 1; ctx.strokeStyle = layer.edge || layer.color;
        ctx.beginPath(); ctx.ellipse(0, 0, p.size, p.size * .44, 0, 0, Math.PI * 2); ctx.fill(); ctx.stroke(); ctx.restore();
        break;
      }
      case 'float':
        disc(p.x + Math.cos(p.phase + time * .65) * p.speed * 3, p.y + Math.sin(p.phase + time * .65) * p.speed * 3, p.size);
        break;
      case 'glint': {
        ctx.globalAlpha = reducedNow ? .3 : Math.pow(Math.sin(Math.PI * f), 4) * .72;
        ctx.fillRect(p.x - p.size, p.y - 1, p.size * 2, 2);
        ctx.fillRect(p.x - 1, p.y - p.size, 2, p.size * 2);
        break;
      }
      case 'ripple':
        if (step < 1) ring(p.x, p.y, step);
        break;
      case 'drip': {
        const wait = p.period - layer.fall - (layer.ripple ? .48 : 0);
        if (step < wait) break;
        const fraction = (step - wait) / layer.fall, end = p.y + layer.fall * ih;
        if (fraction < 1) disc(p.x, p.y + (end - p.y) * fraction ** 2, 3);
        else if (layer.ripple) ring(p.x, end, (step - wait - layer.fall) / .48);
        break;
      }
    }
  }
  function draw() {
    if (!frame) return;
    const { dpr, cover, x, y } = frame, s = dpr * cover;
    ctx.setTransform(1, 0, 0, 1, 0, 0);
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    ctx.setTransform(s, 0, 0, s, x * dpr, y * dpr);
    for (const { layer, count, particles } of records) {
      ctx.save();
      if (layer.clip) {
        const [l, t, r, b] = layer.clip;
        ctx.beginPath(); ctx.rect(l * iw, t * ih, (r - l) * iw, (b - t) * ih); ctx.clip();
      }
      const pulse = (range, phase = 0) => reducedNow ? range[0]
        : range[0] + (range[1] - range[0]) * (.5 + .5 * Math.sin(elapsed * 2 * Math.PI / layer.period + phase));
      if (layer.type === 'glow') {
        const cx = layer.x * iw, cy = layer.y * ih, r = layer.r * iw;
        const gradient = ctx.createRadialGradient(cx, cy, 0, cx, cy, r);
        gradient.addColorStop(0, layer.color); gradient.addColorStop(1, layer.color + '00');
        ctx.globalAlpha = pulse(layer.pulse);
        ctx.fillStyle = gradient; ctx.fillRect(cx - r, cy - r, r * 2, r * 2);
      } else if (layer.type === 'flicker') {
        ctx.globalAlpha = pulse(layer.alpha);
        ctx.fillStyle = layer.color;
        ctx.fillRect((layer.x - layer.w / 2) * iw, (layer.y - layer.h / 2) * ih, layer.w * iw, layer.h * ih);
      } else if (layer.type === 'rays') {
        ctx.translate(layer.x * iw, layer.y * ih);
        for (let i = 0; i < count; i++) {
          ctx.save();
          ctx.rotate((layer.angle - layer.spread / 2 + layer.spread * (i + .5) / count) * Math.PI / 180);
          const len = .55 * ih, width = .05 * iw;
          const gradient = ctx.createLinearGradient(0, 0, len, 0);
          gradient.addColorStop(0, layer.color); gradient.addColorStop(1, layer.color + '00');
          ctx.globalAlpha = pulse(layer.alpha, i * 1.7);
          ctx.fillStyle = gradient;
          ctx.beginPath(); ctx.moveTo(0, 0); ctx.lineTo(len, -width); ctx.lineTo(len, width); ctx.closePath(); ctx.fill();
          ctx.restore();
        }
      } else for (const p of particles) drawParticle(layer, p);
      ctx.restore();
    }
  }
  function tick(now) {
    raf = 0;
    if (!frame || document.hidden) { last = 0; return; }
    if (reduced() !== reducedNow || low() !== liteNow) size();
    if (last) elapsed += Math.min(.05, (now - last) / 1000);
    last = now;
    draw();
    if (!reducedNow) raf = requestAnimationFrame(tick);
  }
  function wake() {
    if (raf) cancelAnimationFrame(raf);
    raf = 0; last = 0;
    if (!document.hidden) { size(); if (frame && !reducedNow) raf = requestAnimationFrame(tick); }
  }
  const resize = new ResizeObserver(wake);
  resize.observe(canvas);
  const motion = matchMedia('(prefers-reduced-motion: reduce)');
  motion.addEventListener('change', wake);
  document.addEventListener('visibilitychange', wake);
  wake();
  return () => {
    if (raf) cancelAnimationFrame(raf);
    resize.disconnect();
    motion.removeEventListener('change', wake);
    document.removeEventListener('visibilitychange', wake);
  };
}
