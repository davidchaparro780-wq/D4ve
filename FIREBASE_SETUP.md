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
   - Las reglas v7.4.0 (cabecera de `firestore.rules`) incluyen `creator_audit`
     (auditoría del Creador), `account_locks/{uid}` (bloqueo atómico junto al perfil
     inhabilitado), `app_config` (configuración remota) y la eliminación de la propia
     cuenta por el dueño (`users/{uid}` y subcolecciones). Sin publicarlas, el Panel
     del Creador no podrá cargar la auditoría, la inhabilitación quedará en modo
     degradado sin `account_locks` y la app no podrá borrar cuentas en Firestore.
   - Opción CLI (con `firebase-tools` instalado y sesión iniciada):
     ```bash
     firebase deploy --only firestore:rules
     ```
     El proyecto por defecto ya está en `.firebaserc` y `firebase.json`.

4. **Verificar en la app**
   - Inicia sesión con la cuenta del Creador Oficial (`Davidchaparro780@gmail.com`,
     correo verificado).
   - Perfil → **Panel del Creador → Usuarios**.
   - Ahí aparecen las cuentas que hayan iniciado sesión, incluidas las sesiones
     anónimas (marcadas como **ANÓNIMO**), con nombre, correo/ID, marca y modelo del
     teléfono, verificación, última actividad y el interruptor para **inhabilitar / habilitar**.
     La búsqueda también encuentra usuarios por marca o modelo del teléfono; escribe
     en el buscador y tras una pausa consulta el directorio completo en Firestore
     (búsqueda en servidor), no solo la primera página cargada. Los chips
     **Todos / Anónimos / Registrados** filtran por tipo y las tarjetas superiores
     resumen cargados, activas, en línea y anónimos.
   - Diagnóstico → **Proyecto Firebase** debe mostrar `daveplayer-51e85`.

## Cómo funciona la inhabilitación de usuarios

- Cada cuenta autenticada (incluidos los invitados anónimos) escribe su perfil en
  Firestore `users/{uid}` al iniciar sesión y en cada `ON_RESUME`, junto con su
  `isGuest`, `deviceBrand` (fabricante) y `deviceModel` (modelo) para identificarla
  en el Panel del Creador. Los invitados siguen sin sincronizar canciones ni ajustes
  en la nube: solo registran su perfil y presencia.
- El creador puede listar todos los `users/{uid}` y alternar únicamente los campos
  `disabled`, `disabledAt`, `disabledBy` y `disabledReason` (reglas en `firestore.rules`).
  Inhabilitar exige un motivo de 3 a 200 caracteres y el Creador no puede inhabilitar
  su propia cuenta; `account_locks/{uid}` aplica las mismas condiciones (`disabledBy`
  debe ser el Creador autenticado y el motivo de 3 a 200 caracteres). Antes de escribir,
  la app refresca el ID token de Firebase Auth para que el claim `email_verified` de las
  reglas esté actualizado.
- Compatibilidad de reglas (desde v7.7.1 / v8.0.0): la escritura se intenta en tres
  niveles y solo se reintenta cuando Firestore responde `PERMISSION_DENIED`:
  1. Batch atómico `users/{uid}` + `account_locks/{uid}` (reglas v7.4.0 actuales).
  2. Perfil con `disabledReason` y lock opcional por separado (reglas v7.2.0–v7.3.x
     que aún no permitían `account_locks`).
  3. Perfil legacy sin `disabledReason` (reglas anteriores a v7.2.0).
  Cualquier otro error (red, backend no disponible, etc.) se propaga y el Panel del
  Creador lo muestra en un diálogo visible además del aviso de la lista. Publica
  `firestore.rules` v7.4.0 para guardar siempre motivo, lock y auditoría.
- La lectura del gate también tolera reglas antiguas: si leer u observar
  `account_locks/{uid}` devuelve `PERMISSION_DENIED` (reglas previas a v7.4.0), la app
  usa solo `users/{uid}` en lugar de quedar atrapada en verificación. Los errores de
  red o backend siguen fallando cerrado (`UNAVAILABLE`) hasta recuperar conexión.
  Al habilitar en modo compatible, si existe un lock y no se puede borrar, el error se
  propaga en vez de mostrar la cuenta como habilitada.
- Cuando una cuenta está inhabilitada:
  - La app lee `disabled == true` al iniciar sesión, al arrancar y al volver a primer
    plano, y sustituye toda la interfaz por una pantalla de bloqueo no descartable
    ("Cuenta inhabilitada"): no se puede omitir, entrar como invitado ni seguir usando
    la app en ese dispositivo.
  - El bloqueo se guarda localmente en el dispositivo (`AccountLockStore`), por lo que
    sobrevive reinicios y falta de conexión. Al bloquear se pausa la reproducción.
  - Se conserva la sesión de Firebase Auth solo para poder comprobar en Firestore si
    el creador volvió a habilitar la cuenta. El botón "Comprobar de nuevo" (o volver a
    abrir la app) consulta `users/{uid}` y libera la app automáticamente cuando
    `disabled` deja de ser `true`.
  - La pantalla de bloqueo incluye **"Acceso del Creador Oficial"**: un diálogo
    restringido (sin crear cuenta, sin invitado y sin omitir) donde solo la cuenta
    verificada del creador puede iniciar sesión y liberar el dispositivo.
  - El Panel del Creador → **Usuarios** escucha `users` en tiempo real (sin pulsar
    recargar), tiene buscador por nombre/correo/UID, pide confirmación antes de
    inhabilitar y muestra **"En línea ahora"** o la última conexión
    ("Hoy/Ayer/fecha"). La app activa actualiza `lastSeenAt` cada 60 s mientras está
    abierta en primer plano.
  - Mientras la app está abierta, escucha `users/{uid}` en tiempo real: el bloqueo se
    aplica en cuanto el creador inhabilita la cuenta y se libera automáticamente
    cuando la vuelve a habilitar (solo con confirmación del servidor, nunca desde caché).
  - Las reglas bloquean sus escrituras en `users/{uid}` y en las subcolecciones
    `favorites`, `playlists` e `history`.
  - Las reglas también validan que el dueño no pueda falsear `isCreator`,
    `emailVerified`, `isGuest` ni `email`: esos campos deben coincidir con los claims
    reales de Firebase Auth (`email_verified`, `sign_in_provider`, `email`). Publica
    `firestore.rules` para activar esta protección.
  - `CloudSyncWorker` no reintenta la sincronización.
- La cuenta del Creador Oficial nunca se bloquea.
- El bloqueo es a nivel de la app + Firestore en el dispositivo. Si el usuario borra
  los datos de la app o la reinstala, podría volver a abrir la app como invitado o con
  otra cuenta; su cuenta inhabilitada seguirá sin poder sincronizar. Para bloquear
  también el inicio de sesión de esa cuenta en Firebase Authentication
  (`disabled: true` en Auth) se incluye la Cloud Function de ejemplo en `functions/`
  (`syncDisabledToAuth`): copia `users/{uid}.disabled` a Auth con Admin SDK. Requiere
  plan Blaze y credenciales de administrador; pasos al final de este documento.

## Correos de verificación y Spam

La app ya pide los correos en español (`FirebaseAuth.setLanguageCode("es")`) y muestra
botones **Abrir mi correo** / **Reenviar correo** con instrucciones para buscar en
Spam/No deseado y marcarlo como **«No es spam»**. Eso ayuda a que el usuario encuentre
el mensaje, pero la clasificación como Spam la decide el proveedor de correo según el
remitente y el dominio; no se puede controlar solo desde el APK.

Para mejorar la entrega en Recibidos, entra a **Firebase Console → proyecto
`daveplayer-51e85`** con la cuenta propietaria:

1. **Authentication → Templates → Email address verification**:
   - Idioma: **Español**.
   - Nombre del remitente: **DaVE Player** (no dejes el nombre genérico de Firebase).
   - Asunto claro, por ejemplo: `Verifica tu correo para DaVE Player`.
   - En el cuerpo indica que el enlace vence y que, si no solicitaste el correo, lo
     ignores. Evita mayúsculas excesivas, signos `!!!` y palabras como «gratis» o
     «premio».
   - Configura un correo de respuesta (`Reply-to`) real.
2. **Authentication → Settings → Authorized domains**: añade tu dominio propio si lo
   tienes y, para personalizar el dominio del enlace de acción, conecta un dominio
   verificado en Firebase Hosting (DNS con SPF/DKIM/DMARC correctos).
3. **Máxima entregabilidad (recomendado a largo plazo)**: envía los correos con tu
   propio dominio mediante SMTP/API autenticado (por ejemplo SendGrid, Resend o
   Mailgun) desde una Cloud Function o la extensión *Trigger Email*, con SPF, DKIM y
   DMARC configurados. Eso requiere plan Blaze, un dominio propio y credenciales que
   no se guardan en la app; el remitente por defecto de Firebase es
   `noreply@daveplayer-51e85.firebaseapp.com` y no se puede cambiar desde el cliente.

Después de cambiar la plantilla en la consola, las nuevas verificaciones y
reenvíos usarán el remitente y el texto actualizados.

### Verificación automática y cooldown en la app

- Al volver a DaVE desde la app de correo o el navegador (`ON_RESUME`), si la sesión
  tiene el correo pendiente, la app recarga el usuario y su ID token (`reload()` +
  `getIdToken(true)`) y detecta la verificación sin pulsar «Ya verifiqué mi correo».
  El aviso de registro se cierra solo y el perfil pasa a «Correo verificado».
- Si el enlace de Firebase (`https://daveplayer-51e85.firebaseapp.com/__/auth/action?...`)
  se abre directamente en la app, `MainActivity` extrae `mode=verifyEmail` y `oobCode`,
  aplica el código con `applyActionCode` y recarga la sesión. El manifest declara el
  intent filter correspondiente; para que Android lo enrute sin preguntar hace falta
  verificar el dominio (App Links con `assetlinks.json`). Con el dominio por defecto
  `firebaseapp.com` ese archivo no existe, así que el flujo normal es: el navegador
  verifica el correo, vuelves a DaVE y la app lo detecta automáticamente al reanudar.
- El botón **Reenviar correo** tiene un cooldown de 60 segundos con cuenta atrás
  (`verificationResendButtonLabel`) para evitar envíos repetidos que empeoran la
  reputación del remitente.

### SMTP propio con dominio autenticado (plan Blaze)

La opción **Authentication → Templates → Configuración del SMTP** de Firebase Console
permite usar tu propio servidor SMTP para los correos de Auth (si no aparece activa,
requiere actualizar al plan Blaze/Identity Platform). Pasos recomendados:

1. Consigue un dominio propio (por ejemplo `daveplayer.app`) y verifícalo en un
   proveedor transaccional como Resend, SendGrid o Mailgun.
2. Configura en el DNS del dominio:
   - **SPF**: `TXT @  v=spf1 include:<proveedor> ~all` (usa el include exacto que
     indique el proveedor).
   - **DKIM**: los registros `CNAME`/`TXT` que entregue el proveedor (firma de correo).
   - **DMARC**: `TXT _dmarc  v=DMARC1; p=quarantine; rua=mailto:dmarc@tudominio.com`
     (empieza con `p=none` si quieres observar antes de cuarentena).
3. En Firebase Console → Authentication → Templates → Configuración del SMTP, activa
   el SMTP personalizado con host, puerto, usuario, contraseña y remitente
   `no-reply@tudominio.com` (por ejemplo `DaVE Player <no-reply@daveplayer.app>`).
   Esas credenciales viven solo en la consola, nunca en el APK.
4. En **Authentication → Templates → Email address verification**, pulsa el lápiz de
   la URL de acción y cambia el dominio del enlace a tu dominio personalizado cuando
   esté autorizado en Firebase Hosting/dominios autorizados. Si usas dominio propio,
   publica `https://tudominio.com/.well-known/assetlinks.json` con el SHA-256 de
   `app/dave.keystore` (`110cd41e39fd3e3c66f225e8896a335c8945caacc021f14001bc21d4b5018634`)
   y añade un intent filter con ese host en `AndroidManifest.xml` para abrir el enlace
   directo en la app.
5. Envía una verificación de prueba y revisa las cabeceras (`Authentication-Results`,
   `SPF`, `DKIM`, `DMARC`) en Gmail para confirmar que pasa los tres controles.

### Bloquear también el inicio de sesión en Firebase Auth (Cloud Function)

El archivo `functions/index.js` incluye `syncDisabledToAuth`, que escucha
`users/{uid}` y ejecuta `getAuth().updateUser(uid, { disabled })` cuando el Creador
cambia `disabled`. Pasos (requieren plan Blaze y Firebase CLI con sesión iniciada):

```bash
firebase login
cd functions
npm install
cd ..
firebase deploy --only functions
```

- La función ignora al Creador Oficial (`isCreator == true`) y los documentos sin
  cambios en `disabled`.
- Si una cuenta está inhabilitada en Auth, `signInWithEmail` devuelve
  `ERROR_USER_DISABLED` y la app muestra «Esta cuenta está deshabilitada». Al volver a
  habilitarla en el Panel del Creador, la función reactiva el usuario en Auth.
- La protección inmediata en el dispositivo sigue siendo Firestore + bloqueo local;
  la función es la capa adicional para que la cuenta no pueda iniciar sesión en otro
  teléfono tras reinstalar la app.

## Firebase App Check (modo Supervisión / Monitor)

La app inicializa **Firebase App Check** al arrancar (`AppCheckInitializer` en
`DaVEApplication`):

- **Release**: proveedor **Play Integrity** (`firebase-appcheck-playintegrity`) solo
  si el dispositivo tiene Google Play Store; si falta (por ejemplo, un APK sideload
  en un equipo sin Play Store), se omite el proveedor y Firestore/Auth siguen
  funcionando.
- **Debug**: proveedor de depuración (`firebase-appcheck-debug`), solo en builds debug.
  En release nunca se instala el proveedor de depuración.
- **Política fijada en código** (`AppCheckPolicy`): modo **Supervisión (Monitor)**,
  nunca bloqueo de enforcement; `BLOCKS_SIDELOADED_APKS = false` y
  `TOKEN_AUTO_REFRESH = true`. El cliente no puede activar enforcement por sí mismo
  (eso solo se configura en Firebase Console), pero el código deja documentado y
  probado que la distribución por GitHub Releases depende de que App Check permanezca
  en modo Supervisión.

> **Importante para sideload (GitHub Releases):** mantén **Cloud Firestore** e
> **Identity Toolkit (Authentication)** en modo **Supervisión (Monitor)** / *Sin
> aplicar*. **No cambies a «Aplicar» (Enforce)**: los APK de release instalados fuera
> de Google Play y los builds debug no deben quedar bloqueados por App Check.

Pasos en Firebase Console (proyecto `daveplayer-51e85`) con la cuenta propietaria:

1. **Configuración del proyecto → Aplicaciones → app Android `com.auraplayer`**:
   añade la huella SHA-256 de la keystore de release
   `110cd41e39fd3e3c66f225e8896a335c8945caacc021f14001bc21d4b5018634`
   (y la SHA-1 ya registrada). Sin esta huella Play Integrity no puede emitir tokens.
2. **App Check → Apps → `com.auraplayer` → Play Integrity**: elige
   **Play Integrity** y guarda. Los tokens de depuración no son obligatorios mientras
   App Check siga en modo Supervisión; si quieres ver métricas de builds debug,
   ejecuta la app debug y registra el token que aparece en logcat
   (`AppCheck` / `DebugAppCheckProviderFactory`) en **App Check → Apps → Administrar
   tokens de depuración**.
3. **App Check → APIs**: deja **Cloud Firestore** e **Identity Toolkit
   (Authentication)** en modo **Supervisión (Monitor)** de forma permanente. Revisa
   las métricas de vez en cuando, pero no actives «Aplicar» mientras la distribución
   sea por GitHub Releases + actualizador integrado.
4. Prueba en el celular: inicia sesión y abre el Panel del Creador; con App Check en
   Supervisión, Firestore y Auth deben responder con normalidad aunque el APK esté
   instalado por sideload.

No guardes secretos en el APK: App Check usa atestación del dispositivo y no
requiere claves en el cliente.

## Eliminar cuenta desde la app y por correo

En **Perfil → Eliminar cuenta** cualquier usuario (registrado o invitado) puede
borrar definitivamente su cuenta:

- **Registrados**: deben confirmar su contraseña actual; la app reautentica con
  Firebase Auth (`reauthenticate`) antes de borrar.
- **Invitados**: no tienen contraseña; se borra su usuario anónimo de Auth y sus
  datos locales.
- La eliminación borra en orden: perfil y subcolecciones `favorites`, `playlists`,
  `history` en Firestore (`users/{uid}`), luego el usuario en Firebase
  Authentication (`delete()`), y finalmente limpia metadatos locales y el snapshot
  del ámbito en `LocalAccountDataVault`. El Creador Oficial no puede eliminar su
  cuenta desde la app.
- Requiere publicar las reglas de `firestore.rules` v7.4.0: el dueño tiene
  `allow delete` sobre `users/{uid}` y sus subcolecciones (aunque estuviera
  inhabilitado). Si las reglas antiguas siguen publicadas, la app muestra
  «Firestore rechazó la operación. Publica las reglas actualizadas de
  firestore.rules.» y no borra la cuenta de Auth.
- **Requisito de Google Play**: además de la eliminación dentro de la app, debes
  ofrecer una vía web para solicitar la eliminación sin instalar la app. Puedes usar
  un enlace `mailto:` en la ficha de Play, por ejemplo
  `mailto:davidchaparro780@gmail.com?subject=Eliminar%20cuenta%20DaVE` indicando que
  se borrarán perfil, datos sincronizados y cuenta de Auth en un plazo razonable.

## Auditoría del Creador

Cada vez que el Creador inhabilita o habilita una cuenta desde el panel, la app
registra una entrada inmutable en la colección `creator_audit/{id}`:

```json
{
  "targetUid": "uid-del-usuario",
  "targetEmail": "usuario@example.com",
  "targetName": "Nombre",
  "targetIsGuest": false,
  "action": "disable",            // o "enable"
  "reason": "Incumplimiento de normas",
  "byUid": "uid-del-creador",
  "byEmail": "correo-del-creador",
  "createdAt": "<serverTimestamp>"
}
```

- Las reglas solo permiten **leer** y **crear** al Creador verificado, validan que
  `byUid`/`byEmail` coincidan con el token, que `targetUid` no sea el propio Creador,
  que `action` sea `disable` o `enable`, que inhabilitar tenga motivo de 3 a 200
  caracteres y que `createdAt` sea la hora del servidor. Nadie puede modificar ni
  borrar entradas desde el cliente.
- El **Panel del Creador** muestra la tarjeta **Auditoría del Creador** con las
  últimas 50 acciones (quién, a quién, cuándo y motivo) y un botón para refrescar.
- La escritura de la auditoría es *best-effort*: si las reglas aún no incluyen
  `creator_audit`, la inhabilitación se guarda igualmente y el panel muestra el error
  de la auditoría hasta publicar `firestore.rules`.

## Publicar y verificar las reglas actuales (v7.4.0)

Las reglas de `firestore.rules` **no se despliegan desde GitHub Actions** porque el
repositorio no guarda credenciales de administrador de Firebase. Deben publicarse
manualmente después de cada cambio en `firestore.rules`:

1. Abre Firebase Console → proyecto `daveplayer-51e85` → **Firestore Database** →
   **Reglas**, pega el contenido íntegro de `firestore.rules` y pulsa **Publicar**.
   En la consola deben aparecer las colecciones `account_locks` y `creator_audit` en
   las reglas publicadas y la fecha de publicación debe ser posterior a la del commit
   que actualizó `firestore.rules`.
2. O con la CLI (requiere `firebase-tools` y sesión con la cuenta propietaria):
   ```bash
   firebase login
   firebase deploy --only firestore:rules
   ```
3. Comprueba en la app con la cuenta del Creador Oficial:
   - Panel del Creador → Usuarios: inhabilita una cuenta de prueba no creadora con un
     motivo de al menos 3 caracteres; el interruptor debe cambiar y
     `users/{uid}` debe mostrar `disabled=true`, `disabledBy` y `disabledReason`.
   - En Firestore debe existir `account_locks/{uid}` con el mismo motivo y una nueva
     entrada en `creator_audit`.
   - Habilita de nuevo la cuenta: `disabled` debe desaparecer, `account_locks/{uid}`
     debe borrarse y la auditoría debe registrar la acción `enable`.
4. Si el Panel muestra el diálogo «No se pudo actualizar la cuenta», revisa en este
   orden: reglas publicadas, sesión del Creador con correo verificado (vuelve a
   iniciar sesión para refrescar el token) y conectividad con Firestore. Con reglas
   v7.2.0–v7.3.x la app aplica el modo compatible con `disabledReason` pero sin
   `account_locks`; con reglas pre-v7.2.0 aplica el modo legacy sin motivo.
