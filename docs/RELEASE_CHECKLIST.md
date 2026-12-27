# Checklist de release

## Antes de crear el tag

- [ ] `versionCode` y `versionName` actualizados en `app/build.gradle.kts`.
- [ ] Novedades de la versión añadidas al inicio de `WhatsNew.highlights` en `AppEnhancements.kt`.
- [ ] `version.json` y `docs/version.json` idénticos: `versionCode`, `versionName`, `downloadUrl`
      al tag nuevo, changelog curado que empiece por `vX.Y.Z:` y `sha256` vacío.
      El campo `signature` lo genera el job `update-version-json`; no editar `version.json` después.
- [ ] Secreto `UPDATE_MANIFEST_PRIVATE_KEY` presente en GitHub Actions y `scripts/update-manifest-public.pem`
      coincide con `UPDATE_MANIFEST_PUBLIC_KEY_SPKI_BASE64` en `UpdateManager.kt`.
- [ ] `README.md`, `FIREBASE_SETUP.md` y `docs/ARCHITECTURE.md` sin referencias obsoletas.
- [ ] `firestore.rules` v7.4.0 publicadas en Firebase Console (lo hace el propietario; CI no tiene credenciales).
- [ ] Rama de integración con PR a `main` y checks de `Pull Request Checks` en verde.

## Puerta de calidad local

```bash
export ANDROID_HOME=/ruta/al/android-sdk
export JAVA_HOME=/ruta/al/jdk17
export DAVE_KEYSTORE_FILE="$PWD/app/dave.keystore"
export DAVE_KEYSTORE_PASSWORD=daveplayer
./gradlew lintDebug ktlintCheck detekt --no-daemon -Dorg.gradle.java.home="$JAVA_HOME"
python3 scripts/check-quality-budgets.py --show
./gradlew testDebugUnitTest testReleaseUnitTest assembleDebug assembleRelease bundleRelease \
  compileDebugAndroidTestKotlin --no-daemon -Dorg.gradle.java.home="$JAVA_HOME"
bash scripts/check-16kb-alignment.sh app/build/outputs/apk/release/app-release.apk
bash scripts/check-size-budget.sh app/build/outputs/apk/release/app-release.apk app/build/outputs/bundle/release/app-release.aab
```

- [ ] Lint, ktlint y detekt en verde sin superar el presupuesto.
- [ ] Tests debug y release en verde (los tests de capturas Robolectric no deben fallar por red).
- [ ] APK release firmado con `app/dave.keystore` (SHA-256 `110cd41e39fd3e3c66f225e8896a335c8945caacc021f14001bc21d4b5018634`).
- [ ] APK alineado a 16 KB y dentro del presupuesto de tamaño.

## Publicación

- [ ] Fusionar el PR a `main` con todos los checks en verde.
- [ ] Crear y empujar el tag: `git tag vX.Y.Z && git push origin vX.Y.Z` (nunca reescribir un tag publicado).
- [ ] Supervisar `Release v* (Tests + APK + AAB)`; si un job falla por red, relanzarlo antes de tocar el código.
- [ ] Confirmar assets del release: `app-release.apk`, `app-debug.apk`, `app-release.aab`, `version.json`.
- [ ] Confirmar que el job `update-version-json` dejó en `main` el SHA-256, tamaño, firma ECDSA P-256
      (`signature`) y changelog curado, y que las notas del release usan el changelog curado.
- [ ] Confirmar que `version.json` y `docs/version.json` remotos incluyen `signature` y que la firma
      valida contra `scripts/update-manifest-public.pem`; el asset `version.json` del release coincide.

## Verificación remota

```bash
gh release download vX.Y.Z --pattern 'app-release.apk' --dir /tmp/opencode/release-check --clobber
sha256sum /tmp/opencode/release-check/app-release.apk
/var/home/zirakitop/.cache/dave-build/android-sdk/build-tools/36.0.0/apksigner verify --print-certs /tmp/opencode/release-check/app-release.apk | grep -i 110cd41e
git fetch origin main && git show origin/main:version.json
```

- [ ] SHA-256 del APK descargado coincide con `version.json` remoto, el asset `version.json` y `docs/version.json`.
- [ ] `version.json` remoto tiene `signature` válida contra `scripts/update-manifest-public.pem` (el actualizador rechaza manifiestos sin firma o sin SHA-256).
- [ ] Firma `110cd41e...` confirmada con `apksigner`.
- [ ] `aapt2 dump badging` muestra `versionCode 315`/`versionName 8.1.2` (o los de la versión).
- [ ] Alineación 16 KB verificada sobre el APK descargado.
- [ ] Prueba física best-effort si hay dispositivo ADB: `bash scripts/adb-smoke-test.sh` (sin `pm clear` ni desinstalar).

## Rollback

- Un release con fallo crítico no se borra ni se reescribe el tag: se publica un parche `vX.Y.(Z+1)`
  con el `versionCode` siguiente y, si hace falta, se marca el release anterior como pre-release o
  se despublica el asset defectuoso desde GitHub. El actualizador solo acepta versiones más nuevas,
  por lo que nunca se fuerza un downgrade.
