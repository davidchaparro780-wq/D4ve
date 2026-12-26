## Resumen

<!-- Qué cambia y por qué. -->

## Tipo de cambio

- [ ] Hotfix (corrección urgente)
- [ ] Mejora / feature
- [ ] Calidad, CI o documentación
- [ ] Migración de plataforma

## Checklist

- [ ] No modifiqué áreas protegidas sin justificarlo abajo (google-services.json, dave.keystore,
      CreatorConfig, Death Note HUD, MotionGate, App Check Monitor, R8/Protobuf, Media3, offline,
      LRC, sleep timer, panel creador, firestore.rules v7.4.0, Discover/MinPlayer HUD, Cuaderno de Reglas).
- [ ] Cambié `firestore.rules` solo si es imprescindible y documenté el despliegue manual.
- [ ] Actualicé tests y presupuestos de calidad; no aumenté líneas base sin justificación.
- [ ] Ejecuté lintDebug, ktlintCheck, detekt, presupuesto, tests debug/release y build.
- [ ] Si subí versión: actualicé `AppEnhancements.kt`, `version.json` y `docs/version.json`.

## Evidencia de pruebas

<!-- Comandos ejecutados y resultado. -->
