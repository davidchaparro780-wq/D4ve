const { onDocumentWritten } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getAuth } = require("firebase-admin/auth");
const { getFirestore, FieldValue } = require("firebase-admin/firestore");

initializeApp();

const LOCK_COLLECTION = "account_locks";

async function writeLock(uid, data) {
  await getFirestore().collection(LOCK_COLLECTION).doc(uid).set(
    {
      disabled: true,
      disabledBy: data.disabledBy || "system",
      disabledReason: data.disabledReason || "Cuenta inhabilitada",
      disabledAt: data.disabledAt || FieldValue.serverTimestamp(),
    },
    { merge: true }
  );
}

async function deleteLock(uid) {
  await getFirestore().collection(LOCK_COLLECTION).doc(uid).delete();
}

async function setAuthDisabled(uid, disabled) {
  try {
    await getAuth().updateUser(uid, { disabled });
  } catch (error) {
    // Si el usuario aún no existe en Auth (por ejemplo, un doc huérfano), no rompas el flujo.
    if (error?.code === "auth/user-not-found") {
      console.warn(`users/${uid} sin usuario en Firebase Auth; se omite la sincronización`);
      return;
    }
    throw error;
  }
}

/**
 * Sincroniza el bloqueo de Firestore `users/{uid}.disabled` con Firebase Authentication
 * (`disabled: true`) y con el registro inmutable `account_locks/{uid}`. El registro de
 * bloqueo impide que un usuario inhabilitado borre y recree su perfil para saltarse el
 * bloqueo incluso si las reglas de Firestore fallaran o la cuenta se borrara.
 *
 * Requiere plan Blaze y desplegar con:
 *   cd functions && npm install
 *   firebase deploy --only functions
 */
exports.syncDisabledToAuth = onDocumentWritten("users/{uid}", async (event) => {
  const before = event.data?.before?.data();
  const after = event.data?.after?.data();
  const uid = event.params.uid;

  if (!after) {
    // Si el perfil inhabilitado se elimina, conserva el bloqueo persistente y Auth deshabilitado.
    if (before && before.isCreator !== true && before.disabled === true) {
      try {
        await writeLock(uid, before);
        await setAuthDisabled(uid, true);
      } catch (error) {
        console.error(`No se pudo conservar el bloqueo de ${uid}:`, error);
        throw error;
      }
    }
    return;
  }

  // El Creador Oficial nunca se bloquea.
  if (after.isCreator === true) {
    try {
      await deleteLock(uid);
    } catch (error) {
      console.warn(`No se pudo limpiar el bloqueo del creador ${uid}:`, error);
    }
    return;
  }

  const shouldDisable = after.disabled === true;
  const wasDisabled = before?.disabled === true;

  try {
    if (shouldDisable) {
      await writeLock(uid, after);
    } else {
      await deleteLock(uid);
    }
  } catch (error) {
    console.error(`No se pudo actualizar account_locks/${uid}:`, error);
    throw error;
  }

  // Alta normal (disabled=false) o cambio sin efecto en `disabled`: no hace falta tocar Auth.
  if (before && shouldDisable === wasDisabled) return;
  if (!before && !shouldDisable) return;

  await setAuthDisabled(uid, shouldDisable);
});
