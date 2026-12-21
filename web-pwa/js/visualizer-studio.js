/* VibeMusic PWA — Canvas visualizer studio. */
(() => {
  'use strict';
  const VM = window.VM;
  const MODES = Object.freeze(['OFF', 'BARS', 'MIRRORED_BARS', 'SOUNDCLOUD_WAVE', 'SMOOTH_WAVE', 'RING', 'GLOW_PULSE', 'DOTS']);
  const PALETTE = Object.freeze(['#1ed760', '#ff5500', '#1db954', '#fa243c', '#ffcc00', '#a238ff', '#ffffff', '#00d1ff', '#ff4fa3', '#7cff6b', '#8b8bff', '#ff9f43']);
  let frame = 0, observer = null, canvases = new Set(), phase = 0, lastTime = 0;
  const coverColors = new Map();
  const clamp = (n, min, max) => Math.max(min, Math.min(max, n));
  function colorFor(theme, index, cover) {
    const mode = theme.visualizerColorMode || 'ACCENT';
    if (mode === 'WHITE') return '#ffffff';
    if (mode === 'CUSTOM') return theme.visualizerCustomColor || '#1ed760';
    if (mode === 'COVER' && cover) return cover;
    if (mode === 'GRADIENT') return ['#ff4fa3', theme.visualizerCustomColor || '#1ed760', '#00d1ff'][index % 3];
    return VM.argbToCss(theme.accent || 0xFF1ED760);
  }
  function loadCoverColor(canvas) {
    const url = canvas.dataset.coverUrl || '';
    if (!url || typeof Image === 'undefined') return;
    if (coverColors.has(url)) { canvas.dataset.coverColor = coverColors.get(url); return; }
    const image = new Image();
    image.crossOrigin = 'anonymous';
    image.onload = () => {
      try {
        const sample = document.createElement('canvas'); sample.width = 12; sample.height = 12;
        const sampleContext = sample.getContext('2d', { willReadFrequently: true });
        sampleContext.drawImage(image, 0, 0, 12, 12);
        const pixels = sampleContext.getImageData(0, 0, 12, 12).data;
        let red = 0, green = 0, blue = 0, count = 0;
        for (let i = 0; i < pixels.length; i += 4) {
          if (pixels[i + 3] < 96) continue;
          red += pixels[i]; green += pixels[i + 1]; blue += pixels[i + 2]; count += 1;
        }
        if (!count) return;
        const hex = '#' + [red, green, blue].map((value) => Math.round(value / count).toString(16).padStart(2, '0')).join('');
        coverColors.set(url, hex); canvas.dataset.coverColor = hex; draw(canvas, 0);
      } catch (_) { /* Remote covers without CORS fall back to the theme accent. */ }
    };
    image.src = url;
  }
  function context(canvas) {
    const dpr = Math.min(window.devicePixelRatio || 1, 2), rect = canvas.getBoundingClientRect();
    const w = Math.max(1, rect.width), h = Math.max(1, rect.height);
    if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
      canvas.width = Math.round(w * dpr); canvas.height = Math.round(h * dpr);
    }
    const ctx = canvas.getContext('2d');
    if (!ctx) return null;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    return { ctx, w, h };
  }
  function draw(canvas, delta) {
    const theme = VM.state && VM.state.theme || {};
    const storedMode = canvas.dataset.vmVisualizer || theme.visualizer || 'BARS';
    const mode = storedMode === 'WAVE' ? 'SOUNDCLOUD_WAVE' : storedMode;
    if (!MODES.includes(mode) || mode === 'OFF') return;
    const target = context(canvas); if (!target) return;
    const { ctx, w, h } = target, active = canvas.classList.contains('is-playing');
    if (active) phase += delta * 0.001;
    const t = phase, mid = h / 2, count = 48;
    const spectrum = active && typeof VM.getVisualizerSpectrum === 'function' ? VM.getVisualizerSpectrum() : null;
    const energyAt = (index, total) => {
      if (!spectrum || !spectrum.length) return null;
      const start = Math.min(spectrum.length - 1, Math.floor(index / total * spectrum.length));
      const span = Math.max(1, Math.floor(spectrum.length / total));
      let sum = 0;
      for (let offset = 0; offset < span && start + offset < spectrum.length; offset += 1) sum += spectrum[start + offset] / 255;
      return sum / span;
    };
    ctx.clearRect(0, 0, w, h);
    ctx.lineCap = 'round'; ctx.lineJoin = 'round';
    const color = (i) => colorFor(theme, i, canvas.dataset.coverColor);
    const amplitude = active ? 0.62 : 0.12;
    if (mode === 'BARS' || mode === 'MIRRORED_BARS') {
      const gap = 3, bw = Math.max(2, (w - gap * (count - 1)) / count);
      for (let i = 0; i < count; i++) {
        const measured = energyAt(i, count);
        const wave = measured == null ? 0.12 + Math.abs(Math.sin(t * 2.4 + i * 0.31)) * amplitude : 0.08 + measured * 0.92;
        const bh = Math.max(3, wave * h * (measured == null ? (0.45 + 0.55 * Math.abs(Math.sin(i * 0.13 + t))) : 0.82));
        const x = i * (bw + gap), c = color(i);
        ctx.fillStyle = c;
        if (mode === 'MIRRORED_BARS') { ctx.fillRect(x, mid - bh, bw, bh); ctx.fillRect(x, mid, bw, bh); }
        else ctx.fillRect(x, h - bh, bw, bh);
      }
    } else if (mode === 'RING' || mode === 'GLOW_PULSE') {
      const radius = Math.min(w, h) * (mode === 'RING' ? 0.27 : 0.2) * (1 + (active ? Math.sin(t * 2.1) * 0.1 : 0));
      ctx.beginPath(); ctx.arc(w / 2, mid, radius, 0, Math.PI * 2);
      ctx.strokeStyle = color(0); ctx.lineWidth = mode === 'RING' ? 5 : 10;
      ctx.shadowBlur = mode === 'GLOW_PULSE' ? 24 + Math.sin(t * 2) * 12 : 14; ctx.shadowColor = color(1);
      ctx.stroke(); ctx.shadowBlur = 0;
      if (mode === 'RING') {
        for (let i = 0; i < 72; i++) {
          const a = i / 72 * Math.PI * 2, r1 = radius + 5, measured = energyAt(i, 72), r2 = r1 + (active ? 5 + (measured == null ? Math.abs(Math.sin(t * 2 + i)) : measured) * 14 : 4);
          ctx.beginPath(); ctx.moveTo(w / 2 + Math.cos(a) * r1, mid + Math.sin(a) * r1);
          ctx.lineTo(w / 2 + Math.cos(a) * r2, mid + Math.sin(a) * r2); ctx.strokeStyle = color(i); ctx.lineWidth = 2; ctx.stroke();
        }
      }
    } else if (mode === 'DOTS') {
      for (let i = 0; i < 30; i++) {
        const x = (i + 0.5) * w / 30, measured = energyAt(i, 30);
        const y = mid + Math.sin(t * 2 + i * 0.42) * h * (measured == null ? amplitude : measured) * 0.42;
        ctx.beginPath(); ctx.arc(x, y, 2 + (active ? (measured == null ? Math.abs(Math.sin(t + i)) : measured) * 3 : 1), 0, Math.PI * 2);
        ctx.fillStyle = color(i); ctx.fill();
      }
    } else {
      ctx.beginPath();
      for (let i = 0; i <= 160; i++) {
        const x = i / 160 * w, u = i / 160;
        const measured = energyAt(Math.floor(u * 48), 48);
        const envelope = mode === 'SOUNDCLOUD_WAVE' ? 0.22 + Math.abs(Math.sin(u * 39 + t * 1.5)) * 0.72 : 0.5 + Math.sin(u * Math.PI) * 0.5;
        const signal = measured == null ? amplitude : (0.08 + measured * 0.92);
        const y = mid + Math.sin(u * (mode === 'SOUNDCLOUD_WAVE' ? 48 : 9) + t * 2.5) * h * signal * envelope * 0.48;
        if (!i) ctx.moveTo(x, y); else ctx.lineTo(x, y);
      }
      ctx.strokeStyle = color(1); ctx.lineWidth = mode === 'SOUNDCLOUD_WAVE' ? 2.8 : 3.5;
      ctx.shadowBlur = 10; ctx.shadowColor = color(0); ctx.stroke(); ctx.shadowBlur = 0;
      if (mode === 'SOUNDCLOUD_WAVE') {
        ctx.globalAlpha = 0.3; ctx.lineWidth = 1;
        ctx.beginPath(); ctx.moveTo(0, mid); ctx.lineTo(w, mid); ctx.strokeStyle = color(0); ctx.stroke(); ctx.globalAlpha = 1;
      }
    }
  }
  function tick(now) {
    const delta = lastTime ? Math.min(50, now - lastTime) : 16; lastTime = now;
    canvases.forEach((canvas) => {
      if (!canvas.isConnected) { canvases.delete(canvas); return; }
      draw(canvas, delta);
    });
    const hasPlayingCanvas = Array.from(canvases).some((canvas) => canvas.isConnected && canvas.classList.contains('is-playing'));
    if (canvases.size && hasPlayingCanvas) frame = requestAnimationFrame(tick); else frame = 0;
  }
  function scan(root) {
    if (root.matches && root.matches('canvas[data-vm-visualizer]')) { canvases.add(root); loadCoverColor(root); }
    if (root.querySelectorAll) root.querySelectorAll('canvas[data-vm-visualizer]').forEach((canvas) => { canvases.add(canvas); loadCoverColor(canvas); });
    if (canvases.size && !frame) { lastTime = 0; frame = requestAnimationFrame(tick); }
  }
  function init() {
    scan(document);
    if (typeof MutationObserver !== 'undefined') {
      observer = new MutationObserver((records) => records.forEach((record) => record.addedNodes.forEach((node) => { if (node.nodeType === 1) scan(node); })));
      observer.observe(document.getElementById('view') || document.body, { childList: true, subtree: true });
    }
  }
  VM.visualizerStudio = Object.freeze({ modes: MODES, palette: PALETTE, colorFor, init });
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init, { once: true }); else init();
})();
