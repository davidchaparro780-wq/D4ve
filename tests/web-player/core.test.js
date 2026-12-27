'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const core = require('../../docs/reproductor-core.js');

function bytesFromAscii(text) {
  const out = new Uint8Array(text.length);
  for (let i = 0; i < text.length; i++) out[i] = text.charCodeAt(i) & 0xff;
  return out;
}

function utf8(text) {
  return new TextEncoder().encode(text);
}

function concatBytes(...chunks) {
  const total = chunks.reduce((sum, chunk) => sum + chunk.length, 0);
  const out = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    out.set(chunk, offset);
    offset += chunk.length;
  }
  return out;
}

function u32be(value) {
  return new Uint8Array([(value >>> 24) & 0xff, (value >>> 16) & 0xff, (value >>> 8) & 0xff, value & 0xff]);
}

function u32le(value) {
  return new Uint8Array([value & 0xff, (value >>> 8) & 0xff, (value >>> 16) & 0xff, (value >>> 24) & 0xff]);
}

function syncsafe(value) {
  return new Uint8Array([(value >> 21) & 0x7f, (value >> 14) & 0x7f, (value >> 7) & 0x7f, value & 0x7f]);
}

function mp4Box(type, payload) {
  return concatBytes(u32be(payload.length + 8), bytesFromAscii(type), payload);
}

const PNG_BYTES = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 1, 2, 3, 4]);
const JPEG_BYTES = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 5, 6, 7, 8]);

function buildId3v23() {
  const textFrame = (id, text) => {
    const payload = concatBytes(new Uint8Array([3]), utf8(text));
    return concatBytes(bytesFromAscii(id), u32be(payload.length), new Uint8Array([0, 0]), payload);
  };
  const picturePayload = concatBytes(
    new Uint8Array([0]),
    bytesFromAscii('image/png\0'),
    new Uint8Array([3]),
    bytesFromAscii('Portada\0'),
    PNG_BYTES
  );
  const apic = concatBytes(bytesFromAscii('APIC'), u32be(picturePayload.length), new Uint8Array([0, 0]), picturePayload);
  const frames = concatBytes(
    textFrame('TIT2', 'Canción de prueba'),
    textFrame('TPE1', 'Artista Ñandú'),
    textFrame('TALB', 'Álbum de prueba'),
    textFrame('TCON', 'Rock'),
    textFrame('TRCK', '3/12'),
    textFrame('TDRC', '2024'),
    apic
  );
  const header = concatBytes(bytesFromAscii('ID3'), new Uint8Array([3, 0, 0]), syncsafe(frames.length));
  return concatBytes(header, frames);
}

function buildFlac() {
  const streamInfo = new Uint8Array(34);
  const sampleRate = 44100;
  const totalSamples = 441000; // 10 s
  streamInfo[10] = (sampleRate >> 12) & 0xff;
  streamInfo[11] = (sampleRate >> 4) & 0xff;
  streamInfo[12] = (sampleRate & 0x0f) << 4;
  streamInfo[13] = Math.floor(totalSamples / 4294967296) & 0x0f;
  streamInfo[14] = Math.floor(totalSamples / 16777216) & 0xff;
  streamInfo[15] = Math.floor(totalSamples / 65536) & 0xff;
  streamInfo[16] = Math.floor(totalSamples / 256) & 0xff;
  streamInfo[17] = totalSamples & 0xff;

  const commentLines = ['TITLE=Nocturno', 'ARTIST=DaVE', 'ALBUM=Luces', 'DATE=2025', 'TRACKNUMBER=7'];
  const vendor = bytesFromAscii('test');
  const comments = [u32le(vendor.length), vendor, u32le(commentLines.length)];
  for (const line of commentLines) {
    const encoded = utf8(line);
    comments.push(u32le(encoded.length), encoded);
  }
  const vorbisComment = concatBytes(...comments);

  const mime = bytesFromAscii('image/jpeg');
  const description = bytesFromAscii('cover');
  const picture = concatBytes(
    u32be(3), u32be(mime.length), mime,
    u32be(description.length), description,
    u32be(10), u32be(10), u32be(24), u32be(0),
    u32be(JPEG_BYTES.length), JPEG_BYTES
  );

  const block = (type, payload, last) => {
    const head = new Uint8Array(4);
    head[0] = (last ? 0x80 : 0) | type;
    head[1] = (payload.length >> 16) & 0xff;
    head[2] = (payload.length >> 8) & 0xff;
    head[3] = payload.length & 0xff;
    return concatBytes(head, payload);
  };
  return concatBytes(
    bytesFromAscii('fLaC'),
    block(0, streamInfo, false),
    block(4, vorbisComment, false),
    block(6, picture, true),
    new Uint8Array(64) // audio simulado
  );
}

function vorbisCommentBlock(lines) {
  const vendor = bytesFromAscii('dave');
  const parts = [u32le(vendor.length), vendor, u32le(lines.length)];
  for (const line of lines) {
    const encoded = utf8(line);
    parts.push(u32le(encoded.length), encoded);
  }
  return concatBytes(...parts);
}

function buildOggVorbis() {
  return concatBytes(
    bytesFromAscii('OggS'),
    new Uint8Array(22),
    new Uint8Array([0x03]),
    bytesFromAscii('vorbis'),
    vorbisCommentBlock(['TITLE=Onda', 'ARTIST=Mar', 'ALBUM=Olas']),
    new Uint8Array(32)
  );
}

function buildOggOpus() {
  const tags = vorbisCommentBlock(['TITLE=Opus Uno', 'ARTIST=Dúo']);
  return concatBytes(bytesFromAscii('OggS'), new Uint8Array(22), bytesFromAscii('OpusHead'), new Uint8Array(11), bytesFromAscii('OpusTags'), tags);
}

function buildMp4() {
  const dataAtom = (type, payload) => mp4Box('data', concatBytes(u32be(type), u32be(0), payload));
  const ilst = mp4Box('ilst', concatBytes(
    mp4Box('\u00a9nam', dataAtom(1, utf8('Amanecer'))),
    mp4Box('\u00a9ART', dataAtom(1, utf8('Sol'))),
    mp4Box('\u00a9alb', dataAtom(1, utf8('Horizonte'))),
    mp4Box('\u00a9day', dataAtom(1, utf8('2023-04-01'))),
    mp4Box('covr', dataAtom(13, JPEG_BYTES)),
    mp4Box('trkn', dataAtom(0, new Uint8Array([0, 0, 0, 4, 0, 9, 0, 0])))
  ));
  const hdlr = mp4Box('hdlr', new Uint8Array(24));
  const meta = mp4Box('meta', concatBytes(new Uint8Array(4), hdlr, ilst));
  const udta = mp4Box('udta', meta);
  const mvhdPayload = new Uint8Array(100);
  mvhdPayload[0] = 0; // versión 0
  new DataView(mvhdPayload.buffer).setUint32(12, 1000);
  new DataView(mvhdPayload.buffer).setUint32(16, 123456);
  const mvhd = mp4Box('mvhd', mvhdPayload);
  const moov = mp4Box('moov', concatBytes(mvhd, udta));
  return concatBytes(mp4Box('ftyp', bytesFromAscii('M4A isom')), moov);
}

test('formatTime handles seconds, minutes and hours', () => {
  assert.equal(core.formatTime(0), '0:00');
  assert.equal(core.formatTime(59.9), '0:59');
  assert.equal(core.formatTime(65), '1:05');
  assert.equal(core.formatTime(3600), '1:00:00');
  assert.equal(core.formatTime(3723), '1:02:03');
  assert.equal(core.formatTime(NaN), '0:00');
  assert.equal(core.formatTime(-4), '0:00');
  assert.equal(core.formatDurationLong(180), '3 min');
  assert.equal(core.formatDurationLong(4500), '1 h 15 min');
});

test('file helpers detect audio extensions and split "Artist - Title"', () => {
  assert.equal(core.isAudioFile('tema.MP3', ''), true);
  assert.equal(core.isAudioFile('portada.png', 'image/png'), false);
  assert.equal(core.isAudioFile('voz.bin', 'audio/ogg'), true);
  assert.equal(core.extensionOf('a.b.FLAC'), 'flac');
  assert.deepEqual(core.parseFileName('Dawid Podsiadło — Phantom Liberty (Official).mp3'), {
    title: 'Phantom Liberty (Official)', artist: 'Dawid Podsiadło'
  });
  assert.deepEqual(core.parseFileName('Mi_canción_favorita.mp3'), { title: 'Mi canción favorita', artist: '' });
  assert.deepEqual(core.parseFileName('01 - Intro.flac'), { title: 'Intro', artist: '' });
  assert.deepEqual(core.parseFileName('Solo un tema.ogg'), { title: 'Solo un tema', artist: '' });
});

test('buildPlayOrder respects natural order and deterministic shuffle', () => {
  assert.deepEqual(core.buildPlayOrder(4, 2, false), [0, 1, 2, 3]);
  const random = () => 0.42;
  const order = core.buildPlayOrder(5, 2, true, random);
  assert.equal(order.length, 5);
  assert.equal(order[0], 2);
  assert.deepEqual([...order].sort(), [0, 1, 2, 3, 4]);
  assert.deepEqual(core.buildPlayOrder(0, 0, true), []);
  // Fisher-Yates con random constante no deja huecos ni duplicados.
  const again = core.buildPlayOrder(6, 5, true, random);
  assert.equal(again[0], 5);
  assert.deepEqual([...again].sort(), [0, 1, 2, 3, 4, 5]);
});

test('parseID3v2 reads titles, artists and embedded APIC picture', () => {
  const tag = buildId3v23();
  // Relleno posterior al tag para comprobar que el límite syncsafe se respeta.
  const withAudio = concatBytes(tag, new Uint8Array(128).fill(0xff));
  const parsed = core.parseID3v2(withAudio);
  assert.equal(parsed.title, 'Canción de prueba');
  assert.equal(parsed.artist, 'Artista Ñandú');
  assert.equal(parsed.album, 'Álbum de prueba');
  assert.equal(parsed.genre, 'Rock');
  assert.equal(parsed.track, '3/12');
  assert.equal(parsed.year, '2024');
  assert.equal(parsed.cover.mime, 'image/png');
  assert.deepEqual([...parsed.cover.data], [...PNG_BYTES]);
  assert.equal(core.parseID3v2(bytesFromAscii('no es id3')), null);
});

test('parseID3v2 understands UTF-16 text frames with BOM', () => {
  const text = 'Ñoño';
  const payload = new Uint8Array(1 + 2 + text.length * 2);
  payload[0] = 1;
  payload[1] = 0xff;
  payload[2] = 0xfe;
  const view = new DataView(payload.buffer);
  for (let i = 0; i < text.length; i++) view.setUint16(3 + i * 2, text.charCodeAt(i), true);
  const frame = concatBytes(bytesFromAscii('TIT2'), u32be(payload.length), new Uint8Array([0, 0]), payload);
  const tag = concatBytes(bytesFromAscii('ID3'), new Uint8Array([3, 0, 0]), syncsafe(frame.length), frame);
  assert.equal(core.parseID3v2(tag).title, 'Ñoño');
});

test('parseFlacMetadata reads streaminfo duration, vorbis comments and picture', () => {
  const parsed = core.parseFlacMetadata(buildFlac());
  assert.equal(parsed.title, 'Nocturno');
  assert.equal(parsed.artist, 'DaVE');
  assert.equal(parsed.album, 'Luces');
  assert.equal(parsed.year, '2025');
  assert.equal(parsed.track, '7');
  assert.equal(parsed.duration, 10);
  assert.equal(parsed.cover.mime, 'image/jpeg');
  assert.deepEqual([...parsed.cover.data], [...JPEG_BYTES]);
  assert.equal(core.parseFlacMetadata(bytesFromAscii('nope')), null);
});

test('parseOggMetadata reads Vorbis and Opus comment headers', () => {
  const vorbis = core.parseOggMetadata(buildOggVorbis());
  assert.equal(vorbis.title, 'Onda');
  assert.equal(vorbis.artist, 'Mar');
  assert.equal(vorbis.album, 'Olas');

  const opus = core.parseOggMetadata(buildOggOpus());
  assert.equal(opus.title, 'Opus Uno');
  assert.equal(opus.artist, 'Dúo');
  assert.equal(core.parseOggMetadata(bytesFromAscii('ID3xxxxx')), null);
});

test('parseMp4Metadata reads moov atoms, duration and cover', () => {
  const parsed = core.parseMp4Metadata(buildMp4());
  assert.equal(parsed.title, 'Amanecer');
  assert.equal(parsed.artist, 'Sol');
  assert.equal(parsed.album, 'Horizonte');
  assert.equal(parsed.year, '2023-04-01');
  assert.equal(parsed.track, '4');
  assert.equal(parsed.duration, 123.456);
  assert.equal(parsed.cover.mime, 'image/jpeg');
  assert.deepEqual([...parsed.cover.data], [...JPEG_BYTES]);
  assert.equal(core.parseMp4Metadata(concatBytes(mp4Box('ftyp', bytesFromAscii('isom')), u32be(16), bytesFromAscii('mdat'), new Uint8Array(8))), null);
});

test('Vorbis comments decode METADATA_BLOCK_PICTURE as base64', () => {
  const commentLines = ['TITLE=Con portada'];
  const mime = bytesFromAscii('image/png');
  const pic = concatBytes(
    u32be(3), u32be(mime.length), mime,
    u32be(0),
    u32be(1), u32be(1), u32be(24), u32be(0),
    u32be(PNG_BYTES.length), PNG_BYTES
  );
  let binary = '';
  for (const byte of pic) binary += String.fromCharCode(byte);
  const base64 = Buffer.from(binary, 'binary').toString('base64');
  commentLines.push('METADATA_BLOCK_PICTURE=' + base64);
  const parsed = core.parseVorbisComments(vorbisCommentBlock(commentLines));
  assert.equal(parsed.title, 'Con portada');
  assert.equal(parsed.cover.mime, 'image/png');
  assert.deepEqual([...parsed.cover.data], [...PNG_BYTES]);
});

test('normalizePhoneAddress accepts IPs, hostnames, ports and full URLs', () => {
  assert.deepEqual(core.normalizePhoneAddress('192.168.0.161'), {
    address: '192.168.0.161:8080',
    url: 'http://192.168.0.161:8080/'
  });
  assert.deepEqual(core.normalizePhoneAddress('  192.168.1.5:9090 '), {
    address: '192.168.1.5:9090',
    url: 'http://192.168.1.5:9090/'
  });
  assert.deepEqual(core.normalizePhoneAddress('http://192.168.43.2:8080/party?x=1'), {
    address: '192.168.43.2:8080',
    url: 'http://192.168.43.2:8080/'
  });
  assert.equal(core.normalizePhoneAddress('mi-celular.local').url, 'http://mi-celular.local:8080/');
  assert.ok(core.normalizePhoneAddress('').error);
  assert.ok(core.normalizePhoneAddress('   ').error);
  assert.ok(core.normalizePhoneAddress('http://').error);
  assert.ok(core.normalizePhoneAddress('192.168.0.1:99999').error);
  assert.ok(core.normalizePhoneAddress('192.168.0.1:0').error);
  assert.ok(core.normalizePhoneAddress('no vale con espacios').error);
  assert.ok(core.normalizePhoneAddress('ftp://192.168.0.2').error);
});

test('normalizePhoneCode exige exactamente 4 dígitos', () => {
  assert.deepEqual(core.normalizePhoneCode('8837'), { code: '8837' });
  assert.deepEqual(core.normalizePhoneCode(' 0042 '), { code: '0042' });
  assert.ok(core.normalizePhoneCode('').error);
  assert.ok(core.normalizePhoneCode('   ').error);
  assert.ok(core.normalizePhoneCode('123').error);
  assert.ok(core.normalizePhoneCode('12345').error);
  assert.ok(core.normalizePhoneCode('12a4').error);
  assert.ok(core.normalizePhoneCode('8837 ').code === '8837');
});

test('matchPhoneSongs empareja por título, artista, álbum y duración con tolerancia', () => {
  const cloud = [
    { title: 'Arcane bell', artist: 'Misterio', album: 'M', duration: 12.4 },
    { title: 'Dark pulse', artist: 'Misterio', album: 'M', duration: 8.0 },
    { title: 'Solo en la nube', artist: 'X', album: 'Y', duration: 100 },
    { title: 'Repetida', artist: 'A', album: 'B', duration: 3.0 },
    { title: 'Repetida', artist: 'A', album: 'B', duration: 3.0 }
  ];
  const songs = [
    { id: 1, title: '  arcane   BELL ', artist: 'misterio', album: 'm', duration: 12400 },
    { id: 2, title: 'Dark pulse', artist: 'Misterio', album: 'M', duration: 8000 },
    { id: 3, title: 'Repetida', artist: 'A', album: 'B', duration: 3050 },
    { id: 4, title: 'Repetida', artist: 'A', album: 'B', duration: 2950 },
    { id: 5, title: 'Repetida', artist: 'A', album: 'B', duration: 3000 },
    { id: 6, title: 'Dark pulse', artist: 'Misterio', album: 'M', duration: 9500 },
    { id: 7, title: 'Otra', artist: 'Z', album: 'Q', duration: 1000 }
  ];
  const result = core.matchPhoneSongs(songs, cloud);
  assert.equal(result.matches.length, 4);
  assert.equal(result.matches.find((item) => item.song.id === 1).cloud.title, 'Arcane bell');
  assert.equal(result.matches.find((item) => item.song.id === 2).cloud.title, 'Dark pulse');
  assert.deepEqual(result.unusedCloud.map((track) => track.title), ['Solo en la nube']);
  assert.deepEqual(result.unmatchedSongs.map((song) => song.id), [5, 6, 7]);
  // No se empareja dos veces la misma entrada de la nube (1 a 1).
  assert.equal(new Set(result.matches.map((item) => item.cloud)).size, result.matches.length);
  // Tolerancia: 50 ms entra; 200 ms no.
  const near = core.matchPhoneSongs([{ id: 1, title: 'A', artist: '', album: '', duration: 3050 }], [{ title: 'A', artist: '', album: '', duration: 3.0 }]);
  assert.equal(near.matches.length, 1);
  const far = core.matchPhoneSongs([{ id: 1, title: 'A', artist: '', album: '', duration: 3200 }], [{ title: 'A', artist: '', album: '', duration: 3.0 }]);
  assert.equal(far.matches.length, 0);
  assert.deepEqual(core.matchPhoneSongs([], cloud), { matches: [], unmatchedSongs: [], unusedCloud: cloud });
});

test('normalizeImageMime and guessImageMime identify common formats', () => {
  assert.equal(core.guessImageMime(PNG_BYTES), 'image/png');
  assert.equal(core.guessImageMime(JPEG_BYTES), 'image/jpeg');
  assert.equal(core.guessImageMime(new Uint8Array([0x47, 0x49, 0x46, 0x38, 0x39, 0x61])), 'image/gif');
  assert.equal(core.guessImageMime(new Uint8Array([0x52, 0x49, 0x46, 0x46, 0, 0, 0, 0, 0x57, 0x45, 0x42, 0x50])), 'image/webp');
  assert.equal(core.guessImageMime(new Uint8Array([1, 2, 3, 4])), 'image/jpeg');
});

test('EQ presets cover the 10 standard bands', () => {
  assert.equal(core.EQ_FREQUENCIES.length, 10);
  for (const preset of core.EQ_PRESETS) {
    assert.equal(preset.gains.length, 10, preset.id);
    for (const gain of preset.gains) assert.ok(gain >= -12 && gain <= 12, preset.id);
  }
  assert.equal(new Set(core.EQ_PRESETS.map((preset) => preset.id)).size, core.EQ_PRESETS.length);
});

test('normalizeEmail e isValidEmail validan direcciones de correo', () => {
  assert.equal(core.normalizeEmail('  David.Chaparro@Example.COM '), 'david.chaparro@example.com');
  assert.equal(core.normalizeEmail(null), '');
  assert.equal(core.isValidEmail('david.chaparro780@gmail.com'), true);
  assert.equal(core.isValidEmail('  usuario@dominio.co '), true);
  assert.equal(core.isValidEmail(''), false);
  assert.equal(core.isValidEmail('sin-arroba.example.com'), false);
  assert.equal(core.isValidEmail('a@b'), false);
  assert.equal(core.isValidEmail('a b@c.co'), false);
  assert.equal(core.isValidEmail('a@b..co'), false);
});

test('authErrorMessage traduce códigos de Firebase y usa un mensaje de respaldo', () => {
  assert.match(core.authErrorMessage('EMAIL_EXISTS'), /Ya existe una cuenta/);
  assert.match(core.authErrorMessage('INVALID_LOGIN_CREDENTIALS'), /Correo o contraseña incorrectos/);
  assert.match(core.authErrorMessage('WEAK_PASSWORD : Password should be at least 6 characters'), /al menos 6 caracteres/);
  assert.match(core.authErrorMessage('USER_DISABLED'), /inhabilitada/);
  assert.match(core.authErrorMessage('TOO_MANY_ATTEMPTS_TRY_LATER'), /Demasiados intentos/);
  assert.match(core.authErrorMessage('NETWORK_ERROR'), /No se pudo conectar/);
  assert.match(core.authErrorMessage('LIBRARY_TOO_LARGE'), /límite de la nube/);
  assert.match(core.authErrorMessage('CODIGO_RARO'), /No se pudo completar/);
  assert.equal(core.authErrorMessage('CODIGO_RARO', 'Respaldo'), 'Respaldo');
});

test('cloudKey normaliza nombre y tamaño para emparejar archivos', () => {
  assert.equal(core.cloudKey('  Canción.MP3 ', 1234), 'canción.mp3|1234');
  assert.equal(core.cloudKey('canción.mp3', 1234), 'canción.mp3|1234');
  assert.equal(core.cloudKey('CANCION.mp3', 1234), 'cancion.mp3|1234');
  assert.equal(core.cloudKey('a\u0301.mp3', 7), '\u00e1.mp3|7');
  assert.equal(core.cloudKey('x.mp3', 'not-a-number'), 'x.mp3|0');
  assert.equal(core.cloudKey('', 5), '|5');
});

test('cloudEntryFromTrack y serializeCloudLibrary generan la lista canónica', () => {
  const entry = core.cloudEntryFromTrack({
    fileName: '  Canción.mp3 ',
    fileSize: 2048,
    fileModified: 1700000000000,
    title: '  Título   de prueba ',
    artist: ' Artista ',
    album: 'Álbum',
    duration: 12.34567,
    addedAt: 99.9
  });
  assert.deepEqual(entry, {
    key: 'canción.mp3|2048',
    name: 'Canción.mp3',
    size: 2048,
    lastModified: 1700000000000,
    title: 'Título de prueba',
    artist: 'Artista',
    album: 'Álbum',
    duration: 12.346,
    addedAt: 99
  });
  const fallback = core.cloudEntryFromTrack({ fileName: 'otra-cosa.mp3', fileSize: 10, addedAt: 1 });
  assert.equal(fallback.title, 'otra-cosa');
  assert.equal(core.cloudEntryFromTrack({ fileName: 'sin-tamano.mp3', fileSize: 0 }), null);
  assert.equal(core.cloudEntryFromTrack(null), null);

  const json = core.serializeCloudLibrary([
    { fileName: 'B.mp3', fileSize: 20, addedAt: 30, title: 'B' },
    { fileName: 'a.mp3', fileSize: 10, addedAt: 10, title: 'A' },
    { fileName: 'A.MP3', fileSize: 10, addedAt: 40, title: 'Duplicada' },
    { fileName: '', fileSize: 5, addedAt: 1 },
    { fileName: 'C.mp3', fileSize: 30, addedAt: 20, title: 'C' }
  ], 1234);
  const parsed = JSON.parse(json);
  assert.equal(parsed.version, core.CLOUD_LIBRARY_VERSION);
  assert.equal(parsed.updatedAt, 1234);
  assert.deepEqual(parsed.tracks.map((t) => t.title), ['A', 'C', 'B']);
  assert.equal(parsed.tracks[0].key, 'a.mp3|10');
  assert.equal(core.serializeCloudLibrary([], 'no-number'), '{"version":1,"updatedAt":0,"tracks":[]}');
});

test('parseCloudLibrary tolera JSON corrupto, entradas inválidas y duplicados', () => {
  const empty = { version: 1, updatedAt: 0, tracks: [] };
  assert.deepEqual(core.parseCloudLibrary(null), empty);
  assert.deepEqual(core.parseCloudLibrary('{roto'), empty);
  assert.deepEqual(core.parseCloudLibrary({ version: 1, updatedAt: 5 }), empty);
  assert.deepEqual(core.parseCloudLibrary('[1,2,3]'), empty);
  assert.deepEqual(core.parseCloudLibrary('null'), empty);

  const roundTrip = core.parseCloudLibrary(JSON.stringify({
    version: 99,
    updatedAt: 777,
    tracks: [
      { name: 'b.mp3', size: 20, lastModified: 2, title: 'B', addedAt: 20 },
      { name: 'A.mp3', size: 10, lastModified: 1, title: 'A', addedAt: 10 },
      { name: 'a.mp3', size: 10, title: 'Duplicada', addedAt: 30 },
      { name: 'invalida.mp3', size: 0, title: 'X' },
      null
    ]
  }));
  assert.equal(roundTrip.version, core.CLOUD_LIBRARY_VERSION);
  assert.equal(roundTrip.updatedAt, 777);
  assert.deepEqual(roundTrip.tracks.map((t) => t.title), ['A', 'B']);
  assert.equal(roundTrip.tracks[0].key, 'a.mp3|10');
  assert.equal(roundTrip.tracks[0].artist, '');
  assert.equal(roundTrip.tracks[1].addedAt, 20);
});

test('planLibraryMerge empareja por clave, prefiere misma fecha y conserva addedAt de la nube', () => {
  const localA = { id: 'local-a', fileName: 'A.MP3', fileSize: 100, fileModified: 111, title: 'A local', addedAt: 10 };
  const localB = { id: 'local-b', fileName: 'b.mp3', fileSize: 200, fileModified: 222, title: 'B local', addedAt: 20 };
  const localC = { id: 'local-c', fileName: 'solo-local.mp3', fileSize: 400, title: 'Local', addedAt: 30 };
  const cloudA = core.cloudEntryFromTrack({ fileName: 'a.mp3', fileSize: 100, fileModified: 111, title: 'A nube', artist: 'Intérprete', addedAt: 5 });
  const cloudD = core.cloudEntryFromTrack({ fileName: 'd.mp3', fileSize: 500, title: 'D nube', addedAt: 7 });
  const plan = core.planLibraryMerge([localA, localB, localC], [cloudA, cloudD]);
  assert.deepEqual(plan.map((item) => item.kind), ['local', 'cloud', 'local', 'local']);
  assert.equal(plan[0].localId, 'local-a');
  assert.equal(plan[0].entry.addedAt, 5);
  assert.equal(plan[0].entry.title, 'A local');
  assert.equal(plan[0].entry.artist, '');
  assert.equal(plan[0].entry.name, 'A.MP3');
  assert.equal(plan[1].entry.key, 'd.mp3|500');
  assert.equal(plan[1].entry.title, 'D nube');
  assert.equal(plan[2].localId, 'local-b');
  assert.equal(plan[2].entry.addedAt, 20);
  assert.equal(plan[3].localId, 'local-c');

  // Con dos locales con el mismo nombre y tamaño, empareja el de igual lastModified.
  const dup1 = { id: 'x', fileName: 'dup.mp3', fileSize: 50, fileModified: 1, title: 'X', addedAt: 100 };
  const dup2 = { id: 'y', fileName: 'dup.mp3', fileSize: 50, fileModified: 2, title: 'Y', addedAt: 200 };
  const cloudDup = core.cloudEntryFromTrack({ fileName: 'dup.mp3', fileSize: 50, fileModified: 2, title: 'Y nube', addedAt: 5 });
  const planDup = core.planLibraryMerge([dup1, dup2], [cloudDup]);
  assert.equal(planDup.length, 2);
  assert.equal(planDup[0].kind, 'local');
  assert.equal(planDup[0].localId, 'y');
  assert.equal(planDup[0].entry.addedAt, 5);
  assert.equal(planDup[1].localId, 'x');
  assert.equal(planDup[1].entry.addedAt, 100);
});

test('utf8ByteLength mide bytes UTF-8 y el límite de nube está definido', () => {
  assert.equal(core.utf8ByteLength('abc'), 3);
  assert.equal(core.utf8ByteLength('canción'), 8);
  assert.equal(core.utf8ByteLength('ñ'), 2);
  assert.equal(core.utf8ByteLength('🎵'), 4);
  assert.equal(core.utf8ByteLength(''), 0);
  assert.equal(core.utf8ByteLength(null), 0);
  assert.equal(core.CLOUD_LIBRARY_MAX_BYTES, 800000);
  assert.equal(core.CLOUD_LIBRARY_VERSION, 1);
});
