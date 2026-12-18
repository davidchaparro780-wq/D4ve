/* Non-invasive Cursed Notebook visual observer:
 * - Toggles `body.is-playing` from the existing #audio-player element so the
 *   subtle crimson pulse fires ONLY while music is playing.
 * - Animates thin bone & blood-red vertical bars organically without touching
 *   app.js's existing Web Audio MediaElementSourceNode.
 */
(function () {
  function initCursedNotebook() {
    var audio = document.getElementById('audio-player');
    var dock = document.querySelector('.player-center-dock .transport-btns');

    var viz = null;
    var bars = [];
    if (dock && !document.getElementById('cn-player-visualizer')) {
      viz = document.createElement('div');
      viz.id = 'cn-player-visualizer';
      viz.className = 'cn-player-visualizer';
      viz.setAttribute('aria-hidden', 'true');
      for (var i = 0; i < 12; i++) {
        var bar = document.createElement('span');
        viz.appendChild(bar);
        bars.push(bar);
      }
      dock.appendChild(viz);
    }

    var playing = false;
    var phase = 0;
    var rafId = null;

    function syncBodyState() {
      playing = Boolean(audio && !audio.paused && !audio.ended);
      document.body.classList.toggle('is-playing', playing);
      if (playing && !rafId) {
        rafId = requestAnimationFrame(tick);
      } else if (!playing && bars.length) {
        for (var j = 0; j < bars.length; j++) {
          bars[j].style.height = '3px';
        }
      }
    }

    function tick() {
      if (!playing) {
        rafId = null;
        return;
      }
      phase += 0.14;
      for (var k = 0; k < bars.length; k++) {
        var w = Math.abs(Math.sin(phase + k * 0.65));
        var h = Math.round(3 + w * 14 * (0.65 + 0.35 * Math.abs(Math.cos(phase * 0.4 + k * 0.3))));
        bars[k].style.height = h + 'px';
      }
      rafId = requestAnimationFrame(tick);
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
