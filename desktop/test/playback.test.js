const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const src = require('node:fs').readFileSync(require.resolve('../src/app.js'), 'utf8');

// Run the renderer's handlers with deterministic audio events and a virtual clock.
function player(overrides = {}) {
  const events = {}, timers = new Map(), calls = [];
  const state = {
    audio: { addEventListener: (name, fn) => events[name] = fn, duration: 120, currentTime: 115 },
    playlist: ['A', 'B', 'C'], currentIndex: 0, isPlaying: true, isDJAutomix: true,
    activeRadioStation: null, isABLooping: false, isShuffle: false, djTimer: null,
    sleepTimerMode: null, repeatMode: 0, masterGain: null, showToast() {},
    setTimeout(fn) { timers.set(fn, fn); return fn; },
    clearTimeout(id) { timers.delete(id); },
    playTrack(i, restart) {
      state.cancelDJTransition();
      calls.push([i, restart]);
      state.currentIndex = i;
    },
    totalSecondsListened: 1, navigator: {}, progressFill: {style:{}},
    currentTimeEl: {}, totalTimeEl: {}, formatTime() {}, renderLyrics() {}, updatePlayPauseUI() {},
    ...overrides
  };
  const handlers = src.slice(src.indexOf("audio.addEventListener('timeupdate'"),
    src.indexOf('\n});', src.indexOf("audio.addEventListener('ended'")) + 4);
  const dj = src.slice(src.indexOf('function hasNextTrack()'), src.indexOf('btnToggleDJ?.addEventListener'));
  vm.runInNewContext(dj + handlers, state);
  events.timeupdate();
  return { state, calls, timers, events, tick: () => [...timers.values()].forEach(fn => fn()) };
}

test('repeat one requests a restart on ended, never an early transition', () => {
  const p = player({repeatMode: 2});
  p.tick();
  assert.deepEqual(p.calls, []);
  p.events.ended();
  assert.deepEqual(p.calls, [[0, true]]);
});

test('end-track timer and final track prevent an early mix', () => {
  assert.equal(player({sleepTimerMode: 'end-track'}).timers.size, 0);
  const p = player({currentIndex: 2});
  p.tick();
  p.events.ended();
  assert.equal(p.state.isPlaying, false);
  assert.deepEqual(p.calls, []);
});

test('repeat all wraps and a normal mix advances once', () => {
  const p = player({currentIndex: 2, repeatMode: 1});
  p.tick();
  assert.deepEqual(p.calls, [[0, true]]);
  const normal = player();
  normal.tick();
  assert.deepEqual(normal.calls, [[1, true]]);
});

for (const event of ['pause', 'seeking', 'ended', 'emptied']) {
  test(event + ' cancels stale DJ timer', () => {
    const p = player();
    assert.equal(p.timers.size, 1);
    p.events[event]();
    p.tick();
    assert.deepEqual(p.calls, event === 'ended' ? [[1, true]] : []);
  });
}

test('a manual track change invalidates the scheduled transition', () => {
  const p = player();
  p.state.currentIndex = 1;
  p.tick();
  assert.deepEqual(p.calls, []);
});

test('repeat restarts the loaded audio without toggling pause or creating a new URL', async () => {
  const p = player({repeatMode: 2, playlist: [{title:'A', artist:'B', fileObj:{}}]});
  let plays = 0;
  Object.assign(p.state.audio, {src: 'blob:existing', play: async () => { plays++; }});
  Object.assign(p.state, {
    initAudioEngine() {}, audioCtx: null, playerTitle: {}, playerArtist: {}, playerArt: {},
    applyDynamicArtworkPalette() {}, artGlow: {style:{}}, setupMediaSession() {}, renderQueueDrawer() {},
    document: {getElementById() {}}, favorites: new Set(), btnLike: {classList: {remove() {}}},
    renderTrackList() {}, renderPhoneTracksList() {}, applyPlaybackRateAndPitch() {},
    localStorage: {setItem() {}}, trackPlayCounts: {}
  });
  vm.runInContext(src.slice(src.indexOf('function playTrack('), src.indexOf('function updatePlayPauseUI(')), p.state);
  p.events.ended();
  await Promise.resolve();
  assert.equal(plays, 1);
  assert.equal(p.state.audio.currentTime, 0);
  assert.equal(p.state.audio.src, 'blob:existing');
});
