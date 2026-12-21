# Configuración de Firebase (DaVE Player)

Proyecto configurado en `app/google-services.json`: **`daveplayer-51e85`** (app Android `com.auraplayer`).

## Síntoma: "Firestore: PERMISSION_DENIED — Permission denied on the service"

La app inicia sesión y registra cuentas en Firebase Authentication, pero Firestore
responde `403 ACCESS_DENIED` (`Permission denied on the service.`) incluso antes de
evaluar las reglas. Eso significa que **Cloud Firestore no está disponible para la
API key del proyecto**, no que falten permisos de un usuario concreto.

Pasos para corregirlo (con la cuenta propietaria del proyecto):

1. **Crear la base de datos de Firestore**
   - Firebase Console → proyecto `daveplayer-51e85` → **Firestore Database**.
   - Si aparece "Crear base de datos", créala en modo producción y elige la región.
   - Esto habilita la **Cloud Firestore API** en Google Cloud.

2. **Revisar la API key en Google Cloud**
   - Google Cloud Console → proyecto `daveplayer-51e85` (número `508227142666`) →
     **APIs y servicios → Credenciales**.
   - Abre la API key de Android (empieza por `AIzaSy...`).
   - **Restricciones de API**: elige "No restringir clave" o, si prefieres restringir,
     permite al menos **Cloud Firestore API**, **Identity Toolkit API** y
     **Firebase Installations API**.
   - **Restricciones de aplicación**: aplicación Android `com.auraplayer` con las
     huellas SHA-1 de las keystores usadas para firmar:
     - Release (`app/dave.keystore`): `94:23:AE:78:48:61:41:CD:98:92:E6:89:13:01:9A:2C:F1:F3:95:8E`
     - Debug local: `DF:47:9C:86:28:D7:F9:7C:48:D7:84:DC:F2:1A:09:B7:70:90:8C:95`

3. **Publicar las reglas de Firestore**
   - Opción consola: Firestore Database → **Reglas** → pegar el contenido de
     `firestore.rules` → **Publicar**.
   - Opción CLI (con `firebase-tools` instalado y sesión iniciada):
     ```bash
     firebase deploy --only firestore:rules
     ```
     El proyecto por defecto ya está en `.firebaserc` y `firebase.json`.

4. **Verificar en la app**
   - Inicia sesión con la cuenta del Creador Oficial (`Davidchaparro780@gmail.com`,
     correo verificado).
   - Perfil → **Panel del Creador → Usuarios**.
   - Ahí aparecen las cuentas que hayan iniciado sesión (nombre, correo, verificación,
     última actividad) y el interruptor para **inhabilitar / habilitar**.
   - Diagnóstico → **Proyecto Firebase** debe mostrar `daveplayer-51e85`.

## Cómo funciona la inhabilitación de usuarios

- Cada cuenta autenticada (nunca invitados) escribe su perfil en Firestore
  `users/{uid}` al iniciar sesión y en cada `ON_RESUME`.
- El creador puede listar todos los `users/{uid}` y alternar únicamente los campos
  `disabled`, `disabledAt` y `disabledBy` (reglas en `firestore.rules`).
- Cuando una cuenta está inhabilitada:
  - La app lee `disabled == true` al iniciar sesión/volver a primer plano, cierra su
    sesión y muestra "Cuenta inhabilitada".
  - Las reglas bloquean sus escrituras en `users/{uid}` y en las subcolecciones
    `favorites`, `playlists` e `history`.
  - `CloudSyncWorker` no reintenta la sincronización.
- El bloqueo es a nivel de la app + Firestore. Bloquear el inicio de sesión en
  Firebase Authentication (`disabled: true` en Auth) requiere Admin SDK (por ejemplo
  una Cloud Function con `admin.auth().updateUser(uid, { disabled })`), que no se
  incluye porque necesita el plan Blaze y credenciales de administrador.
