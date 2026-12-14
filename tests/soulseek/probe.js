const {Soulseek, saveTrack} = require('../../desktop/soulseek');
const assert = require('node:assert/strict');
const fs = require('node:fs/promises');
const path = require('node:path');
const folder = process.argv[3];
const client = () => new Soulseek({user:'listener', password:'test'},
  {host:'127.0.0.1', port:Number(process.argv[2])});

(async () => {
  const hits = await client().run('dave test');
  assert.equal(hits.length, 1);
  if (!process.argv[4]) assert.equal(hits[0].duration, 2);
  for (let i = 0; i < (process.argv[4] ? 1 : 2); i++) {
    let progress = 0;
    const saved = await saveTrack(client(), hits[0], folder, n => { progress = n; });
    assert.equal(progress, 100);
    await fs.copyFile(saved, path.join(folder, i + '.wav'));
  }
  if (process.argv[4]) return;
  await assert.rejects(saveTrack(client(), hits[0], folder, () => {}), /cerrada/);
  assert.equal((await fs.readdir(folder)).length, 4);
})().catch(e => { console.error(e); process.exitCode = 1; });
