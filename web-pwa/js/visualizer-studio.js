/* VibeMusic PWA — Canvas visualizer studio. */
(() => {
  'use strict';
  const VM = window.VM;
  const MODES = Object.freeze(['OFF', 'BARS', 'MIRRORED_BARS', 'SOUNDCLOUD_WAVE', 'SMOOTH_WAVE', 'RING', 'GLOW_PULSE', 'DOTS']);
  const PALETTE = Object.freeze(['#1ed760', '#ff5500', '#1db954', '#fa243c', '#ffcc00', '#a238ff', '#ffffff', '#00d1ff', '#ff4fa3', '#7cff6b', '#8b8bff', '#ff9f43']);
  let frame = 0, observer = null, canvases = new Set(), phase = 0, lastTime = 0;
  const clamp = (n, min, max) => Math.max(min, Math.min(max, n));
  function colorFor(theme, index, cover) {
    const mode = theme.visualizerColorMode || 'ACCENT';
    if (mode === 'WHITE') return '#ffffff';
    if (mode === 'CUSTOM') return theme.visualizerCustomColor || '#1ed760';
    if (mode === 'COVER' && cover) return cover;
    if (mode === 'GRADIENT') return ['#ff4fa3', theme.visualizerCustomColor || '#1ed760', '#00d1ff'][index % 3];
    return VM.argbToCss(theme.accent || 0xFF1ED760);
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
    const mode = canvas.dataset.vmVisualizer || theme.visualizer || 'BARS';
    if (!MODES.includes(mode) || mode === 'OFF') return;
    const target = context(canvas); if (!target) return;
    const { ctx, w, h } = target, active = canvas.classList.contains('is-playing');
    if (active) phase += delta * 0.001;
    const t = phase, mid = h / 2, count = 48;
    ctx.clearRect(0, 0, w, h);
    ctx.lineCap = 'round'; ctx.lineJoin = 'round';
    const color = (i) => colorFor(theme, i, canvas.dataset.coverColor);
    const amplitude = active ? 0.62 : 0.12;
    if (mode === 'BARS' || mode === 'MIRRORED_BARS') {
      const gap = 3, bw = Math.max(2, (w - gap * (count - 1)) / count);
      for (let i = 0; i < count; i++) {
        const wave = 0.12 + Math.abs(Math.sin(t * 2.4 + i * 0.31)) * amplitude;
        const bh = Math.max(3, wave * h * (0.45 + 0.55 * Math.abs(Math.sin(i * 0.13 + t))));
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
          const a = i / 72 * Math.PI * 2, r1 = radius + 5, r2 = r1 + (active ? 5 + Math.abs(Math.sin(t * 2 + i)) * 14 : 4);
          ctx.beginPath(); ctx.moveTo(w / 2 + Math.cos(a) * r1, mid + Math.sin(a) * r1);
          ctx.lineTo(w / 2 + Math.cos(a) * r2, mid + Math.sin(a) * r2); ctx.strokeStyle = color(i); ctx.lineWidth = 2; ctx.stroke();
        }
      }
    } else if (mode === 'DOTS') {
      for (let i = 0; i < 30; i++) {
        const x = (i + 0.5) * w / 30, y = mid + Math.sin(t * 2 + i * 0.42) * h * amplitude * 0.42;
        ctx.beginPath(); ctx.arc(x, y, 2 + (active ? Math.abs(Math.sin(t + i)) * 3 : 1), 0, Math.PI * 2);
        ctx.fillStyle = color(i); ctx.fill();
      }
    } else {
      ctx.beginPath();
      for (let i = 0; i <= 160; i++) {
        const x = i / 160 * w, u = i / 160;
        const envelope = mode === 'SOUNDCLOUD_WAVE' ? 0.22 + Math.abs(Math.sin(u * 39 + t * 1.5)) * 0.72 : 0.5 + Math.sin(u * Math.PI) * 0.5;
        const y = mid + Math.sin(u * (mode === 'SOUNDCLOUD_WAVE' ? 48 : 9) + t * 2.5) * h * amplitude * envelope * 0.48;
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
    if (root.matches && root.matches('canvas[data-vm-visualizer]')) canvases.add(root);
    if (root.querySelectorAll) root.querySelectorAll('canvas[data-vm-visualizer]').forEach((canvas) => canvases.add(canvas));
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
