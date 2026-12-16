// Records every in-game sound to webm for the sound package page: node tools/game-page/soundpack_rec.js OUT_DIR docs/design/sfx/pack-jobs.json [name-prefix] (game server on :8765)
const { chromium } = require('playwright'); const fs = require('fs');
const out = process.argv[2];
(async () => {
  const b = await chromium.launch({ args: ['--autoplay-policy=no-user-gesture-required'] });
  const p = await b.newPage({ viewport: { width: 390, height: 844 } }); const errs = []; p.on('pageerror', e => errs.push(e.message));
  await p.goto('http://127.0.0.1:8765/index.html?auto=0&novn&nopace&notitle&noftue'); await p.waitForTimeout(3000);
  const list = await p.evaluate(async () => {
    const s = __snd(); s.A.c || s.phone('x'); await new Promise(z=>setTimeout(z,300)); const A = s.A; s.BGM.stop(0); await s.phoneLoad(); await s.kitLoad();
    const dst = A.c.createMediaStreamDestination(); A.comp.connect(dst); window.__dst = dst;
    return { sfx: Object.keys(s.sfx) };
  });
  console.log('sfx', list.sfx.join(' '));
  const rec = async (name, code, ms) => {
    const b64 = await p.evaluate(async ({ code, ms }) => {
      const s = __snd(); s.BGM.stop(0);
      const r = new MediaRecorder(window.__dst.stream, { mimeType: 'audio/webm' }); const parts = []; r.ondataavailable = e => parts.push(e.data);
      r.start(); await new Promise(z => setTimeout(z, 120)); (new Function('s', code))(s);
      await new Promise(z => setTimeout(z, ms)); r.stop(); await new Promise(z => r.onstop = z);
      const buf = await new Blob(parts).arrayBuffer(); let bs = ''; const u = new Uint8Array(buf); for (let i = 0; i < u.length; i += 8192) bs += String.fromCharCode.apply(null, u.subarray(i, i + 8192)); return btoa(bs);
    }, { code, ms });
    fs.writeFileSync(`${out}/${name}.webm`, Buffer.from(b64, 'base64'));
  };
  const jobs = JSON.parse(fs.readFileSync(process.argv[3]));
  for (const [name, code, ms] of jobs.filter(x => !process.argv[4] || x[0].startsWith(process.argv[4]))) { await rec(name, code, ms); process.stdout.write(name + ' '); }
  console.log('\n', errs.join('|') || 'noerr'); await b.close();
})();
