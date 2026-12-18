/* Cursed Notebook Cinematic Intro & 11-Point Motion Engine (non-invasive):
 * - Startup intro (~3.2s), skippable by click/tap/keypress, once per session
 *   via sessionStorage flag ('dave_cn_intro_seen'). Unmounts cleanly.
 * - Stops all infinite loops on pause, background (`visibilitychange`), & unmount.
 * - Cursor-tracking ink-bleed hover glow, single restartable ink-drop ripple,
 *   progress ink-wipe + bone preview hairline + drag trail, non-sine spring
 *   visualizer (stiffness:180, damping:22, 20% jitter), scroll parallax (±4px),
 *   row click shake, page turn, vertical time slide, reduced-motion support.
 */
(function () {
  var SESSION_KEY = 'dave_cn_intro_seen';
  var prefersReduced = Boolean(
    window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches
  );
  var isMobile = function () { return window.innerWidth <= 768; };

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

  function buildFeatherSvg(cls) {
    return (
      '<svg class="cn-intro-feather ' + cls + '" viewBox="0 0 36 100" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">' +
      '<path d="M18 4 C32 24, 30 58, 18 92 C6 58, 4 24, 18 4 Z" fill="currentColor"/>' +
      '<line x1="18" y1="2" x2="18" y2="98" stroke="#E6DFD3" stroke-opacity="0.35" stroke-width="1"/>' +
      '</svg>'
    );
  }

  function mountStartupIntro() {
    var seen = false;
    try { seen = sessionStorage.getItem(SESSION_KEY) === '1'; } catch (_) {}
    if (seen) {
      document.body.classList.add('cn-ui-reveal');
      return;
    }

    var overlay = document.createElement('div');
    overlay.id = 'cn-startup-intro';
    overlay.className = 'cn-intro-overlay';
    overlay.setAttribute('aria-label', 'DaVE Player Intro');

    var titleText = 'DaVE PLAYER';
    var lettersHtml = '';
    for (var i = 0; i < titleText.length; i++) {
      var ch = titleText[i] === ' ' ? '&nbsp;' : titleText[i];
      var d = 1100 + i * 40;
      lettersHtml += '<span style="animation-delay:' + d + 'ms">' + ch + '</span>';
    }

    overlay.innerHTML =
      '<div class="cn-intro-pulse"></div>' +
      buildFeatherSvg('f1') +
      buildFeatherSvg('f2') +
      buildFeatherSvg('f3') +
      '<div class="cn-intro-line-wrap">' +
        '<div class="cn-intro-line-bleed"></div>' +
        '<div class="cn-intro-line"></div>' +
      '</div>' +
      '<div class="cn-intro-title-block">' +
        '<div class="cn-intro-title">' + lettersHtml + '</div>' +
        '<div class="cn-intro-underline"></div>' +
      '</div>' +
      '<div class="cn-intro-drop"></div>' +
      '<div class="cn-intro-ripple"></div>';

    document.body.appendChild(overlay);

    var dismissed = false;
    var autoTimer = null;
    var revealTimer = null;

    function cleanup() {
      overlay.removeEventListener('click', skip);
      document.removeEventListener('keydown', skip);
      if (autoTimer) clearTimeout(autoTimer);
      if (revealTimer) clearTimeout(revealTimer);
      if (overlay.parentNode) overlay.parentNode.removeChild(overlay);
    }

    function skip() {
      if (dismissed) return;
      dismissed = true;
      try { sessionStorage.setItem(SESSION_KEY, '1'); } catch (_) {}
      document.body.classList.add('cn-ui-reveal');
      overlay.classList.add('cn-intro-exit');
      setTimeout(cleanup, prefersReduced ? 180 : 420);
    }

    overlay.addEventListener('click', skip);
    document.addEventListener('keydown', skip);

    if (prefersReduced) {
      autoTimer = setTimeout(skip, 420);
    } else {
      revealTimer = setTimeout(function () {
        document.body.classList.add('cn-ui-reveal');
      }, 2000);
      autoTimer = setTimeout(skip, 2200);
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
    mountStartupIntro();

    var audio = document.getElementById('audio-player');
    var playBtn = document.getElementById('btn-play-pause');
    var dock = document.querySelector('.player-center-dock .transport-btns');
    var nowPlaying = document.querySelector('.now-playing');
    var artFrame = document.querySelector('.art-frame');
    var progressWrap = document.getElementById('progress-container');
    var progressFill = document.getElementById('progress-fill');
    var playerTitle = document.getElementById('player-title');
    var currentTimeEl = document.getElementById('current-time');
    var totalTimeEl = document.getElementById('total-time');

    initInkBleedHover();

    // Bone hover preview hairline + drag red trail on progress bar
    if (progressWrap) {
      var previewLine = document.createElement('div');
      previewLine.className = 'cn-scrub-preview-line';
      progressWrap.appendChild(previewLine);
      progressWrap.addEventListener('pointermove', function (e) {
        var rect = progressWrap.getBoundingClientRect();
        var x = Math.max(0, Math.min(rect.width, e.clientX - rect.left));
        previewLine.style.left = x + 'px';
      }, { passive: true });
      progressWrap.addEventListener('pointerdown', function () {
        progressWrap.classList.add('cn-dragging');
      });
      window.addEventListener('pointerup', function () {
        progressWrap.classList.remove('cn-dragging');
      });
    }

    // Play/Pause ink-drop ripple + 90° icon swap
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

    // Track row click sealed shake
    document.addEventListener('click', function (e) {
      var row = e.target && e.target.closest ? e.target.closest('.track-row') : null;
      if (row && !prefersReduced) {
        restartClass(row, 'cn-sealed-shake', 120);
      }
    });

    // Subtle ±4px scroll parallax on track rows (desktop only, not reduced motion)
    var tableContainer = document.querySelector('.table-container');
    if (tableContainer && !prefersReduced) {
      var scrollTick = false;
      tableContainer.addEventListener('scroll', function () {
        if (scrollTick || isMobile()) return;
        scrollTick = true;
        requestAnimationFrame(function () {
          var st = tableContainer.scrollTop;
          var shift = Math.max(-4, Math.min(4, ((st % 160) / 160 - 0.5) * 8));
          var rows = tableContainer.querySelectorAll('.track-row');
          for (var r = 0; r < rows.length; r++) {
            var dir = r % 2 === 0 ? 1 : -1;
            rows[r].style.setProperty('--cn-parallax', (shift * dir).toFixed(2) + 'px');
          }
          scrollTick = false;
        });
      }, { passive: true });
    }

    // Staggered row entrance (40ms, 300ms)
    var trackContainer = document.querySelector('.song-table tbody') || tableContainer;
    if (trackContainer && typeof MutationObserver !== 'undefined') {
      new MutationObserver(function (mutations) {
        var idx = 0;
        mutations.forEach(function (m) {
          m.addedNodes.forEach(function (node) {
            if (node.nodeType === 1 && node.classList && node.classList.contains('track-row') && !prefersReduced) {
              node.style.animationDelay = Math.min(idx, 18) * 40 + 'ms';
              node.classList.add('cn-row-enter');
              idx++;
            }
          });
        });
      }).observe(trackContainer, { childList: true, subtree: true });
    }

    // Track change: page turn + art ink-bleed reveal + progress ink-wipe
    if (playerTitle && typeof MutationObserver !== 'undefined') {
      var lastTitle = playerTitle.textContent;
      new MutationObserver(function () {
        var nextTitle = playerTitle.textContent;
        if (nextTitle !== lastTitle) {
          lastTitle = nextTitle;
          if (!prefersReduced) {
            restartClass(nowPlaying, 'cn-page-turn', 280);
            restartClass(artFrame, 'cn-art-reveal', 370);
            restartClass(progressFill, 'cn-ink-wipe', 320);
          }
        }
      }).observe(playerTitle, { childList: true, characterData: true, subtree: true });
    }

    // Dry vertical slide on time / duration change (150ms)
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

    // Non-sine spring-physics vertical bars (stiffness:180, damping:22, 20% random jitter)
    var barCount = 12;
    var RESTING_SCALE = 4 / 18;
    var bars = [];
    var scales = [];
    var vels = [];
    var targets = [];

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
        targets.push(RESTING_SCALE);
      }
      dock.appendChild(viz);
    }

    var playing = false;
    var inBackground = document.hidden;
    var targetTimer = 0;
    var lastTs = 0;
    var rafId = null;

    function syncState() {
      playing = Boolean(audio && !audio.paused && !audio.ended);
      inBackground = Boolean(document.hidden);
      document.body.classList.toggle('is-playing', playing);
      document.body.classList.toggle('cn-bg', inBackground);

      if (prefersReduced || inBackground) {
        if (rafId) { cancelAnimationFrame(rafId); rafId = null; }
        for (var r = 0; r < bars.length; r++) {
          scales[r] = playing && !inBackground ? 0.52 : RESTING_SCALE;
          vels[r] = 0;
          bars[r].style.transform = 'scaleY(' + scales[r].toFixed(3) + ')';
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
      targetTimer += dt;

      if (playing && targetTimer >= 0.11) {
        targetTimer = 0;
        var mobileScale = isMobile() ? 0.72 : 1.0;
        for (var t = 0; t < barCount; t++) {
          var centerBias = 1 - (Math.abs(t - barCount / 2) / (barCount / 2)) * 0.35;
          var jitter = 0.8 + Math.random() * 0.4; // 20% random jitter
          var energy = (0.18 + Math.random() * 0.68) * centerBias * jitter * mobileScale;
          targets[t] = Math.max(RESTING_SCALE, Math.min(0.98, energy));
        }
      }

      var k = 180;
      var c = 22;
      var settled = true;

      for (var m = 0; m < bars.length; m++) {
        var goal = playing ? targets[m] : RESTING_SCALE;
        var acc = k * (goal - scales[m]) - c * vels[m];
        vels[m] += acc * dt;
        scales[m] = Math.max(RESTING_SCALE * 0.8, Math.min(1, scales[m] + vels[m] * dt));
        bars[m].style.transform = 'scaleY(' + scales[m].toFixed(3) + ')';
        if (Math.abs(scales[m] - goal) > 0.008 || Math.abs(vels[m]) > 0.02) settled = false;
      }

      if ((!playing && settled) || inBackground) {
        for (var s = 0; s < bars.length; s++) {
          scales[s] = RESTING_SCALE;
          vels[s] = 0;
          bars[s].style.transform = 'scaleY(' + RESTING_SCALE.toFixed(3) + ')';
        }
        rafId = null;
        return;
      }

      rafId = requestAnimationFrame(stepSpring);
    }

    if (audio) {
      ['play', 'playing', 'pause', 'ended', 'emptied'].forEach(function (evt) {
        audio.addEventListener(evt, syncState);
      });
    }
    document.addEventListener('visibilitychange', syncState);
    window.addEventListener('beforeunload', function () {
      if (rafId) { cancelAnimationFrame(rafId); rafId = null; }
    });
    syncState();
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', initCursedNotebook);
  } else {
    initCursedNotebook();
  }
})();
