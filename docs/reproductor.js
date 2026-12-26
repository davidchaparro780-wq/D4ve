/*
 * DaVE Player — Reproductor web para PC.
 *
 * Todo ocurre en el navegador: los archivos locales se leen con File API, la
 * biblioteca se guarda en IndexedDB y el audio se reproduce con <audio> +
 * Web Audio API (ecualizador de 10 bandas y visualizador). No se envía nada a
 * ningún servidor.
 */
(function () {
  'use strict';

  var Core = window.DavePlayerCore;
  if (!Core) {
    if (window.console) console.error('DaVE Player: no se cargó reproductor-core.js');
    return;
  }

  // ---------------------------------------------------------------------------
  // Constantes
  // ---------------------------------------------------------------------------

  var DB_NAME = 'dave-player-web';
  var DB_VERSION = 1;
  var DB_STORE = 'tracks';
  var SETTINGS_KEY = 'dave_web_player_v1';
  var PHONE_KEY = 'dave_web_phone_address';
  var SEEK_STEP = 5;
  var MAX_COVER_BYTES = 12 * 1024 * 1024;
  var ADD_BATCH_SIZE = 4;
  var IDLE_VIZ_BARS = 36;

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
    pendingResume: null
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
    return {
      id: record.id,
      file: record.file,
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
          file: file,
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
        var haystack = normalizeSearch(track.title + ' ' + track.artist + ' ' + track.album + ' ' + (track.file ? track.file.name : ''));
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
      for (var i = 0; i < state.tracks.length; i++) totalDuration += state.tracks[i].duration || 0;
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
    var classes = 'track-row' + (current ? ' is-current' : '') + (playing ? ' is-playing' : '');
    var title = escapeHtml(track.title);
    var artist = escapeHtml(track.artist || 'Artista desconocido');
    var album = escapeHtml(track.album || '—');
    var cover = track.coverUrl
      ? '<img src="' + track.coverUrl + '" alt="" loading="lazy" draggable="false">'
      : '<span class="cover-fallback" aria-hidden="true"><svg class="icon"><use href="#i-music"></use></svg></span>';
    var action = playing ? 'Pausar' : 'Reproducir';
    return '<li class="' + classes + '" data-id="' + track.id + '">' +
      '<button type="button" class="track-hit"' + (current ? ' aria-current="true"' : '') + '>' +
      '<span class="sr-only track-action">' + action + '</span>' +
      '<span class="track-index" aria-hidden="true"><span class="track-num">' + (index + 1) + '</span><span class="playing-bars"><i></i><i></i><i></i></span></span>' +
      '<span class="track-cover">' + cover + '</span>' +
      '<span class="track-main"><span class="track-title">' + title + '</span><span class="track-artist">' + artist + '</span></span>' +
      '<span class="track-album" title="' + album + '"' + (track.album ? '' : ' aria-hidden="true"') + '>' + album + '</span>' +
      '<span class="track-duration">' + (track.duration ? Core.formatTime(track.duration) : '--:--') + '</span>' +
      '</button>' +
      '<button type="button" class="track-remove" data-action="remove" aria-label="Quitar ' + title + ' de la biblioteca" title="Quitar de la biblioteca"><svg class="icon" aria-hidden="true"><use href="#i-x"></use></svg></button>' +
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
    state.tracks.forEach(function (track) { existing[track.id] = true; });
    var seen = {};
    var fresh = [];
    files.forEach(function (file) {
      var id = makeTrackId(file);
      if (existing[id] || seen[id]) return;
      seen[id] = true;
      fresh.push({ id: id, file: file });
    });
    var skipped = files.length - fresh.length;
    if (!fresh.length) {
      showToast('Esas canciones ya están en tu biblioteca.', 'info');
      return Promise.resolve();
    }
    state.busy = true;
    updateLibraryControls();
    var added = 0;
    var persistFailed = false;
    // Conserva el orden de selección aunque los metadatos terminen a distinto ritmo.
    var addedBase = Math.max(Date.now(), lastAddedAt + 1);
    var addedSeq = 0;
    var total = fresh.length;
    setLibraryStatus('Leyendo ' + total + (total === 1 ? ' canción' : ' canciones') + '… 0/' + total);

    function nextBatch(start) {
      if (start >= total) return Promise.resolve();
      var batch = fresh.slice(start, start + ADD_BATCH_SIZE);
      return Promise.all(batch.map(function (item) {
        return buildTrack(item.id, item.file).catch(function (err) {
          console.warn('DaVE Player: no se pudo añadir ' + item.file.name, err);
          return null;
        });
      })).then(function (built) {
        var chain = Promise.resolve();
        built.forEach(function (track) {
          if (!track) return;
          track.addedAt = addedBase + addedSeq;
          addedSeq += 1;
          lastAddedAt = track.addedAt;
          state.tracks.push(track);
          added++;
          if (state.persistDisabled) return;
          chain = chain.then(function () {
            return idbPut(recordFromTrack(track)).catch(function (err) {
              console.warn('DaVE Player: IndexedDB rechazó la pista', err);
              state.persistDisabled = true;
              persistFailed = true;
            });
          });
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
      if (added === 0) {
        updateLibraryControls();
        showToast('No se pudo leer ninguna de las canciones seleccionadas.', 'error');
        return;
      }
      renderLibrary();
      if (!state.currentId) {
        var visible = getVisibleTracks();
        if (visible.length) {
          startQueue(visible.map(function (track) { return track.id; }), visible[0].id);
          setCurrent(visible[0].id, { autoplay: false });
        }
      }
      var message = 'Se añadieron ' + added + (added === 1 ? ' canción' : ' canciones');
      if (skipped > 0) message += ' · ' + skipped + (skipped === 1 ? ' duplicada omitida' : ' duplicadas omitidas');
      showToast(message, 'success');
      if (persistFailed) {
        showToast('La biblioteca supera el espacio del navegador: estas canciones solo estarán disponibles durante esta sesión.', 'warn');
      } else {
        requestPersistentStorage();
      }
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
    var removal = state.persistDisabled ? Promise.resolve() : idbDelete(id).catch(function (err) {
      console.warn('DaVE Player: no se pudo borrar la pista de IndexedDB', err);
    });
    return removal.then(function () {
      renderLibrary();
    });
  }

  function clearLibrary() {
    if (!state.tracks.length) return Promise.resolve();
    var confirmed = window.confirm('¿Vaciar la biblioteca? Se quitarán todas las canciones guardadas en este navegador.');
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
      renderLibrary();
      showToast('Biblioteca vaciada.', 'info');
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

  function startQueue(listIds, startId) {
    var ids = listIds.slice();
    if (ids.indexOf(startId) === -1) ids = state.tracks.map(function (track) { return track.id; });
    var startIndex = ids.indexOf(startId);
    state.queue = ids;
    state.order = Core.buildPlayOrder(ids.length, startIndex, state.shuffle, Math.random);
    state.orderPos = state.shuffle ? 0 : startIndex;
  }

  function setCurrent(id, options) {
    var track = getTrack(id);
    if (!track) return;
    options = options || {};
    var autoplay = !!options.autoplay;
    var startAt = typeof options.startAt === 'number' && options.startAt > 0 ? options.startAt : 0;
    state.currentId = id;
    lastPositionSaveAt = 0;
    audio.src = track.url;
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
    startQueue(list.map(function (track) { return track.id; }), id);
    setCurrent(id, { autoplay: true });
  }

  function playOrderPos(pos) {
    var id = null;
    for (var i = pos; i < state.order.length; i++) {
      var candidate = state.queue[state.order[i]];
      if (candidate && getTrack(candidate)) {
        id = candidate;
        state.orderPos = i;
        break;
      }
    }
    if (!id) {
      for (var j = 0; j < state.order.length; j++) {
        var fallback = state.queue[state.order[j]];
        if (fallback && getTrack(fallback)) {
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
      var list = getVisibleTracks();
      var first = list[0] || state.tracks[0];
      if (first) playFromList(list.length ? list : state.tracks, first.id);
      else els.fileInput.click();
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
    showToast('No se pudo reproducir «' + (track ? track.title : 'la canción') + '». Puede que el navegador no admita este formato.', 'error');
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
        if (!state.persistDisabled) {
          idbPut(recordFromTrack(track)).catch(function () {});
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
        if (actionLabel) actionLabel.textContent = isCurrent && playing ? 'Pausar' : 'Reproducir';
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
    if (!getTrack(id)) return;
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
  // Celular por WiFi (abre la consola del servidor local del teléfono)
  // ---------------------------------------------------------------------------

  function setPhoneHint(text, kind) {
    els.phoneHint.className = 'info-note' + (kind ? ' is-' + kind : '');
    els.phoneHint.textContent = text;
  }

  function onPhoneSubmit(event) {
    event.preventDefault();
    var result = Core.normalizePhoneAddress(els.phoneAddress.value);
    if (result.error) {
      setPhoneHint(result.error, 'error');
      return;
    }
    try { window.localStorage.setItem(PHONE_KEY, result.address); } catch (err) { /* nada */ }
    els.phoneAddress.value = result.address;
    setPhoneHint('Abriendo la consola de tu celular en una pestaña nueva…', 'ok');
    window.open(result.url, '_blank', 'noopener');
    window.setTimeout(function () {
      setPhoneHint('La página del celular pedirá el código de 4 dígitos que aparece en la app.', '');
    }, 4500);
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

    window.addEventListener('keydown', onKeyDown);
    window.addEventListener('dragenter', onDragEnter);
    window.addEventListener('dragover', onDragOver);
    window.addEventListener('dragleave', onDragLeave);
    window.addEventListener('drop', onDrop);
    window.addEventListener('dragend', function () {
      dragDepth = 0;
      document.body.classList.remove('is-dragging');
    });
    window.addEventListener('pagehide', function () { saveSettings(true); });
    document.addEventListener('visibilitychange', function () {
      if (document.visibilityState === 'hidden') saveSettings(true);
      else if (state.isPlaying) resizeVisualizer();
    });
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
      'volumeValue', 'dropOverlay', 'toastRegion', 'phoneForm', 'phoneAddress', 'phoneHint'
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

    try {
      var savedPhone = window.localStorage.getItem(PHONE_KEY);
      if (savedPhone && els.phoneAddress) els.phoneAddress.value = savedPhone;
    } catch (err) { /* nada */ }

    restorePromise = restoreLibrary().catch(function (err) {
      console.warn('DaVE Player: no se pudo restaurar la biblioteca', err);
      state.loaded = true;
      els.libraryLoading.hidden = true;
      renderLibrary();
    }).then(function () { restorePromise = null; });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
  else init();
})();
