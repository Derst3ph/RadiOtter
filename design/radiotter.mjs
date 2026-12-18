// Erzeugt Titelbilder (PNG) und Intro-Videos (MP4) für RadiOtter mit dem installierten Edge.
// Aufruf: node radiotter.mjs
import { spawn } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";

const HERE = path.dirname(fileURLToPath(import.meta.url));

// Läuft im Browser.
function studio(soundBase64) {
  const W = 1280, H = 720;
  const THEMES = {
    Hell: { bg: ["#dad3fb", "#dfe6fb", "#d3e9fa"], name: "#1b1836", accent: "#5b3fd6", tick: "#6d5bd0", band: "#5533c9" },
    Dunkel: { bg: ["#2b2450", "#1b1a38", "#182845"], name: "#f4f2ff", accent: "#a99bff", tick: "#8a85c9", band: "#a99bff" },
  };
  const shape = (g, d, fill, stroke, width) => {
    const p = new Path2D(d);
    if (fill) { g.fillStyle = fill; g.fill(p); }
    if (stroke) { g.strokeStyle = stroke; g.lineWidth = width; g.lineCap = "round"; g.lineJoin = "round"; g.stroke(p); }
  };
  const oval = (g, x, y, rx, ry, fill) => { g.fillStyle = fill; g.beginPath(); g.ellipse(x, y, rx, ry, 0, 0, 7); g.fill(); };

  // Der Otter mit Kopfhörern, gezeichnet auf 240 x 240.
  function otter(g, t) {
    const fur = "#9a6240", deep = "#6e4129", cream = "#f6e3c8", ink = "#24161a";
    // Flacher, breiter Kopf mit kleinen seitlichen Ohren und breiter Schnauze: typisch Otter.
    for (const x of [62, 178]) { oval(g, x, 72, 19, 19, fur); oval(g, x, 73, 9, 9, deep); }
    shape(g, "M120 66 C186 66 214 108 214 146 C214 194 172 214 120 214 C68 214 26 194 26 146 C26 108 54 66 120 66 Z", fur);
    shape(g, "M120 132 C146 118 196 132 192 166 C188 196 156 206 120 206 C84 206 52 196 48 166 C44 132 94 118 120 132 Z", cream);
    for (const x of [86, 154]) { oval(g, x, 112, 9, 10, ink); oval(g, x + 3, 108, 3.2, 3.2, "#fff"); }
    shape(g, "M101 137 C101 126 139 126 139 137 C139 144 128 151 120 151 C112 151 101 144 101 137 Z", ink);
    shape(g, "M120 151 L120 163 M98 162 C102 176 116 176 120 163 C124 176 138 176 142 162", null, ink, 5);
    shape(g, "M78 154 L14 144 M78 165 L12 166 M80 176 L22 189 M162 154 L226 144 M162 165 L228 166 M160 176 L218 189", null, "#c9a27e", 4);
    const band = g.fillStyleBand;
    shape(g, "M28 130 C20 -14 220 -14 212 130", null, band, 15);
    for (const x of [12, 194]) {
      g.fillStyle = band; g.beginPath(); g.roundRect(x, 104, 34, 68, 16); g.fill();
      g.fillStyle = "#ffb61c"; g.beginPath(); g.roundRect(x + 12, 118, 10, 40, 5); g.fill();
    }
    // Funkwellen neben den Muscheln.
    if (t !== undefined) {
      for (let i = 0; i < 2; i++) {
        const a = Math.max(0, Math.min(1, (t - 0.95 - i * 0.16) * 5)) * (t < 1.75 ? 1 : Math.max(0.35, 1 - (t - 1.75) * 3));
        g.globalAlpha = a; g.strokeStyle = "#ffb61c"; g.lineWidth = 7; g.lineCap = "round";
        for (const [cx, from] of [[30, Math.PI * 0.82], [210, -Math.PI * 0.18]]) {
          g.beginPath(); g.arc(cx, 134, 34 + i * 17, from, from + Math.PI * 0.36); g.stroke();
        }
        g.globalAlpha = 1;
      }
    }
  }

  const FONT = 'italic 700 154px "LogoSchrift"';
  function wordWidth(g) { g.font = FONT; return g.measureText("RadiOtter").width; }
  function word(g, x, y, theme) {
    g.font = FONT; g.textBaseline = "middle"; g.letterSpacing = "-3px";
    g.lineWidth = 4; g.lineJoin = "round";
    g.fillStyle = g.strokeStyle = theme.name; g.fillText("Radi", x, y); g.strokeText("Radi", x, y);
    const rest = x + g.measureText("Radi").width;
    g.fillStyle = g.strokeStyle = theme.accent; g.fillText("Otter", rest, y); g.strokeText("Otter", rest, y);
  }

  function mark(g, x, y, size, theme, t) {
    g.save(); g.translate(x, y); g.scale(size / 240, size / 240);
    g.fillStyleBand = theme.band; otter(g, t); g.restore();
  }

  function logo(name) {
    const theme = THEMES[name], c = document.createElement("canvas"), g = c.getContext("2d");
    g.letterSpacing = "-3px";
    const text = wordWidth(g);
    c.width = Math.ceil(250 + 36 + text + 24); c.height = 250;
    mark(g, 5, 8, 240, theme);
    word(g, 286, 140, theme);
    return c.toDataURL("image/png");
  }

  function symbol() {
    const c = document.createElement("canvas"); c.width = c.height = 1024;
    mark(c.getContext("2d"), 32, 32, 960, THEMES.Hell);
    return c.toDataURL("image/png");
  }

  const clamp = v => Math.max(0, Math.min(1, v));
  const ease = v => 1 - (1 - clamp(v)) ** 3;
  const pop = v => { const k = clamp(v) - 1; return 1 + 2.7 * k ** 3 + 1.7 * k ** 2; };

  function frame(g, name, t) {
    const theme = THEMES[name];
    const bg = g.createLinearGradient(0, 0, W, H);
    theme.bg.forEach((c, i) => bg.addColorStop(i / 2, c));
    g.fillStyle = bg; g.fillRect(0, 0, W, H);

    // Senderskala mit wandernder Nadel, wie beim Suchen.
    const scale = 1 - ease((t - 0.55) / 0.25);
    if (scale > 0) {
      g.globalAlpha = scale * ease(t / 0.12);
      g.fillStyle = theme.tick;
      for (let i = 0; i < 27; i++) {
        const h = i % 5 === 0 ? 34 : 16;
        g.fillRect(380 + i * 20, 360 - h / 2, 3, h);
      }
      g.fillStyle = "#ffb61c"; g.fillRect(380 + 520 * ease(t / 0.55), 334, 7, 52);
      g.globalAlpha = 1;
    }
    if (t < 0.45) return;

    g.letterSpacing = "-3px";
    const size = 270, gap = 90, text = wordWidth(g);
    const total = size + gap + text, fit = Math.min(1, 1120 / total);
    const move = ease((t - 1.0) / 0.45);
    // Erst steht der Otter in der Mitte, dann rückt er nach links und macht dem Namen Platz.
    const left = (W - total * fit) / 2;
    const x = (W - size * fit) / 2 * (1 - move) + left * move;
    const s = size * fit * pop((t - 0.45) / 0.45);
    g.globalAlpha = ease((t - 0.45) / 0.15);
    mark(g, x + (size * fit - s) / 2, 360 - s / 2 - 6, s, theme, t);
    g.globalAlpha = 1;
    if (move > 0) {
      g.save();
      const wx = left + (size + gap) * fit;
      g.beginPath(); g.rect(wx - 10, 0, (text + 30) * fit * ease((t - 1.05) / 0.5), H); g.clip();
      g.translate(wx, 366); g.scale(fit, fit);
      word(g, 0, 0, theme);
      g.restore();
    }
  }

  // MP4 aus fertig kodierten Spuren: je Spur ein zusammenhängender Datenblock.
  function mp4(tracks) {
    const u8 = (...p) => { const a = p.map(x => typeof x === "string" ? new TextEncoder().encode(x) : new Uint8Array(x)); const out = new Uint8Array(a.reduce((n, x) => n + x.length, 0)); let o = 0; for (const x of a) { out.set(x, o); o += x.length; } return out; };
    const n = (v, bytes = 4) => Array.from({ length: bytes }, (_, i) => (v / 2 ** (8 * (bytes - 1 - i))) & 255);
    const zero = len => new Uint8Array(len);
    const box = (type, ...p) => { const body = u8(...p); return u8(n(body.length + 8), type, body); };
    const full = (type, flags, ...p) => box(type, n(flags), ...p);
    const matrix = u8(n(0x10000), zero(12), n(0x10000), zero(12), n(0x40000000));
    const descriptor = (tag, ...p) => { const body = u8(...p); return u8([tag, body.length], body); };
    const entry = t => t.video
      ? box("avc1", zero(6), n(1, 2), zero(16), n(W, 2), n(H, 2), n(0x480000), n(0x480000), zero(4), n(1, 2), zero(32), n(24, 2), [255, 255], box("avcC", t.config))
      : box("mp4a", zero(6), n(1, 2), zero(8), n(1, 2), n(16, 2), zero(4), n(t.timescale, 2), zero(2),
          full("esds", 0, descriptor(3, n(0, 2), [0], descriptor(4, [0x40, 0x15], n(0, 3), n(128000), n(128000), descriptor(5, t.config)), descriptor(6, [2]))));
    const trak = (t, i, offset) => {
      const duration = t.samples.length * t.step;
      const stbl = box("stbl",
        full("stsd", 0, n(1), entry(t)),
        full("stts", 0, n(1), n(t.samples.length), n(t.step)),
        t.video ? full("stss", 0, n(t.samples.filter(s => s.key).length), ...t.samples.flatMap((s, k) => s.key ? [n(k + 1)] : [])) : zero(0),
        full("stsc", 0, n(1), n(1), n(t.samples.length), n(1)),
        full("stsz", 0, n(0), n(t.samples.length), ...t.samples.map(s => n(s.data.length))),
        full("stco", 0, n(1), n(offset)));
      return box("trak",
        full("tkhd", 3, zero(8), n(i + 1), zero(4), n(duration / t.timescale * 1000), zero(8), zero(4), n(t.video ? 0 : 0x100, 2), zero(2), matrix, n(t.video ? W * 65536 : 0), n(t.video ? H * 65536 : 0)),
        box("mdia",
          full("mdhd", 0, zero(8), n(t.timescale), n(duration), n(0x55c4, 2), zero(2)),
          full("hdlr", 0, zero(4), t.video ? "vide" : "soun", zero(13)),
          box("minf",
            t.video ? full("vmhd", 1, zero(8)) : full("smhd", 0, zero(4)),
            box("dinf", full("dref", 0, n(1), full("url ", 1))),
            stbl)));
    };
    const ftyp = box("ftyp", "isom", n(512), "isomiso2avc1mp41");
    const data = tracks.map(t => u8(...t.samples.map(s => s.data)));
    let offset = ftyp.length + 8;
    const offsets = data.map(d => { const at = offset; offset += d.length; return at; });
    const mdat = box("mdat", ...data);
    const length = Math.max(...tracks.map(t => t.samples.length * t.step / t.timescale));
    const moov = box("moov",
      full("mvhd", 0, zero(8), n(1000), n(length * 1000), n(0x10000), n(0x100, 2), zero(10), matrix, zero(24), n(tracks.length + 1)),
      ...tracks.map((t, i) => trak(t, i, offsets[i])));
    return u8(ftyp, mdat, moov);
  }

  async function video(name) {
    const c = document.createElement("canvas"); c.width = W; c.height = H;
    const g = c.getContext("2d");
    const picture = { video: true, timescale: 30000, step: 1000, samples: [] };
    const tone = { video: false, timescale: 44100, step: 1024, samples: [] };
    const collect = track => ({
      output: (chunk, meta) => {
        if (meta?.decoderConfig?.description) track.config = new Uint8Array(meta.decoderConfig.description.slice(0));
        const data = new Uint8Array(chunk.byteLength); chunk.copyTo(data);
        track.samples.push({ data, key: chunk.type === "key" });
      },
      error: e => { throw e; },
    });
    const pictures = new VideoEncoder(collect(picture));
    pictures.configure({ codec: "avc1.640028", width: W, height: H, bitrate: 3_000_000, framerate: 30, latencyMode: "realtime", avc: { format: "avc" } });
    for (let i = 0; i < 60; i++) {
      frame(g, name, (i + 1) / 30);
      const shot = new VideoFrame(c, { timestamp: Math.round(i * 1e6 / 30) });
      pictures.encode(shot, { keyFrame: i % 30 === 0 });
      shot.close();
      await new Promise(r => setTimeout(r, 15));
    }
    await pictures.flush();
    const audio = new AudioContext({ sampleRate: 44100 });
    const sound = await audio.decodeAudioData(Uint8Array.from(atob(soundBase64), ch => ch.charCodeAt(0)).buffer);
    const samples = sound.getChannelData(0).slice(0, 88200);
    const tones = new AudioEncoder(collect(tone));
    tones.configure({ codec: "mp4a.40.2", sampleRate: 44100, numberOfChannels: 1, bitrate: 128000 });
    const data = new AudioData({ format: "f32-planar", sampleRate: 44100, numberOfFrames: samples.length, numberOfChannels: 1, timestamp: 0, data: samples });
    tones.encode(data);
    data.close();
    await tones.flush();
    const bytes = mp4([picture, tone]);
    return await new Promise(r => { const f = new FileReader(); f.onload = () => r(f.result); f.readAsDataURL(new Blob([bytes], { type: "video/mp4" })); });
  }

  // Kontrollbild: sechs Zeitpunkte nebeneinander.
  function sheet(name) {
    const c = document.createElement("canvas"); c.width = 1280; c.height = 480;
    const one = document.createElement("canvas"); one.width = W; one.height = H;
    [0.3, 0.7, 0.95, 1.25, 1.55, 2].forEach((t, i) => {
      frame(one.getContext("2d"), name, t);
      c.getContext("2d").drawImage(one, (i % 3) * 427, Math.floor(i / 3) * 240, 427, 240);
    });
    return c.toDataURL("image/png");
  }
  window.studio = { logo, symbol, video, sheet };
}

const profile = fs.mkdtempSync(path.join(os.tmpdir(), "radiotter-"));
const sound = fs.readFileSync(path.join(HERE, "Startton-A-Kino.wav")).toString("base64");
const page = path.join(profile, "studio.html");
fs.writeFileSync(page, "<!doctype html><meta charset=utf-8><body></body>");
const edge = spawn("C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe",
  ["--headless=new", "--mute-audio", "--autoplay-policy=no-user-gesture-required", "--remote-debugging-port=9335",
   "--user-data-dir=" + profile, "file:///" + page.replaceAll("\\", "/")], { stdio: "ignore" });
const sleep = ms => new Promise(r => setTimeout(r, ms));
let target;
for (let i = 0; i < 40 && !target; i++) {
  await sleep(500);
  try { target = (await (await fetch("http://127.0.0.1:9335/json")).json()).find(x => x.type === "page" && x.url.startsWith("file")); } catch {}
}
const ws = new WebSocket(target.webSocketDebuggerUrl);
await new Promise(r => ws.onopen = r);
await sleep(1500); // die Seite muss fertig geladen sein
let id = 0;
const waiting = new Map();
ws.onmessage = m => { const d = JSON.parse(m.data); if (d.id) waiting.get(d.id)(d); };
const send = (method, params = {}) => new Promise(r => { waiting.set(++id, r); ws.send(JSON.stringify({ id, method, params })); });
const run = async expression => {
  const d = await send("Runtime.evaluate", { expression, awaitPromise: true, returnByValue: true });
  if (d.result.exceptionDetails) throw new Error(d.result.exceptionDetails.exception.description);
  return d.result.result.value;
};
const save = (file, dataUrl) => fs.writeFileSync(path.join(HERE, file), Buffer.from(dataUrl.slice(dataUrl.indexOf(",") + 1), "base64"));

try {
  await run(`(${studio})(${JSON.stringify(sound)})`);
  // Work Sans (freie Lizenz, siehe schrift/) vor dem Zeichnen laden.
  const font = fs.readFileSync(path.join(HERE, "schrift", "WorkSans-BoldItalic.ttf")).toString("base64");
  await run(`new FontFace("LogoSchrift", "url(data:font/ttf;base64,${font})", { style: "italic", weight: "700" }).load().then(f => { document.fonts.add(f); })`);
  for (const name of ["Hell", "Dunkel"]) {
    save(`RadiOtter-Logo-${name}.png`, await run(`studio.logo("${name}")`));
    save(`RadiOtter-Intro-${name}.mp4`, await run(`studio.video("${name}")`));
    if (process.argv[2]) fs.writeFileSync(path.join(process.argv[2], `sheet-${name}.png`), Buffer.from((await run(`studio.sheet("${name}")`)).split(",")[1], "base64"));
  }
  save("RadiOtter-Symbol.png", await run("studio.symbol()"));
} finally {
  await send("Browser.close");
  edge.kill();
}
