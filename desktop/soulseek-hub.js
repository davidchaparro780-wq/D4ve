const fs = require('node:fs');
const path = require('node:path');
const { randomUUID } = require('node:crypto');
const { Soulseek, saveTrack } = require('./soulseek');

async function indexAudio(root, alias) {
  const files = new Map();
  async function scan(dir, prefix, depth) {
    if (depth > 30) throw Error('Demasiados niveles de carpetas');
    for (const item of await fs.promises.readdir(dir, {withFileTypes:true})) {
      if (item.isSymbolicLink() || item.name.startsWith('.') || item.name.includes('\\')) continue;
      const location = path.join(dir, item.name);
      const name = prefix + '\\' + item.name;
      if (item.isDirectory()) await scan(location, name, depth + 1);
      if (!item.isFile() || !/\.(flac|mp3|m4a|ogg|opus|aac|wav|alac)$/i.test(name)) continue;
      const {size, ino, mtimeMs} = await fs.promises.stat(location);
      if (size > 0) files.set(name, {location, size, ino, mtimeMs});
    }
  }
  if (path.basename(root).startsWith('.')) throw Error('Selecciona una carpeta de música visible');
  await scan(await fs.promises.realpath(root), alias, 0);
  if (!files.size) throw Error('No se encontró audio para compartir');
  return files;
}

class Hub {
  constructor(profile, music, emit, create = auth => new Soulseek(auth)) {
    this.emit = emit;
    this.create = create;
    this.music = music;
    this.db = path.join(profile, 'soulseek-queue.json');
    this.jobs = [];
    this.folders = [];
    this.messages = [];
    this.unread = 0;
    this.hits = [];
    this.epoch = 0;
    if (fs.existsSync(this.db)) {
      for (const {id, file} of JSON.parse(fs.readFileSync(this.db, 'utf8'))) {
        if (!/^[a-f0-9-]{36}$/.test(id)) continue;
        const bytes = fs.statSync(this.partial(id), {throwIfNoEntry:false})?.size || 0;
        this.jobs.push({id, file, state:'Pausa', percent:Math.floor(100 * bytes / file.size)});
      }
    }
  }
  partial(id) { return path.join(this.music, '.dave-parts', id + '.part'); }
  persist() {
    fs.writeFileSync(this.db + '.tmp', JSON.stringify(this.jobs.map(({id,file}) => ({id,file}))));
    fs.renameSync(this.db + '.tmp', this.db);
  }
  state() {
    return {
      user:this.client?.user, jobs:this.jobs, messages:this.messages, unread:this.unread,
      folders:this.folders.map(({name, files}) => name + ' · ' + files.size + ' archivos')
    };
  }
  notify(extra = {}) { this.emit({...this.state(), ...extra}); }
  log(line) {
    this.messages.push(line);
    this.messages = this.messages.slice(-150);
    this.notify();
  }
  async connect(credentials) {
    if (this.client) return this.client;
    if (this.connecting) return this.connecting;
    const epoch = this.epoch;
    const client = this.create(credentials);
    if (this.account !== client.user) { this.messages = []; this.unread = 0; }
    this.account = client.user;
    client.onChat = (user, msg) => { this.unread++; this.log(user + ' → tú · ' + msg); };
    client.onClose = () => {
      if (this.client === client) this.disconnect();
    };
    this.connecting = client.start().then(() => {
      if (this.epoch !== epoch || client.closed) throw Error('Sesión cerrada');
      this.client = client;
      this.notify();
      return client;
    }).catch(e => { client.close(); throw e; }).finally(() => { this.connecting = null; });
    return this.connecting;
  }
  disconnect() {
    const client = this.client;
    this.client = null;
    this.epoch++;
    this.folders = [];
    for (const job of this.jobs) if (job.state === 'En cola' || job === this.active) job.state = 'Pausa';
    client?.close();
    this.notify();
  }
  async share(root) {
    const epoch = this.epoch;
    const alias = 'Audio ' + (this.folders.length + 1);
    const files = await indexAudio(root, alias);
    if (this.epoch !== epoch || !this.client) return;
    this.folders.push({name:alias + ' · ' + path.basename(root), files});
    this.client.share(new Map(this.folders.flatMap(f => [...f.files])));
    this.notify();
  }
  unshare() {
    this.epoch++;
    this.folders = [];
    this.client?.share(new Map());
    this.notify();
  }
  async control(action, id) {
    const job = this.jobs.find(j => j.id === id);
    if (!job) throw Error('Archivo no encontrado en la cola');
    if (action === 'resume') {
      if (this.active === job) return;
      job.state = 'En cola';
    } else {
      job.state = 'Pausa';
      if (this.active === job) {
        this.client?.cancel();
        await this.task;
      }
      if (action === 'remove') {
        fs.rmSync(this.partial(id), {force:true});
        this.jobs = this.jobs.filter(j => j !== job);
        this.persist();
      }
    }
    this.notify();
    this.pump();
  }
  enqueue(file) {
    if (!file) throw Error('Repite la búsqueda');
    if (this.jobs.some(j => j.file.user === file.user && j.file.path === file.path && j.file.size === file.size)) {
      throw Error('El archivo ya está en la cola');
    }
    this.jobs.push({file, state:'En cola', percent:0, id:randomUUID()});
    this.persist();
    this.notify();
    this.pump();
  }
  pump() {
    if (this.active || !this.client) return;
    const job = this.jobs.find(j => j.state === 'En cola');
    if (!job) return;
    this.active = job;
    job.state = 'Descargando';
    this.notify();
    const client = this.client;
    const tmp = this.partial(job.id);
    this.task = (async () => {
      try {
        await fs.promises.mkdir(path.dirname(tmp), {recursive:true});
        if (job.state === 'Pausa') return;
        const saved = await saveTrack(client, job.file, this.music, percent => {
          if (percent === job.percent) return;
          job.percent = percent;
          this.notify();
        }, tmp, () => job.state === 'Pausa');
        this.jobs = this.jobs.filter(j => j !== job);
        this.persist();
        this.notify({saved});
      } catch (e) {
        if (job.state !== 'Pausa') job.state = e.message;
      } finally {
        this.active = null;
        this.notify();
        this.pump();
      }
    })();
  }
}

module.exports = {Hub, indexAudio};
