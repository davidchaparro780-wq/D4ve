const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('electronAPI', {
  soulseek: (action, credentials, value) => ipcRenderer.invoke("soulseek", action, credentials, value),
  onSoulseekProgress: (callback) => ipcRenderer.on("soulseek-progress", (_, percent) => callback(percent)),
  minimize: () => ipcRenderer.send('window-minimize'),
  maximize: () => ipcRenderer.send('window-maximize'),
  close: () => ipcRenderer.send('window-close'),
  openFolderDialog: () => ipcRenderer.invoke('dialog:open-folder'),
  openFilesDialog: () => ipcRenderer.invoke('dialog:open-files'),
  scanFolder: (folderPath) => ipcRenderer.invoke('fs:scan-folder', folderPath),
  parseMetadata: (filePath) => ipcRenderer.invoke('fs:parse-metadata', filePath)
});
