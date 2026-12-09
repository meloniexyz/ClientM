// Interface sounds, made with Web Audio so the launcher ships no sound files. Each kind of action has its
// own voice (a wooden tick, a pluck, a chime, a breath of air, a low hum) so they can be told apart by ear,
// and repeats vary a little in pitch. window.sfx.<name>() plays one; nothing plays while muted.
(function () {
  const KEY = 'clientm_muted';
  let muted = false;
  try {
    muted = localStorage.getItem(KEY) === '1';
  } catch (_) {}
  let ctx = null;
  let out = null;
  let hiss = null;

  function ready() {
    if (muted) return false;
    if (!ctx) {
      ctx = new AudioContext();
      const soft = ctx.createBiquadFilter();
      soft.type = 'lowpass';
      soft.frequency.value = 5000;
      out = ctx.createGain();
      out.gain.value = 0.5;
      out.connect(soft).connect(ctx.destination);
      // One second of white noise, reused by air().
      hiss = ctx.createBuffer(1, ctx.sampleRate, ctx.sampleRate);
      const d = hiss.getChannelData(0);
      for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
    }
    if (ctx.state === 'suspended') ctx.resume();
    return true;
  }

  // Fades a gain in over `attack` seconds and out by `end`.
  function envelope(level, t, end, attack) {
    const g = ctx.createGain();
    g.gain.setValueAtTime(0.0001, t);
    g.gain.exponentialRampToValueAtTime(level, t + attack);
    g.gain.exponentialRampToValueAtTime(0.0001, end);
    g.connect(out);
    return g;
  }

  // A pitched voice: wave shape, gliding from one frequency to another over `ms`, starting `at` ms from now.
  function note(shape, from, to, ms, level, at, attack) {
    if (!ready()) return;
    const t = ctx.currentTime + (at || 0) / 1000;
    const end = t + ms / 1000;
    const osc = ctx.createOscillator();
    osc.type = shape;
    osc.frequency.setValueAtTime(from, t);
    osc.frequency.exponentialRampToValueAtTime(to, end);
    osc.connect(envelope(level, t, end, attack || 0.008));
    osc.start(t);
    osc.stop(end + 0.02);
  }

  // A breath of filtered noise whose colour sweeps from one frequency to another.
  function air(from, to, ms, level) {
    if (!ready()) return;
    const t = ctx.currentTime;
    const end = t + ms / 1000;
    const src = ctx.createBufferSource();
    src.buffer = hiss;
    const band = ctx.createBiquadFilter();
    band.type = 'bandpass';
    band.Q.value = 1.4;
    band.frequency.setValueAtTime(from, t);
    band.frequency.exponentialRampToValueAtTime(to, end);
    src.connect(band).connect(envelope(level, t, end, ms / 3000));
    src.start(t);
    src.stop(end + 0.02);
  }

  // A few percent up or down, so the same button never sounds exactly the same twice.
  const vary = (f) => f * (0.96 + Math.random() * 0.08);
  // Steps of a pentatonic scale: a row of chips plays upwards from left to right, each one its own note.
  const SCALE = [0, 2, 4, 7, 9, 12, 14, 16, 19, 21];
  const step = (i, base) => (base || 587) * Math.pow(2, SCALE[Math.min(i || 0, SCALE.length - 1)] / 12);

  window.sfx = {
    // Plain buttons: a short low wooden tick.
    tap: () => note('triangle', vary(210), 120, 55, 0.3),
    // Chips: a bright pluck with a faint octave on top, higher for each chip along the row.
    // A long row (the theme cards) passes a lower starting note, so its last pluck is still gentle.
    select: (i, base) => (note('triangle', step(i, base), step(i, base), 170, 0.14), note('sine', step(i, base) * 2, step(i, base) * 2, 90, 0.05)),
    // The theme switch: a two-note chime, falling into dark and rising into light.
    dark: () => (note('sine', 880, 880, 160, 0.11), note('sine', 587, 587, 320, 0.11, 90)),
    light: () => (note('sine', 587, 587, 160, 0.11), note('sine', 880, 880, 320, 0.11, 90)),
    // Sound switched back on: a single clear bell.
    unmute: () => (note('sine', 1047, 1047, 380, 0.1), note('sine', 2093, 2093, 200, 0.03)),
    // Dialogs: air moving up as one opens, down as it closes.
    open: () => air(500, 2600, 220, 0.5),
    close: () => air(2200, 450, 180, 0.35),
    // Errors: two low, slightly rough hums.
    error: () => (note('sawtooth', 150, 140, 140, 0.09, 0, 0.02), note('sawtooth', 118, 108, 240, 0.09, 150, 0.02)),
    // Play: a rising chord that rings out.
    play: () => [392, 523, 659, 784].forEach((f, i) => note(i < 3 ? 'triangle' : 'sine', f, f, 520 - i * 60, 0.1, i * 75)),
    muted: () => muted,
    setMuted(on) {
      muted = !!on;
      try {
        localStorage.setItem(KEY, muted ? '1' : '0');
      } catch (_) {}
    },
  };
})();
