/*
 * DaVE Player — Núcleo del reproductor web.
 *
 * Funciones puras sin acceso al DOM: formato de tiempo, nombres de archivo,
 * orden de reproducción, presets de ecualizador y lectura de metadatos
 * (ID3v2, FLAC, OGG/Opus y MP4/M4A). Se usa desde `reproductor.js` en el
 * navegador y desde las pruebas con Node (`tests/web-player/core.test.js`).
 */
(function (root, factory) {
  'use strict';
  var api = factory();
  if (typeof module === 'object' && module.exports) module.exports = api;
  if (root) root.DavePlayerCore = api;
})(typeof globalThis !== 'undefined' ? globalThis : this, function () {
  'use strict';

  // ---------------------------------------------------------------------------
  // Constantes
  // ---------------------------------------------------------------------------

  var AUDIO_EXTENSIONS = ['mp3', 'm4a', 'aac', 'flac', 'wav', 'ogg', 'oga', 'opus', 'webm'];

  var EQ_FREQUENCIES = [31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];

  // Ganancias en dB para las 10 bandas de EQ_FREQUENCIES.
  var EQ_PRESETS = [
    { id: 'flat', name: 'Plano', gains: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0] },
    { id: 'bass', name: 'Graves', gains: [7, 6, 4, 2, 0, 0, 0, 0, 1, 1] },
    { id: 'rock', name: 'Rock', gains: [5, 4, 2, 0, -1, 0, 2, 3, 4, 4] },
    { id: 'pop', name: 'Pop', gains: [-1, 1, 3, 4, 3, 1, 0, 1, 2, 2] },
    { id: 'vocal', name: 'Vocal', gains: [-3, -2, -1, 0, 2, 4, 4, 3, 1, 0] },
    { id: 'electronic', name: 'Electrónica', gains: [6, 5, 2, 0, -1, 1, 2, 3, 4, 5] },
    { id: 'jazz', name: 'Jazz', gains: [4, 3, 1, 2, -1, -1, 0, 1, 2, 3] },
    { id: 'classical', name: 'Clásica', gains: [4, 3, 2, 0, -1, -1, 0, 2, 3, 4] }
  ];

  // ---------------------------------------------------------------------------
  // Utilidades generales
  // ---------------------------------------------------------------------------

  function clamp(value, min, max) {
    return Math.min(max, Math.max(min, value));
  }

  /** Formatea segundos como m:ss o h:mm:ss. */
  function formatTime(seconds) {
    if (typeof seconds !== 'number' || !isFinite(seconds) || seconds < 0) return '0:00';
    var total = Math.floor(seconds);
    var h = Math.floor(total / 3600);
    var m = Math.floor((total % 3600) / 60);
    var s = total % 60;
    var ss = s < 10 ? '0' + s : String(s);
    if (h > 0) return h + ':' + (m < 10 ? '0' + m : String(m)) + ':' + ss;
    return m + ':' + ss;
  }

  /** Duración legible para contadores: "3 min", "1 h 12 min". */
  function formatDurationLong(seconds) {
    if (typeof seconds !== 'number' || !isFinite(seconds) || seconds <= 0) return '';
    var totalMinutes = Math.round(seconds / 60);
    if (totalMinutes < 1) return 'menos de 1 min';
    var h = Math.floor(totalMinutes / 60);
    var m = totalMinutes % 60;
    if (h > 0) return h + ' h' + (m > 0 ? ' ' + m + ' min' : '');
    return m + ' min';
  }

  function extensionOf(fileName) {
    var name = String(fileName || '');
    var dot = name.lastIndexOf('.');
    if (dot <= 0 || dot === name.length - 1) return '';
    return name.slice(dot + 1).toLowerCase();
  }

  function isAudioFile(fileName, mimeType) {
    var ext = extensionOf(fileName);
    if (AUDIO_EXTENSIONS.indexOf(ext) !== -1) return true;
    return typeof mimeType === 'string' && mimeType.toLowerCase().indexOf('audio/') === 0;
  }

  /**
   * Deduce título y artista desde el nombre de archivo ("Artista - Título.mp3").
   * Si no hay separador, todo el nombre limpio es el título.
   */
  function parseFileName(fileName) {
    var name = String(fileName || '').trim();
    var base = name.replace(/\.[^.]+$/, '');
    base = base.replace(/_+/g, ' ').replace(/\s+/g, ' ').trim();
    if (!base) return { title: name || 'Sin título', artist: '' };
    var match = base.match(/^(.+?)\s+[-\u2013\u2014]\s+(.+)$/);
    if (match) {
      var left = match[1].trim();
      var right = match[2].trim();
      if (/^\d{1,3}$/.test(left)) {
        // "01 - Canción": el prefijo numérico no es un artista.
        return { title: right, artist: '' };
      }
      return { title: right, artist: left };
    }
    return { title: base, artist: '' };
  }

  /**
   * Normaliza la dirección del servidor WiFi del celular (LocalMusicServer).
   * Acepta "192.168.0.161", "192.168.0.161:8080" o una URL completa; si falta
   * el puerto usa 8080. Devuelve { address, url } o { error }.
   */
  function normalizePhoneAddress(rawValue) {
    var raw = String(rawValue || '').trim().replace(/^https?:\/\//i, '');
    raw = raw.split(/[\/?#]/)[0].trim();
    if (!raw) return { error: 'Escribe la dirección que muestra tu celular, por ejemplo 192.168.0.161:8080.' };
    if (!/^[a-zA-Z0-9]([a-zA-Z0-9.-]*[a-zA-Z0-9])?(:[0-9]{1,5})?$/.test(raw)) {
      return { error: 'Dirección no válida. Usa el formato 192.168.0.161:8080.' };
    }
    var port = 8080;
    var match = raw.match(/:([0-9]{1,5})$/);
    if (match) {
      port = Number(match[1]);
      if (!(port >= 1 && port <= 65535)) return { error: 'El puerto debe estar entre 1 y 65535.' };
    } else {
      raw = raw + ':' + port;
    }
    return { address: raw, url: 'http://' + raw + '/' };
  }

  /**
   * Orden de reproducción.
   * - Sin aleatorio: orden natural [0..n-1] (la posición inicial es startIndex).
   * - Con aleatorio: startIndex primero y el resto barajado (Fisher-Yates).
   */
  function buildPlayOrder(length, startIndex, shuffle, random) {
    var n = Math.max(0, Math.floor(Number(length) || 0));
    var start = Math.floor(Number(startIndex));
    if (!isFinite(start)) start = 0;
    var natural = [];
    var i;
    for (i = 0; i < n; i++) natural.push(i);
    if (!shuffle) return natural;
    var rest = natural.filter(function (index) { return index !== start; });
    var rand = typeof random === 'function' ? random : Math.random;
    for (i = rest.length - 1; i > 0; i--) {
      var j = Math.floor(rand() * (i + 1));
      if (j < 0 || j >= rest.length) j = 0;
      var tmp = rest[i];
      rest[i] = rest[j];
      rest[j] = tmp;
    }
    if (start >= 0 && start < n) rest.unshift(start);
    return rest;
  }

  // ---------------------------------------------------------------------------
  // Lectura binaria
  // ---------------------------------------------------------------------------

  function asciiAt(bytes, offset, length) {
    var out = '';
    var end = Math.min(bytes.length, offset + length);
    for (var i = offset; i < end; i++) out += String.fromCharCode(bytes[i]);
    return out;
  }

  function readUint16BE(bytes, offset) {
    return (bytes[offset] << 8) | bytes[offset + 1];
  }

  function readUint24BE(bytes, offset) {
    return (bytes[offset] << 16) | (bytes[offset + 1] << 8) | bytes[offset + 2];
  }

  function readUint32BE(bytes, offset) {
    return bytes[offset] * 0x1000000 + ((bytes[offset + 1] << 16) | (bytes[offset + 2] << 8) | bytes[offset + 3]);
  }

  function readUint32LE(bytes, offset) {
    return bytes[offset] + (bytes[offset + 1] << 8) + (bytes[offset + 2] << 16) + bytes[offset + 3] * 0x1000000;
  }

  function readSyncsafe32(bytes, offset) {
    return ((bytes[offset] & 0x7f) << 21) |
      ((bytes[offset + 1] & 0x7f) << 14) |
      ((bytes[offset + 2] & 0x7f) << 7) |
      (bytes[offset + 3] & 0x7f);
  }

  function decodeText(bytes, encoding) {
    if (!bytes || bytes.length === 0) return '';
    try {
      return new TextDecoder(encoding).decode(bytes);
    } catch (err) {
      // Respaldo manual para entornos sin TextDecoder completo.
      var out = '';
      for (var i = 0; i < bytes.length; i++) out += String.fromCharCode(bytes[i]);
      return out;
    }
  }

  function cleanText(value) {
    if (typeof value !== 'string') return '';
    return value
      .replace(/\u0000/g, '')
      .replace(/\s+/g, ' ')
      .trim()
      .slice(0, 240);
  }

  function assignIfEmpty(target, key, value) {
    var clean = cleanText(value);
    if (clean && !target[key]) target[key] = clean;
  }

  function normalizeImageMime(mime) {
    var m = String(mime || '').trim().toLowerCase();
    if (m === 'jpg' || m === 'jpeg' || m === 'image/jpg') return 'image/jpeg';
    if (m === 'png' || m === 'image/png') return 'image/png';
    if (m === 'webp' || m === 'image/webp') return 'image/webp';
    if (m === 'gif' || m === 'image/gif') return 'image/gif';
    if (m.indexOf('image/') === 0) return m;
    return '';
  }

  function guessImageMime(data) {
    if (!data || data.length < 4) return 'image/jpeg';
    if (data[0] === 0x89 && data[1] === 0x50 && data[2] === 0x4e && data[3] === 0x47) return 'image/png';
    if (data[0] === 0xff && data[1] === 0xd8) return 'image/jpeg';
    if (data[0] === 0x47 && data[1] === 0x49 && data[2] === 0x46) return 'image/gif';
    if (data[0] === 0x52 && data[1] === 0x49 && data[2] === 0x46 && data[3] === 0x46 &&
        data.length >= 12 && data[8] === 0x57 && data[9] === 0x45 && data[10] === 0x42 && data[11] === 0x50) {
      return 'image/webp';
    }
    return 'image/jpeg';
  }

  function base64ToBytes(text) {
    var clean = String(text || '').replace(/\s+/g, '');
    if (!clean) return new Uint8Array(0);
    try {
      if (typeof atob === 'function') {
        var binary = atob(clean);
        var out = new Uint8Array(binary.length);
        for (var i = 0; i < binary.length; i++) out[i] = binary.charCodeAt(i);
        return out;
      }
      if (typeof Buffer !== 'undefined') return new Uint8Array(Buffer.from(clean, 'base64'));
    } catch (err) {
      return new Uint8Array(0);
    }
    return new Uint8Array(0);
  }

  // ---------------------------------------------------------------------------
  // ID3v2 (MP3)
  // ---------------------------------------------------------------------------

  function decodeEncodedText(bytes, encodingByte) {
    if (!bytes || bytes.length === 0) return '';
    if (encodingByte === 1) {
      if (bytes.length >= 2 && bytes[0] === 0xfe && bytes[1] === 0xff) return decodeText(bytes.subarray(2), 'utf-16be');
      if (bytes.length >= 2 && bytes[0] === 0xff && bytes[1] === 0xfe) return decodeText(bytes.subarray(2), 'utf-16le');
      return decodeText(bytes, 'utf-16le');
    }
    if (encodingByte === 2) return decodeText(bytes, 'utf-16be');
    if (encodingByte === 3) return decodeText(bytes, 'utf-8');
    return decodeText(bytes, 'iso-8859-1');
  }

  function decodeId3TextFrame(frame) {
    if (!frame || frame.length < 1) return '';
    var text = decodeEncodedText(frame.subarray(1), frame[0]);
    var parts = text.split('\u0000').map(function (part) { return part.trim(); }).filter(Boolean);
    return cleanText(parts.join(', '));
  }

  function parseId3Picture(frame, isV22) {
    if (!frame || frame.length < 5) return null;
    var encoding = frame[0];
    var pos = 1;
    var mime;
    if (isV22) {
      var format = asciiAt(frame, 1, 3).toUpperCase();
      pos = 4;
      mime = format === 'PNG' ? 'image/png' : 'image/jpeg';
    } else {
      var mimeStart = pos;
      while (pos < frame.length && frame[pos] !== 0) pos++;
      if (pos >= frame.length) return null;
      mime = normalizeImageMime(asciiAt(frame, mimeStart, pos - mimeStart)) || 'image/jpeg';
      pos += 1; // terminador del MIME
    }
    if (pos >= frame.length) return null;
    pos += 1; // tipo de imagen
    // Descripción terminada en nulo (2 bytes en UTF-16).
    if (encoding === 1 || encoding === 2) {
      while (pos + 1 < frame.length) {
        if (frame[pos] === 0 && frame[pos + 1] === 0) { pos += 2; break; }
        pos += 2;
      }
    } else {
      while (pos < frame.length && frame[pos] !== 0) pos++;
      pos += 1;
    }
    if (pos >= frame.length) return null;
    var data = frame.subarray(pos);
    if (data.length === 0) return null;
    return { mime: normalizeImageMime(mime) || guessImageMime(data), data: data };
  }

  function parseID3v2(bytes) {
    if (!bytes || bytes.length < 10) return null;
    if (asciiAt(bytes, 0, 3) !== 'ID3') return null;
    var version = bytes[3];
    if (version < 2 || version > 4) return null;
    var flags = bytes[5];
    var tagSize = readSyncsafe32(bytes, 6);
    var limit = Math.min(bytes.length, 10 + tagSize);
    var pos = 10;
    if (version >= 3 && (flags & 0x40)) {
      // Cabecera extendida.
      if (pos + 4 > limit) return {};
      var extSize = version === 4 ? readSyncsafe32(bytes, pos) : readUint32BE(bytes, pos);
      pos += version === 4 ? Math.max(extSize, 4) : 4 + extSize;
    }
    var result = {};
    while (pos + 6 <= limit) {
      var id;
      var frameSize;
      var headerSize;
      if (version === 2) {
        id = asciiAt(bytes, pos, 3);
        frameSize = readUint24BE(bytes, pos + 3);
        headerSize = 6;
      } else {
        id = asciiAt(bytes, pos, 4);
        frameSize = version === 4 ? readSyncsafe32(bytes, pos + 4) : readUint32BE(bytes, pos + 4);
        headerSize = 10;
      }
      if (!/^[A-Z0-9]{3,4}$/.test(id) || frameSize <= 0) break; // relleno
      var start = pos + headerSize;
      var end = start + frameSize;
      if (end > limit) break;
      if (version === 3) {
        var formatFlags3 = bytes[pos + 9];
        if (formatFlags3 & 0xc0) { pos = end; continue; } // comprimido/cifrado
      } else if (version === 4) {
        var formatFlags4 = bytes[pos + 9];
        if (formatFlags4 & 0x0c) { pos = end; continue; } // comprimido/cifrado
      }
      var frame = bytes.subarray(start, end);
      switch (id) {
        case 'TIT2': case 'TT2': assignIfEmpty(result, 'title', decodeId3TextFrame(frame)); break;
        case 'TPE1': case 'TP1': assignIfEmpty(result, 'artist', decodeId3TextFrame(frame)); break;
        case 'TALB': case 'TAL': assignIfEmpty(result, 'album', decodeId3TextFrame(frame)); break;
        case 'TPE2': case 'TP2': assignIfEmpty(result, 'albumArtist', decodeId3TextFrame(frame)); break;
        case 'TCON': case 'TCO': assignIfEmpty(result, 'genre', decodeId3TextFrame(frame)); break;
        case 'TRCK': case 'TRK': assignIfEmpty(result, 'track', decodeId3TextFrame(frame)); break;
        case 'TDRC': case 'TYER': case 'TYE': assignIfEmpty(result, 'year', decodeId3TextFrame(frame)); break;
        case 'APIC': case 'PIC':
          if (!result.cover) {
            var picture = parseId3Picture(frame, version === 2);
            if (picture) result.cover = picture;
          }
          break;
      }
      pos = end;
    }
    return result;
  }

  // ---------------------------------------------------------------------------
  // Comentarios Vorbis (FLAC, OGG, Opus)
  // ---------------------------------------------------------------------------

  function parseVorbisComments(bytes, out) {
    var result = out || {};
    if (!bytes || bytes.length < 8) return result;
    var pos = 0;
    var vendorLen = readUint32LE(bytes, pos);
    pos += 4 + vendorLen;
    if (pos + 4 > bytes.length) return result;
    var count = readUint32LE(bytes, pos);
    pos += 4;
    var fields = {};
    for (var i = 0; i < count && pos + 4 <= bytes.length; i++) {
      var len = readUint32LE(bytes, pos);
      pos += 4;
      if (len <= 0 || pos + len > bytes.length) break;
      var line = decodeText(bytes.subarray(pos, pos + len), 'utf-8');
      pos += len;
      var eq = line.indexOf('=');
      if (eq <= 0) continue;
      var key = line.slice(0, eq).trim().toUpperCase();
      var value = line.slice(eq + 1).trim();
      if (!value) continue;
      if (key === 'METADATA_BLOCK_PICTURE') {
        if (!result.cover) {
          var fromBlock = parseFlacPicture(base64ToBytes(value));
          if (fromBlock) result.cover = fromBlock;
        }
        continue;
      }
      if (key === 'COVERART') {
        if (!result.cover) {
          var legacy = base64ToBytes(value);
          if (legacy.length > 0) result.cover = { mime: guessImageMime(legacy), data: legacy };
        }
        continue;
      }
      if (!fields[key]) fields[key] = [];
      fields[key].push(value);
    }
    function joined(key) {
      return fields[key] ? cleanText(fields[key].join(', ')) : '';
    }
    assignIfEmpty(result, 'title', joined('TITLE'));
    assignIfEmpty(result, 'artist', joined('ARTIST'));
    assignIfEmpty(result, 'album', joined('ALBUM'));
    assignIfEmpty(result, 'albumArtist', joined('ALBUMARTIST') || joined('ALBUM ARTIST'));
    assignIfEmpty(result, 'genre', joined('GENRE'));
    assignIfEmpty(result, 'year', joined('DATE') || joined('YEAR'));
    assignIfEmpty(result, 'track', joined('TRACKNUMBER'));
    return result;
  }

  // ---------------------------------------------------------------------------
  // FLAC
  // ---------------------------------------------------------------------------

  function parseFlacPicture(bytes) {
    if (!bytes || bytes.length < 32) return null;
    var pos = 4; // tipo de imagen
    var mimeLen = readUint32BE(bytes, pos);
    pos += 4;
    if (mimeLen > 256 || pos + mimeLen > bytes.length) return null;
    var rawMime = asciiAt(bytes, pos, mimeLen);
    pos += mimeLen;
    if (rawMime === '-->') return null; // imagen enlazada por URL
    if (pos + 4 > bytes.length) return null;
    var descLen = readUint32BE(bytes, pos);
    pos += 4 + descLen;
    if (pos + 20 > bytes.length) return null;
    pos += 16; // ancho, alto, profundidad y colores
    var dataLen = readUint32BE(bytes, pos);
    pos += 4;
    if (dataLen <= 0 || pos + dataLen > bytes.length) return null;
    var data = bytes.subarray(pos, pos + dataLen);
    return { mime: normalizeImageMime(rawMime) || guessImageMime(data), data: data };
  }

  function parseFlacMetadata(bytes) {
    if (!bytes || bytes.length < 4 || asciiAt(bytes, 0, 4) !== 'fLaC') return null;
    var result = {};
    var pos = 4;
    while (pos + 4 <= bytes.length) {
      var header = bytes[pos];
      var isLast = (header & 0x80) !== 0;
      var type = header & 0x7f;
      var length = readUint24BE(bytes, pos + 1);
      var start = pos + 4;
      var end = start + length;
      if (end > bytes.length) break;
      var block = bytes.subarray(start, end);
      if (type === 0 && length >= 18) {
        var sampleRate = (block[10] << 12) | (block[11] << 4) | (block[12] >> 4);
        var totalSamples = (block[13] & 0x0f) * 4294967296 +
          ((block[14] << 24) >>> 0) + (block[15] << 16) + (block[16] << 8) + block[17];
        if (sampleRate > 0 && totalSamples > 0) result.duration = totalSamples / sampleRate;
      } else if (type === 4) {
        parseVorbisComments(block, result);
      } else if (type === 6) {
        if (!result.cover) {
          var picture = parseFlacPicture(block);
          if (picture) result.cover = picture;
        }
      }
      pos = end;
      if (isLast) break;
    }
    return result;
  }

  // ---------------------------------------------------------------------------
  // OGG (Vorbis / Opus)
  // ---------------------------------------------------------------------------

  function indexOfBytes(haystack, needle, from) {
    var start = from || 0;
    var limit = haystack.length - needle.length;
    outer: for (var i = start; i <= limit; i++) {
      for (var j = 0; j < needle.length; j++) {
        if (haystack[i + j] !== needle[j]) continue outer;
      }
      return i;
    }
    return -1;
  }

  function parseOggMetadata(bytes) {
    if (!bytes || bytes.length < 4 || asciiAt(bytes, 0, 4) !== 'OggS') return null;
    var result = {};
    var vorbisMarker = [0x03, 0x76, 0x6f, 0x72, 0x62, 0x69, 0x73]; // "\x03vorbis"
    var index = indexOfBytes(bytes, vorbisMarker);
    if (index !== -1) {
      parseVorbisComments(bytes.subarray(index + vorbisMarker.length), result);
      return result;
    }
    var opusMarker = [0x4f, 0x70, 0x75, 0x73, 0x54, 0x61, 0x67, 0x73]; // "OpusTags"
    index = indexOfBytes(bytes, opusMarker);
    if (index !== -1) parseVorbisComments(bytes.subarray(index + opusMarker.length), result);
    return result;
  }

  // ---------------------------------------------------------------------------
  // MP4 / M4A
  // ---------------------------------------------------------------------------

  function forEachBox(bytes, start, end, callback) {
    var pos = start;
    var stop = Math.min(end, bytes.length);
    while (pos + 8 <= stop) {
      var size = readUint32BE(bytes, pos);
      var type = asciiAt(bytes, pos + 4, 4);
      var header = 8;
      if (size === 1) {
        if (pos + 16 > stop) break;
        size = readUint32BE(bytes, pos + 8) * 4294967296 + readUint32BE(bytes, pos + 12);
        header = 16;
      } else if (size === 0) {
        size = stop - pos;
      }
      if (size < header || pos + size > stop) break;
      if (callback(type, pos + header, pos + size) === false) break;
      pos += size;
    }
  }

  function parseMp4Metadata(bytes) {
    if (!bytes || bytes.length < 8) return null;
    var moovStart = -1;
    var moovEnd = -1;
    forEachBox(bytes, 0, bytes.length, function (type, start, end) {
      if (type === 'moov') {
        moovStart = start;
        moovEnd = end;
        return false;
      }
      return true;
    });
    if (moovStart === -1) return null;

    var result = {};

    function parseIlst(start, end) {
      forEachBox(bytes, start, end, function (type, itemStart, itemEnd) {
        var dataStart = -1;
        var dataEnd = -1;
        forEachBox(bytes, itemStart, itemEnd, function (innerType, innerStart, innerEnd) {
          if (innerType === 'data') {
            dataStart = innerStart;
            dataEnd = innerEnd;
            return false;
          }
          return true;
        });
        if (dataStart === -1 || dataStart + 8 > dataEnd) return;
        var dataType = readUint32BE(bytes, dataStart);
        var value = bytes.subarray(dataStart + 8, dataEnd);
        var text = cleanText(decodeText(value, 'utf-8'));
        switch (type) {
          case '\u00a9nam': assignIfEmpty(result, 'title', text); break;
          case '\u00a9ART': assignIfEmpty(result, 'artist', text); break;
          case '\u00a9alb': assignIfEmpty(result, 'album', text); break;
          case 'aART': assignIfEmpty(result, 'albumArtist', text); break;
          case '\u00a9gen': assignIfEmpty(result, 'genre', text); break;
          case '\u00a9day': assignIfEmpty(result, 'year', text.slice(0, 10)); break;
          case 'trkn':
            if (!result.track && value.length >= 4) {
              var track = readUint16BE(value, 2);
              if (track > 0) result.track = String(track);
            }
            break;
          case 'covr':
            if (!result.cover && value.length > 0) {
              var mime = dataType === 14 ? 'image/png' : dataType === 13 ? 'image/jpeg' : guessImageMime(value);
              result.cover = { mime: mime, data: value };
            }
            break;
        }
      });
    }

    function parseMeta(start, end) {
      // `meta` es un FullBox: 4 bytes de versión/flags antes de sus hijos.
      var childrenStart = start + 4;
      if (start + 8 <= end && asciiAt(bytes, start + 4, 4) === 'hdlr') childrenStart = start;
      forEachBox(bytes, childrenStart, end, function (type, childStart, childEnd) {
        if (type === 'ilst') parseIlst(childStart, childEnd);
      });
    }

    function parseUdta(start, end) {
      forEachBox(bytes, start, end, function (type, childStart, childEnd) {
        if (type === 'meta') parseMeta(childStart, childEnd);
      });
    }

    function parseMvhd(start, end) {
      if (end - start < 20) return;
      var version = bytes[start];
      var timescale;
      var duration;
      if (version === 1) {
        if (end - start < 32) return;
        timescale = readUint32BE(bytes, start + 20);
        duration = readUint32BE(bytes, start + 24) * 4294967296 + readUint32BE(bytes, start + 28);
      } else {
        timescale = readUint32BE(bytes, start + 12);
        duration = readUint32BE(bytes, start + 16);
      }
      if (timescale > 0 && duration > 0) result.duration = duration / timescale;
    }

    forEachBox(bytes, moovStart, moovEnd, function (type, start, end) {
      if (type === 'mvhd') parseMvhd(start, end);
      else if (type === 'udta') parseUdta(start, end);
      else if (type === 'meta') parseMeta(start, end);
      else if (type === 'ilst') parseIlst(start, end);
    });
    return result;
  }

  return {
    AUDIO_EXTENSIONS: AUDIO_EXTENSIONS,
    EQ_FREQUENCIES: EQ_FREQUENCIES,
    EQ_PRESETS: EQ_PRESETS,
    clamp: clamp,
    formatTime: formatTime,
    formatDurationLong: formatDurationLong,
    extensionOf: extensionOf,
    isAudioFile: isAudioFile,
    parseFileName: parseFileName,
    normalizePhoneAddress: normalizePhoneAddress,
    buildPlayOrder: buildPlayOrder,
    asciiAt: asciiAt,
    readUint16BE: readUint16BE,
    readUint24BE: readUint24BE,
    readUint32BE: readUint32BE,
    readUint32LE: readUint32LE,
    readSyncsafe32: readSyncsafe32,
    parseID3v2: parseID3v2,
    parseFlacPicture: parseFlacPicture,
    parseFlacMetadata: parseFlacMetadata,
    parseVorbisComments: parseVorbisComments,
    parseOggMetadata: parseOggMetadata,
    parseMp4Metadata: parseMp4Metadata,
    guessImageMime: guessImageMime
  };
});
