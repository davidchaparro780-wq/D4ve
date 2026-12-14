const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs/promises');
const path = require('node:path');
const os = require('node:os');
const {inflateSync} = require('node:zlib');
const {Hub, indexAudio} = require('../soulseek-hub');
const {Soulseek} = require('../soulseek');

async function fixture(t) {
  const folder = await fs.mkdtemp(path.join(os.tmpdir(), 'dave-queue-'));
  t.after(() => fs.rm(folder, {recursive:true, force:true}));
  return folder;
}
const track = name => ({user:'peer', path:'Music\\' + name + '.wav', size:5});

test('queue advances after failure and resumes partial data without overwriting prior downloads', async t => {
  const root = await fixture(t);
  const sequence = [], saved = [];
  const create = () => ({
    user:'pc', async start() {}, close() {},
    async run(_, file, write, offset) {
      sequence.push([file.path, offset]);
      if (file.path.endsWith('a.wav') && !offset) {
        await write(Buffer.from('12'),2);
        throw Error('Interrupción');
      }
      await write(Buffer.from('12345'.slice(offset)),5);
    }
  });
  const make = () => new Hub(root, root, event => { if (event.saved) saved.push(event.saved); }, create);
  let hub = make();
  await hub.connect({});
  await fs.writeFile(path.join(root,'b.wav'), 'old');
  hub.enqueue(track('a'));
  hub.enqueue(track('b'));
  assert.throws(() => hub.enqueue(track('b')), /ya está/);
  while (hub.active) await hub.task;
  assert.equal(hub.jobs.length,1);
  assert.equal(await fs.readFile(path.join(root,'b.wav'),'utf8'),'old');
  assert.equal(await fs.readFile(saved[0],'utf8'),'12345');
  hub.disconnect();
  hub = make();
  assert.equal(hub.jobs[0].percent,40);
  await hub.connect({});
  await hub.control('resume',hub.jobs[0].id);
  await hub.task;
  assert.deepEqual(sequence,[['Music\\a.wav',0],['Music\\b.wav',0],['Music\\a.wav',2]]);
  assert.equal(await fs.readFile(saved[1],'utf8'),'12345');
  assert.equal(make().jobs.length,0);
});

test('share list includes only indexed audio under virtual names and can be revoked', async t => {
  const root = await fixture(t);
  await fs.mkdir(path.join(root,'Album'));
  await fs.writeFile(path.join(root,'Album','prueba.mp3'),'sound');
  await fs.writeFile(path.join(root,'texto.txt'),'private');
  await fs.writeFile(path.join(root,'.hidden.mp3'),'hidden');
  if (process.platform !== 'win32') await fs.symlink(path.join(root,'texto.txt'),path.join(root,'link.wav'));
  const indexed = await indexAudio(root,'Audio 1');
  assert.deepEqual([...indexed.keys()],['Audio 1\\Album\\prueba.mp3']);
  const client = new Soulseek({user:'test',password:'local'});
  client.server = {socket:{write() {}}};
  client.share(indexed);
  const list = inflateSync(client.listing());
  assert.equal(list.readUInt32LE(),1);
  assert.ok(list.includes('prueba.mp3'));
  assert.ok(!list.includes(root));
  client.share(new Map());
  assert.equal(inflateSync(client.listing()).readUInt32LE(),0);
});
