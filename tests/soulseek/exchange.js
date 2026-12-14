const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {Hub} = require('../../desktop/soulseek-hub');
const {Soulseek} = require('../../desktop/soulseek');
const folder = process.argv[3];
const auth = {user:'pc',password:'test'};
const delay = ms => new Promise(resolve => setTimeout(resolve,ms));
async function until(ok) {
  for (let i = 0; i < 200; i++) { if (ok()) return; await delay(50); }
  throw Error('test timed out');
}
let hub, saved, stopping;
function create() {
  return new Hub(folder, path.join(folder,'downloads'), state => {
    if (state.saved) saved = state.saved;
    const job = state.jobs[0];
    if (job && job.percent > 0 && job.percent < 100 && !stopping && job.state === 'Descargando') {
      stopping = true;
      hub.control('pause', job.id);
    }
  }, creds => new Soulseek(creds, {host:'127.0.0.1', port:+process.argv[2]}));
}
(async () => {
  hub = create();
  const client = await hub.connect(auth);
  await hub.share(path.join(folder,'music'));
  assert.equal(client.shares.size, 1);
  client.chat('android','hola móvil');
  await until(() => hub.messages.some(line => line.includes('hola PC')));
  const results = await client.run('android');
  assert.equal(results.length,1);
  hub.enqueue(results[0]);
  await until(() => stopping && !hub.active);
  const id = hub.jobs[0].id;
  assert.equal(fs.statSync(hub.partial(id)).size,65536);
  hub.disconnect();
  hub = create();
  assert.equal(hub.jobs[0].state,'Pausa');
  assert.equal(hub.folders.length,0);
  await hub.connect(auth);
  await hub.control('resume',id);
  await until(() => saved);
  assert.equal(hub.jobs.length,0);
  fs.copyFileSync(saved,path.join(folder,'received-on-pc.wav'));
  fs.writeFileSync(path.join(folder,'pc-ready'),'');
  await until(() => fs.existsSync(path.join(folder,'android-ready')));
})().catch(e => {console.error(e); process.exitCode=1;}).finally(() => hub.disconnect());
