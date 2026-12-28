/* VibeMusic PWA — Studio 2.0 Canvas visualizer. */
(() => {
  'use strict';
  const VM = window.VM;
  const MODES = Object.freeze(['OFF', 'BARS', 'MIRRORED_BARS', 'SOUNDCLOUD_WAVE', 'SMOOTH_WAVE', 'RING', 'GLOW_PULSE', 'DOTS']);
  const COLOR_MODES = Object.freeze(['ACCENT', 'COVER', 'GRADIENT', 'WHITE', 'CUSTOM', 'RAINBOW']);
  const PLACEMENTS = Object.freeze(['BELOW_COVER', 'BEHIND_COVER', 'FULL_BACKGROUND', 'AROUND_COVER']);
  const PALETTE = Object.freeze(['#1ed760', '#ff5500', '#1db954', '#fa243c', '#ffcc00', '#a238ff', '#ffffff', '#00d1ff', '#ff4fa3', '#7cff6b', '#8b8bff', '#ff9f43']);
  const clamp = (value, min, max) => Math.max(min, Math.min(max, value));
  const finite = (value, fallback, min, max) => clamp(Number.isFinite(Number(value)) ? Number(value) : fallback, min, max);
  let frame = 0, observer = null, canvases = new Set(), phase = 0, lastTime = 0;
  const coverColors = new Map(), dynamics = new WeakMap(), originalParents = new WeakMap();

  function normalizeConfig(source) {
    const input = source && typeof source === 'object' ? source : {};
    const read = (shortName, themeName, fallback) => input[shortName] != null ? input[shortName] : (input[themeName] != null ? input[themeName] : fallback);
    const colorMode = String(read('colorMode', 'visualizerColorMode', 'ACCENT')).toUpperCase();
    const placement = String(read('placement', 'visualizerPlacement', 'BELOW_COVER')).toUpperCase();
    return {
      mode: String(read('mode', 'visualizer', 'SOUNDCLOUD_WAVE')).toUpperCase() === 'WAVE' ? 'SOUNDCLOUD_WAVE' : String(read('mode', 'visualizer', 'SOUNDCLOUD_WAVE')).toUpperCase(),
      colorMode: COLOR_MODES.includes(colorMode) ? colorMode : 'ACCENT',
      placement: PLACEMENTS.includes(placement) ? placement : 'BELOW_COVER',
      barCount: Math.round(finite(read('barCount', 'visualizerBarCount', 40), 40, 12, 64)),
      sensitivity: finite(read('sensitivity', 'visualizerSensitivity', 1.35), 1.35, 0.4, 2.5),
      smoothing: finite(read('smoothing', 'visualizerSmoothing', 0.55), 0.55, 0, 0.92),
      thicknessDp: finite(read('thicknessDp', 'visualizerThicknessDp', 3.2), 3.2, 1.5, 8),
      cornerRadiusDp: finite(read('cornerRadiusDp', 'visualizerCornerRadiusDp', 3), 3, 0, 10),
      opacity: finite(read('opacity', 'visualizerOpacity', 0.94), 0.94, 0.18, 1),
      bassBoost: finite(read('bassBoost', 'visualizerBassBoost', 1), 1, 0, 2),
      primaryHex: read('primaryHex', 'visualizerCustomColor', '#1ed760'),
      secondaryHex: read('secondaryHex', 'visualizerSecondaryColor', '#38bdf8'),
      heightDp: Math.round(finite(read('heightDp', 'visualizerHeightDp', 84), 84, 36, 220)),
      glowIntensity: finite(read('glowIntensity', 'visualizerGlowIntensity', 0.65), 0.65, 0, 1),
      barGapDp: finite(read('barGapDp', 'visualizerBarGapDp', 2.4), 2.4, 0, 8),
      mirrorReflection: read('mirrorReflection', 'visualizerMirrorReflection', true) !== false,
      symmetric: read('symmetric', 'visualizerSymmetric', false) === true,
      peakCaps: read('peakCaps', 'visualizerPeakCaps', true) !== false,
      autoGain: read('autoGain', 'visualizerAutoGain', true) !== false
    };
  }

  function colorFor(theme, index, cover, currentPhase, count) {
    const config = normalizeConfig(theme);
    if (config.colorMode === 'WHITE') return '#ffffff';
    if (config.colorMode === 'CUSTOM') return config.primaryHex || '#1ed760';
    if (config.colorMode === 'COVER' && cover) return cover;
    if (config.colorMode === 'RAINBOW') {
      const hue = ((((index / Math.max(1, count || 48)) * 360) + ((currentPhase || 0) * 57.29578)) % 360 + 360) % 360;
      return 'hsl(' + hue + ', 88%, 50%)';
    }
    if (config.colorMode === 'GRADIENT') return ['#ff4fa3', config.primaryHex || '#1ed760', config.secondaryHex || '#00d1ff'][index % 3];
    return VM.argbToCss(theme && theme.accent || 0xFF1ED760);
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

  function applyPlacement(canvas, config) {
    if (!canvas.style) return;
    const placement = config.placement;
    let stage = null;
    if (placement === 'FULL_BACKGROUND') {
      const overlay = canvas.closest && canvas.closest('.player-overlay');
      if (overlay && canvas.parentElement !== overlay) {
        if (!originalParents.has(canvas) && canvas.parentElement) {
          originalParents.set(canvas, { parent: canvas.parentElement, next: canvas.nextSibling || null });
        }
        overlay.insertBefore(canvas, overlay.firstChild);
      }
      stage = overlay || (canvas.closest && canvas.closest('.player-stage'));
    } else {
      const saved = originalParents.get(canvas);
      if (saved && saved.parent && canvas.parentElement !== saved.parent) {
        saved.parent.insertBefore(canvas, saved.next && saved.next.parentNode === saved.parent ? saved.next : null);
      }
      stage = canvas.closest && (canvas.closest('.player-stage') || canvas.closest('.hud-layer'));
    }
    if (placement === 'BELOW_COVER') {
      canvas.style.position = '';
      canvas.style.inset = '';
      canvas.style.transform = '';
      canvas.style.zIndex = '';
      canvas.style.pointerEvents = '';
      canvas.style.height = config.heightDp + 'px';
      canvas.style.width = '100%';
      canvas.style.opacity = '1';
      return;
    }
    if (stage && stage.style) {
      stage.style.position = 'relative';
      stage.style.isolation = 'isolate';
      const artwork = stage.querySelector && stage.querySelector('.player-art-wrap');
      if (artwork && artwork.style) {
        artwork.style.position = 'relative';
        artwork.style.zIndex = '1';
      }
    }
    canvas.style.position = 'absolute';
    canvas.style.pointerEvents = 'none';
    canvas.style.zIndex = '0';
    canvas.style.left = '0';
    canvas.style.width = '100%';
    canvas.style.transform = '';
    canvas.style.inset = 'auto';
    canvas.style.right = 'auto';
    canvas.style.bottom = 'auto';
    canvas.style.opacity = '1';
    if (placement === 'BEHIND_COVER') {
      canvas.style.top = '50px';
      canvas.style.height = '300px';
    } else if (placement === 'AROUND_COVER') {
      canvas.style.top = '0';
      canvas.style.height = Math.max(180, config.heightDp) + 'px';
    } else {
      canvas.style.top = '0';
      canvas.style.height = '100%';
      canvas.style.inset = '0';
    }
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

  function roundRect(ctx, x, y, width, height, radius) {
    const safeRadius = Math.max(0, Math.min(radius, width / 2, height / 2));
    ctx.beginPath();
    if (typeof ctx.roundRect === 'function') ctx.roundRect(x, y, width, height, safeRadius);
    else ctx.rect(x, y, width, height);
    ctx.fill();
  }

  function draw(canvas, delta) {
    const theme = VM.state && VM.state.theme || {};
    const storedMode = canvas.dataset.vmVisualizer || theme.visualizer || 'BARS';
    const config = normalizeConfig(Object.assign({}, theme, { mode: storedMode }));
    const mode = config.mode;
    if (!MODES.includes(mode) || mode === 'OFF') return;
    applyPlacement(canvas, config);
    const target = context(canvas); if (!target) return;
    const ctx = target.ctx, w = target.w, h = target.h;
    const active = canvas.classList.contains('is-playing');
    if (active) phase += delta * 0.001;
    const count = config.barCount;
    const mid = h / 2;
    const canvasState = dynamics.get(canvas) || { smooth: new Array(count).fill(0.08), peaks: new Array(count).fill(0.1), rollingPeak: 0.35 };
    if (canvasState.smooth.length !== count) { canvasState.smooth = new Array(count).fill(0.08); canvasState.peaks = new Array(count).fill(0.1); }
    const spectrum = active && typeof VM.getVisualizerSpectrum === 'function' ? VM.getVisualizerSpectrum() : null;
    const hasSpectrum = !!(spectrum && spectrum.length);
    const raw = Array.from({ length: count }, (_, i) => {
      if (hasSpectrum) {
        const fraction = config.symmetric ? Math.abs(i - (count - 1) / 2) / Math.max(1, (count - 1) / 2) : i / count;
        const start = Math.min(spectrum.length - 1, Math.floor(fraction * spectrum.length));
        const span = Math.max(1, Math.floor(spectrum.length / count));
        let sum = 0;
        for (let offset = 0; offset < span && start + offset < spectrum.length; offset += 1) sum += Number(spectrum[start + offset]) / 255;
        return clamp(sum / span, 0, 1);
      }
      const t = config.symmetric ? Math.abs(i - (count - 1) / 2) / Math.max(1, count / 2) : i / Math.max(1, count - 1);
      const envelope = 0.18 + 0.52 * Math.abs(Math.sin(t * Math.PI * 3 + phase)) + 0.30 * Math.abs(Math.cos(t * Math.PI * 5 - phase * 1.4));
      return active ? envelope : 0.08;
    });
    const rawHasSignal = hasSpectrum && raw.some((value) => value > 0.07);
    if (rawHasSignal) {
      const framePeak = Math.max(0.08, ...raw);
      canvasState.rollingPeak = framePeak > canvasState.rollingPeak
        ? canvasState.rollingPeak * 0.65 + framePeak * 0.35
        : Math.max(0.22, canvasState.rollingPeak * 0.992);
    }
    const gain = config.autoGain && rawHasSignal ? clamp(0.92 / Math.max(0.22, canvasState.rollingPeak), 0.8, 3.2) : 1;
    const amps = raw.map((source, i) => {
      const isBass = config.symmetric ? Math.abs(i - (count - 1) / 2) < count * 0.16 : i < count * 0.22;
      const targetLevel = clamp(source * gain * config.sensitivity * (isBass ? 1 + config.bassBoost * 0.38 : 1), 0.06, 1);
      const previous = canvasState.smooth[i];
      const smoothing = targetLevel > previous ? config.smoothing * 0.35 : 0.35 + config.smoothing * 0.56;
      const next = previous * smoothing + targetLevel * (1 - smoothing);
      canvasState.smooth[i] = next;
      canvasState.peaks[i] = next >= canvasState.peaks[i] ? next : Math.max(next, canvasState.peaks[i] - 0.014);
      return next;
    });
    dynamics.set(canvas, canvasState);
    const color = (index, alpha) => colorFor(Object.assign({}, config, { colorMode: config.colorMode }), index, canvas.dataset.coverColor, phase, count);
    const placementAlpha = config.placement === 'BEHIND_COVER' ? 0.46 : (config.placement === 'FULL_BACKGROUND' ? 0.34 : 1);
    const alpha = config.opacity * placementAlpha;
    const glow = config.glowIntensity;
    const gap = config.barGapDp;
    const thickness = config.thicknessDp;
    const radius = config.cornerRadiusDp;
    const barWidth = Math.max(1.8, (w - gap * (count - 1)) / count);
    ctx.clearRect(0, 0, w, h);
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';

    if (mode === 'BARS' || mode === 'MIRRORED_BARS') {
      const baseline = mode === 'MIRRORED_BARS' ? mid : (config.mirrorReflection ? h * 0.72 : h);
      const reflected = h - baseline;
      const width = Math.min(barWidth, thickness * 2.8);
      const offset = (w - (count * width + gap * (count - 1))) / 2;
      for (let i = 0; i < count; i += 1) {
        const x = offset + i * (width + gap), c = color(i), height = baseline * amps[i] * (mode === 'MIRRORED_BARS' ? 0.46 : 0.94);
        ctx.fillStyle = c;
        ctx.shadowBlur = glow * 18; ctx.shadowColor = c;
        if (mode === 'MIRRORED_BARS') roundRect(ctx, x, mid - height, width, height * 2, radius);
        else {
          roundRect(ctx, x, baseline - height, width, height, radius);
          if (config.mirrorReflection && reflected > 3) {
            const reflectionHeight = reflected * amps[i] * 0.88;
            const gradient = ctx.createLinearGradient(0, baseline, 0, baseline + reflectionHeight);
            gradient.addColorStop(0, c); gradient.addColorStop(1, 'rgba(0,0,0,0)');
            ctx.fillStyle = gradient;
            roundRect(ctx, x, baseline + 2, width, reflectionHeight, radius);
          }
        }
        ctx.shadowBlur = 0;
        if (config.peakCaps) {
          ctx.fillStyle = '#ffffff';
          const peakY = mode === 'MIRRORED_BARS' ? mid - baseline * canvasState.peaks[i] * 0.46 : baseline - baseline * canvasState.peaks[i] * 0.94 - 3;
          roundRect(ctx, x, Math.max(0, peakY), width, 2, 1);
        }
      }
    } else if (mode === 'SOUNDCLOUD_WAVE') {
      const split = h * 0.66, width = Math.min(barWidth, thickness * 2.4), offset = (w - (count * width + gap * (count - 1))) / 2;
      for (let i = 0; i < count; i += 1) {
        const x = offset + i * (width + gap), up = split * amps[i] * 0.92, down = (h - split) * amps[i] * 0.8;
        const c = color(i);
        ctx.fillStyle = c; ctx.shadowBlur = glow * 12; ctx.shadowColor = c;
        roundRect(ctx, x, split - up, width, up, radius);
        if (config.peakCaps) {
          ctx.fillStyle = '#ffffff';
          roundRect(ctx, x, Math.max(0, split - split * canvasState.peaks[i] * 0.92 - 3), width, 2, 1);
        }
        ctx.shadowBlur = 0;
        const reflection = ctx.createLinearGradient(0, split, 0, split + down);
        reflection.addColorStop(0, c); reflection.addColorStop(1, 'rgba(0,0,0,0)');
        ctx.fillStyle = reflection;
        roundRect(ctx, x, split + 2, width, down, radius);
      }
    } else if (mode === 'SMOOTH_WAVE') {
      const baseline = config.mirrorReflection ? h * 0.72 : h;
      ctx.beginPath();
      amps.forEach((value, i) => {
        const x = i / (count - 1) * w, y = baseline - baseline * value * 0.88;
        if (!i) ctx.moveTo(x, y); else {
          const px = (i - 1) / (count - 1) * w, py = baseline - baseline * amps[i - 1] * 0.88;
          const mx = (px + x) / 2;
          ctx.quadraticCurveTo(mx, py, x, y);
        }
      });
      const lineColor = config.colorMode === 'RAINBOW' ? 'hsl(' + ((phase * 57.3) % 360) + ', 90%, 58%)' : color(Math.floor(count / 2));
      ctx.strokeStyle = lineColor; ctx.lineWidth = thickness; ctx.shadowBlur = glow * 22; ctx.shadowColor = lineColor; ctx.stroke(); ctx.shadowBlur = 0;
      if (config.mirrorReflection) {
        ctx.globalAlpha = 0.32;
        ctx.beginPath();
        amps.forEach((value, i) => {
          const x = i / (count - 1) * w, y = baseline + baseline * value * 0.88 * 0.34;
          if (!i) ctx.moveTo(x, y); else {
            const px = (i - 1) / (count - 1) * w, py = baseline + baseline * amps[i - 1] * 0.88 * 0.34;
            ctx.quadraticCurveTo((px + x) / 2, py, x, y);
          }
        });
        ctx.strokeStyle = lineColor; ctx.lineWidth = thickness * 0.8; ctx.stroke(); ctx.globalAlpha = 1;
      }
    } else if (mode === 'RING' || mode === 'GLOW_PULSE') {
      const average = amps.reduce((sum, value) => sum + value, 0) / count;
      const radiusValue = Math.min(w, h) * (mode === 'RING' ? 0.34 + average * 0.04 : 0.25 + average * 0.15);
      ctx.beginPath(); ctx.arc(w / 2, mid, radiusValue, 0, Math.PI * 2);
      ctx.strokeStyle = color(0); ctx.lineWidth = mode === 'RING' ? 2.5 : 3 + glow * 5;
      ctx.shadowBlur = glow * 28; ctx.shadowColor = color(1); ctx.stroke(); ctx.shadowBlur = 0;
      if (mode === 'RING') {
        for (let i = 0; i < count; i += 1) {
          const angle = i / count * Math.PI * 2 - Math.PI / 2;
          const extent = Math.min(w, h) * 0.16 * amps[i];
          ctx.beginPath(); ctx.moveTo(w / 2 + Math.cos(angle) * radiusValue, mid + Math.sin(angle) * radiusValue);
          ctx.lineTo(w / 2 + Math.cos(angle) * (radiusValue + extent), mid + Math.sin(angle) * (radiusValue + extent));
          ctx.strokeStyle = color(i); ctx.lineWidth = Math.max(1.5, thickness); ctx.stroke();
        }
      }
    } else if (mode === 'DOTS') {
      const baseline = config.mirrorReflection ? h * 0.72 : h, step = w / count;
      for (let i = 0; i < count; i += 1) {
        const x = (i + 0.5) * step, y = baseline - baseline * amps[i] * 0.84;
        ctx.beginPath(); ctx.arc(x, y, Math.max(2, thickness * 0.75), 0, Math.PI * 2);
        ctx.fillStyle = color(i); ctx.shadowBlur = glow * 16; ctx.shadowColor = color(i); ctx.fill(); ctx.shadowBlur = 0;
        if (config.peakCaps) {
          ctx.beginPath(); ctx.arc(x, baseline - baseline * canvasState.peaks[i] * 0.84, 1.7, 0, Math.PI * 2); ctx.fillStyle = '#fff'; ctx.fill();
        }
        if (config.mirrorReflection) {
          ctx.globalAlpha = 0.28; ctx.beginPath(); ctx.arc(x, baseline + (baseline - y) * 0.32, Math.max(1.5, thickness * 0.6), 0, Math.PI * 2); ctx.fillStyle = color(i); ctx.fill(); ctx.globalAlpha = 1;
        }
      }
    }
  }

  function tick(now) {
    const delta = lastTime ? Math.min(50, now - lastTime) : 16; lastTime = now;
    canvases.forEach((canvas) => {
      if (!canvas.isConnected) { canvases.delete(canvas); return; }
      draw(canvas, delta);
    });
    const playing = Array.from(canvases).some((canvas) => canvas.isConnected && canvas.classList.contains('is-playing'));
    if (canvases.size && playing) frame = requestAnimationFrame(tick); else frame = 0;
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
  const BUILT_IN_PRESETS = Object.freeze([
    Object.freeze({ id: 'vibemusic', name: 'VibeMusic', config: Object.freeze({ mode: 'MIRRORED_BARS', colorMode: 'GRADIENT', placement: 'BELOW_COVER', heightDp: 96, glowIntensity: 0.78, barGapDp: 2.4, mirrorReflection: false, symmetric: true, peakCaps: true, autoGain: true }) }),
    Object.freeze({ id: 'soundcloud', name: 'SoundCloud', config: Object.freeze({ mode: 'SOUNDCLOUD_WAVE', colorMode: 'CUSTOM', primaryHex: '#ff5500', placement: 'BELOW_COVER', heightDp: 88, glowIntensity: 0.62, barGapDp: 1.8 }) }),
    Object.freeze({ id: 'spotify', name: 'Spotify', config: Object.freeze({ mode: 'BARS', colorMode: 'CUSTOM', primaryHex: '#1db954', placement: 'BELOW_COVER', heightDp: 92, glowIntensity: 0.72, barGapDp: 2.6, mirrorReflection: true, symmetric: true }) }),
    Object.freeze({ id: 'yandex', name: 'Яндекс Музыка', config: Object.freeze({ mode: 'GLOW_PULSE', colorMode: 'GRADIENT', placement: 'BEHIND_COVER', heightDp: 160, glowIntensity: 0.9, barGapDp: 2, symmetric: true, peakCaps: false }) }),
    Object.freeze({ id: 'apple-music', name: 'Apple Music', config: Object.freeze({ mode: 'SMOOTH_WAVE', colorMode: 'GRADIENT', placement: 'BELOW_COVER', heightDp: 92, glowIntensity: 0.75, barGapDp: 1.6, mirrorReflection: true, symmetric: true, peakCaps: false }) }),
    Object.freeze({ id: 'deezer', name: 'Deezer', config: Object.freeze({ mode: 'BARS', colorMode: 'GRADIENT', placement: 'BELOW_COVER', heightDp: 96, glowIntensity: 0.85, barGapDp: 2.2, mirrorReflection: true }) }),
    Object.freeze({ id: 'club-background', name: 'Клуб / Фон', config: Object.freeze({ mode: 'MIRRORED_BARS', colorMode: 'RAINBOW', placement: 'FULL_BACKGROUND', heightDp: 180, glowIntensity: 0.95, barGapDp: 2.8, mirrorReflection: false, symmetric: true, peakCaps: true, autoGain: true }) })
  ]);
  VM.visualizerStudio = Object.freeze({
    modes: MODES, colorModes: COLOR_MODES, placements: PLACEMENTS, palette: PALETTE,
    presets: BUILT_IN_PRESETS, normalizeConfig, colorFor, init
  });
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init, { once: true }); else init();
})();
