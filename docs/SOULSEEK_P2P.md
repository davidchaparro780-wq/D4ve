# Soulseek P2P en DaVE Player

## Uso

En Android abre **Ajustes → Soulseek P2P / API**. Activa la integración y selecciona **P2P Directo**. Escribe tu usuario y contraseña, prueba la conexión y guarda la configuración. En **Descubrir** elige **Soulseek P2P**, escribe una consulta y toca la flecha de descarga en un resultado. Las pistas se reproducen desde la biblioteca una vez guardadas.

En Windows x64 extrae todo el ZIP y abre **DaVE.exe**. En **Biblioteca → Soulseek P2P** escribe las credenciales, pulsa **Conectar** y busca un artista o una canción. **Descargar** guarda el archivo en Música/DaVEPlayer y lo añade a la lista actual. Desde el código fuente se usa Electron con `npm install` y `npm start` dentro de `desktop`. El navegador convencional carece de los sockets TCP necesarios.

Utiliza una sola sesión por cuenta y descarga únicamente material autorizado. El protocolo de acceso transmite las credenciales sin cifrar. Usa una contraseña exclusiva. Android las conserva en las preferencias privadas de la aplicación. La interfaz de PC borra la contraseña del formulario al cerrarlo. Si vienes de una versión que rellenaba automáticamente los campos, sustitúyelos por los de tu cuenta. Una conexión aceptada solo verifica el acceso al servidor.

## Cola, chat y carpetas compartidas

En Android, desplaza la fila de filtros en **Descubrir** hasta **Soulseek · Cola y chat**. El botón cambia si recibes mensajes. En PC abre **Biblioteca → Soulseek P2P**. En ambos equipos, cerrar el panel mantiene la sesión. **Desconectar** detiene la sesión activa. Una búsqueda o descarga posterior puede iniciar una conexión nueva.

- **Cola**. Los archivos se descargan de uno en uno, en orden de llegada. Pausar o fallar una transferencia deja paso a la siguiente. **Reanudar** solicita los bytes que faltan. **Quitar** elimina la tarea y su copia parcial. Después de reiniciar, las tareas pendientes aparecen en pausa. Conecta tu cuenta y pulsa **Reanudar** en cada tarea que quieras continuar.
- **Chat**. Introduce el nombre de usuario de la otra persona y envía un mensaje privado. Se muestran los últimos 150 mensajes en memoria. Las confirmaciones al servidor indican recepción por el cliente. No garantizan que la otra persona haya leído el mensaje.
- **Compartir**. Elige expresamente cada carpeta. Cualquier usuario de Soulseek que se conecte podrá consultar y descargar los audios de esas carpetas y sus subcarpetas. Los nombres de las raíces se sustituyen por alias como «Audio 1». Los nombres de subcarpetas y archivos siguen siendo visibles. Se omiten nombres que empiezan por punto y, en PC, enlaces simbólicos. No selecciones carpetas con contenido privado. Al retirar el acceso con **Dejar de compartir todo**, desconectar o reiniciar, el índice se descarta. Para actualizarlo vuelve a seleccionar las carpetas.

Android guarda parciales en almacenamiento privado y publica la pista terminada en Música/DaVEPlayer. PC guarda parciales en la subcarpeta oculta por nombre `.dave-parts` y conserva las tareas en el perfil de Electron. En ambos clientes la reanudación depende de que el usuario remoto conserve la misma ruta y el tamaño publicado. Soulseek no proporciona una huella para detectar cambios de contenido de igual longitud. Si sospechas que cambió el original, quita la tarea y búscala de nuevo.

## Cambios tras la revisión

- La implementación antigua identificaba a DaVE como otro cliente y generaba cuentas aleatorias. Ahora usa la versión experimental 177.1 del [protocolo documentado por Nicotine+](https://github.com/nicotine-plus/nicotine-plus/blob/master/doc/SLSKPROTOCOL.md) y pide credenciales.
- Android podía descartar los resultados por el límite de tiempo de la búsqueda combinada, ocultar otros usuarios con el mismo título o devolver canciones de un catálogo local al elegir Soulseek. El filtro dedicado consulta solo esa fuente y distingue usuario, ruta y tamaño. El modo slskd sigue disponible por separado.
- Los clientes procesan respuestas comprimidas por zlib, comprueban el usuario y el identificador de búsqueda, admiten conexiones directas e inversas y leen los mensajes completos aunque TCP los fragmente. Limitan el tamaño de los mensajes, la descompresión y las conexiones simultáneas.
- Antes se podía aceptar la primera conexión recibida como archivo y se enviaban 12 bytes en el sentido equivocado. Ahora se envía QueueUpload (43), se comprueban dirección, ruta y tamaño de TransferRequest (40), y se acepta con TransferResponse (41). En la conexión F se recibe el identificador de 4 bytes del emisor y se contesta con un desplazamiento de 8 bytes igual a cero.
- Antes bastaban 32 KiB para marcar una descarga como correcta. Ahora se exige el tamaño anunciado. Android publica el archivo en MediaStore al completarlo y conserva los archivos anteriores. Windows usa un archivo temporal, después crea un enlace físico con nombre libre en la misma carpeta. Esto requiere un sistema de archivos que admita enlaces físicos, como NTFS.
- El cliente de PC ejecuta las conexiones en el proceso principal de Electron. El formulario solo puede seleccionar descargas por índice de la última búsqueda. Los resultados se presentan como texto.

## Verificación del 14 de diciembre de 2026

Se compiló el APK de depuración y se verificó la firma v2. Pasaron las 96 pruebas unitarias Android y 11 pruebas de escritorio, incluidas las de cola y publicación de carpetas. Se verificaron la suma de la distribución de Electron 29.4.6 y la integridad del ZIP portátil.

Se probó por separado el transporte Kotlin compilado por Gradle sobre JVM y el módulo de Node empleado por Electron. Un servidor local de coordinación y una instancia independiente de Nicotine+ 3.3.11 en modo headless compartieron únicamente un WAV de prueba generado en una carpeta temporal. Ambos clientes buscaron «dave test», recibieron un resultado y descargaron el archivo por TCP desde Nicotine+. Se compararon todos los bytes. Otra prueba local comprobó conexiones inversas, descarte de resultados con identificador incorrecto y rechazo de un archivo cortado a los 40 000 bytes.

El WAV tiene 176 444 bytes. Su SHA-256 fue `1e04282d5cf9a27201b1f3d2c0351d9fac892566b41a5c76712b1851c7d17640`. El protocolo comprueba la longitud. La comparación de contenido es parte del ensayo y requiere conocer de antemano el original.

En la prueba cruzada entre ambos motores, cada cliente compartió audio, respondió a búsquedas y subió un WAV al otro. El servidor local recibió las confirmaciones de ambos mensajes privados. El motor Android partió de 40 000 bytes existentes. El cliente de escritorio se pausó a los 65 536 bytes y reconstruyó su cola desde disco antes de reanudar. Ambos archivos finales coincidieron byte por byte con el original. La prueba Android usa la clase Kotlin que se empaqueta en el APK sobre una JVM, sin ejecutar el selector de carpetas, las preferencias ni la pantalla de un teléfono.

El acceso público a `server.slsknet.org:2242` devolvió `ECONNREFUSED` desde el entorno de compilación antes de autenticar. Quedan sin verificar la red pública, el comportamiento detrás de NAT reales, la interfaz en Windows y el funcionamiento en un teléfono Android. El ensayo local usa un servidor de coordinación de prueba, sin índices públicos ni cuentas de terceros.

## Repetir las pruebas

Desde la raíz del proyecto con Android SDK 35, JDK 17 en PATH, Node.js, Python 3 y un entorno Python con nicotine-plus 3.3.11 y sus dependencias de ejecución en modo headless. Las pruebas buscan la biblioteca Kotlin 2.0.21 en la caché predeterminada de Gradle.

```sh
bash gradlew testDebugUnitTest assembleDebug
node --test desktop/test/*.test.js
python3 tests/soulseek/exchange.py
python3 tests/soulseek/loopback.py
python3 tests/soulseek/nicotine.py
```

Para comprobar Internet desde una red con acceso a Soulseek, comparte una grabación propia de nombre único desde otro cliente con otra cuenta. Busca ese nombre desde cada aplicación por separado. Comprueba el usuario que aparece, el tamaño, la reproducción y la suma SHA-256 frente al original. No reutilices la misma cuenta en ambos extremos.

## Alcance

Una sesión por cuenta mantiene el chat privado, las búsquedas, la publicación de audio y una descarga activa mientras vive el proceso. El sistema puede suspender Android en segundo plano. Se esperan hasta dos minutos para iniciar una transferencia, con 30 segundos de inactividad permitida en el flujo de archivo. La ventana de búsqueda es de 8,5 segundos. Los pares que no acepten conexiones directas ni inversas pueden quedar fuera. Estas funciones corresponden al modo P2P directo. El chat se limita a conversaciones privadas entre usuarios.
