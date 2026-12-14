// Soulseek TCP client for the Electron main process.
const net = require('node:net');
const crypto = require('node:crypto');
const { once } = require('node:events');
const { inflateSync, deflateSync } = require('node:zlib');
const fs = require('node:fs/promises');
const path = require('node:path');

const u32 = n => { const b = Buffer.alloc(4); b.writeUInt32LE(n); return b; };
const string = s => Buffer.concat([u32(Buffer.byteLength(s)), Buffer.from(s)]);
const u64 = n => { const b = Buffer.alloc(8); b.writeBigUInt64LE(BigInt(n)); return b; };
const entry = (name, size) => Buffer.concat([Buffer.from([1]), string(name), u64(size), string(''), u32(0)]);
const nonce = () => crypto.randomInt(1, 0x7fffffff);
function send(socket, code, parts, init = false) {
  const data = Buffer.concat([init ? Buffer.from([code]) : u32(code), ...parts]);
  socket.write(Buffer.concat([u32(data.length), data]));
}

class Cursor {
  constructor(data) { this.data = data; this.pos = 0; }
  byte() { return this.data.readUInt8(this.pos++); }
  int() { const n = this.data.readUInt32LE(this.pos); this.pos += 4; return n; }
  size() { const n = this.data.readBigUInt64LE(this.pos); this.pos += 8; return Number(n); }
  text() {
    const n = this.int();
    if (n > 65536 || this.pos + n > this.data.length) throw Error('Cadena inválida');
    this.pos += n;
    return this.data.toString('utf8', this.pos - n, this.pos);
  }
}

// Retain bytes beyond the current frame, including raw data after PeerInit.
class Reader {
  constructor(socket) {
    this.socket = socket;
    this.chunks = socket[Symbol.asyncIterator]();
    this.rest = Buffer.alloc(0);
  }
  async take(n) {
    const result = Buffer.alloc(n);
    let offset = 0;
    while (offset < n) {
      if (!this.rest.length) {
        const chunk = await this.chunks.next();
        if (chunk.done) throw Error('Conexión cerrada antes de completar la transferencia');
        this.rest = chunk.value;
      }
      const used = this.rest.copy(result, offset, 0, n - offset);
      offset += used;
      this.rest = this.rest.subarray(used);
    }
    return result;
  }
  async frame(init = false) {
    const size = (await this.take(4)).readUInt32LE();
    if (size < (init ? 1 : 4) || size > (init ? 65536 : 4194304)) throw Error('Mensaje inválido');
    const data = new Cursor(await this.take(size));
    return [init ? data.byte() : data.int(), data];
  }
}

class Soulseek {
  constructor({user, password}, endpoint = {host:'server.slsknet.org', port:2242}) {
    if (!user?.trim() || !password) throw Error('Ingresa usuario y contraseña de Soulseek');
    this.user = user.trim();
    this.password = password;
    this.endpoint = endpoint;
    this.sockets = new Set();
    this.shares = new Map();
    this.pending = new Map();
    this.indirect = new Map();
    this.uploads = new Set();
    this.results = new Map();
    this.token = nonce();
    this.reverse = nonce();
  }
  track(socket) {
    if (this.closed || this.sockets.size >= 24) {
      socket.destroy();
      throw Error('Límite de conexiones');
    }
    this.sockets.add(socket);
    socket.on('close', () => this.sockets.delete(socket));
    socket.on('error', () => socket.destroy());
    socket.setTimeout(8000, () => socket.destroy(Error('Tiempo de conexión agotado')));
    return new Reader(socket);
  }
  async connect(address) {
    const stream = this.track(net.connect(address));
    await once(stream.socket, 'connect');
    return stream;
  }
  close() {
    if (this.closed) return;
    this.closed = true;
    this.cancel();
    this.searchFail?.(Error('Desconectado'));
    this.listener?.close();
    for (const socket of this.sockets) socket.destroy();
    this.shares.clear();
    this.onClose?.();
  }
  cancel() {
    const job = this.job;
    if (!job) return;
    job.control?.destroy();
    job.stream?.destroy();
    job.reject(Error('Pausa'));
  }
  async start() {
    await this.login();
    this.route().catch(error => {
      this.job?.reject(error);
      this.searchFail?.(error);
      this.close();
    });
  }
  chat(user, message) {
    if (!user.trim() || !message.trim() || message.length > 2000) throw Error('Mensaje no válido');
    send(this.server.socket, 22, [string(user.trim()), string(message.trim())]);
  }
  share(files) {
    this.shares = files;
    if (!files.size) for (const socket of this.uploads) socket.destroy();
    const dirs = new Set([...files.keys()].map(k => path.win32.dirname(k)));
    send(this.server.socket, 35, [u32(dirs.size), u32(files.size)]);
    send(this.server.socket, 71, [Buffer.from([files.size ? 1 : 0])]);
  }
  listing() {
    const folders = new Map();
    for (const [name, info] of this.shares) {
      const dir = path.win32.dirname(name);
      if (!folders.has(dir)) folders.set(dir, []);
      folders.get(dir).push(entry(path.win32.basename(name), info.size));
    }
    const chunks = [u32(folders.size)];
    for (const [dir, files] of folders) chunks.push(string(dir), u32(files.length), ...files);
    return deflateSync(Buffer.concat([...chunks, u32(0), u32(0)]));
  }
  request(user, type, work) {
    for (const table of [this.pending, this.indirect]) {
      for (const [key, req] of table) if (req.expires < Date.now()) table.delete(key);
    }
    if (this.pending.has(user)) {
      if (type === 'F') this.pending.set(user, {user, type, work, expires: Date.now() + 20000});
      return;
    }
    if (this.pending.size + this.indirect.size >= 128) return;
    this.pending.set(user, {user, type, work, expires: Date.now() + 20000});
    send(this.server.socket, 3, [string(user)]);
  }
  respond(data) {
    if (!this.shares.size) return;
    const user = data.text(), token = data.int(), terms = data.text().toLowerCase().split(/\s+/);
    if (user === this.user || !terms.some(t => t.length >= 2 && !t.startsWith('-'))) return;
    const snapshot = this.shares, hits = [];
    for (const [name, info] of snapshot) {
      const key = name.toLowerCase();
      if (terms.every(t => t.startsWith('-') ? !key.includes(t.slice(1)) : key.includes(t.replace(/^\*/, '')))) {
        hits.push(entry(name, info.size));
        if (hits.length === 50) break;
      }
    }
    if (!hits.length) return;
    this.request(user, 'P', r => {
      if (snapshot !== this.shares) return r.socket.destroy();
      const payload = Buffer.concat([string(this.user), u32(token), u32(hits.length), ...hits,
        Buffer.from([1]), u32(0), u32(0), u32(0), u32(0)]);
      send(r.socket, 9, [deflateSync(payload)]);
      r.socket.end();
    });
  }
  async serve(r, user, name) {
    const file = this.shares.get(name);
    if (!file) return send(r.socket, 50, [string(name), string('File not shared.')]);
    const ticket = nonce();
    send(r.socket, 40, [u32(1), u32(ticket), string(name), u64(file.size)]);
    let [code, response] = await r.frame();
    while (code === 51) {
      if (response.text() === name) send(r.socket, 44, [string(name), u32(1)]);
      [code, response] = await r.frame();
    }
    if (code !== 41 || response.int() !== ticket || !response.byte()) return;
    this.request(user, 'F', async stream => {
      this.uploads.add(stream.socket);
      try {
        if (this.shares.get(name) !== file) return stream.socket.destroy();
        stream.socket.write(u32(ticket));
        const offset = Number((await stream.take(8)).readBigUInt64LE());
        if (offset > file.size || await fs.realpath(file.location) !== file.location) throw Error('Ruta inválida');
        const source = await fs.open(file.location, 'r');
        try {
          const stat = await source.stat();
          if (stat.size !== file.size || stat.ino !== file.ino || stat.mtimeMs !== file.mtimeMs) throw Error('Archivo modificado');
          const { pipeline } = require('node:stream/promises');
          await pipeline(source.createReadStream({start:offset, end:file.size - 1}), stream.socket);
        } finally { await source.close(); }
      } finally { this.uploads.delete(stream.socket); }
    });
  }
  async login() {
    const server = this.server = await this.connect(this.endpoint);
    const md5 = crypto.createHash('md5').update(this.user + this.password).digest('hex');
    send(server.socket, 1, [string(this.user), string(this.password), u32(177), string(md5), u32(1)]);
    const [code, data] = await server.frame();
    if (code !== 1) throw Error('Respuesta de acceso inválida');
    if (!data.byte()) throw Error('Acceso rechazado: ' + data.text());
    server.socket.setTimeout(0);
    this.listener = net.createServer(socket => {
      this.incoming(socket).catch(() => socket.destroy());
    });
    this.listener.listen(0, '0.0.0.0');
    await once(this.listener, 'listening');
    this.listener.on('error', () => this.close());
    send(server.socket, 2, [u32(this.listener.address().port)]);
  }
  async run(query, target, write, offset = 0) {
    const standalone = !this.server;
    try {
      if (standalone) await this.start();
      if (this.closed) throw Error('Sesión cerrada');
      if (!target && !query) return;
      if (!target) {
        if (this.searchFail) throw Error('Ya hay una búsqueda en curso');
        this.results.clear();
        this.token = nonce();
        let timer;
        try {
          return await new Promise((resolve, reject) => {
            this.searchFail = reject;
            timer = setTimeout(() => resolve([...this.results.values()]), 8500);
            send(this.server.socket, 26, [u32(this.token), string(query)]);
          });
        } finally { clearTimeout(timer); this.searchFail = null; }
      }
      if (this.job) throw Error('Otra descarga en curso');
      const job = this.job = {target, write, offset, reverse:nonce()};
      try {
        await new Promise((resolve, reject) => {
          Object.assign(job, {resolve, reject});
          job.timer = setTimeout(() => reject(Error('El usuario no inició la transferencia')), 120000);
          send(this.server.socket, 3, [string(target.user)]);
        });
      } finally {
        clearTimeout(job.timer);
        this.job = null;
        job.control?.destroy();
        job.stream?.destroy();
        await job.writing;
      }
    } finally { if (standalone) this.close(); }
  }
  async route() {
    while (!this.closed) {
      const [code, data] = await this.server.frame();
      if (code === 41) throw Error('Cuenta conectada desde otro dispositivo');
      if (code === 22) {
        const id = data.int();
        data.int();
        this.onChat?.(data.text(), data.text());
        send(this.server.socket, 23, [u32(id)]);
      }
      if (code === 26 || (code === 93 && data.byte() === 3 && data.int() === 49)) this.respond(data);
      if (code !== 18 && code !== 3) continue;
      const user = data.text();
      const req = code === 3 && this.pending.get(user);
      if (req) this.pending.delete(user);
      const job = this.job;
      if (code === 3 && !req && job?.target.user !== user) continue;
      const type = code === 3 ? (req?.type || 'P') : data.text();
      if (type !== 'P' && type !== 'F') continue;
      const host = u32(data.int()).reverse().join('.');
      const port = data.int();
      const token = code === 18 ? data.int() : null;
      this.outgoing({host, port}, user, type, token, req, job).catch(() => {
        if (code === 3 && !this.closed) {
          const id = req ? nonce() : job.reverse;
          if (req) this.indirect.set(id, req);
          send(this.server.socket, 18, [u32(id), string(user), string(type)]);
        }
      });
    }
  }
  async outgoing(address, user, type, token, req, job) {
    if (!address.port || address.host === '0.0.0.0') throw Error('Usuario no disponible');
    const r = await this.connect(address);
    if (token === null) {
      send(r.socket, 1, [string(this.user), string(type), u32(0)], true);
      if (req) {
        Promise.resolve(req.work(r)).catch(() => r.socket.destroy());
        return;
      }
      if (job !== this.job) return r.socket.destroy();
      job.control = r.socket;
      send(r.socket, 43, [string(job.target.path)]);
    } else send(r.socket, 0, [u32(token)], true);
    this.peer(r, user, type).catch(() => r.socket.destroy());
  }
  async incoming(socket) {
    const r = this.track(socket);
    const [code, data] = await r.frame(true);
    if (code === 0) {
      const id = data.int(), req = this.indirect.get(id);
      this.indirect.delete(id);
      if (req && req.expires >= Date.now()) return req.work(r);
      if (id !== this.job?.reverse) return socket.destroy();
      this.job.control = socket;
      send(socket, 43, [string(this.job.target.path)]);
      return this.peer(r, this.job.target.user, 'P');
    }
    if (code !== 1) return socket.destroy();
    return this.peer(r, data.text(), data.text());
  }
  async peer(r, user, type) {
    if (type === 'F') {
      const job = this.job;
      if (!job || job.target.user !== user || (await r.take(4)).readUInt32LE() !== job.ticket ||
          job !== this.job || job.stream) return r.socket.destroy();
      job.stream = r.socket;
      clearTimeout(job.timer);
      r.socket.setTimeout(30000);
      try {
        r.socket.write(u64(job.offset));
        let done = job.offset;
        while (done < job.target.size) {
          const chunk = await r.take(Math.min(65536, job.target.size - done));
          if (this.job !== job) return;
          done += chunk.length;
          job.writing = job.write(chunk, done);
          await job.writing;
        }
        job.resolve();
      } catch (e) { job.reject(e); }
      return;
    }
    if (type !== 'P') return r.socket.destroy();
    if (this.job?.target.user === user) r.socket.setTimeout(120000);
    while (!this.closed) {
      const [code, data] = await r.frame();
      if (code === 4) send(r.socket, 5, [this.listing()]);
      if (code === 43) await this.serve(r, user, data.text());
      if (code === 9) {
        this.parse(user, data.data.subarray(data.pos));
        return r.socket.destroy();
      }
      const job = this.job;
      if (!job || job.target.user !== user) continue;
      if (code === 40) {
        const direction = data.int(), ticket = data.int();
        if (direction !== 1 || data.text() !== job.target.path || job.ticket !== undefined) continue;
        if (data.size() !== job.target.size) return job.reject(Error('El tamaño publicado cambió'));
        job.ticket = ticket;
        send(r.socket, 41, [u32(ticket), Buffer.from([1])]);
      }
      if ([46, 50].includes(code) && data.text() === job.target.path) {
        return job.reject(Error('El usuario rechazó la transferencia'));
      }
    }
  }
  parse(user, compressed) {
    const data = new Cursor(inflateSync(compressed, {maxOutputLength: 8388608}));
    if (data.text() !== user || data.int() !== this.token) return;
    const count = Math.min(1000, data.int());
    for (let i = 0; i < count && this.results.size < 100; i++) {
      data.byte();
      const name = data.text(), size = data.size();
      data.text();
      const attrs = data.int();
      if (attrs > 64) return;
      let bitrate = 0, duration = 0;
      for (let j = 0; j < attrs; j++) {
        const key = data.int(), value = data.int();
        if (key === 0) bitrate = value;
        if (key === 1) duration = value;
      }
      if (Number.isSafeInteger(size) && size > 0 && /\.(flac|mp3|m4a|ogg|opus|wav|aac|alac)$/i.test(name)) {
        this.results.set(JSON.stringify([user, name]), {user, path:name, size, bitrate, duration});
      }
    }
  }
}

// Keep incomplete files out of the music library. A hard link publishes without overwriting.
async function saveTrack(client, file, folder, progress, partial, paused = () => false) {
  await fs.mkdir(folder, {recursive:true});
  const name = path.win32.basename(file.path).replace(/[<>:"/\\|?*\x00-\x1f]/g, '_');
  const {name:base, ext} = path.parse(name);
  const tmp = partial || path.join(folder, crypto.randomUUID() + '.part');
  const out = await fs.open(tmp, partial ? 'a' : 'wx');
  let published = false;
  try {
    try {
      const offset = (await out.stat()).size;
      if (paused()) throw Error('Pausa');
      if (offset > file.size) throw Error('Parcial incompatible. Quita el archivo de la cola.');
      if (offset < file.size) await client.run(null, file, async (chunk, done) => {
        await out.writeFile(chunk);
        progress(Math.floor(100 * done / file.size));
      }, offset);
      if ((await out.stat()).size !== file.size) throw Error('Archivo incompleto');
    } finally { await out.close(); }
    for (let i = 0; i < 1000; i++) {
      const dest = path.join(folder, (base.slice(0, 120) || 'Audio') + (i ? ' (' + i + ')' : '') + ext);
      try {
        await fs.link(tmp, dest);
        published = true;
        return dest;
      } catch (e) { if (e.code !== 'EEXIST') throw e; }
    }
    throw Error('Demasiados archivos con el mismo nombre');
  } finally { if (!partial || published) await fs.unlink(tmp); }
}

module.exports = { Soulseek, saveTrack };
