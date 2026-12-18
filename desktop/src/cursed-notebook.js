/* Cursed Notebook Motion Engine (non-invasive, GPU transform/opacity only):
 * - #1 Staggered entrance on track rows (translateX -6px -> 0, 40ms stagger).
 * - #2 Cursor-tracking ink-bleed hover glow coordinates (--mx, --my).
 * - #3 Single restartable ink-drop ripple on Play/Pause click.
 * - #4 Ink-wipe progress reset on track change.
 * - #6 Radial ink-bleed album art reveal mask on track change.
 * - #7 Spring-physics vertical visualizer bars (stiffness:180, damping:22, 20% jitter).
 *      Settles smoothly to flat 4px baseline in ~300ms when paused and cancels RAF!
 * - #8 Dry vertical slide on time / duration change (150ms).
 * - #9 Quick page turn (rotateY 0 -> -8deg -> 0 + opacity 0.7, 260ms) on track change.
 * - #10 Toggles body.is-playing so ambient vignette & grain shift stop when paused.
 * - #11 90° icon swap on play/pause + 100ms horizontal shake on track row click.
 * - Honors prefers-reduced-motion strictly.
 */
(function () {
  var prefersReduced = Boolean(
    window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches
  );

  function restartClass(el, cls, ms) {
    if (!el) return;
    el.classList.remove(cls);
    void el.offsetWidth;
    el.classList.add(cls);
    if (ms) {
      setTimeout(function () {
        el.classList.remove(cls);
      }, ms);
    }
  }

  function initInkBleedHover() {
    if (prefersReduced) return;
    var selector = '.btn-action-pill,.btn-glow-primary,.btn-outline-secondary,.btn-dock-chip,.btn-fx-pill,.filter-chip,.chip-btn,.btn-play-hero,.btn-icon-round,.art-frame';
    document.querySelectorAll(selector).forEach(function (el) {
      el.classList.add('cn-ink-bleed');
    });
    document.addEventListener('pointermove', function (e) {
      var target = e.target && e.target.closest ? e.target.closest(selector) : null;
      if (!target) return;
      var rect = target.getBoundingClientRect();
      target.style.setProperty('--mx', (e.clientX - rect.left) + 'px');
      target.style.setProperty('--my', (e.clientY - rect.top) + 'px');
    }, { passive: true });
  }

  function initCursedNotebook() {
    var audio = document.getElementById('audio-player');
    var playBtn = document.getElementById('btn-play-pause');
    var dock = document.querySelector('.player-center-dock .transport-btns');
    var nowPlaying = document.querySelector('.now-playing');
    var artFrame = document.querySelector('.art-frame');
    var progressFill = document.getElementById('progress-fill');
    var playerTitle = document.getElementById('player-title');
    var currentTimeEl = document.getElementById('current-time');
    var totalTimeEl = document.getElementById('total-time');

    initInkBleedHover();

    // #3 Single restartable ink-drop ripple on Play/Pause click + #11 icon rotation swap
    if (playBtn) {
      playBtn.addEventListener('click', function () {
        if (!prefersReduced) {
          var prev = playBtn.querySelector('.cn-ink-drop');
          if (prev) prev.remove();
          var drop = document.createElement('span');
          drop.className = 'cn-ink-drop';
          playBtn.appendChild(drop);
          setTimeout(function () {
            if (drop.parentNode) drop.parentNode.removeChild(drop);
          }, 430);
        }
        var icon = playBtn.querySelector('i');
        if (icon) restartClass(icon, 'cn-icon-swap', 160);
      });
    }

    // #11 Subtle 100ms horizontal shake on track row click ("sealed" feedback)
    document.addEventListener('click', function (e) {
      var row = e.target && e.target.closest ? e.target.closest('.track-row') : null;
      if (row && !prefersReduced) {
        restartClass(row, 'cn-sealed-shake', 120);
      }
    });

    // #1 Track row entrance stagger when rows render dynamically
    var trackContainer = document.querySelector('.song-table tbody') || document.querySelector('.table-container');
    if (trackContainer && typeof MutationObserver !== 'undefined') {
      var rowObserver = new MutationObserver(function (mutations) {
        var idx = 0;
        mutations.forEach(function (m) {
          m.addedNodes.forEach(function (node) {
            if (node.nodeType === 1 && node.classList && node.classList.contains('track-row')) {
              if (!prefersReduced) {
                node.style.animationDelay = Math.min(idx, 18) * 40 + 'ms';
                node.classList.add('cn-row-enter');
                idx++;
              }
            }
          });
        });
      });
      rowObserver.observe(trackContainer, { childList: true, subtree: true });
    }

    // #4 Progress wipe + #6 art ink-bleed reveal + #9 page turn on track change
    if (playerTitle && typeof MutationObserver !== 'undefined') {
      var lastTitle = playerTitle.textContent;
      var titleObserver = new MutationObserver(function () {
        var nextTitle = playerTitle.textContent;
        if (nextTitle !== lastTitle) {
          lastTitle = nextTitle;
          if (!prefersReduced) {
            restartClass(nowPlaying, 'cn-page-turn', 280);
            restartClass(artFrame, 'cn-art-reveal', 270);
            restartClass(progressFill, 'cn-ink-wipe', 320);
          }
        }
      });
      titleObserver.observe(playerTitle, { childList: true, characterData: true, subtree: true });
    }

    // #8 Dry vertical slide on time / duration change (150ms)
    function observeTimeEl(el) {
      if (!el || typeof MutationObserver === 'undefined') return;
      var lastVal = el.textContent;
      new MutationObserver(function () {
        if (el.textContent !== lastVal) {
          lastVal = el.textContent;
          if (!prefersReduced) restartClass(el, 'cn-time-slide', 165);
        }
      }).observe(el, { childList: true, characterData: true, subtree: true });
    }
    observeTimeEl(currentTimeEl);
    observeTimeEl(totalTimeEl);

    // #7 Spring-physics vertical bars (stiffness: 180, damping: 22, 20% random jitter)
    var barCount = 12;
    var RESTING_SCALE = 4 / 18; // exact 4px baseline on 18px container
    var bars = [];
    var scales = [];
    var vels = [];
    var jitters = [];

    if (dock && !document.getElementById('cn-player-visualizer')) {
      var viz = document.createElement('div');
      viz.id = 'cn-player-visualizer';
      viz.className = 'cn-player-visualizer';
      viz.setAttribute('aria-hidden', 'true');
      for (var i = 0; i < barCount; i++) {
        var bar = document.createElement('span');
        bar.style.transform = 'scaleY(' + RESTING_SCALE.toFixed(3) + ')';
        viz.appendChild(bar);
        bars.push(bar);
        scales.push(RESTING_SCALE);
        vels.push(0);
        jitters.push(0.8 + Math.random() * 0.4);
      }
      dock.appendChild(viz);
    }

    var playing = false;
    var phase = 0;
    var jitterAccum = 0;
    var lastTs = 0;
    var rafId = null;

    function syncBodyState() {
      playing = Boolean(audio && !audio.paused && !audio.ended);
      document.body.classList.toggle('is-playing', playing);
      if (prefersReduced) {
        if (rafId) {
          cancelAnimationFrame(rafId);
          rafId = null;
        }
        for (var r = 0; r < bars.length; r++) {
          bars[r].style.transform = 'scaleY(' + (playing ? 0.55 : RESTING_SCALE).toFixed(3) + ')';
        }
        return;
      }
      if (!rafId) {
        lastTs = 0;
        rafId = requestAnimationFrame(stepSpring);
      }
    }

    function stepSpring(ts) {
      if (!lastTs) lastTs = ts;
      var dt = Math.min(0.05, Math.max(0.001, (ts - lastTs) / 1000));
      lastTs = ts;
      phase += dt;
      jitterAccum += dt;

      if (playing && jitterAccum >= 0.09) {
        jitterAccum = 0;
        for (var j = 0; j < barCount; j++) {
          jitters[j] = 0.8 + Math.random() * 0.4; // 20% organic random jitter
        }
      }

      var k = 180;
      var c = 22;
      var settled = true;

      for (var m = 0; m < bars.length; m++) {
        var target = RESTING_SCALE;
        if (playing) {
          var centerBias = 1 - (Math.abs(m - barCount / 2) / (barCount / 2)) * 0.35;
          var wave = Math.abs(Math.sin(phase * 3.0 + m * 0.65)) * 0.55 + Math.abs(Math.cos(phase * 4.8 + m * 0.4)) * 0.25;
          target = Math.max(RESTING_SCALE, Math.min(0.98, (0.22 + wave) * centerBias * jitters[m]));
        }
        var acc = k * (target - scales[m]) - c * vels[m];
        vels[m] += acc * dt;
        scales[m] = Math.max(RESTING_SCALE * 0.8, Math.min(1, scales[m] + vels[m] * dt));
        bars[m].style.transform = 'scaleY(' + scales[m].toFixed(3) + ')';

        if (Math.abs(scales[m] - target) > 0.008 || Math.abs(vels[m]) > 0.02) {
          settled = false;
        }
      }

      if (!playing && settled) {
        for (var s = 0; s < bars.length; s++) {
          scales[s] = RESTING_SCALE;
          vels[s] = 0;
          bars[s].style.transform = 'scaleY(' + RESTING_SCALE.toFixed(3) + ')';
        }
        rafId = null; // Kill loop completely when paused and settled
        return;
      }

      rafId = requestAnimationFrame(stepSpring);
    }

    if (audio) {
      ['play', 'playing', 'pause', 'ended', 'emptied'].forEach(function (evt) {
        audio.addEventListener(evt, syncBodyState);
      });
      syncBodyState();
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', initCursedNotebook);
  } else {
    initCursedNotebook();
  }
})();
