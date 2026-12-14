(() => {
  const api = window.electronAPI;
  if (!api?.soulseek) return;
  const el = name => document.getElementById('slsk-' + name);
  const panel = el('panel'), results = el('results'), status = el('status');
  el('open').style.display = 'flex';
  el('open').onclick = () => { panel.showModal(); if (!el('messages').hidden) api.soulseek('read'); };
  el('close').onclick = () => panel.close();
  panel.onclose = () => { el('password').value = ''; };
  panel.addEventListener('keydown', e => e.stopPropagation());
  const tabs = el('tabs').querySelectorAll('button');
  function select(view) {
    if (view === 'messages') api.soulseek('read');
    for (const tab of tabs) {
      el(tab.dataset.view).hidden = tab.dataset.view !== view;
      tab.setAttribute('aria-pressed', String(tab.dataset.view === view));
    }
  }
  for (const tab of tabs) tab.onclick = () => select(tab.dataset.view);

  function label(text) {
    const p = document.createElement('p');
    p.textContent = text;
    return p;
  }
  let online = false;
  function update(state) {
    online = Boolean(state.user);
    const badge = state.unread ? ' (' + state.unread + ')' : '';
    el('open').querySelector('span').textContent = 'Soulseek P2P' + badge;
    el('tabs').querySelector('[data-view=messages]').textContent = 'Chat' + badge;
    if (state.unread && panel.open && !el('messages').hidden) api.soulseek('read');
    if (online) {
      el('user').value = state.user;
      el('password').value = '';
    }
    el('user').disabled = online;
    el('password').hidden = online;
    el('password').required = !online;
    el('test').hidden = online;
    el('disconnect').hidden = !online;
    el('folders').replaceChildren(...state.folders.map(label));
    el('history').replaceChildren(...state.messages.slice().reverse().map(label));
    const queue = el('queue');
    queue.replaceChildren();
    if (!state.jobs.length) queue.append(label('La cola está vacía.'));
    for (const job of state.jobs) {
      const row = document.createElement('div');
      row.className = 'slsk-row';
      row.append(label(job.file.path.split(/[\\/]/).pop() + ' · ' + job.percent + '% · ' + job.state));
      const active = ['Descargando', 'En cola'].includes(job.state);
      for (const action of [active ? 'pause' : 'resume', 'remove']) {
        const btn = document.createElement('button');
        btn.textContent = {pause:'Pausar', resume:'Reanudar', remove:'Quitar'}[action];
        btn.onclick = () => execute(action, job.id);
        row.append(btn);
      }
      queue.append(row);
    }
    if (state.saved) {
      status.textContent = 'Guardado en ' + state.saved;
      api.parseMetadata(state.saved).then(meta => { playlist.push(meta); renderTrackList(); });
    }
  }
  api.onSoulseekProgress(update);
  api.soulseek('state').then(update);
  el('disconnect').onclick = () => execute('disconnect');
  el('share').onclick = () => execute('share');
  el('stop').onclick = () => execute('unshare');
  el('chat').onsubmit = e => {
    e.preventDefault();
    execute('chat', {peer:el('peer').value.trim(), text:el('text').value.trim()});
  };

  function render(files) {
    results.replaceChildren();
    files.forEach((file, index) => {
      const row = document.createElement('div');
      row.className = 'slsk-row';
      const label = document.createElement('div'), info = document.createElement('small');
      label.textContent = file.path.split(/[\\/]/).pop();
      label.title = file.path;
      info.textContent = file.user + ' · ' + (file.size / 1048576).toFixed(2) + ' MiB' +
        (file.bitrate ? ' · ' + file.bitrate + ' kbps' : '');
      const button = document.createElement('button');
      button.textContent = 'Descargar';
      button.onclick = () => execute('download', index);
      label.append(info);
      row.append(label, button);
      results.append(row);
    });
  }

  async function execute(action, value) {
    const credentials = { user:el('user').value, password:el('password').value };
    if (action === 'search') results.replaceChildren();
    if (action === 'search') {
      select('results');
      el('form').querySelector('button[type=submit]').disabled = true;
    }
    status.textContent = action === 'search' ? 'Buscando en Soulseek…' : 'Procesando…';
    try {
      const data = await api.soulseek(action, credentials, value);
      if (action === 'search') {
        render(data);
        status.textContent = data.length ? data.length + ' archivos encontrados' : 'Sin resultados de Soulseek';
      } else {
        if (action === 'chat') el('text').value = '';
        if (action === 'download') select('queue');
        status.textContent = online ? 'En línea · ' + el('user').value : 'Desconectado';
      }
    } catch (e) {
      status.textContent = e.message.replace(/^Error invoking remote method .*?: Error: /, '');
    } finally {
      if (action === 'search') el('form').querySelector('button[type=submit]').disabled = false;
    }
  }
  el('test').onclick = () => execute('test');
  el('form').onsubmit = event => {
    event.preventDefault();
    execute('search', el('query').value);
  };
})();
