// Генерация иконки запуска (PNG для API 24-25). Без зависимостей: свой PNG-энкодер.
const fs = require('fs');
const zlib = require('zlib');
const path = require('path');

const CRC_TABLE = (() => {
  const t = new Int32Array(256);
  for (let n = 0; n < 256; n++) {
    let c = n;
    for (let k = 0; k < 8; k++) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    t[n] = c;
  }
  return t;
})();

function crc32(buf) {
  let c = 0xffffffff;
  for (let i = 0; i < buf.length; i++) c = CRC_TABLE[(c ^ buf[i]) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
  const len = Buffer.alloc(4);
  len.writeUInt32BE(data.length, 0);
  const body = Buffer.concat([Buffer.from(type, 'ascii'), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(body), 0);
  return Buffer.concat([len, body, crc]);
}

function writePng(file, w, h, rgba) {
  const raw = Buffer.alloc((w * 4 + 1) * h);
  for (let y = 0; y < h; y++) {
    raw[y * (w * 4 + 1)] = 0;
    rgba.copy(raw, y * (w * 4 + 1) + 1, y * w * 4, (y + 1) * w * 4);
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(w, 0);
  ihdr.writeUInt32BE(h, 4);
  ihdr[8] = 8; ihdr[9] = 6; ihdr[10] = 0; ihdr[11] = 0; ihdr[12] = 0;
  const png = Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk('IHDR', ihdr),
    chunk('IDAT', zlib.deflateSync(raw, { level: 9 })),
    chunk('IEND', Buffer.alloc(0)),
  ]);
  fs.writeFileSync(file, png);
}

const mix = (a, b, t) => a + (b - a) * t;

// Цвета
const BG1 = [0xfa, 0xfe, 0xff];
const BG2 = [0xdf, 0xef, 0xf3];
const INK = [0x0b, 0x4a, 0x56];

function render(size) {
  const rgba = Buffer.alloc(size * size * 4);
  const S = size;
  const cx = S * 0.5, cy = S * 0.5;
  const R = S * 0.268;            // радиус глобуса
  const ring = S * 0.026;         // толщина кольца
  const inner = S * 0.021;        // толщина меридианов
  const radius = S * 0.225;       // скругление фона (для старых лаунчеров)
  const SS = 4;

  const insideRound = (x, y) => {
    const dx = Math.max(radius - x, 0, x - (S - radius));
    const dy = Math.max(radius - y, 0, y - (S - radius));
    if (dx === 0 || dy === 0) return true;
    return dx * dx + dy * dy <= radius * radius;
  };

  // расстояние до эллипса (приближение): нормализуем
  const ellipseDist = (x, y, rx, ry) => {
    const nx = (x - cx) / rx, ny = (y - cy) / ry;
    const k = Math.sqrt(nx * nx + ny * ny);
    if (k === 0) return -Math.min(rx, ry);
    const gx = nx / rx, gy = ny / ry;
    const g = Math.sqrt(gx * gx + gy * gy);
    return ((k - 1) / g) * 1.0;
  };

  for (let y = 0; y < S; y++) {
    for (let x = 0; x < S; x++) {
      let r = 0, g = 0, b = 0, a = 0;
      for (let sy = 0; sy < SS; sy++) {
        for (let sx = 0; sx < SS; sx++) {
          const px = x + (sx + 0.5) / SS;
          const py = y + (sy + 0.5) / SS;
          let cr = 0, cg = 0, cb = 0, ca = 0;

          if (insideRound(px, py)) {
            // фон: диагональный градиент + мягкое свечение в центре
            const t = Math.min(1, Math.max(0, (px / S) * 0.45 + (py / S) * 0.55));
            cr = mix(BG1[0], BG2[0], t);
            cg = mix(BG1[1], BG2[1], t);
            cb = mix(BG1[2], BG2[2], t);
            const d = Math.hypot(px - cx, py - cy) / (S * 0.62);
            const glow = Math.max(0, 1 - d) ** 2;
            cr = mix(cr, INK[0], glow * 0.05);
            cg = mix(cg, INK[1], glow * 0.06);
            cb = mix(cb, INK[2], glow * 0.07);
            ca = 255;

            // внешнее «аура»-кольцо
            const dd = Math.hypot(px - cx, py - cy);
            const aura = 1 - Math.min(1, Math.abs(dd - R * 1.36) / (S * 0.007) * 1.4);
            if (aura > 0) {
              const al = aura * 0.22;
              cr = mix(cr, INK[0], al); cg = mix(cg, INK[1], al); cb = mix(cb, INK[2], al);
            }

            // глобус
            let ink = 0;
            ink = Math.max(ink, 1 - Math.min(1, Math.abs(dd - R) / ring * 1.6));
            const e1 = Math.abs(ellipseDist(px, py, R, R * 0.44));
            const e2 = Math.abs(ellipseDist(px, py, R * 0.44, R));
            const m = Math.min(e1, e2);
            ink = Math.max(ink, (1 - Math.min(1, m / inner * 1.6)) * 0.82);
            // линия экватора/меридиана не должна выходить за кольцо
            if (dd > R + ring * 0.5) ink *= 0.0;
            if (ink > 0) {
              const al = Math.min(1, ink);
              cr = mix(cr, INK[0], al);
              cg = mix(cg, INK[1], al);
              cb = mix(cb, INK[2], al);
            }
          }
          r += cr * ca; g += cg * ca; b += cb * ca; a += ca;
        }
      }
      const n = SS * SS;
      const idx = (y * S + x) * 4;
      if (a > 0) {
        rgba[idx] = Math.min(255, Math.round(r / a));
        rgba[idx + 1] = Math.min(255, Math.round(g / a));
        rgba[idx + 2] = Math.min(255, Math.round(b / a));
      }
      rgba[idx + 3] = Math.round(a / n);
    }
  }
  return rgba;
}

const out = path.join(__dirname, '..', 'app', 'res');
const sizes = {
  'mipmap-mdpi': 48,
  'mipmap-hdpi': 72,
  'mipmap-xhdpi': 96,
  'mipmap-xxhdpi': 144,
  'mipmap-xxxhdpi': 192,
};
for (const [dir, size] of Object.entries(sizes)) {
  const d = path.join(out, dir);
  fs.mkdirSync(d, { recursive: true });
  writePng(path.join(d, 'ic_launcher.png'), size, size, render(size));
  console.log(dir, size);
}
