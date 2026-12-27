/*
 * DaVE Player — Reproductor web para PC.
 *
 * Los archivos locales se leen con File API y se reproducen con <audio> +
 * Web Audio API (ecualizador de 10 bandas y visualizador). La biblioteca se
 * guarda en IndexedDB de este navegador. Si el usuario inicia sesión con su
 * cuenta DaVE Player, la lista de canciones (solo metadatos, nunca el audio)
 * se sincroniza con Firestore a través de `reproductor-cloud.js`.
 */
(function () {
  'use strict';

  var Core = window.DavePlayerCore;
  if (!Core) {
    if (window.console) console.error('DaVE Player: no se cargó reproductor-core.js');
    return;
  }
  var cloud = window.DaveCloud && typeof window.DaveCloud.create === 'function' ? window.DaveCloud.create() : null;

  // ---------------------------------------------------------------------------
  // Constantes
  // ---------------------------------------------------------------------------

  var DB_NAME = 'dave-player-web';
  var DB_VERSION = 1;
  var DB_STORE = 'tracks';
  var SETTINGS_KEY = 'dave_web_player_v1';
  var PHONE_KEY = 'dave_web_phone_address';
  var PHONE_CODE_KEY = 'dave_web_phone_code';
  var PHONE_AUTO_OFF_KEY = 'dave_web_phone_auto_off';
  var PHONE_BRIDGE_URL = 'http://127.0.0.1:8788';
  var SEEK_STEP = 5;
  var MAX_COVER_BYTES = 12 * 1024 * 1024;
  var ADD_BATCH_SIZE = 4;
  var IDLE_VIZ_BARS = 36;
  var CLOUD_SYNC_DELAY = 450;
  var VERIFY_RESEND_COOLDOWN_MS = 30000;

  // ---------------------------------------------------------------------------
  // Estado
  // ---------------------------------------------------------------------------

  var state = {
    tracks: [],
    queue: [],
    order: [],
    orderPos: 0,
    currentId: null,
    isPlaying: false,
    shuffle: false,
    repeat: 0, // 0: off, 1: all, 2: one
    volume: 0.8,
    muted: false,
    eqPreset: 'flat',
    sort: 'added',
    search: '',
    loaded: false,
    busy: false,
    persistDisabled: false,
    pendingResume: null,
    // Cuenta y nube
    authReady: false,
    authOffline: false,
    cloudStatus: 'signed-out', // signed-out | syncing | synced | error
    cloudError: '',
    cloudRetryable: false,
    cloudLastSyncAt: 0,
    // Celular por WiFi (streaming a través del puente local)
    phoneAddress: '',
    phoneCode: '',
    phoneSongs: [],
    phoneStatus: 'idle', // idle | connecting | connected | error
    phoneError: '',
    phoneConnectedAt: 0
  };

  var els = {};
  var audio = null;
  var restorePromise = null;

  // Web Audio
  var audioCtx = null;
  var sourceNode = null;
  var eqFilters = [];
  var analyser = null;
  var vizData = null;
  var vizRaf = 0;
  var reduceMotion = window.matchMedia ? window.matchMedia('(prefers-reduced-motion: reduce)') : { matches: false };

  // Temporizadores / banderas
  var saveTimer = 0;
  var lastPositionSaveAt = 0;
  var lastAddedAt = 0;
  var lastPlaybackErrorAt = 0;
  var seeking = false;
  var searchTimer = 0;
  var dragDepth = 0;

  // Cuenta y sincronización
  var authMode = 'signin';
  var authBusy = false;
  var authRestoreInFlight = false;
  var verifyCooldownTimer = 0;
  var verifyCooldownUntil = 0;
  var cloudSyncTimer = 0;
  var cloudSyncInFlight = false;
  var cloudSyncPending = false;
  var cloudSyncPromise = null;
  var cloudSyncAttempt = 0;
  var cloudLastSavedSignature = null;
  var cloudSyncKeepalive = false;
  var lastCloudToastCode = '';

  var collator = new Intl.Collator('es', { sensitivity: 'base', numeric: true });

  // ---------------------------------------------------------------------------
  // Utilidades DOM
  // ---------------------------------------------------------------------------

  function $(id) {
    return document.getElementById(id);
  }

  function escapeHtml(value) {
    return String(value == null ? '' : value)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function cleanText(value) {
    return String(value == null ? '' : value).replace(/\s+/g, ' ').trim().slice(0, 200);
  }

  function normalizeSearch(text) {
    return String(text || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '');
  }

  function currentTrack() {
    return state.currentId ? getTrack(state.currentId) : null;
  }

  function getTrack(id) {
    for (var i = 0; i < state.tracks.length; i++) {
      if (state.tracks[i].id === id) return state.tracks[i];
    }
    return null;
  }

  // ---------------------------------------------------------------------------
  // Avisos
  // ---------------------------------------------------------------------------

  function showToast(message, kind) {
    if (!els.toastRegion) return;
    while (els.toastRegion.children.length >= 3) els.toastRegion.removeChild(els.toastRegion.firstChild);
    var toast = document.createElement('div');
    toast.className = 'toast is-' + (kind || 'info');
    toast.textContent = message;
    els.toastRegion.appendChild(toast);
    window.setTimeout(function () {
      toast.classList.add('is-leaving');
      window.setTimeout(function () {
        if (toast.parentNode) toast.parentNode.removeChild(toast);
      }, 240);
    }, 4200);
  }

  // ---------------------------------------------------------------------------
  // Ajustes (localStorage)
  // ---------------------------------------------------------------------------

  function loadSettings() {
    try {
      var raw = JSON.parse(window.localStorage.getItem(SETTINGS_KEY) || '{}') || {};
      if (typeof raw.volume === 'number' && isFinite(raw.volume)) state.volume = Core.clamp(raw.volume, 0, 1);
      state.muted = !!raw.muted;
      state.shuffle = !!raw.shuffle;
      if (raw.repeat === 0 || raw.repeat === 1 || raw.repeat === 2) state.repeat = raw.repeat;
      if (Core.EQ_PRESETS.some(function (preset) { return preset.id === raw.eqPreset; })) state.eqPreset = raw.eqPreset;
      if (['added', 'title', 'artist', 'album', 'duration'].indexOf(raw.sort) !== -1) state.sort = raw.sort;
      if (typeof raw.lastTrackId === 'string' && raw.lastTrackId) {
        state.pendingResume = {
          id: raw.lastTrackId,
          position: typeof raw.lastPosition === 'number' && isFinite(raw.lastPosition) && raw.lastPosition > 0 ? raw.lastPosition : 0
        };
      }
    } catch (err) {
      // Ajustes corruptos o almacenamiento bloqueado: valores por defecto.
    }
  }

  function saveSettings(immediate) {
    var write = function () {
      saveTimer = 0;
      try {
        window.localStorage.setItem(SETTINGS_KEY, JSON.stringify({
          volume: state.volume,
          muted: state.muted,
          shuffle: state.shuffle,
          repeat: state.repeat,
          eqPreset: state.eqPreset,
          sort: state.sort,
          lastTrackId: state.currentId || null,
          lastPosition: state.currentId && audio && isFinite(audio.currentTime) ? Math.max(0, audio.currentTime) : 0
        }));
      } catch (err) {
        // Sin almacenamiento: la sesión sigue funcionando.
      }
    };
    if (immediate) {
      if (saveTimer) window.clearTimeout(saveTimer);
      write();
      return;
    }
    if (!saveTimer) saveTimer = window.setTimeout(write, 250);
  }

  function maybeSavePosition() {
    var now = Date.now();
    if (now - lastPositionSaveAt < 2500) return;
    lastPositionSaveAt = now;
    saveSettings();
  }

  // ---------------------------------------------------------------------------
  // IndexedDB (biblioteca persistente en el navegador)
  // ---------------------------------------------------------------------------

  var dbPromise = null;

  function openDb() {
    if (!('indexedDB' in window)) return Promise.resolve(null);
    if (!dbPromise) {
      dbPromise = new Promise(function (resolve) {
        var request;
        try {
          request = window.indexedDB.open(DB_NAME, DB_VERSION);
        } catch (err) {
          resolve(null);
          return;
        }
        request.onupgradeneeded = function () {
          var db = request.result;
          if (!db.objectStoreNames.contains(DB_STORE)) db.createObjectStore(DB_STORE, { keyPath: 'id' });
        };
        request.onsuccess = function () { resolve(request.result); };
        request.onerror = function () { resolve(null); };
        request.onblocked = function () { resolve(null); };
      });
    }
    return dbPromise;
  }

  function idbRequest(mode, action) {
    return openDb().then(function (db) {
      if (!db) throw new Error('IndexedDB no disponible');
      return new Promise(function (resolve, reject) {
        var tx;
        try {
          tx = db.transaction(DB_STORE, mode);
        } catch (err) {
          reject(err);
          return;
        }
        var store = tx.objectStore(DB_STORE);
        var req = action(store);
        var result;
        if (req) req.onsuccess = function () { result = req.result; };
        tx.oncomplete = function () { resolve(result); };
        tx.onerror = function () { reject(tx.error || (req && req.error) || new Error('Error de IndexedDB')); };
        tx.onabort = function () { reject(tx.error || new Error('Transacción cancelada')); };
      });
    });
  }

  function idbGetAll() {
    return idbRequest('readonly', function (store) { return store.getAll(); });
  }

  function idbPut(record) {
    return idbRequest('readwrite', function (store) { return store.put(record); });
  }

  function idbDelete(id) {
    return idbRequest('readwrite', function (store) { return store.delete(id); });
  }

  function idbClear() {
    return idbRequest('readwrite', function (store) { return store.clear(); });
  }

  function recordFromTrack(track) {
    return {
      id: track.id,
      file: track.file,
      fileName: track.fileName || (track.file && track.file.name) || '',
      fileSize: track.fileSize != null ? track.fileSize : (track.file ? track.file.size : 0),
      fileModified: track.fileModified != null ? track.fileModified : (track.file ? track.file.lastModified : 0),
      title: track.title,
      artist: track.artist,
      album: track.album,
      albumArtist: track.albumArtist,
      genre: track.genre,
      year: track.year,
      track: track.track,
      duration: track.duration,
      cover: track.coverBlob || null,
      addedAt: track.addedAt
    };
  }

  function trackFromRecord(record) {
    if (!record || !record.id || !(record.file instanceof Blob)) return null;
    var coverBlob = record.cover instanceof Blob ? record.cover : null;
    var fileName = record.fileName || record.file.name || '';
    var fileSize = typeof record.fileSize === 'number' && isFinite(record.fileSize) ? record.fileSize : record.file.size;
    var fileModified = typeof record.fileModified === 'number' && isFinite(record.fileModified) ? record.fileModified : (record.file.lastModified || 0);
    return {
      id: record.id,
      file: record.file,
      fileName: fileName,
      fileSize: fileSize,
      fileModified: fileModified,
      url: URL.createObjectURL(record.file),
      coverBlob: coverBlob,
      coverUrl: coverBlob ? URL.createObjectURL(coverBlob) : null,
      title: cleanText(record.title) || Core.parseFileName(record.file.name || '').title,
      artist: cleanText(record.artist),
      album: cleanText(record.album),
      albumArtist: cleanText(record.albumArtist),
      genre: cleanText(record.genre),
      year: cleanText(record.year),
      track: cleanText(record.track),
      duration: typeof record.duration === 'number' && isFinite(record.duration) && record.duration > 0 ? record.duration : 0,
      addedAt: typeof record.addedAt === 'number' ? record.addedAt : 0,
      ext: Core.extensionOf(record.file.name || '')
    };
  }

  function requestPersistentStorage() {
    try {
      if (navigator.storage && typeof navigator.storage.persist === 'function') {
        navigator.storage.persist().catch(function () {});
      }
    } catch (err) {
      // Sin soporte de almacenamiento persistente.
    }
  }

  // ---------------------------------------------------------------------------
  // Identidad y metadatos de cada pista
  // ---------------------------------------------------------------------------

  function hashString(text) {
    var hash = 0x811c9dc5;
    for (var i = 0; i < text.length; i++) {
      hash ^= text.charCodeAt(i);
      hash = Math.imul(hash, 0x01000193);
    }
    return (hash >>> 0).toString(36);
  }

  function makeTrackId(file) {
    var seed = file.name + '|' + file.size + '|' + file.lastModified;
    return 'tr-' + hashString(seed) + '-' + file.size.toString(36).slice(-6);
  }

  function readMp4Moov(file) {
    var offset = 0;
    var guard = 0;
    function step() {
      if (offset + 8 > file.size || guard++ > 256) return Promise.resolve(null);
      return file.slice(offset, offset + 16).arrayBuffer().then(function (buffer) {
        var head = new Uint8Array(buffer);
        if (head.length < 8) return null;
        var size = Core.readUint32BE(head, 0);
        var type = Core.asciiAt(head, 4, 4);
        var header = 8;
        if (size === 1) {
          if (head.length < 16) return null;
          size = Core.readUint32BE(head, 8) * 4294967296 + Core.readUint32BE(head, 12);
          header = 16;
        } else if (size === 0) {
          size = file.size - offset;
        }
        if (size < header) return null;
        if (type === 'moov') {
          var end = Math.min(file.size, offset + Math.min(size, 64 * 1024 * 1024));
          return file.slice(offset, end).arrayBuffer().then(function (moovBuffer) {
            return new Uint8Array(moovBuffer);
          });
        }
        offset += size;
        return step();
      });
    }
    return step().catch(function () { return null; });
  }

  function extractMetadata(file) {
    var ext = Core.extensionOf(file.name);
    return Promise.resolve().then(function () {
      if (ext === 'mp3') {
        return file.slice(0, 10).arrayBuffer().then(function (headBuffer) {
          var head = new Uint8Array(headBuffer);
          if (head.length < 10 || Core.asciiAt(head, 0, 3) !== 'ID3') return {};
          var tagSize = Core.readSyncsafe32(head, 6) + 10;
          var end = Math.min(file.size, tagSize + 64, 32 * 1024 * 1024);
          return file.slice(0, end).arrayBuffer().then(function (tagBuffer) {
            return Core.parseID3v2(new Uint8Array(tagBuffer)) || {};
          });
        });
      }
      if (ext === 'flac') {
        return file.slice(0, Math.min(file.size, 8 * 1024 * 1024)).arrayBuffer().then(function (buffer) {
          return Core.parseFlacMetadata(new Uint8Array(buffer)) || {};
        });
      }
      if (ext === 'm4a' || ext === 'mp4') {
        return readMp4Moov(file).then(function (moov) {
          return moov ? Core.parseMp4Metadata(moov) || {} : {};
        });
      }
      if (ext === 'ogg' || ext === 'oga' || ext === 'opus') {
        return file.slice(0, Math.min(file.size, 512 * 1024)).arrayBuffer().then(function (buffer) {
          return Core.parseOggMetadata(new Uint8Array(buffer)) || {};
        });
      }
      return {};
    }).catch(function (err) {
      console.warn('DaVE Player: no se pudieron leer los metadatos de ' + file.name, err);
      return {};
    });
  }

  function probeDuration(file) {
    return new Promise(function (resolve) {
      var settled = false;
      var timer = 0;
      var url = URL.createObjectURL(file);
      var probe = new Audio();
      var finish = function (value) {
        if (settled) return;
        settled = true;
        window.clearTimeout(timer);
        probe.removeAttribute('src');
        try { probe.load(); } catch (err) { /* nada */ }
        URL.revokeObjectURL(url);
        resolve(value);
      };
      timer = window.setTimeout(function () { finish(0); }, 8000);
      probe.preload = 'metadata';
      probe.addEventListener('loadedmetadata', function () {
        finish(isFinite(probe.duration) && probe.duration > 0 ? probe.duration : 0);
      }, { once: true });
      probe.addEventListener('error', function () { finish(0); }, { once: true });
      probe.src = url;
    });
  }

  function buildTrack(id, file) {
    return extractMetadata(file).then(function (parsed) {
      var fallback = Core.parseFileName(file.name);
      var coverBlob = null;
      if (parsed.cover && parsed.cover.data && parsed.cover.data.length > 0 && parsed.cover.data.length <= MAX_COVER_BYTES) {
        coverBlob = new Blob([parsed.cover.data], { type: parsed.cover.mime || 'image/jpeg' });
      }
      var duration = typeof parsed.duration === 'number' && isFinite(parsed.duration) && parsed.duration > 0 ? parsed.duration : 0;
      var durationPromise = duration > 0 ? Promise.resolve(duration) : probeDuration(file);
      return durationPromise.then(function (resolvedDuration) {
        var track = {
          id: id,
          cloudOnly: false,
          file: file,
          fileName: file.name,
          fileSize: file.size,
          fileModified: file.lastModified || 0,
          url: URL.createObjectURL(file),
          coverBlob: coverBlob,
          coverUrl: coverBlob ? URL.createObjectURL(coverBlob) : null,
          title: cleanText(parsed.title) || fallback.title || file.name,
          artist: cleanText(parsed.artist) || cleanText(fallback.artist),
          album: cleanText(parsed.album),
          albumArtist: cleanText(parsed.albumArtist),
          genre: cleanText(parsed.genre),
          year: cleanText(parsed.year),
          track: cleanText(parsed.track),
          duration: resolvedDuration,
          addedAt: Date.now(),
          ext: Core.extensionOf(file.name)
        };
        return track;
      });
    });
  }

  function releaseTrack(track) {
    if (!track) return;
    try { if (track.url) URL.revokeObjectURL(track.url); } catch (err) { /* nada */ }
    try { if (track.coverUrl) URL.revokeObjectURL(track.coverUrl); } catch (err) { /* nada */ }
  }

  // ---------------------------------------------------------------------------
  // Biblioteca: orden, búsqueda y render
  // ---------------------------------------------------------------------------

  function sortTracks(list, sort) {
    var arr = list.slice();
    function textKey(track, key) {
      var value = String(track[key] || '').trim();
      return value || '\uffff';
    }
    if (sort === 'title') {
      arr.sort(function (a, b) { return collator.compare(textKey(a, 'title'), textKey(b, 'title')) || collator.compare(a.artist || '\uffff', b.artist || '\uffff'); });
    } else if (sort === 'artist') {
      arr.sort(function (a, b) { return collator.compare(textKey(a, 'artist'), textKey(b, 'artist')) || collator.compare(textKey(a, 'title'), textKey(b, 'title')); });
    } else if (sort === 'album') {
      arr.sort(function (a, b) { return collator.compare(textKey(a, 'album'), textKey(b, 'album')) || collator.compare(textKey(a, 'title'), textKey(b, 'title')); });
    } else if (sort === 'duration') {
      arr.sort(function (a, b) { return (a.duration || 0) - (b.duration || 0) || collator.compare(textKey(a, 'title'), textKey(b, 'title')); });
    } else {
      arr.sort(function (a, b) { return (a.addedAt || 0) - (b.addedAt || 0); });
    }
    return arr;
  }

  function getVisibleTracks() {
    var query = normalizeSearch(state.search).trim();
    var list = state.tracks;
    if (query) {
      var terms = query.split(/\s+/).filter(Boolean);
      list = state.tracks.filter(function (track) {
        var haystack = normalizeSearch(track.title + ' ' + track.artist + ' ' + track.album + ' ' + (track.fileName || (track.file ? track.file.name : '')));
        return terms.every(function (term) { return haystack.indexOf(term) !== -1; });
      });
    }
    return sortTracks(list, state.sort);
  }

  function updateCounts(visibleCount) {
    var total = state.tracks.length;
    var shown = typeof visibleCount === 'number' ? visibleCount : total;
    var label;
    if (state.search.trim() && shown !== total) {
      label = shown + ' de ' + total + (total === 1 ? ' canción' : ' canciones');
    } else {
      label = total + (total === 1 ? ' canción' : ' canciones');
    }
    if (total > 0) {
      var totalDuration = 0;
      var cloudOnlyCount = 0;
      var streamCount = 0;
      for (var i = 0; i < state.tracks.length; i++) {
        totalDuration += state.tracks[i].duration || 0;
        if (state.tracks[i].streamUrl) streamCount += 1;
        else if (state.tracks[i].cloudOnly) cloudOnlyCount += 1;
      }
      if (streamCount > 0) label += ' · ' + streamCount + ' por WiFi';
      if (cloudOnlyCount > 0) label += ' · ' + cloudOnlyCount + ' sin archivo';
      var long = Core.formatDurationLong(totalDuration);
      if (long) label += ' · ' + long;
    }
    els.trackCount.textContent = label;
  }

  function updateLibraryControls() {
    var hasTracks = state.tracks.length > 0;
    els.searchInput.disabled = !hasTracks;
    els.sortSelect.disabled = !hasTracks;
    els.btnClearLibrary.disabled = !hasTracks || state.busy;
    els.btnAddFiles.disabled = state.busy;
    els.btnAddFolder.disabled = state.busy;
    els.btnEmptyFiles.disabled = state.busy;
    els.btnEmptyFolder.disabled = state.busy;
    els.sortSelect.value = state.sort;
  }

  function trackRowHtml(track, index) {
    var current = track.id === state.currentId;
    var playing = current && state.isPlaying;
    var stream = isStreamTrack(track);
    var cloudOnly = !!track.cloudOnly && !stream;
    var classes = 'track-row' + (current ? ' is-current' : '') + (playing ? ' is-playing' : '') + (cloudOnly ? ' is-cloud' : '') + (stream ? ' is-stream' : '');
    var title = escapeHtml(track.title);
    var artist = escapeHtml(track.artist || 'Artista desconocido');
    var album = escapeHtml(track.album || '—');
    var cover;
    if (track.coverUrl) {
      cover = '<img src="' + track.coverUrl + '" alt="" loading="lazy" draggable="false">';
    } else if (cloudOnly) {
      cover = '<span class="cover-fallback" aria-hidden="true"><svg class="icon"><use href="#i-cloud"></use></svg></span>';
    } else {
      cover = '<span class="cover-fallback" aria-hidden="true"><svg class="icon"><use href="#i-music"></use></svg></span>';
    }
    var indexHtml = cloudOnly
      ? '<span class="track-index is-cloud" aria-hidden="true"><svg class="icon"><use href="#i-cloud"></use></svg></span>'
      : '<span class="track-index" aria-hidden="true"><span class="track-num">' + (index + 1) + '</span><span class="playing-bars"><i></i><i></i><i></i></span></span>';
    var action = cloudOnly ? 'Sin archivo en este dispositivo' : (playing ? 'Pausar' : 'Reproducir');
    var badge = cloudOnly
      ? '<span class="track-cloud-badge">Solo en la nube · añade el archivo</span>'
      : (stream ? '<span class="track-stream-badge">Celular por WiFi · streaming</span>' : '');
    var removeHtml = stream ? '' : '<button type="button" class="track-remove" data-action="remove" aria-label="Quitar ' + title + ' de la biblioteca" title="Quitar de la biblioteca"><svg class="icon" aria-hidden="true"><use href="#i-x"></use></svg></button>';
    return '<li class="' + classes + '" data-id="' + track.id + '">' +
      '<button type="button" class="track-hit"' + (current ? ' aria-current="true"' : '') + '>' +
      '<span class="sr-only track-action">' + action + '</span>' +
      indexHtml +
      '<span class="track-cover">' + cover + '</span>' +
      '<span class="track-main"><span class="track-title">' + title + '</span><span class="track-artist">' + artist + '</span>' + badge + '</span>' +
      '<span class="track-album" title="' + album + '"' + (track.album ? '' : ' aria-hidden="true"') + '>' + album + '</span>' +
      '<span class="track-duration">' + (track.duration ? Core.formatTime(track.duration) : '--:--') + '</span>' +
      '</button>' +
      removeHtml +
      '</li>';
  }

  function renderLibrary() {
    if (!state.loaded) return;
    var visible = getVisibleTracks();
    var total = state.tracks.length;
    els.libraryLoading.hidden = true;
    els.emptyState.hidden = total > 0;
    var noResults = total > 0 && visible.length === 0;
    els.noResults.hidden = !noResults;
    if (noResults) {
      els.noResults.innerHTML = 'No hay canciones que coincidan con <strong>“' + escapeHtml(state.search.trim()) + '”</strong>.';
    }
    els.trackList.hidden = visible.length === 0;
    if (visible.length) {
      var html = '';
      for (var i = 0; i < visible.length; i++) html += trackRowHtml(visible[i], i);
      els.trackList.innerHTML = html;
    } else {
      els.trackList.innerHTML = '';
    }
    updatePlayUI();
    updateCounts(visible.length);
    updateLibraryControls();
  }

  function updateRowDuration(track) {
    var row = els.trackList.querySelector('.track-row[data-id="' + track.id + '"] .track-duration');
    if (row) row.textContent = track.duration ? Core.formatTime(track.duration) : '--:--';
  }

  function setLibraryStatus(text) {
    if (text) {
      els.libraryStatusText.textContent = text;
      els.libraryStatus.hidden = false;
    } else {
      els.libraryStatus.hidden = true;
      els.libraryStatusText.textContent = '';
    }
  }

  // ---------------------------------------------------------------------------
  // Añadir, quitar y vaciar
  // ---------------------------------------------------------------------------

  function addFiles(fileList) {
    var files = Array.prototype.slice.call(fileList || []).filter(function (file) {
      return file && file.size > 0 && Core.isAudioFile(file.name, file.type);
    });
    if (!files.length) {
      showToast('No se encontraron archivos de audio compatibles.', 'warn');
      return Promise.resolve();
    }
    if (state.busy) {
      showToast('Espera a que termine de leerse la tanda anterior.', 'info');
      return Promise.resolve();
    }
    var waiting = state.loaded ? Promise.resolve() : (restorePromise || Promise.resolve());
    return waiting.then(function () { return runAddFiles(files); });
  }

  function runAddFiles(files) {
    var existing = {};
    var cloudByKey = {};
    state.tracks.forEach(function (track) {
      if (track.cloudOnly) {
        var key = Core.cloudKey(track.fileName || '', track.fileSize || 0);
        (cloudByKey[key] = cloudByKey[key] || []).push(track);
      } else {
        existing[track.id] = true;
      }
    });
    var seen = {};
    var work = [];
    var relinkTaken = [];
    files.forEach(function (file) {
      var id = makeTrackId(file);
      if (existing[id] || seen[id]) return;
      seen[id] = true;
      var candidates = cloudByKey[Core.cloudKey(file.name, file.size)] || [];
      var match = null;
      for (var i = 0; i < candidates.length; i++) {
        if (relinkTaken.indexOf(candidates[i]) !== -1) continue;
        if (!match || candidates[i].fileModified === (file.lastModified || 0)) {
          match = candidates[i];
          if (candidates[i].fileModified === (file.lastModified || 0)) break;
        }
      }
      if (match) {
        relinkTaken.push(match);
        work.push({ id: id, file: file, relink: match });
      } else if (candidates.length > 0) {
        // Misma canción que ya está en la nube dentro de esta tanda: duplicada.
        return;
      } else {
        work.push({ id: id, file: file, relink: null });
      }
    });
    var skipped = files.length - work.length;
    if (!work.length) {
      showToast('Esas canciones ya están en tu biblioteca.', 'info');
      return Promise.resolve();
    }
    state.busy = true;
    updateLibraryControls();
    var added = 0;
    var relinked = 0;
    var persistFailed = false;
    // Conserva el orden de selección aunque los metadatos terminen a distinto ritmo.
    var addedBase = Math.max(Date.now(), lastAddedAt + 1);
    var addedSeq = 0;
    var total = work.length;
    setLibraryStatus('Leyendo ' + total + (total === 1 ? ' canción' : ' canciones') + '… 0/' + total);

    function replaceCloudTrack(cloudTrack, localTrack) {
      for (var i = 0; i < state.tracks.length; i++) {
        if (state.tracks[i] === cloudTrack) {
          state.tracks[i] = localTrack;
          return;
        }
      }
      state.tracks.push(localTrack);
    }

    function addToChain(track, chain) {
      if (state.persistDisabled) return chain;
      return chain.then(function () {
        return idbPut(recordFromTrack(track)).catch(function (err) {
          console.warn('DaVE Player: IndexedDB rechazó la pista', err);
          state.persistDisabled = true;
          persistFailed = true;
        });
      });
    }

    function nextBatch(start) {
      if (start >= total) return Promise.resolve();
      var batch = work.slice(start, start + ADD_BATCH_SIZE);
      return Promise.all(batch.map(function (item) {
        return buildTrack(item.id, item.file).catch(function (err) {
          console.warn('DaVE Player: no se pudo añadir ' + item.file.name, err);
          return null;
        });
      })).then(function (built) {
        var chain = Promise.resolve();
        built.forEach(function (track, index) {
          if (!track) return;
          var item = batch[index];
          if (item.relink) {
            // El archivo local recupera su sitio en la biblioteca de la cuenta.
            var cloudTrack = item.relink;
            track.addedAt = cloudTrack.addedAt || Date.now();
            replaceCloudTrack(cloudTrack, track);
            relinked += 1;
            chain = addToChain(track, chain);
            return;
          }
          track.addedAt = addedBase + addedSeq;
          addedSeq += 1;
          lastAddedAt = track.addedAt;
          state.tracks.push(track);
          added += 1;
          chain = addToChain(track, chain);
        });
        return chain.then(function () {
          var done = Math.min(start + ADD_BATCH_SIZE, total);
          setLibraryStatus('Leyendo ' + total + (total === 1 ? ' canción' : ' canciones') + '… ' + Math.min(done, total) + '/' + total);
          return nextBatch(start + ADD_BATCH_SIZE);
        });
      });
    }

    return nextBatch(0).then(function () {
      state.busy = false;
      setLibraryStatus(null);
      if (added === 0 && relinked === 0) {
        updateLibraryControls();
        showToast('No se pudo leer ninguna de las canciones seleccionadas.', 'error');
        return;
      }
      if (state.currentId && !getTrack(state.currentId)) {
        stopPlayback();
        ensurePlaybackSelection();
      }
      renderLibrary();
      if (!state.currentId) {
        var visible = getVisibleTracks().filter(isPlayable);
        if (visible.length) {
          startQueue(visible.map(function (track) { return track.id; }), visible[0].id);
          setCurrent(visible[0].id, { autoplay: false });
        }
      }
      var parts = [];
      if (added > 0) parts.push('Se añadieron ' + added + (added === 1 ? ' canción' : ' canciones'));
      if (relinked > 0) parts.push((added > 0 ? 'se vincularon ' : 'Se vincularon ') + relinked + (relinked === 1 ? ' canción' : ' canciones') + ' de tu cuenta');
      if (skipped > 0) parts.push(skipped + (skipped === 1 ? ' duplicada omitida' : ' duplicadas omitidas'));
      showToast(parts.join(' · '), 'success');
      if (persistFailed) {
        showToast('La biblioteca supera el espacio del navegador: estas canciones solo estarán disponibles durante esta sesión.', 'warn');
      } else {
        requestPersistentStorage();
      }
      if (isSignedIn()) scheduleCloudSync(250);
    }, function (err) {
      state.busy = false;
      setLibraryStatus(null);
      updateLibraryControls();
      console.error('DaVE Player: fallo al añadir archivos', err);
      showToast('Ocurrió un error al añadir las canciones.', 'error');
    });
  }

  function removeTrack(id) {
    var track = getTrack(id);
    if (!track) return Promise.resolve();
    var wasCurrent = state.currentId === id;
    var wasPlaying = state.isPlaying;
    var inQueue = state.queue.indexOf(id) !== -1;
    if (inQueue) {
      var nextId = null;
      if (wasCurrent) {
        var nextPos = state.orderPos + 1;
        if (nextPos < state.order.length) nextId = state.queue[state.order[nextPos]];
        else if (state.repeat === 1 && state.queue.length > 1) nextId = state.queue[state.order[0]];
      } else {
        nextId = state.currentId;
      }
      var queueIndex = state.queue.indexOf(id);
      state.queue.splice(queueIndex, 1);
      if (nextId === id) nextId = null;
      if (wasCurrent) {
        if (nextId && getTrack(nextId)) {
          var startIndex = state.queue.indexOf(nextId);
          state.order = Core.buildPlayOrder(state.queue.length, startIndex, state.shuffle, Math.random);
          state.orderPos = state.shuffle ? 0 : startIndex;
          setCurrent(nextId, { autoplay: wasPlaying });
        } else {
          stopPlayback();
        }
      } else if (state.currentId) {
        var currentIndex = state.queue.indexOf(state.currentId);
        if (state.shuffle) {
          state.order = Core.buildPlayOrder(state.queue.length, currentIndex, true, Math.random);
          state.orderPos = 0;
        } else {
          state.order = state.queue.map(function (_, index) { return index; });
          state.orderPos = currentIndex;
        }
      }
    } else if (wasCurrent) {
      stopPlayback();
    }
    state.tracks = state.tracks.filter(function (item) { return item.id !== id; });
    releaseTrack(track);
    if (state.tracks.length === 0) {
      state.search = '';
      els.searchInput.value = '';
    }
    var removal = (track.cloudOnly || state.persistDisabled) ? Promise.resolve() : idbDelete(id).catch(function (err) {
      console.warn('DaVE Player: no se pudo borrar la pista de IndexedDB', err);
    });
    return removal.then(function () {
      renderLibrary();
      if (isSignedIn()) scheduleCloudSync(250);
    });
  }

  function clearLibrary() {
    if (!state.tracks.length) return Promise.resolve();
    var message = isSignedIn()
      ? '¿Vaciar la biblioteca? Se quitarán todas las canciones de este navegador y de tu cuenta.'
      : '¿Vaciar la biblioteca? Se quitarán todas las canciones guardadas en este navegador.';
    var confirmed = window.confirm(message);
    if (!confirmed) return Promise.resolve();
    stopPlayback();
    var tracks = state.tracks.slice();
    state.tracks = [];
    tracks.forEach(releaseTrack);
    state.search = '';
    els.searchInput.value = '';
    var clearing = state.persistDisabled ? Promise.resolve() : idbClear().catch(function (err) {
      console.warn('DaVE Player: no se pudo vaciar IndexedDB', err);
    });
    return clearing.then(function () {
      applyPhoneStreaming();
      showToast(state.phoneSongs.length
        ? 'Se vaciaron las canciones guardadas. Las del celular conectado siguen disponibles.'
        : 'Biblioteca vaciada.', 'info');
      if (isSignedIn()) scheduleCloudSync(0);
    });
  }

  // ---------------------------------------------------------------------------
  // Selectores de archivos y carpetas
  // ---------------------------------------------------------------------------

  function pickFiles() {
    if (state.busy) {
      showToast('Espera a que termine de leerse la tanda anterior.', 'info');
      return;
    }
    els.fileInput.value = '';
    els.fileInput.click();
  }

  function collectDirectoryHandle(dirHandle, out) {
    var iterator = dirHandle.values();
    function step() {
      return iterator.next().then(function (result) {
        if (result.done) return;
        var handle = result.value;
        if (handle.name && handle.name.charAt(0) === '.') return step();
        if (handle.kind === 'file') {
          return handle.getFile().then(function (file) { out.push(file); return step(); }, function () { return step(); });
        }
        if (handle.kind === 'directory') {
          return collectDirectoryHandle(handle, out).then(step);
        }
        return step();
      });
    }
    return step();
  }

  function pickFolder() {
    if (state.busy) {
      showToast('Espera a que termine de leerse la tanda anterior.', 'info');
      return;
    }
    if (typeof window.showDirectoryPicker === 'function') {
      window.showDirectoryPicker({ id: 'dave-music', mode: 'read' }).then(function (dirHandle) {
        var files = [];
        return collectDirectoryHandle(dirHandle, files).then(function () { return addFiles(files); });
      }).catch(function (err) {
        if (err && err.name === 'AbortError') return;
        console.warn('DaVE Player: showDirectoryPicker no disponible, usando selector clásico', err);
        els.folderInput.value = '';
        els.folderInput.click();
      });
      return;
    }
    els.folderInput.value = '';
    els.folderInput.click();
  }

  // ---------------------------------------------------------------------------
  // Arrastrar y soltar (archivos y carpetas)
  // ---------------------------------------------------------------------------

  function dragHasFiles(event) {
    var dt = event.dataTransfer;
    if (!dt) return false;
    var types = dt.types;
    if (!types) return false;
    for (var i = 0; i < types.length; i++) if (types[i] === 'Files') return true;
    return false;
  }

  function collectEntry(entry, out) {
    if (entry.isFile) {
      return new Promise(function (resolve) {
        entry.file(function (file) { out.push(file); resolve(); }, function () { resolve(); });
      });
    }
    if (entry.isDirectory) {
      var reader = entry.createReader();
      var readBatch = function () {
        return new Promise(function (resolve) {
          reader.readEntries(function (batch) { resolve(batch); }, function () { resolve([]); });
        }).then(function (batch) {
          if (!batch || !batch.length) return;
          var chain = Promise.resolve();
          batch.forEach(function (child) {
            if (child.name && child.name.charAt(0) === '.') return;
            chain = chain.then(function () { return collectEntry(child, out); });
          });
          return chain.then(readBatch);
        });
      };
      return readBatch();
    }
    return Promise.resolve();
  }

  function filesFromDataTransfer(dataTransfer) {
    var items = dataTransfer.items ? Array.prototype.slice.call(dataTransfer.items) : [];
    var entries = [];
    items.forEach(function (item) {
      if (item && typeof item.webkitGetAsEntry === 'function') {
        var entry = item.webkitGetAsEntry();
        if (entry) entries.push(entry);
      }
    });
    if (!entries.length) return Promise.resolve(Array.prototype.slice.call(dataTransfer.files || []));
    var out = [];
    var chain = Promise.resolve();
    entries.forEach(function (entry) {
      chain = chain.then(function () { return collectEntry(entry, out); });
    });
    return chain.then(function () { return out; });
  }

  // ---------------------------------------------------------------------------
  // Motor de audio (Web Audio API) y ecualizador
  // ---------------------------------------------------------------------------

  function ensureAudioGraph() {
    if (audioCtx) return;
    var Ctx = window.AudioContext || window.webkitAudioContext;
    if (!Ctx) return;
    try {
      audioCtx = new Ctx();
      sourceNode = audioCtx.createMediaElementSource(audio);
      var node = sourceNode;
      eqFilters = Core.EQ_FREQUENCIES.map(function (frequency) {
        var filter = audioCtx.createBiquadFilter();
        filter.type = 'peaking';
        filter.frequency.value = frequency;
        filter.Q.value = 1.1;
        filter.gain.value = 0;
        node.connect(filter);
        node = filter;
        return filter;
      });
      analyser = audioCtx.createAnalyser();
      analyser.fftSize = 128;
      analyser.smoothingTimeConstant = 0.8;
      node.connect(analyser);
      analyser.connect(audioCtx.destination);
      applyEqPreset(state.eqPreset);
    } catch (err) {
      console.warn('DaVE Player: Web Audio no está disponible; se usará el audio básico', err);
      audioCtx = null;
      sourceNode = null;
      eqFilters = [];
      analyser = null;
    }
  }

  function applyEqPreset(id, skipSave) {
    var preset = null;
    for (var i = 0; i < Core.EQ_PRESETS.length; i++) if (Core.EQ_PRESETS[i].id === id) preset = Core.EQ_PRESETS[i];
    if (!preset) preset = Core.EQ_PRESETS[0];
    state.eqPreset = preset.id;
    if (eqFilters.length) {
      eqFilters.forEach(function (filter, index) {
        var gain = preset.gains[index] || 0;
        if (audioCtx) {
          try { filter.gain.setTargetAtTime(gain, audioCtx.currentTime, 0.03); } catch (err) { filter.gain.value = gain; }
        } else {
          filter.gain.value = gain;
        }
      });
    }
    if (els.eqCurrent) els.eqCurrent.textContent = preset.name;
    if (els.eqChips) {
      var chips = els.eqChips.querySelectorAll('.chip');
      for (var c = 0; c < chips.length; c++) {
        chips[c].setAttribute('aria-pressed', chips[c].getAttribute('data-eq') === preset.id ? 'true' : 'false');
      }
    }
    if (!skipSave) saveSettings();
  }

  function resumeAudioContext() {
    ensureAudioGraph();
    if (audioCtx && audioCtx.state === 'suspended') {
      try { audioCtx.resume().catch(function () {}); } catch (err) { /* nada */ }
    }
  }

  // ---------------------------------------------------------------------------
  // Visualizador
  // ---------------------------------------------------------------------------

  function drawVizBars(values, active) {
    var canvas = els.visualizer;
    if (!canvas) return;
    var ctx = canvas.getContext('2d');
    if (!ctx) return;
    var w = canvas.width;
    var h = canvas.height;
    if (w < 2 || h < 2) return;
    ctx.clearRect(0, 0, w, h);
    var count = values.length;
    var gap = Math.max(2, Math.round(w * 0.006));
    var barW = Math.max(1, (w - gap * (count - 1)) / count);
    var maxH = h * 0.84;
    var centerY = h / 2;
    var fill = 'rgba(230, 223, 211, 0.2)';
    if (active) {
      var gradient = ctx.createLinearGradient(0, 0, w, 0);
      gradient.addColorStop(0, '#b31217');
      gradient.addColorStop(0.55, '#e0454a');
      gradient.addColorStop(1, '#e6dfd3');
      fill = gradient;
    }
    ctx.fillStyle = fill;
    for (var i = 0; i < count; i++) {
      var value = Core.clamp(values[i], 0, 1);
      var barH = Math.max(2, value * maxH);
      var x = i * (barW + gap);
      var y = centerY - barH / 2;
      ctx.beginPath();
      if (typeof ctx.roundRect === 'function') ctx.roundRect(x, y, barW, barH, Math.min(barW / 2, 3));
      else ctx.rect(x, y, barW, barH);
      ctx.fill();
    }
  }

  function drawVizIdle() {
    var values = [];
    for (var i = 0; i < IDLE_VIZ_BARS; i++) values.push(0.07 + 0.045 * Math.abs(Math.sin(i * 0.52)));
    drawVizBars(values, false);
  }

  function drawVizStatic() {
    var values = [];
    for (var i = 0; i < IDLE_VIZ_BARS; i++) values.push(0.18 + 0.3 * Math.abs(Math.sin(i * 0.63)));
    drawVizBars(values, true);
  }

  function drawVizFrame() {
    if (!analyser) return;
    if (!vizData || vizData.length !== analyser.frequencyBinCount) vizData = new Uint8Array(analyser.frequencyBinCount);
    analyser.getByteFrequencyData(vizData);
    var values = [];
    var maxBin = vizData.length - 1;
    for (var i = 0; i < IDLE_VIZ_BARS; i++) {
      var bin = Math.min(maxBin, 1 + Math.round((i * (vizData.length - 6)) / IDLE_VIZ_BARS));
      var raw = (vizData[bin] || 0) / 255;
      values.push(Math.max(0.05, Math.min(1, Math.pow(raw, 1.25) * 1.12)));
    }
    drawVizBars(values, true);
  }

  function startVizLoop() {
    if (!analyser) {
      drawVizIdle();
      return;
    }
    if (reduceMotion.matches) {
      drawVizStatic();
      return;
    }
    if (vizRaf) return;
    var tick = function () {
      if (!state.isPlaying) {
        vizRaf = 0;
        drawVizIdle();
        return;
      }
      drawVizFrame();
      vizRaf = window.requestAnimationFrame(tick);
    };
    vizRaf = window.requestAnimationFrame(tick);
  }

  function stopVizLoop() {
    if (vizRaf) {
      window.cancelAnimationFrame(vizRaf);
      vizRaf = 0;
    }
    drawVizIdle();
  }

  function resizeVisualizer() {
    var canvas = els.visualizer;
    if (!canvas) return;
    var rect = canvas.getBoundingClientRect();
    var dpr = Math.min(window.devicePixelRatio || 1, 2);
    var width = Math.max(1, Math.round((rect.width || 300) * dpr));
    var height = Math.max(1, Math.round((rect.height || 52) * dpr));
    if (canvas.width !== width || canvas.height !== height) {
      canvas.width = width;
      canvas.height = height;
    }
    if (!vizRaf) drawVizIdle();
  }

  // ---------------------------------------------------------------------------
  // Reproducción y cola
  // ---------------------------------------------------------------------------

  function isStreamTrack(track) {
    return !!(track && track.streamUrl);
  }

  function isPlayable(track) {
    return !!(track && (track.file || track.streamUrl));
  }

  function startQueue(listIds, startId) {
    var ids = (listIds || []).filter(function (id) {
      var track = getTrack(id);
      return isPlayable(track);
    });
    var allPlayable = state.tracks.filter(isPlayable).map(function (track) { return track.id; });
    if (ids.indexOf(startId) === -1) ids = allPlayable;
    if (!ids.length) {
      state.queue = [];
      state.order = [];
      state.orderPos = 0;
      return;
    }
    var startIndex = Math.max(0, ids.indexOf(startId));
    state.queue = ids;
    state.order = Core.buildPlayOrder(ids.length, startIndex, state.shuffle, Math.random);
    state.orderPos = state.shuffle ? 0 : startIndex;
  }

  function setCurrent(id, options) {
    var track = getTrack(id);
    if (!isPlayable(track)) return;
    options = options || {};
    var autoplay = !!options.autoplay;
    var startAt = typeof options.startAt === 'number' && options.startAt > 0 ? options.startAt : 0;
    state.currentId = id;
    lastPositionSaveAt = 0;
    if (track.streamUrl) audio.setAttribute('crossorigin', 'anonymous');
    else audio.removeAttribute('crossorigin');
    audio.src = track.streamUrl || track.url;
    if (startAt > 0) {
      var onMeta = function () {
        audio.removeEventListener('loadedmetadata', onMeta);
        var limit = isFinite(audio.duration) && audio.duration > 0 ? audio.duration : track.duration;
        if (limit > 0) {
          try { audio.currentTime = Math.min(startAt, Math.max(0, limit - 2)); } catch (err) { /* nada */ }
        }
        updateProgressUI();
        saveSettings();
      };
      audio.addEventListener('loadedmetadata', onMeta);
    }
    try { audio.load(); } catch (err) { /* nada */ }
    if (autoplay) {
      resumeAudioContext();
      var promise = audio.play();
      if (promise && typeof promise.catch === 'function') {
        promise.catch(function (err) {
          if (err && (err.name === 'AbortError' || err.name === 'NotAllowedError')) return;
          failPlayback(track);
        });
      }
    } else {
      state.isPlaying = false;
    }
    updateNowPlayingUI();
    updatePlayUI();
    updateProgressUI();
    updateMediaSessionMeta();
    saveSettings();
  }

  function playFromList(list, id) {
    var ids = (list || []).filter(isPlayable).map(function (track) { return track.id; });
    startQueue(ids, id);
    if (getTrack(id) && isPlayable(getTrack(id))) setCurrent(id, { autoplay: true });
  }

  function playOrderPos(pos) {
    var id = null;
    for (var i = pos; i < state.order.length; i++) {
      var candidate = state.queue[state.order[i]];
      if (isPlayable(getTrack(candidate))) {
        id = candidate;
        state.orderPos = i;
        break;
      }
    }
    if (!id) {
      for (var j = 0; j < state.order.length; j++) {
        var fallback = state.queue[state.order[j]];
        if (isPlayable(getTrack(fallback))) {
          id = fallback;
          state.orderPos = j;
          break;
        }
      }
    }
    if (!id) {
      stopPlayback();
      return;
    }
    setCurrent(id, { autoplay: true });
  }

  function playCurrent() {
    if (!state.currentId) {
      var list = getVisibleTracks().filter(isPlayable);
      var allPlayable = state.tracks.filter(isPlayable);
      var first = list[0] || allPlayable[0];
      if (first) {
        playFromList(list.length ? list : allPlayable, first.id);
      } else if (state.tracks.length > 0) {
        showToast('Estas canciones están en tu cuenta, pero sus archivos no están en este dispositivo. Conecta el celular por WiFi con Servidor WiFi o añade los archivos para escucharlas.', 'info');
      } else {
        els.fileInput.click();
      }
      return;
    }
    resumeAudioContext();
    var promise = audio.play();
    if (promise && typeof promise.catch === 'function') {
      promise.catch(function (err) {
        if (err && (err.name === 'AbortError' || err.name === 'NotAllowedError')) return;
        failPlayback(currentTrack());
      });
    }
  }

  function togglePlay() {
    if (!state.currentId) {
      playCurrent();
      return;
    }
    if (audio.paused) playCurrent();
    else audio.pause();
  }

  function goNext(auto) {
    if (!state.currentId || !state.queue.length) return;
    if (auto && state.repeat === 2) {
      try { audio.currentTime = 0; } catch (err) { /* nada */ }
      playCurrent();
      return;
    }
    if (state.orderPos + 1 < state.order.length) {
      state.orderPos += 1;
      playOrderPos(state.orderPos);
      return;
    }
    if (state.repeat === 1) {
      var start = state.shuffle ? Math.floor(Math.random() * state.queue.length) : 0;
      state.order = Core.buildPlayOrder(state.queue.length, start, state.shuffle, Math.random);
      state.orderPos = 0;
      playOrderPos(0);
      return;
    }
    if (!auto) {
      // Pulsación manual de "siguiente" al final: vuelve a empezar la cola.
      state.orderPos = 0;
      playOrderPos(0);
      return;
    }
    // Fin natural de la cola sin repetición.
    state.isPlaying = false;
    audio.pause();
    try { audio.currentTime = 0; } catch (err) { /* nada */ }
    updatePlayUI();
    updateProgressUI();
    saveSettings(true);
  }

  function goPrev() {
    if (!state.currentId) return;
    if (audio.currentTime > 3) {
      try { audio.currentTime = 0; } catch (err) { /* nada */ }
      updateProgressUI();
      return;
    }
    if (state.orderPos > 0) {
      state.orderPos -= 1;
      playOrderPos(state.orderPos);
      return;
    }
    if (state.repeat === 1 && state.order.length > 1) {
      state.orderPos = state.order.length - 1;
      playOrderPos(state.orderPos);
      return;
    }
    try { audio.currentTime = 0; } catch (err) { /* nada */ }
    updateProgressUI();
  }

  function seekBy(delta) {
    if (!state.currentId) return;
    var duration = isFinite(audio.duration) && audio.duration > 0 ? audio.duration : 0;
    if (!duration) return;
    try { audio.currentTime = Core.clamp((audio.currentTime || 0) + delta, 0, duration); } catch (err) { /* nada */ }
    updateProgressUI();
  }

  function stopPlayback() {
    if (audio) {
      audio.pause();
      audio.removeAttribute('src');
      try { audio.load(); } catch (err) { /* nada */ }
    }
    state.currentId = null;
    state.isPlaying = false;
    state.queue = [];
    state.order = [];
    state.orderPos = 0;
    stopVizLoop();
    updateNowPlayingUI();
    updatePlayUI();
    updateProgressUI();
    updateMediaSessionMeta();
    saveSettings();
  }

  function failPlayback(track) {
    var now = Date.now();
    if (now - lastPlaybackErrorAt < 1500) return;
    lastPlaybackErrorAt = now;
    state.isPlaying = false;
    var message = track && track.streamUrl
      ? 'No se pudo reproducir «' + track.title + '» por WiFi. Revisa que el Servidor WiFi del celular siga activo y en la misma red.'
      : 'No se pudo reproducir «' + (track ? track.title : 'la canción') + '». Puede que el navegador no admita este formato.';
    showToast(message, 'error');
    updatePlayUI();
  }

  function toggleShuffle() {
    state.shuffle = !state.shuffle;
    if (state.currentId && state.queue.indexOf(state.currentId) !== -1) {
      var index = state.queue.indexOf(state.currentId);
      state.order = Core.buildPlayOrder(state.queue.length, index, state.shuffle, Math.random);
      state.orderPos = state.shuffle ? 0 : index;
    }
    updateModeUI();
    saveSettings();
    showToast(state.shuffle ? 'Aleatorio activado.' : 'Aleatorio desactivado.', 'info');
  }

  function cycleRepeat() {
    state.repeat = (state.repeat + 1) % 3;
    updateModeUI();
    saveSettings();
    var messages = ['Repetición desactivada.', 'Repetir toda la cola.', 'Repetir esta canción.'];
    showToast(messages[state.repeat], 'info');
  }

  function setVolume(value) {
    state.volume = Core.clamp(value, 0, 1);
    if (audio) audio.volume = state.volume;
    if (state.volume > 0 && state.muted) {
      state.muted = false;
      if (audio) audio.muted = false;
    }
    updateVolumeUI();
    saveSettings();
  }

  function toggleMute() {
    state.muted = !state.muted;
    if (audio) audio.muted = state.muted;
    updateVolumeUI();
    saveSettings();
  }

  // ---------------------------------------------------------------------------
  // Eventos del elemento <audio>
  // ---------------------------------------------------------------------------

  function onAudioPlay() {
    state.isPlaying = true;
    updatePlayUI();
    updateMediaSessionState('playing');
    startVizLoop();
    saveSettings();
  }

  function onAudioPause() {
    if (state.isPlaying) {
      state.isPlaying = false;
      updatePlayUI();
      saveSettings(true);
    }
    updateMediaSessionState('paused');
    stopVizLoop();
  }

  function onAudioEnded() {
    state.isPlaying = false;
    updatePlayUI();
    stopVizLoop();
    goNext(true);
  }

  function onAudioTimeUpdate() {
    updateProgressUI();
    if (state.isPlaying) maybeSavePosition();
  }

  function onAudioDurationChange() {
    if (!state.currentId) return;
    var duration = audio.duration;
    if (isFinite(duration) && duration > 0) {
      var track = currentTrack();
      if (track && (track.duration === 0 || Math.abs(track.duration - duration) > 1.5)) {
        track.duration = duration;
        updateRowDuration(track);
        updateCounts(getVisibleTracks().length);
        if (!track.cloudOnly && !isStreamTrack(track)) {
          if (!state.persistDisabled) {
            idbPut(recordFromTrack(track)).catch(function () {});
          }
          if (isSignedIn()) scheduleCloudSync(1200);
        }
      }
    }
    updateProgressUI();
  }

  function onAudioError() {
    if (!state.currentId || !audio.error || audio.error.code === 1) return;
    failPlayback(currentTrack());
  }

  // ---------------------------------------------------------------------------
  // Interfaz: ahora suena, transporte, volumen, modos y progreso
  // ---------------------------------------------------------------------------

  function updateNowPlayingUI() {
    var track = currentTrack();
    var hasCover = !!(track && track.coverUrl);
    els.nowArt.classList.toggle('has-cover', hasCover);
    if (hasCover) {
      if (els.nowCover.getAttribute('src') !== track.coverUrl) els.nowCover.src = track.coverUrl;
      els.nowCover.alt = 'Carátula de ' + track.title;
    } else {
      els.nowCover.removeAttribute('src');
      els.nowCover.alt = '';
    }
    els.nowTitle.textContent = track ? track.title : 'Nada en reproducción';
    els.nowArtist.textContent = track ? (track.artist || 'Artista desconocido') : 'Añade tu música para empezar';
    if (track && track.album) {
      els.nowAlbum.textContent = track.album;
      els.nowAlbum.hidden = false;
    } else {
      els.nowAlbum.textContent = '';
      els.nowAlbum.hidden = true;
    }

    els.dockTitle.textContent = track ? track.title : 'Sin reproducción';
    els.dockArtist.textContent = track ? (track.artist || 'Artista desconocido') : 'Añade música para empezar';
    els.dockCoverImg.hidden = !hasCover;
    els.dockCoverFallback.hidden = hasCover;
    if (hasCover) {
      if (els.dockCoverImg.getAttribute('src') !== track.coverUrl) els.dockCoverImg.src = track.coverUrl;
      els.dockCoverImg.alt = '';
    } else {
      els.dockCoverImg.removeAttribute('src');
    }
  }

  function updatePlayUI() {
    var hasCurrent = !!state.currentId;
    var playing = hasCurrent && state.isPlaying;
    els.playIconUse.setAttribute('href', playing ? '#i-pause' : '#i-play');
    els.btnPlay.setAttribute('aria-label', playing ? 'Pausar' : 'Reproducir');
    els.btnPlay.title = playing ? 'Pausar (Espacio)' : 'Reproducir (Espacio)';
    els.btnPrev.disabled = !hasCurrent;
    els.btnNext.disabled = !hasCurrent;
    els.nowPanel.classList.toggle('is-playing', playing);
    var rows = els.trackList.querySelectorAll('.track-row');
    for (var i = 0; i < rows.length; i++) {
      var row = rows[i];
      var rowId = row.getAttribute('data-id');
      var isCurrent = rowId === state.currentId;
      row.classList.toggle('is-current', isCurrent);
      row.classList.toggle('is-playing', isCurrent && playing);
      var hit = row.querySelector('.track-hit');
      if (hit) {
        var actionLabel = hit.querySelector('.track-action');
        if (actionLabel) {
          if (row.classList.contains('is-cloud')) actionLabel.textContent = 'Sin archivo en este dispositivo';
          else actionLabel.textContent = isCurrent && playing ? 'Pausar' : 'Reproducir';
        }
        if (isCurrent) hit.setAttribute('aria-current', 'true');
        else hit.removeAttribute('aria-current');
      }
    }
  }

  function updateProgressUI(overrideCurrent) {
    var track = currentTrack();
    var duration = 0;
    if (track) duration = isFinite(audio.duration) && audio.duration > 0 ? audio.duration : track.duration || 0;
    var current = typeof overrideCurrent === 'number' ? overrideCurrent : (track && isFinite(audio.currentTime) ? audio.currentTime : 0);
    var fraction = duration > 0 ? Core.clamp(current / duration, 0, 1) : 0;
    els.seekBar.disabled = !track || duration <= 0;
    if (!seeking) els.seekBar.value = String(Math.round(fraction * 1000));
    els.seekBar.style.setProperty('--fill', (fraction * 100).toFixed(2) + '%');
    els.currentTime.textContent = Core.formatTime(track ? current : 0);
    els.totalTime.textContent = duration > 0 ? Core.formatTime(duration) : '0:00';
  }

  function updateVolumeUI() {
    var percent = Math.round(state.volume * 100);
    els.volumeBar.value = String(percent);
    els.volumeBar.style.setProperty('--fill', percent + '%');
    els.volumeValue.textContent = state.muted ? 'Silencio' : percent + '%';
    els.muteIconUse.setAttribute('href', state.muted || state.volume === 0 ? '#i-volume-x' : '#i-volume');
    els.btnMute.setAttribute('aria-pressed', state.muted ? 'true' : 'false');
    els.btnMute.setAttribute('aria-label', state.muted ? 'Activar sonido' : 'Silenciar');
    els.btnMute.title = state.muted ? 'Activar sonido (M)' : 'Silenciar (M)';
    els.volumeBar.setAttribute('aria-valuetext', percent + '%');
  }

  function updateModeUI() {
    els.btnShuffle.classList.toggle('is-active', state.shuffle);
    els.btnShuffle.setAttribute('aria-pressed', state.shuffle ? 'true' : 'false');
    els.btnRepeat.classList.toggle('is-active', state.repeat > 0);
    els.btnRepeat.classList.toggle('is-repeat-one', state.repeat === 2);
    els.btnRepeat.setAttribute('aria-pressed', state.repeat > 0 ? 'true' : 'false');
    els.repeatBadge.hidden = state.repeat !== 2;
    var labels = ['Repetir desactivado', 'Repetir toda la cola', 'Repetir esta canción'];
    els.btnRepeat.setAttribute('aria-label', labels[state.repeat]);
    els.btnRepeat.title = labels[state.repeat] + ' (R)';
  }

  // ---------------------------------------------------------------------------
  // Media Session (teclas multimedia y panel del sistema)
  // ---------------------------------------------------------------------------

  function updateMediaSessionMeta() {
    if (!('mediaSession' in navigator)) return;
    var track = currentTrack();
    if (!track) {
      try { navigator.mediaSession.metadata = null; } catch (err) { /* nada */ }
      return;
    }
    var artwork = [];
    if (track.coverUrl) {
      artwork.push({ src: track.coverUrl, sizes: '512x512', type: track.coverBlob && track.coverBlob.type ? track.coverBlob.type : 'image/jpeg' });
    }
    try {
      navigator.mediaSession.metadata = new window.MediaMetadata({
        title: track.title,
        artist: track.artist || 'Artista desconocido',
        album: track.album || 'DaVE Player',
        artwork: artwork
      });
    } catch (err) {
      // MediaMetadata no disponible.
    }
  }

  function updateMediaSessionState(playbackState) {
    if (!('mediaSession' in navigator)) return;
    try { navigator.mediaSession.playbackState = playbackState; } catch (err) { /* nada */ }
    if (!state.currentId || typeof navigator.mediaSession.setPositionState !== 'function') return;
    var duration = isFinite(audio.duration) && audio.duration > 0 ? audio.duration : 0;
    if (duration <= 0) return;
    try {
      navigator.mediaSession.setPositionState({
        duration: duration,
        playbackRate: audio.playbackRate || 1,
        position: Core.clamp(audio.currentTime || 0, 0, duration)
      });
    } catch (err) { /* nada */ }
  }

  function setupMediaSession() {
    if (!('mediaSession' in navigator)) return;
    var handlers = {
      play: function () { playCurrent(); },
      pause: function () { if (audio) audio.pause(); },
      stop: function () {
        if (!audio) return;
        audio.pause();
        try { audio.currentTime = 0; } catch (err) { /* nada */ }
      },
      previoustrack: function () { goPrev(); },
      nexttrack: function () { goNext(false); },
      seekbackward: function (details) { seekBy(-(details && details.seekOffset ? details.seekOffset : SEEK_STEP)); },
      seekforward: function (details) { seekBy(details && details.seekOffset ? details.seekOffset : SEEK_STEP); },
      seekto: function (details) {
        if (!audio || !details || typeof details.seekTime !== 'number') return;
        try { audio.currentTime = details.seekTime; } catch (err) { /* nada */ }
        updateProgressUI();
      }
    };
    Object.keys(handlers).forEach(function (action) {
      try { navigator.mediaSession.setActionHandler(action, handlers[action]); } catch (err) { /* acción no soportada */ }
    });
  }

  // ---------------------------------------------------------------------------
  // Teclado
  // ---------------------------------------------------------------------------

  function isTypingTarget(target) {
    return !!(target && target.closest && target.closest('input, textarea, select, [contenteditable="true"]'));
  }

  function onKeyDown(event) {
    if (event.defaultPrevented || event.ctrlKey || event.metaKey || event.altKey) return;
    if (els.accountDialog && els.accountDialog.open) return;
    var target = event.target;
    if (isTypingTarget(target)) return;
    var onControl = !!(target && target.closest && target.closest('button, a, [role="button"]'));
    switch (event.code) {
      case 'Space':
        if (onControl) return;
        event.preventDefault();
        togglePlay();
        break;
      case 'ArrowRight':
        event.preventDefault();
        if (event.shiftKey) goNext(false);
        else seekBy(SEEK_STEP);
        break;
      case 'ArrowLeft':
        event.preventDefault();
        if (event.shiftKey) goPrev();
        else seekBy(-SEEK_STEP);
        break;
      case 'ArrowUp':
        event.preventDefault();
        setVolume(state.volume + 0.05);
        break;
      case 'ArrowDown':
        event.preventDefault();
        setVolume(state.volume - 0.05);
        break;
      case 'KeyM':
        if (!event.repeat) toggleMute();
        break;
      case 'KeyS':
        if (!event.repeat) toggleShuffle();
        break;
      case 'KeyR':
        if (!event.repeat) cycleRepeat();
        break;
      case 'Slash':
        if (onControl) return;
        event.preventDefault();
        if (!els.searchInput.disabled) els.searchInput.focus();
        break;
      default:
        break;
    }
  }

  // ---------------------------------------------------------------------------
  // Fila de la biblioteca y buscador
  // ---------------------------------------------------------------------------

  function handleRowActivate(id) {
    var track = getTrack(id);
    if (!track) return;
    if (!isPlayable(track)) {
      showToast(track.cloudOnly
        ? '«' + track.title + '» está en tu cuenta, pero aún no está conectada al celular por WiFi. Abre Servidor WiFi en la app y pulsa Conectar aquí, o añade el archivo.'
        : '«' + track.title + '» está guardada en tu cuenta, pero su archivo no está en este dispositivo. Añade la carpeta o los archivos para escucharla.', 'info');
      return;
    }
    if (state.currentId === id) {
      togglePlay();
      return;
    }
    playFromList(getVisibleTracks(), id);
  }

  function onTrackListClick(event) {
    var target = event.target;
    if (!target || !target.closest) return;
    var removeBtn = target.closest('.track-remove');
    if (removeBtn) {
      var removeRow = removeBtn.closest('.track-row');
      if (removeRow) removeTrack(removeRow.getAttribute('data-id'));
      return;
    }
    var hit = target.closest('.track-hit');
    if (!hit) return;
    var row = hit.closest('.track-row');
    if (row) handleRowActivate(row.getAttribute('data-id'));
  }

  function onSearchInput() {
    window.clearTimeout(searchTimer);
    searchTimer = window.setTimeout(function () {
      state.search = els.searchInput.value || '';
      renderLibrary();
    }, 70);
  }

  // ---------------------------------------------------------------------------
  // Celular por WiFi (streaming a través del puente local)
  // ---------------------------------------------------------------------------

  function phoneError(message) {
    var err = new Error(message);
    err.phoneMessage = true;
    return err;
  }

  function phoneStreamUrl(songId) {
    return PHONE_BRIDGE_URL + '/stream/' + encodeURIComponent(String(songId)) +
      '?address=' + encodeURIComponent(state.phoneAddress) +
      '&code=' + encodeURIComponent(state.phoneCode);
  }

  function normalizePhoneSong(raw) {
    if (!raw || raw.id == null) return null;
    var id = String(raw.id).trim();
    if (!/^\d{1,18}$/.test(id)) return null;
    var duration = Number(raw.duration);
    if (!isFinite(duration) || duration < 0) duration = 0;
    return {
      id: id,
      title: cleanText(raw.title),
      artist: cleanText(raw.artist),
      album: cleanText(raw.album),
      duration: duration
    };
  }

  function phoneBridgeErrorMessage(status, data) {
    if (status === 401) return 'Código incorrecto. Mira el código de 4 dígitos que muestra la app.';
    if (status === 429) return 'Demasiados intentos fallidos. Espera unos minutos y vuelve a intentarlo.';
    if (data && typeof data.error === 'string' && data.error) return data.error;
    if (status === 502 || status === 504) return 'No se pudo conectar con el celular. Revisa que el Servidor WiFi siga activo y que ambos estén en la misma WiFi.';
    return 'El teléfono respondió con error (' + status + ').';
  }

  function setPhoneHint(text, kind) {
    if (!els.phoneHint) return;
    els.phoneHint.className = 'info-note' + (kind ? ' is-' + kind : '');
    els.phoneHint.textContent = text;
  }

  function isPhoneAutoDisabled() {
    try { return window.localStorage.getItem(PHONE_AUTO_OFF_KEY) === '1'; } catch (err) { return false; }
  }

  function setPhoneAutoDisabled(disabled) {
    try {
      if (disabled) window.localStorage.setItem(PHONE_AUTO_OFF_KEY, '1');
      else window.localStorage.removeItem(PHONE_AUTO_OFF_KEY);
    } catch (err) { /* nada */ }
  }

  function updatePhoneUI() {
    var status = state.phoneStatus;
    if (els.btnPhoneConnect) {
      els.btnPhoneConnect.disabled = status === 'connecting';
      els.btnPhoneConnect.textContent = status === 'connecting' ? 'Conectando…' : (status === 'connected' ? 'Reconectar' : 'Conectar');
    }
    if (els.btnPhoneDisconnect) els.btnPhoneDisconnect.hidden = status !== 'connected';
    if (status === 'connecting') {
      setPhoneHint('Buscando el celular y comprobando el puente local… Si el navegador pide permiso para acceder a la red local, pulsa Permitir.', '');
    } else if (status === 'connected') {
      var matched = 0;
      var unmatched = 0;
      state.tracks.forEach(function (track) {
        if (!track.phoneStream) return;
        if (track.phoneOnly) unmatched += 1;
        else matched += 1;
      });
      var total = state.phoneSongs.length;
      if (total === 0) {
        setPhoneHint('Conectado, pero el celular no tiene canciones en su biblioteca.', 'ok');
      } else {
        var bits = [];
        if (matched > 0) bits.push(matched + ' de tu cuenta');
        if (unmatched > 0) bits.push(unmatched + ' solo en el celular');
        setPhoneHint('Conectado · ' + total + (total === 1 ? ' canción' : ' canciones') + ' por WiFi (' + bits.join(' · ') + ').', 'ok');
      }
    } else if (status === 'error') {
      setPhoneHint(state.phoneError || 'No se pudo conectar con el celular.', 'error');
    } else {
      setPhoneHint('Abre Servidor WiFi en la app. Al iniciar sesión se conectará automáticamente; si no, escribe la dirección y el código de 4 dígitos.', '');
    }
  }

  function stripPhoneStreaming() {
    var kept = [];
    state.tracks.forEach(function (track) {
      if (track.phoneOnly) return;
      if (track.phoneStream || track.streamUrl || track.streamId != null) {
        delete track.streamUrl;
        delete track.streamId;
        delete track.phoneStream;
        delete track.phoneSong;
      }
      kept.push(track);
    });
    state.tracks = kept;
  }

  function finalizePhoneStreaming(oldUrl, oldWasPlaying, oldPosition, oldStreamId) {
    var current = state.currentId ? getTrack(state.currentId) : null;
    if (state.currentId && !current) stopPlayback();
    if ((!current || !isPlayable(current)) && oldStreamId != null) {
      var replacement = null;
      for (var i = 0; i < state.tracks.length; i++) {
        var item = state.tracks[i];
        if (item.phoneStream && String(item.streamId) === String(oldStreamId) && isPlayable(item)) {
          replacement = item;
          break;
        }
      }
      if (replacement) {
        stopPlayback();
        var ids = state.tracks.filter(isPlayable).map(function (track) { return track.id; });
        startQueue(ids, replacement.id);
        setCurrent(replacement.id, { autoplay: oldWasPlaying, startAt: oldPosition });
        renderLibrary();
        return;
      }
    }
    if (current && !isPlayable(current)) {
      stopPlayback();
      current = null;
    }
    if (current && isPlayable(current)) {
      var playable = state.tracks.filter(isPlayable);
      var queueMissing = state.queue.indexOf(current.id) === -1;
      if (!queueMissing) {
        for (var j = 0; j < playable.length; j++) {
          if (state.queue.indexOf(playable[j].id) === -1) { queueMissing = true; break; }
        }
      }
      if (queueMissing) {
        startQueue(playable.map(function (track) { return track.id; }), current.id);
      }
      if (current.streamUrl && current.streamUrl !== oldUrl) {
        setCurrent(current.id, { autoplay: oldWasPlaying, startAt: oldPosition });
      } else {
        updatePlayUI();
      }
    } else if (!state.currentId) {
      ensurePlaybackSelection();
    }
    renderLibrary();
  }

  /**
   * Vuelve a aplicar el streaming del celular sobre la biblioteca actual:
   * empareja sus canciones con las entradas de la cuenta y añade las que no
   * estén en ella. Es idempotente y no persiste nada.
   */
  function applyPhoneStreaming() {
    var oldCurrent = state.currentId ? getTrack(state.currentId) : null;
    var oldUrl = oldCurrent && oldCurrent.streamUrl ? oldCurrent.streamUrl : '';
    var oldStreamId = oldCurrent && oldCurrent.streamId != null ? oldCurrent.streamId : null;
    var oldWasPlaying = !!(oldCurrent && oldCurrent.streamUrl && state.isPlaying);
    var oldPosition = oldCurrent && oldCurrent.streamUrl && audio && isFinite(audio.currentTime) ? audio.currentTime : 0;
    stripPhoneStreaming();
    var summary = { matched: 0, unmatched: 0, total: 0 };
    var songs = state.phoneSongs;
    if (songs && songs.length) {
      var cloudTracks = state.tracks.filter(function (track) { return !!track.cloudOnly; });
      var result = Core.matchPhoneSongs(songs, cloudTracks);
      result.matches.forEach(function (item) {
        var track = item.cloud;
        var song = item.song;
        track.streamId = song.id;
        track.streamUrl = phoneStreamUrl(song.id);
        track.phoneStream = true;
        track.phoneSong = song;
      });
      var baseTime = state.phoneConnectedAt || Date.now();
      result.unmatchedSongs.forEach(function (song, index) {
        var duration = Math.max(0, Math.round(Number(song.duration) || 0) / 1000);
        state.tracks.push({
          id: 'phone-' + String(song.id),
          phoneOnly: true,
          cloudOnly: false,
          phoneStream: true,
          streamId: song.id,
          streamUrl: phoneStreamUrl(song.id),
          phoneSong: song,
          file: null,
          fileName: '',
          fileSize: 0,
          fileModified: 0,
          url: null,
          coverBlob: null,
          coverUrl: null,
          title: song.title || 'Canción del celular',
          artist: song.artist || '',
          album: song.album || '',
          albumArtist: '',
          genre: '',
          year: '',
          track: '',
          duration: duration,
          addedAt: baseTime + index,
          ext: ''
        });
      });
      summary.matched = result.matches.length;
      summary.unmatched = result.unmatchedSongs.length;
      summary.total = songs.length;
    }
    finalizePhoneStreaming(oldUrl, oldWasPlaying, oldPosition, oldStreamId);
    return summary;
  }

  function phoneFetch(url, timeoutMs, options) {
    if (typeof window.fetch !== 'function') return Promise.reject(new Error('fetch no disponible'));
    var opts = { method: 'GET', cache: 'no-store', credentials: 'omit' };
    if (options) {
      Object.keys(options).forEach(function (key) { opts[key] = options[key]; });
    }
    var timer = 0;
    if (typeof window.AbortController === 'function') {
      var controller = new window.AbortController();
      opts.signal = controller.signal;
      timer = window.setTimeout(function () {
        try { controller.abort(); } catch (err) { /* nada */ }
      }, timeoutMs || 10000);
    }
    return window.fetch(url, opts).then(function (res) {
      if (timer) window.clearTimeout(timer);
      return res;
    }, function (err) {
      if (timer) window.clearTimeout(timer);
      throw err;
    });
  }

  function checkPhoneBridge(timeoutMs) {
    return phoneFetch(PHONE_BRIDGE_URL + '/health', timeoutMs || 45000, { headers: { Accept: 'application/json' } }).then(function (res) {
      if (!res.ok) throw new Error('bridge');
      return res.json().catch(function () { return null; }).then(function (data) {
        if (!data || data.ok !== true) throw new Error('bridge');
        return data;
      });
    });
  }

  function fetchPhoneSongs(address, code) {
    var url = PHONE_BRIDGE_URL + '/songs?address=' + encodeURIComponent(address) + '&code=' + encodeURIComponent(code);
    return phoneFetch(url, 18000, { headers: { Accept: 'application/json' } }).then(function (res) {
      return res.json().catch(function () { return null; }).then(function (data) {
        if (!res.ok) throw phoneError(phoneBridgeErrorMessage(res.status, data));
        if (!data || data.ok !== true || !Array.isArray(data.songs)) {
          throw phoneError('El puente local devolvió una respuesta no válida.');
        }
        return data.songs;
      });
    }, function () {
      throw phoneError('No se pudo conectar con el celular. Revisa que el Servidor WiFi siga activo y que ambos estén en la misma WiFi.');
    });
  }

  function phoneSummaryMessage(summary) {
    if (!summary || !summary.total) return 'Celular conectado, pero su biblioteca no tiene canciones.';
    var bits = [];
    if (summary.matched > 0) bits.push(summary.matched + ' de tu cuenta');
    if (summary.unmatched > 0) bits.push(summary.unmatched + ' solo en el celular');
    return 'Celular conectado · ' + summary.total + (summary.total === 1 ? ' canción' : ' canciones') + ' por WiFi (' + bits.join(' · ') + ').';
  }

  function connectPhone(address, code, opts) {
    opts = opts || {};
    if (state.phoneStatus === 'connecting') return Promise.resolve(false);
    state.phoneStatus = 'connecting';
    state.phoneError = '';
    updatePhoneUI();
    // Damos hasta 120 s para que el usuario pueda aceptar el permiso de red local
    // del navegador (Firefox/Zen y Chromium lo piden al usar el puente desde HTTPS).
    return checkPhoneBridge(120000).catch(function () {
      throw phoneError('No se pudo acceder al puente local (127.0.0.1:8788). Comprueba que «python3 scripts/dave-phone-bridge.py» esté en marcha y permite la red local para esta página si el navegador lo pide.');
    }).then(function () {
      return fetchPhoneSongs(address, code);
    }).then(function (rawSongs) {
      var songs = [];
      (rawSongs || []).forEach(function (raw) {
        var song = normalizePhoneSong(raw);
        if (song) songs.push(song);
      });
      state.phoneAddress = address;
      state.phoneCode = code;
      state.phoneSongs = songs;
      state.phoneStatus = 'connected';
      state.phoneError = '';
      state.phoneConnectedAt = Date.now();
      try {
        window.localStorage.setItem(PHONE_KEY, address);
        window.localStorage.setItem(PHONE_CODE_KEY, code);
      } catch (err) { /* nada */ }
      if (!opts.auto) setPhoneAutoDisabled(false);
      var summary = applyPhoneStreaming();
      updatePhoneUI();
      updateAccountUI();
      showToast(phoneSummaryMessage(summary), summary.total > 0 ? 'success' : 'info');
      return true;
    }, function (err) {
      state.phoneStatus = 'error';
      state.phoneError = err && err.message ? err.message : 'No se pudo conectar con el celular.';
      state.phoneSongs = [];
      state.phoneConnectedAt = 0;
      applyPhoneStreaming();
      updatePhoneUI();
      updateAccountUI();
      showToast(state.phoneError, 'error');
      return false;
    }).catch(function (err) {
      console.warn('DaVE Player: error inesperado al conectar el celular', err);
      return false;
    });
  }

  function onPhoneSubmit(event) {
    event.preventDefault();
    if (state.phoneStatus === 'connecting') return;
    var addressResult = Core.normalizePhoneAddress(els.phoneAddress.value);
    if (addressResult.error) {
      setPhoneHint(addressResult.error, 'error');
      if (els.phoneAddress.focus) els.phoneAddress.focus();
      return;
    }
    var codeResult = Core.normalizePhoneCode(els.phoneCode ? els.phoneCode.value : '');
    if (codeResult.error) {
      setPhoneHint(codeResult.error, 'error');
      if (els.phoneCode && els.phoneCode.focus) els.phoneCode.focus();
      return;
    }
    els.phoneAddress.value = addressResult.address;
    if (els.phoneCode) els.phoneCode.value = codeResult.code;
    connectPhone(addressResult.address, codeResult.code, { auto: false });
  }

  function disconnectPhone() {
    if (state.phoneStatus === 'connecting') return;
    state.phoneSongs = [];
    state.phoneCode = '';
    state.phoneStatus = 'idle';
    state.phoneError = '';
    state.phoneConnectedAt = 0;
    setPhoneAutoDisabled(true);
    try { window.localStorage.removeItem(PHONE_CODE_KEY); } catch (err) { /* nada */ }
    if (els.phoneCode) els.phoneCode.value = '';
    applyPhoneStreaming();
    updatePhoneUI();
    updateAccountUI();
    showToast('Celular desconectado. Las canciones de tu cuenta siguen guardadas.', 'info');
  }

  function openPhoneConsole() {
    var result = Core.normalizePhoneAddress((els.phoneAddress && els.phoneAddress.value) || state.phoneAddress);
    if (result.error) {
      setPhoneHint(result.error, 'error');
      return;
    }
    window.open(result.url, '_blank', 'noopener');
  }

  function loadPhonePrefs() {
    try {
      state.phoneAddress = window.localStorage.getItem(PHONE_KEY) || '';
      state.phoneCode = window.localStorage.getItem(PHONE_CODE_KEY) || '';
    } catch (err) {
      state.phoneAddress = '';
      state.phoneCode = '';
    }
    if (els.phoneAddress && state.phoneAddress) els.phoneAddress.value = state.phoneAddress;
    if (els.phoneCode && state.phoneCode) els.phoneCode.value = state.phoneCode;
  }

  function fetchPhoneAutoConfig() {
    return phoneFetch(PHONE_BRIDGE_URL + '/auto', 10000, { headers: { Accept: 'application/json' } }).then(function (res) {
      if (!res.ok) throw new Error('bridge');
      return res.json().catch(function () { return null; });
    }).then(function (data) {
      if (!data || data.ok !== true || data.configured !== true) return null;
      var addressResult = Core.normalizePhoneAddress(data.address);
      var codeResult = Core.normalizePhoneCode(data.code);
      if (addressResult.error || codeResult.error) return null;
      return { address: addressResult.address, code: codeResult.code };
    });
  }

  function connectPhoneFromBridgeConfig() {
    if (state.phoneStatus === 'connecting' || state.phoneStatus === 'connected') return Promise.resolve(false);
    state.phoneStatus = 'connecting';
    state.phoneError = '';
    updatePhoneUI();
    return checkPhoneBridge(120000).then(function () {
      return fetchPhoneAutoConfig();
    }).then(function (creds) {
      if (!creds) {
        state.phoneStatus = 'idle';
        state.phoneError = '';
        updatePhoneUI();
        updateAccountUI();
        return false;
      }
      if (els.phoneAddress) els.phoneAddress.value = creds.address;
      if (els.phoneCode) els.phoneCode.value = creds.code;
      state.phoneStatus = 'idle';
      return connectPhone(creds.address, creds.code, { auto: true, fromBridge: true });
    }, function () {
      // Sin puente, sin permiso de red local o sin configuración guardada: no
      // molestamos con un error; la tarjeta sigue permitiendo conectar a mano.
      state.phoneStatus = 'idle';
      state.phoneError = '';
      updatePhoneUI();
      updateAccountUI();
      return false;
    });
  }

  function autoConnectPhone(opts) {
    opts = opts || {};
    if (state.phoneStatus === 'connecting' || state.phoneStatus === 'connected') return Promise.resolve(false);
    if (isPhoneAutoDisabled()) {
      updatePhoneUI();
      return Promise.resolve(false);
    }
    var addressRaw = state.phoneAddress || (els.phoneAddress ? els.phoneAddress.value : '');
    var codeRaw = state.phoneCode || (els.phoneCode ? els.phoneCode.value : '');
    if (addressRaw && codeRaw) {
      var addressResult = Core.normalizePhoneAddress(addressRaw);
      var codeResult = Core.normalizePhoneCode(codeRaw);
      if (!addressResult.error && !codeResult.error) {
        return connectPhone(addressResult.address, codeResult.code, { auto: true });
      }
    }
    if (opts.allowBridgeConfig) return connectPhoneFromBridgeConfig();
    state.phoneStatus = 'idle';
    updatePhoneUI();
    return Promise.resolve(false);
  }

  // ---------------------------------------------------------------------------
  // Arrastrar y soltar: eventos globales
  // ---------------------------------------------------------------------------

  function onDragEnter(event) {
    if (!dragHasFiles(event)) return;
    event.preventDefault();
    dragDepth += 1;
    document.body.classList.add('is-dragging');
  }

  function onDragOver(event) {
    if (!dragHasFiles(event)) return;
    event.preventDefault();
    if (event.dataTransfer) event.dataTransfer.dropEffect = 'copy';
  }

  function onDragLeave() {
    dragDepth = Math.max(0, dragDepth - 1);
    if (dragDepth === 0) document.body.classList.remove('is-dragging');
  }

  function onDrop(event) {
    if (!dragHasFiles(event)) return;
    event.preventDefault();
    dragDepth = 0;
    document.body.classList.remove('is-dragging');
    var pending = filesFromDataTransfer(event.dataTransfer);
    pending.then(function (files) {
      if (files && files.length) addFiles(files);
      else showToast('No se encontraron archivos de audio compatibles.', 'warn');
    }).catch(function (err) {
      console.warn('DaVE Player: no se pudieron leer los archivos arrastrados', err);
      showToast('No se pudieron leer los archivos arrastrados.', 'error');
    });
  }

  // ---------------------------------------------------------------------------
  // Cuenta DaVE Player y biblioteca en la nube
  // ---------------------------------------------------------------------------

  function isSignedIn() {
    return !!(cloud && cloud.isSignedIn());
  }

  function cloudOnlyTrack(entry) {
    if (!entry) return null;
    var name = entry.name || '';
    return {
      id: 'cloud-' + hashString(entry.key),
      cloudOnly: true,
      file: null,
      fileName: name,
      fileSize: entry.size || 0,
      fileModified: entry.lastModified || 0,
      url: null,
      coverBlob: null,
      coverUrl: null,
      title: entry.title || Core.parseFileName(name).title || name,
      artist: entry.artist || '',
      album: entry.album || '',
      albumArtist: '',
      genre: '',
      year: '',
      track: '',
      duration: entry.duration || 0,
      addedAt: entry.addedAt || 0,
      ext: Core.extensionOf(name)
    };
  }

  function cloudLibrarySignature() {
    return Core.serializeCloudLibrary(state.tracks, 0);
  }

  function cloudEntriesSignature(entries) {
    return JSON.stringify({ version: Core.CLOUD_LIBRARY_VERSION, updatedAt: 0, tracks: entries });
  }

  function removeCloudOnlyTracks() {
    var hasCloudOnly = state.tracks.some(function (track) { return !!track.cloudOnly; });
    if (!hasCloudOnly) return 0;
    var removed = {};
    var kept = [];
    state.tracks.forEach(function (track) {
      if (track.cloudOnly) removed[track.id] = true;
      else kept.push(track);
    });
    state.tracks = kept;
    if (state.currentId && removed[state.currentId]) stopPlayback();
    return Object.keys(removed).length;
  }

  /** Mezcla la biblioteca de la cuenta con la local y devuelve el resultado del plan. */
  function mergeCloudLibraryIntoState(libraryRaw) {
    var cloudLib = Core.parseCloudLibrary(libraryRaw);
    var localTracks = state.tracks.filter(function (track) { return !track.cloudOnly; });
    var localsById = {};
    localTracks.forEach(function (track) { localsById[track.id] = track; });
    var plan = Core.planLibraryMerge(localTracks, cloudLib.tracks);
    var next = [];
    var cloudOnlyCount = 0;
    plan.forEach(function (item) {
      if (item.kind === 'cloud') {
        var cloudTrack = cloudOnlyTrack(item.entry);
        if (cloudTrack) {
          next.push(cloudTrack);
          cloudOnlyCount += 1;
        }
        return;
      }
      var local = localsById[item.localId];
      if (!local) return;
      var canonical = item.entry.addedAt;
      if (typeof canonical === 'number' && isFinite(canonical) && canonical > 0 && local.addedAt !== canonical) {
        local.addedAt = canonical;
      }
      next.push(local);
    });
    var present = {};
    next.forEach(function (track) { present[track.id] = true; });
    localTracks.forEach(function (track) {
      if (!present[track.id]) {
        next.push(track);
        present[track.id] = true;
      }
    });
    state.tracks = next;
    if (state.currentId) {
      var current = getTrack(state.currentId);
      if (!current || !isPlayable(current)) stopPlayback();
    }
    var mergedSig = cloudLibrarySignature();
    var cloudSig = cloudEntriesSignature(cloudLib.tracks);
    return {
      cloudTracks: cloudLib.tracks.length,
      cloudOnly: cloudOnlyCount,
      local: next.length - cloudOnlyCount,
      needsPush: mergedSig !== cloudSig,
      mergedSig: mergedSig,
      updatedAt: cloudLib.updatedAt || 0
    };
  }

  function ensurePlaybackSelection() {
    var current = state.currentId ? getTrack(state.currentId) : null;
    if (current && !isPlayable(current)) {
      stopPlayback();
      current = null;
    }
    if (current) return;
    var playable = getVisibleTracks().filter(isPlayable);
    if (!playable.length) playable = state.tracks.filter(isPlayable);
    if (!playable.length) return;
    startQueue(playable.map(function (track) { return track.id; }), playable[0].id);
    setCurrent(playable[0].id, { autoplay: false });
  }

  function setAuthMessage(text, kind) {
    if (!els.authMessage) return;
    els.authMessage.hidden = !text;
    els.authMessage.className = 'auth-message' + (kind ? ' is-' + kind : '');
    els.authMessage.textContent = text || '';
  }

  function setAccountMessage(text, kind) {
    if (!els.accountMessage) return;
    els.accountMessage.hidden = !text;
    els.accountMessage.className = 'auth-message' + (kind ? ' is-' + kind : '');
    els.accountMessage.textContent = text || '';
  }

  function setCloudStatus(status, message, retryable) {
    state.cloudStatus = status;
    state.cloudError = message || '';
    state.cloudRetryable = !!retryable;
    updateAccountUI();
  }

  function formatClock(timestamp) {
    try {
      return new Intl.DateTimeFormat('es', { hour: '2-digit', minute: '2-digit' }).format(new Date(timestamp));
    } catch (err) {
      var date = new Date(timestamp);
      return ('0' + date.getHours()).slice(-2) + ':' + ('0' + date.getMinutes()).slice(-2);
    }
  }

  function setAvatar(el, text, iconId) {
    if (!el) return;
    if (text) {
      el.textContent = text;
    } else {
      el.innerHTML = '<svg class="icon" aria-hidden="true"><use href="#' + iconId + '"></use></svg>';
    }
  }

  function updateAccountUI() {
    if (!els.btnAccount) return;
    var user = isSignedIn() && cloud ? cloud.currentUser() : null;
    var signedIn = !!user;
    var offlineAccount = !signedIn && state.authOffline && cloud && cloud.hasStoredSession() ? cloud.storedAccount() : null;
    var status = state.cloudStatus;
    els.btnAccount.classList.toggle('is-signed-in', signedIn);
    els.btnAccount.classList.toggle('is-syncing', signedIn && status === 'syncing');
    els.btnAccount.classList.toggle('is-error', (signedIn && status === 'error') || !!offlineAccount);
    if (signedIn) {
      var email = user.email || '';
      els.accountLabel.textContent = email || 'Cuenta DaVE Player';
      els.accountSub.textContent = status === 'syncing'
        ? 'Sincronizando biblioteca…'
        : status === 'error' ? 'Error al sincronizar' : 'Biblioteca sincronizada';
      els.accountDot.hidden = false;
      setAvatar(els.accountAvatar, email.charAt(0).toUpperCase(), 'i-user');
    } else if (offlineAccount) {
      els.accountLabel.textContent = offlineAccount.email || 'Cuenta guardada';
      els.accountSub.textContent = 'Sin conexión · se reintentará';
      els.accountDot.hidden = false;
      setAvatar(els.accountAvatar, (offlineAccount.email || '').charAt(0).toUpperCase(), 'i-user');
    } else {
      els.accountLabel.textContent = 'Iniciar sesión';
      els.accountSub.textContent = 'Guarda tu biblioteca en tu cuenta';
      els.accountDot.hidden = true;
      setAvatar(els.accountAvatar, '', 'i-user');
    }

    if (els.authSignedOut) els.authSignedOut.hidden = signedIn;
    if (els.authSignedIn) els.authSignedIn.hidden = !signedIn;

    if (signedIn) {
      if (els.accountDialogTitle) els.accountDialogTitle.textContent = 'Tu cuenta';
      var verified = user.emailVerified === true;
      els.profileEmail.textContent = user.email || 'Cuenta DaVE Player';
      els.profileName.textContent = user.isCreator ? 'Creador · DaVE Player' : 'Cuenta DaVE Player';
      els.profileBadge.textContent = verified ? 'Verificada' : 'Sin verificar';
      els.profileBadge.classList.toggle('is-unverified', !verified);
      els.verifyNotice.hidden = verified;
      setAvatar(els.profileAvatar, (user.email || '').charAt(0).toUpperCase(), 'i-user');

      var total = state.tracks.length;
      var cloudOnlyCount = 0;
      var streamCount = 0;
      var phoneOnlyCount = 0;
      var localCount = 0;
      for (var i = 0; i < state.tracks.length; i++) {
        var item = state.tracks[i];
        if (item.phoneOnly) phoneOnlyCount += 1;
        else if (item.streamUrl) streamCount += 1;
        else if (item.cloudOnly) cloudOnlyCount += 1;
        else localCount += 1;
      }
      var cloudTotal = localCount + streamCount + cloudOnlyCount;
      if (status === 'syncing') {
        els.syncStatusLabel.textContent = 'Sincronizando…';
        els.syncStatusDetail.textContent = 'Guardando la lista de canciones en tu cuenta.';
      } else if (status === 'error') {
        els.syncStatusLabel.textContent = 'Error';
        els.syncStatusDetail.textContent = state.cloudError || 'No se pudo guardar la biblioteca en tu cuenta.';
      } else {
        els.syncStatusLabel.textContent = total > 0 ? 'Al día' : 'Sin canciones';
        if (total === 0) {
          els.syncStatusDetail.textContent = 'Aún no hay canciones en tu biblioteca.';
        } else {
          var bits = [];
          if (localCount > 0) bits.push(localCount + (localCount === 1 ? ' con archivo aquí' : ' con archivos aquí'));
          if (streamCount > 0) bits.push(streamCount + ' por WiFi');
          if (cloudOnlyCount > 0) bits.push(cloudOnlyCount + ' sin archivo en este equipo');
          if (phoneOnlyCount > 0) bits.push(phoneOnlyCount + ' solo del celular');
          var detail = cloudTotal + (cloudTotal === 1 ? ' canción' : ' canciones') + ' en tu cuenta · ' + bits.join(' · ');
          if (state.cloudLastSyncAt) detail += ' · ' + formatClock(state.cloudLastSyncAt);
          els.syncStatusDetail.textContent = detail;
        }
      }
      els.btnSyncNow.hidden = status !== 'error' || !state.cloudRetryable;
      els.btnSyncNow.disabled = status === 'syncing';
    }

    if (els.emptyNote) {
      els.emptyNote.textContent = signedIn
        ? 'Tu biblioteca se guarda en tu cuenta y en este navegador. Añade canciones para empezar.'
        : 'La biblioteca queda guardada en este navegador; inicia sesión para guardarla en tu cuenta.';
    }
  }

  function applyAuthModeUI() {
    var signup = authMode === 'signup';
    if (els.tabSignIn && els.tabSignUp) {
      els.tabSignIn.classList.toggle('is-active', !signup);
      els.tabSignUp.classList.toggle('is-active', signup);
      els.tabSignIn.setAttribute('aria-pressed', signup ? 'false' : 'true');
      els.tabSignUp.setAttribute('aria-pressed', signup ? 'true' : 'false');
      els.tabSignIn.disabled = authBusy;
      els.tabSignUp.disabled = authBusy;
    }
    if (els.authConfirmField) {
      els.authConfirmField.hidden = !signup;
      if (els.authConfirm) els.authConfirm.disabled = !signup || authBusy;
    }
    if (els.authPassword) els.authPassword.autocomplete = signup ? 'new-password' : 'current-password';
    if (els.accountDialogTitle) els.accountDialogTitle.textContent = signup ? 'Crea tu cuenta' : 'Inicia sesión';
    if (els.btnAuthSubmit) {
      els.btnAuthSubmit.classList.toggle('is-loading', authBusy);
      els.btnAuthSubmit.textContent = authBusy
        ? (signup ? 'Creando cuenta…' : 'Entrando…')
        : (signup ? 'Crear cuenta' : 'Entrar');
    }
  }

  function setAuthBusy(busy) {
    authBusy = !!busy;
    if (els.authEmail) els.authEmail.disabled = authBusy;
    if (els.authPassword) els.authPassword.disabled = authBusy;
    if (els.btnAuthSubmit) els.btnAuthSubmit.disabled = authBusy;
    if (els.btnForgotPassword) els.btnForgotPassword.disabled = authBusy;
    applyAuthModeUI();
  }

  function setAuthMode(mode) {
    if (authBusy) return;
    var next = mode === 'signup' ? 'signup' : 'signin';
    authMode = next;
    if (els.authConfirm) els.authConfirm.value = '';
    setAuthMessage('', '');
    applyAuthModeUI();
  }

  function resetVerifyCooldown() {
    if (verifyCooldownTimer) {
      window.clearInterval(verifyCooldownTimer);
      verifyCooldownTimer = 0;
    }
    verifyCooldownUntil = 0;
    if (els.btnResendVerify) {
      els.btnResendVerify.disabled = false;
      els.btnResendVerify.textContent = 'Reenviar correo';
    }
  }

  function updateVerifyButton() {
    if (!els.btnResendVerify) return;
    var remain = Math.ceil((verifyCooldownUntil - Date.now()) / 1000);
    if (remain > 0) {
      els.btnResendVerify.disabled = true;
      els.btnResendVerify.textContent = 'Reenviar en ' + remain + ' s';
      return;
    }
    resetVerifyCooldown();
  }

  function startVerifyCooldown() {
    verifyCooldownUntil = Date.now() + VERIFY_RESEND_COOLDOWN_MS;
    updateVerifyButton();
    if (verifyCooldownTimer) window.clearInterval(verifyCooldownTimer);
    verifyCooldownTimer = window.setInterval(updateVerifyButton, 500);
  }

  function showCloudErrorToast(message, code) {
    if (code && code === lastCloudToastCode) return;
    lastCloudToastCode = code || '';
    showToast(message, 'error');
  }

  function scheduleCloudSync(delay) {
    if (!isSignedIn() || !cloud) return;
    cloudSyncPending = true;
    if (cloudSyncInFlight) return;
    if (cloudSyncTimer) window.clearTimeout(cloudSyncTimer);
    var wait = typeof delay === 'number' && delay >= 0 ? delay : CLOUD_SYNC_DELAY;
    cloudSyncTimer = window.setTimeout(function () {
      cloudSyncTimer = 0;
      flushCloudSync(false);
    }, wait);
  }

  function flushCloudSync(force, keepalive) {
    if (!isSignedIn() || !cloud) return Promise.resolve();
    if (keepalive === true) cloudSyncKeepalive = true;
    if (cloudSyncTimer) {
      window.clearTimeout(cloudSyncTimer);
      cloudSyncTimer = 0;
    }
    if (cloudSyncInFlight) return cloudSyncPromise || Promise.resolve();

    var signature = cloudLibrarySignature();
    if (!force && signature === cloudLastSavedSignature) {
      cloudSyncPending = false;
      cloudSyncKeepalive = false;
      setCloudStatus('synced');
      return Promise.resolve();
    }
    cloudSyncPending = false;

    var json = Core.serializeCloudLibrary(state.tracks, Date.now());
    if (Core.utf8ByteLength(json) > Core.CLOUD_LIBRARY_MAX_BYTES) {
      var sizeMessage = Core.authErrorMessage('LIBRARY_TOO_LARGE');
      cloudSyncPending = true;
      cloudSyncKeepalive = false;
      setCloudStatus('error', sizeMessage, false);
      showCloudErrorToast(sizeMessage, 'LIBRARY_TOO_LARGE');
      return Promise.resolve();
    }

    var attempt = ++cloudSyncAttempt;
    var sendKeepalive = cloudSyncKeepalive === true;
    cloudSyncKeepalive = false;
    cloudSyncInFlight = true;
    setCloudStatus('syncing');

    var request = cloud.saveWebLibrary(json, sendKeepalive).then(function () {
      if (attempt !== cloudSyncAttempt) return;
      cloudSyncInFlight = false;
      cloudSyncPromise = null;
      cloudLastSavedSignature = signature;
      state.cloudLastSyncAt = Date.now();
      lastCloudToastCode = '';
      cloudSyncPending = cloudLibrarySignature() !== signature;
      if (cloudSyncPending && isSignedIn()) {
        var nextKeepalive = cloudSyncKeepalive === true;
        return flushCloudSync(false, nextKeepalive);
      }
      cloudSyncKeepalive = false;
      setCloudStatus('synced');
    }, function (err) {
      if (attempt !== cloudSyncAttempt) return;
      cloudSyncInFlight = false;
      cloudSyncPromise = null;
      cloudSyncKeepalive = false;
      var code = err && err.code ? err.code : '';
      cloudSyncPending = cloudLibrarySignature() !== cloudLastSavedSignature;

      if (!cloud.isSignedIn() || code === 'ACCOUNT_DISABLED' || code === 'USER_DISABLED') {
        handleAuthLost(code === 'USER_DISABLED' ? 'ACCOUNT_DISABLED' : (code || 'AUTH_REQUIRED'));
        return;
      }
      if (code === 'PERMISSION_DENIED' && typeof cloud.reloadAccount === 'function') {
        cloud.reloadAccount().then(function () {
          if (attempt !== cloudSyncAttempt) return;
          var denied = Core.authErrorMessage('PERMISSION_DENIED');
          cloudSyncPending = true;
          setCloudStatus('error', denied, false);
          showCloudErrorToast('No se pudo sincronizar la biblioteca: ' + denied, 'PERMISSION_DENIED');
        }, function (verifyErr) {
          if (attempt !== cloudSyncAttempt) return;
          var vcode = verifyErr && verifyErr.code ? verifyErr.code : '';
          if (vcode === 'ACCOUNT_DISABLED' || vcode === 'USER_DISABLED') {
            handleAuthLost('ACCOUNT_DISABLED');
            return;
          }
          if (!cloud.isSignedIn() || vcode === 'AUTH_REQUIRED' || vcode === 'TOKEN_EXPIRED' || vcode === 'INVALID_REFRESH_TOKEN' || vcode === 'USER_NOT_FOUND') {
            handleAuthLost(vcode || 'AUTH_REQUIRED');
            return;
          }
          if (vcode === 'NETWORK_ERROR' || vcode === 'SERVER_ERROR' || /^HTTP_5/.test(vcode)) {
            var net = Core.authErrorMessage('NETWORK_ERROR');
            cloudSyncPending = true;
            setCloudStatus('error', net, true);
            showCloudErrorToast('No se pudo sincronizar la biblioteca: ' + net, vcode || 'NETWORK_ERROR');
            return;
          }
          var stillDenied = Core.authErrorMessage('PERMISSION_DENIED');
          cloudSyncPending = true;
          setCloudStatus('error', stillDenied, false);
          showCloudErrorToast('No se pudo sincronizar la biblioteca: ' + stillDenied, 'PERMISSION_DENIED');
        });
        return;
      }
      var retryable = code === 'NETWORK_ERROR' || code === 'SERVER_ERROR' || /^HTTP_5/.test(code) || code === 'TOO_MANY_ATTEMPTS_TRY_LATER' || code === 'CLOUD_ERROR' || code === 'AUTH_REQUIRED';
      var message = Core.authErrorMessage(code);
      setCloudStatus('error', message, retryable);
      showCloudErrorToast('No se pudo sincronizar la biblioteca: ' + message, code || 'CLOUD_ERROR');
    });
    cloudSyncPromise = request;
    return request;
  }

  function handleAuthLost(code) {
    var normalized = code === 'USER_DISABLED' ? 'ACCOUNT_DISABLED' : (code || 'AUTH_REQUIRED');
    var email = '';
    if (cloud && cloud.currentUser()) email = cloud.currentUser().email || '';
    else if (cloud && cloud.hasStoredSession() && cloud.storedAccount()) email = cloud.storedAccount().email || '';
    cloudSyncAttempt += 1;
    if (cloudSyncTimer) {
      window.clearTimeout(cloudSyncTimer);
      cloudSyncTimer = 0;
    }
    cloudSyncInFlight = false;
    cloudSyncPromise = null;
    cloudSyncPending = false;
    cloudSyncKeepalive = false;
    cloudLastSavedSignature = null;
    lastCloudToastCode = '';
    if (cloud) cloud.signOut();
    state.authOffline = false;
    state.cloudStatus = 'signed-out';
    state.cloudError = '';
    state.cloudRetryable = false;
    state.cloudLastSyncAt = 0;
    removeCloudOnlyTracks();
    authMode = 'signin';
    setAuthBusy(false);
    resetVerifyCooldown();
    applyAuthModeUI();
    if (els.authEmail) els.authEmail.value = email;
    if (els.authPassword) els.authPassword.value = '';
    if (els.authConfirm) els.authConfirm.value = '';
    var message = Core.authErrorMessage(normalized);
    setAccountMessage('', '');
    setAuthMessage(message, 'error');
    applyPhoneStreaming();
    updateAccountUI();
    showToast('Se cerró la sesión: ' + message, 'error');
  }

  function adoptAccountLibrary(result) {
    lastCloudToastCode = '';
    cloudSyncPending = false;
    var merge = mergeCloudLibraryIntoState(result ? result.libraryRaw : null);
    state.authOffline = false;
    state.cloudLastSyncAt = merge.updatedAt || 0;
    applyPhoneStreaming();
    cloudLastSavedSignature = merge.cloudSig;
    if (merge.needsPush) {
      cloudSyncPending = true;
      flushCloudSync(false);
    } else {
      setCloudStatus('synced');
    }
    return merge;
  }

  function finishSignIn(result, opts) {
    opts = opts || {};
    state.authOffline = false;
    cloudLastSavedSignature = null;
    lastCloudToastCode = '';
    var merge = adoptAccountLibrary(result);
    setAuthMessage('', '');
    if (opts.isNew) {
      var verifySent = !!(result && result.verificationSent);
      setAccountMessage(verifySent
        ? 'Cuenta creada. Te enviamos un correo para verificar tu dirección; revisa tu bandeja de entrada o spam.'
        : 'Cuenta creada, pero no se pudo enviar el correo de verificación. Usa «Reenviar correo» para intentarlo de nuevo.',
      verifySent ? 'ok' : 'info');
      if (verifySent) startVerifyCooldown();
    } else {
      setAccountMessage('Sesión iniciada. Tu biblioteca se guarda en tu cuenta.', 'ok');
    }
    renderLibrary();
    updateAccountUI();
    if (merge.cloudOnly > 0) {
      showToast('Se recuperaron ' + merge.cloudOnly + (merge.cloudOnly === 1 ? ' canción' : ' canciones') + ' de tu cuenta. Añade sus archivos o conéctalas por WiFi al celular para escucharlas.', 'info');
    } else {
      showToast(opts.isNew ? 'Cuenta creada. Tu biblioteca se sincroniza con tu cuenta.' : 'Sesión iniciada. Tu biblioteca se sincroniza con tu cuenta.', 'success');
    }
    autoConnectPhone({ allowBridgeConfig: true });
  }

  function restoreAuth() {
    var hadStored = !!(cloud && cloud.hasStoredSession());
    if (!cloud || !hadStored) {
      state.authOffline = false;
      state.cloudStatus = 'signed-out';
      setAuthMessage('', '');
      updateAccountUI();
      return Promise.resolve();
    }
    authRestoreInFlight = true;
    return cloud.restore().then(function (result) {
      authRestoreInFlight = false;
      if (!result) {
        state.authOffline = false;
        state.cloudStatus = 'signed-out';
        setAuthMessage('Tu sesión guardada expiró. Inicia sesión de nuevo.', 'info');
        updateAccountUI();
        return;
      }
      var merge = adoptAccountLibrary(result);
      setAccountMessage('', '');
      updateAccountUI();
      if (merge.cloudOnly > 0) {
        showToast('Se recuperaron ' + merge.cloudOnly + (merge.cloudOnly === 1 ? ' canción' : ' canciones') + ' de tu cuenta. Añade sus archivos o conéctalas por WiFi al celular para escucharlas.', 'info');
      }
    }, function (err) {
      authRestoreInFlight = false;
      var code = err && err.code ? err.code : '';
      var stored = cloud.storedAccount ? cloud.storedAccount() : null;
      if (code === 'ACCOUNT_DISABLED') {
        cloud.signOut();
        state.authOffline = false;
        state.cloudStatus = 'signed-out';
        if (els.authEmail && stored && stored.email) els.authEmail.value = stored.email;
        var disabledMessage = Core.authErrorMessage('ACCOUNT_DISABLED');
        setAuthMessage(disabledMessage, 'error');
        updateAccountUI();
        showToast(disabledMessage, 'error');
        return;
      }
      if (code === 'NETWORK_ERROR' || code === 'SERVER_ERROR' || /^HTTP_5/.test(code)) {
        state.authOffline = true;
        state.cloudStatus = 'signed-out';
        updateAccountUI();
        return;
      }
      cloud.signOut();
      state.authOffline = false;
      state.cloudStatus = 'signed-out';
      if (els.authEmail && stored && stored.email) els.authEmail.value = stored.email;
      setAuthMessage(Core.authErrorMessage(code, 'No se pudo restaurar tu sesión. Inicia sesión de nuevo.'), 'info');
      updateAccountUI();
    });
  }

  function retryRestoreAuth() {
    if (!cloud || authRestoreInFlight) return;
    if (!state.authOffline || cloud.isSignedIn() || !cloud.hasStoredSession()) return;
    restoreAuth().then(function () {
      if (cloud.isSignedIn()) {
        showToast('Cuenta reconectada. Tu biblioteca vuelve a sincronizarse.', 'success');
        autoConnectPhone({ allowBridgeConfig: true });
      }
    });
  }

  function onBrowserOnline() {
    if (!cloud) return;
    if (cloud.isSignedIn()) {
      if ((state.cloudStatus === 'error' && state.cloudRetryable) || (cloudSyncPending && !cloudSyncTimer && !cloudSyncInFlight)) {
        flushCloudSync(true);
      }
      return;
    }
    retryRestoreAuth();
  }

  function flushCloudOnUnload() {
    if (!isSignedIn() || !cloud) return;
    if (!cloudSyncPending && !cloudSyncTimer) return;
    flushCloudSync(false, true);
  }

  function openAccountDialog() {
    if (!els.accountDialog) return;
    if (els.accountDialog.open) return;
    if (!isSignedIn() && state.authOffline) {
      setAuthMessage('No hay conexión con el servicio de cuentas. Revisa tu internet; la sesión guardada se reintentará automáticamente.', 'info');
    }
    updateAccountUI();
    if (typeof els.accountDialog.showModal === 'function') {
      try { els.accountDialog.showModal(); } catch (err) { els.accountDialog.setAttribute('open', ''); }
    } else {
      els.accountDialog.setAttribute('open', '');
    }
    if (!isSignedIn() && els.authEmail && !els.authEmail.disabled) {
      window.setTimeout(function () {
        try { els.authEmail.focus(); } catch (err) { /* nada */ }
      }, 30);
    }
  }

  function onAuthSubmit(event) {
    event.preventDefault();
    if (!cloud || authBusy) return;
    if (authRestoreInFlight) {
      setAuthMessage('Estamos comprobando tu sesión guardada. Inténtalo de nuevo en un momento.', 'info');
      return;
    }
    var email = Core.normalizeEmail(els.authEmail.value);
    var password = els.authPassword.value || '';
    var signup = authMode === 'signup';
    if (!Core.isValidEmail(email)) {
      setAuthMessage(Core.authErrorMessage(email ? 'INVALID_EMAIL' : 'MISSING_EMAIL'), 'error');
      els.authEmail.focus();
      return;
    }
    if (!password) {
      setAuthMessage(Core.authErrorMessage('MISSING_PASSWORD'), 'error');
      els.authPassword.focus();
      return;
    }
    if (signup && password.length < 6) {
      setAuthMessage(Core.authErrorMessage('WEAK_PASSWORD'), 'error');
      els.authPassword.focus();
      return;
    }
    if (signup && password !== (els.authConfirm.value || '')) {
      setAuthMessage('Las contraseñas no coinciden. Escríbelas de nuevo.', 'error');
      els.authConfirm.focus();
      return;
    }
    if (state.busy) {
      setAuthMessage('Espera a que termine de leerse la biblioteca e inténtalo de nuevo.', 'info');
      return;
    }
    setAuthMessage('', '');
    setAuthBusy(true);
    var waiting = state.loaded ? Promise.resolve() : (restorePromise || Promise.resolve());
    waiting.then(function () {
      return signup ? cloud.signUp(email, password) : cloud.signIn(email, password);
    }).then(function (result) {
      setAuthBusy(false);
      els.authEmail.value = '';
      els.authPassword.value = '';
      if (els.authConfirm) els.authConfirm.value = '';
      finishSignIn(result, { isNew: signup });
    }, function (err) {
      setAuthBusy(false);
      var code = err && err.code ? err.code : '';
      setAuthMessage(Core.authErrorMessage(code), 'error');
    });
  }

  function onForgotPassword() {
    if (!cloud || authBusy) return;
    var email = Core.normalizeEmail(els.authEmail.value);
    if (!Core.isValidEmail(email)) {
      setAuthMessage('Escribe tu correo electrónico arriba y vuelve a pulsar «¿Olvidaste tu contraseña?».', 'error');
      els.authEmail.focus();
      return;
    }
    setAuthMessage('Enviando correo para restablecer la contraseña…', 'info');
    els.btnForgotPassword.disabled = true;
    cloud.sendPasswordReset(email).then(function () {
      els.btnForgotPassword.disabled = false;
      setAuthMessage('Te enviamos un correo a ' + email + ' para restablecer tu contraseña. Revisa también la carpeta de spam.', 'ok');
    }, function (err) {
      els.btnForgotPassword.disabled = false;
      var code = err && err.code ? err.code : '';
      if (code === 'EMAIL_NOT_FOUND') {
        setAuthMessage('No existe una cuenta con ese correo. Revisa la dirección o crea una cuenta nueva.', 'error');
      } else {
        setAuthMessage(Core.authErrorMessage(code), 'error');
      }
    });
  }

  function onResendVerification() {
    if (!cloud || !isSignedIn()) return;
    if (els.btnResendVerify.disabled) return;
    var startUser = cloud.currentUser();
    var startUid = startUser ? startUser.uid : '';
    els.btnResendVerify.disabled = true;
    els.btnResendVerify.textContent = 'Enviando…';
    cloud.sendVerificationEmail().then(function () {
      if (!cloud.isSignedIn() || !cloud.currentUser() || cloud.currentUser().uid !== startUid) return;
      setAccountMessage('Te reenviamos el correo de verificación. Revisa tu bandeja de entrada o spam.', 'ok');
      startVerifyCooldown();
    }, function (err) {
      if (!cloud.isSignedIn() || !cloud.currentUser() || cloud.currentUser().uid !== startUid) return;
      var code = err && err.code ? err.code : '';
      if (code === 'USER_DISABLED' || code === 'USER_NOT_FOUND' || code === 'TOKEN_EXPIRED' || code === 'INVALID_REFRESH_TOKEN') {
        handleAuthLost(code === 'USER_DISABLED' ? 'ACCOUNT_DISABLED' : code);
        return;
      }
      resetVerifyCooldown();
      setAccountMessage(Core.authErrorMessage(code), 'error');
    });
  }

  function onCheckVerification() {
    if (!cloud || !isSignedIn()) return;
    if (els.btnCheckVerify.disabled) return;
    var startUser = cloud.currentUser();
    var startUid = startUser ? startUser.uid : '';
    els.btnCheckVerify.disabled = true;
    els.btnCheckVerify.textContent = 'Comprobando…';
    cloud.refreshSession().then(function (user) {
      if (!cloud.isSignedIn() || !cloud.currentUser() || cloud.currentUser().uid !== startUid) return;
      els.btnCheckVerify.disabled = false;
      els.btnCheckVerify.textContent = 'Ya verifiqué mi correo';
      if (user && user.emailVerified) {
        setAccountMessage('¡Correo verificado! Ya puedes recuperar tu cuenta si olvidas la contraseña.', 'ok');
        updateAccountUI();
        if (state.cloudStatus === 'error' || cloudSyncPending) scheduleCloudSync(0);
      } else {
        setAccountMessage('Tu correo aún no aparece como verificado. Abre el enlace del correo y vuelve a intentarlo en unos segundos.', 'info');
      }
    }, function (err) {
      if (!cloud.isSignedIn() || !cloud.currentUser() || cloud.currentUser().uid !== startUid) return;
      els.btnCheckVerify.disabled = false;
      els.btnCheckVerify.textContent = 'Ya verifiqué mi correo';
      var code = err && err.code ? err.code : '';
      if (code === 'USER_DISABLED' || code === 'USER_NOT_FOUND' || code === 'TOKEN_EXPIRED' || code === 'INVALID_REFRESH_TOKEN') {
        handleAuthLost(code === 'USER_DISABLED' ? 'ACCOUNT_DISABLED' : code);
        return;
      }
      setAccountMessage(Core.authErrorMessage(code), 'error');
    });
  }

  function onSignOutClick() {
    if (!cloud) return;
    cloudSyncAttempt += 1;
    if (cloudSyncTimer) {
      window.clearTimeout(cloudSyncTimer);
      cloudSyncTimer = 0;
    }
    cloudSyncInFlight = false;
    cloudSyncPromise = null;
    cloudSyncPending = false;
    cloudSyncKeepalive = false;
    cloudLastSavedSignature = null;
    lastCloudToastCode = '';
    cloud.signOut();
    state.authOffline = false;
    state.cloudStatus = 'signed-out';
    state.cloudError = '';
    state.cloudRetryable = false;
    state.cloudLastSyncAt = 0;
    removeCloudOnlyTracks();
    authMode = 'signin';
    setAuthBusy(false);
    resetVerifyCooldown();
    applyAuthModeUI();
    els.authEmail.value = '';
    els.authPassword.value = '';
    if (els.authConfirm) els.authConfirm.value = '';
    setAccountMessage('', '');
    setAuthMessage('Sesión cerrada. Tus canciones locales siguen en este navegador.', 'info');
    applyPhoneStreaming();
    updateAccountUI();
    showToast('Sesión cerrada. Tus canciones locales siguen en este navegador.', 'info');
  }

  // ---------------------------------------------------------------------------
  // Restauración de la biblioteca
  // ---------------------------------------------------------------------------

  function restoreLibrary() {
    return idbGetAll().catch(function (err) {
      console.warn('DaVE Player: no se pudo leer IndexedDB', err);
      return [];
    }).then(function (records) {
      records = records || [];
      records.sort(function (a, b) { return (a.addedAt || 0) - (b.addedAt || 0); });
      records.forEach(function (record) {
        var track = trackFromRecord(record);
        if (track) state.tracks.push(track);
      });
      state.loaded = true;
      els.libraryLoading.hidden = true;
      renderLibrary();

      var resume = state.pendingResume;
      state.pendingResume = null;
      var savedTrack = resume && resume.id ? getTrack(resume.id) : null;
      var visible = getVisibleTracks();
      var initial = savedTrack || visible[0] || null;
      if (initial) {
        startQueue(visible.map(function (track) { return track.id; }), initial.id);
        var startAt = 0;
        if (savedTrack && resume.position > 0) {
          var trackDuration = savedTrack.duration || 0;
          if (!trackDuration || resume.position < trackDuration - 3) startAt = resume.position;
        }
        setCurrent(initial.id, { autoplay: false, startAt: startAt });
      } else {
        updateNowPlayingUI();
        updatePlayUI();
        updateProgressUI();
      }
      document.documentElement.setAttribute('data-player-ready', 'true');
    });
  }

  // ---------------------------------------------------------------------------
  // Eventos de la interfaz
  // ---------------------------------------------------------------------------

  function bindEvents() {
    els.btnAddFiles.addEventListener('click', pickFiles);
    els.btnEmptyFiles.addEventListener('click', pickFiles);
    els.btnAddFolder.addEventListener('click', pickFolder);
    els.btnEmptyFolder.addEventListener('click', pickFolder);

    els.fileInput.addEventListener('change', function () {
      var files = Array.prototype.slice.call(els.fileInput.files || []);
      els.fileInput.value = '';
      addFiles(files);
    });
    els.folderInput.addEventListener('change', function () {
      var files = Array.prototype.slice.call(els.folderInput.files || []);
      els.folderInput.value = '';
      addFiles(files);
    });

    els.searchInput.addEventListener('input', onSearchInput);
    els.searchInput.addEventListener('search', onSearchInput);
    els.sortSelect.addEventListener('change', function () {
      state.sort = els.sortSelect.value;
      saveSettings();
      renderLibrary();
    });
    els.btnClearLibrary.addEventListener('click', function () { clearLibrary(); });

    els.trackList.addEventListener('click', onTrackListClick);

    els.btnPlay.addEventListener('click', togglePlay);
    els.btnPrev.addEventListener('click', goPrev);
    els.btnNext.addEventListener('click', function () { goNext(false); });
    els.btnShuffle.addEventListener('click', toggleShuffle);
    els.btnRepeat.addEventListener('click', cycleRepeat);
    els.btnMute.addEventListener('click', toggleMute);
    els.volumeBar.addEventListener('input', function () {
      setVolume(Number(els.volumeBar.value) / 100);
    });

    els.seekBar.addEventListener('pointerdown', function () { seeking = true; });
    els.seekBar.addEventListener('input', function () {
      var duration = isFinite(audio.duration) && audio.duration > 0 ? audio.duration : 0;
      if (!duration) return;
      var fraction = Number(els.seekBar.value) / 1000;
      var target = fraction * duration;
      try { audio.currentTime = target; } catch (err) { /* nada */ }
      els.currentTime.textContent = Core.formatTime(target);
      els.seekBar.style.setProperty('--fill', (fraction * 100).toFixed(2) + '%');
    });
    els.seekBar.addEventListener('change', function () {
      seeking = false;
      updateProgressUI();
    });
    window.addEventListener('pointerup', function () {
      if (seeking) {
        seeking = false;
        updateProgressUI();
      }
    });
    els.seekBar.addEventListener('keydown', function () { seeking = false; });

    els.eqChips.addEventListener('click', function (event) {
      var chip = event.target.closest ? event.target.closest('.chip') : null;
      if (chip) applyEqPreset(chip.getAttribute('data-eq'));
    });

    els.phoneForm.addEventListener('submit', onPhoneSubmit);
    if (els.btnPhoneDisconnect) els.btnPhoneDisconnect.addEventListener('click', disconnectPhone);
    if (els.btnPhoneOpen) els.btnPhoneOpen.addEventListener('click', openPhoneConsole);

    if (els.btnAccount) els.btnAccount.addEventListener('click', openAccountDialog);
    if (els.accountDialog) {
      if (els.btnAccountClose) els.btnAccountClose.addEventListener('click', function () {
        if (typeof els.accountDialog.close === 'function') els.accountDialog.close();
        else els.accountDialog.removeAttribute('open');
      });
      els.accountDialog.addEventListener('click', function (event) {
        if (event.target === els.accountDialog) {
          if (typeof els.accountDialog.close === 'function') els.accountDialog.close();
          else els.accountDialog.removeAttribute('open');
        }
      });
      els.accountDialog.addEventListener('close', function () {
        setAuthMessage('', '');
        setAccountMessage('', '');
      });
    }
    if (els.tabSignIn) els.tabSignIn.addEventListener('click', function () { setAuthMode('signin'); });
    if (els.tabSignUp) els.tabSignUp.addEventListener('click', function () { setAuthMode('signup'); });
    if (els.authForm) els.authForm.addEventListener('submit', onAuthSubmit);
    if (els.btnForgotPassword) els.btnForgotPassword.addEventListener('click', onForgotPassword);
    if (els.btnResendVerify) els.btnResendVerify.addEventListener('click', onResendVerification);
    if (els.btnCheckVerify) els.btnCheckVerify.addEventListener('click', onCheckVerification);
    if (els.btnSignOut) els.btnSignOut.addEventListener('click', onSignOutClick);
    if (els.btnSyncNow) els.btnSyncNow.addEventListener('click', function () { flushCloudSync(true); });

    window.addEventListener('keydown', onKeyDown);
    window.addEventListener('dragenter', onDragEnter);
    window.addEventListener('dragover', onDragOver);
    window.addEventListener('dragleave', onDragLeave);
    window.addEventListener('drop', onDrop);
    window.addEventListener('dragend', function () {
      dragDepth = 0;
      document.body.classList.remove('is-dragging');
    });
    window.addEventListener('pagehide', function () {
      saveSettings(true);
      flushCloudOnUnload();
    });
    document.addEventListener('visibilitychange', function () {
      if (document.visibilityState === 'hidden') {
        saveSettings(true);
        flushCloudOnUnload();
      } else if (state.isPlaying) {
        resizeVisualizer();
      }
    });
    window.addEventListener('online', onBrowserOnline);
    if (typeof ResizeObserver === 'function' && els.visualizer) {
      new ResizeObserver(resizeVisualizer).observe(els.visualizer);
    }
    window.addEventListener('resize', resizeVisualizer);
  }

  // ---------------------------------------------------------------------------
  // Inicio
  // ---------------------------------------------------------------------------

  function setupAudio() {
    audio = els.audio;
    audio.volume = state.volume;
    audio.muted = state.muted;
    audio.addEventListener('play', onAudioPlay);
    audio.addEventListener('pause', onAudioPause);
    audio.addEventListener('ended', onAudioEnded);
    audio.addEventListener('timeupdate', onAudioTimeUpdate);
    audio.addEventListener('loadedmetadata', onAudioDurationChange);
    audio.addEventListener('durationchange', onAudioDurationChange);
    audio.addEventListener('error', onAudioError);
  }

  function buildEqChips() {
    var html = '';
    Core.EQ_PRESETS.forEach(function (preset) {
      html += '<button type="button" class="chip" data-eq="' + preset.id + '" aria-pressed="false">' + escapeHtml(preset.name) + '</button>';
    });
    els.eqChips.innerHTML = html;
  }

  function cacheElements() {
    [
      'btnAddFiles', 'btnAddFolder', 'btnEmptyFiles', 'btnEmptyFolder', 'fileInput', 'folderInput', 'audio',
      'searchInput', 'sortSelect', 'btnClearLibrary', 'libraryStatus', 'libraryStatusText', 'libraryLoading',
      'emptyState', 'noResults', 'trackList', 'trackCount', 'nowPanel', 'nowArt', 'nowCover', 'nowTitle',
      'nowArtist', 'nowAlbum', 'visualizer', 'eqCurrent', 'eqChips', 'currentTime', 'totalTime', 'seekBar',
      'dockCover', 'dockCoverImg', 'dockCoverFallback', 'dockTitle', 'dockArtist', 'btnShuffle', 'btnPrev',
      'btnPlay', 'btnNext', 'btnRepeat', 'playIconUse', 'repeatBadge', 'btnMute', 'muteIconUse', 'volumeBar',
      'volumeValue', 'dropOverlay', 'toastRegion', 'phoneForm', 'phoneAddress', 'phoneCode', 'btnPhoneConnect',
      'btnPhoneDisconnect', 'btnPhoneOpen', 'phoneHint', 'emptyNote',
      'btnAccount', 'accountAvatar', 'accountLabel', 'accountSub', 'accountDot', 'accountDialog',
      'accountDialogTitle', 'btnAccountClose', 'authSignedOut', 'authSignedIn', 'tabSignIn', 'tabSignUp',
      'authForm', 'authEmail', 'authPassword', 'authConfirmField', 'authConfirm', 'authMessage',
      'btnAuthSubmit', 'btnForgotPassword', 'profileAvatar', 'profileEmail', 'profileName', 'profileBadge',
      'verifyNotice', 'btnResendVerify', 'btnCheckVerify', 'accountMessage', 'syncStatusLabel',
      'syncStatusDetail', 'btnSyncNow', 'btnSignOut'
    ].forEach(function (id) { els[id] = $(id); });
  }

  function init() {
    cacheElements();
    loadSettings();
    buildEqChips();
    bindEvents();
    setupAudio();
    setupMediaSession();
    resizeVisualizer();
    els.sortSelect.value = state.sort;
    applyEqPreset(state.eqPreset, true);
    updateVolumeUI();
    updateModeUI();
    updatePlayUI();
    setLibraryStatus(null);
    applyAuthModeUI();
    updateAccountUI();

    loadPhonePrefs();
    updatePhoneUI();

    restorePromise = restoreLibrary().catch(function (err) {
      console.warn('DaVE Player: no se pudo restaurar la biblioteca', err);
      state.loaded = true;
      els.libraryLoading.hidden = true;
      renderLibrary();
    }).then(function () {
      return restoreAuth();
    }).catch(function (err) {
      console.warn('DaVE Player: no se pudo restaurar la sesión', err);
      updateAccountUI();
    }).then(function () {
      document.documentElement.setAttribute('data-auth-ready', 'true');
      restorePromise = null;
      autoConnectPhone({ allowBridgeConfig: isSignedIn() });
    });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
