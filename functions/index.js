const { onDocumentWritten } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");

initializeApp();

/**
 * Sincroniza el bloqueo de Firestore `users/{uid}.disabled` con Firebase Authentication
 * (`disabled: true`) para que una cuenta inhabilitada tampoco pueda iniciar sesión.
 *
 * Requiere plan Blaze y desplegar con:
 *   cd functions && npm install
 *   firebase deploy --only functions
 */
exports.syncDisabledToAuth = onDocumentWritten("users/{uid}", async (event) => {
  const before = event.data?.before?.data();
  const after = event.data?.after?.data();
  if (!after) return;
  // El Creador Oficial nunca se bloquea.
  if (after.isCreator === true) return;

  const uid = event.params.uid;
  const shouldDisable = after.disabled === true;
  const wasDisabled = before?.disabled === true;
  // Alta normal (disabled=false) o cambio sin efecto en `disabled`: nada que hacer.
  if (before && shouldDisable === wasDisabled) return;
  if (!before && !shouldDisable) return;

  try {
    await getAuth().updateUser(uid, { disabled: shouldDisable });
  } catch (error) {
    // Si el usuario aún no existe en Auth (por ejemplo, un doc huérfano), no rompas el flujo.
    if (error?.code === "auth/user-not-found") {
      console.warn(`users/${uid} sin usuario en Firebase Auth; se omite la sincronización`);
      return;
    }
    throw error;
  }
});
