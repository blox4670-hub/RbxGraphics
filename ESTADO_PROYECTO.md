# Estado de RbxGraphics 0.1.8 Alpha

Actualizado el 17 de diciembre de 2026. Versión Android `0.1.8-alpha`, `versionCode 9`, paquete `com.zertax.rbxgraphics`. Preparación de la prerelease oficial. Este documento permite retomar el proyecto con una sesión nueva. La 0.1.9 queda pendiente de autorización.

## Arquitectura

| Componente | Responsabilidad |
| --- | --- |
| `MainActivity`, `Dashboard`, `Lang` | Seis secciones, navegación adaptable, selector independiente de orientación, preferencias y traducciones español, inglés y portugués de Brasil. |
| `Bridge`, `GraphicsService`, `IGraphicsService.aidl` | Binder de Shizuku autorizado por ADB, operaciones limitadas sobre Roblox y gestión de conexión. Versión interna del servicio 16. |
| `FastFlags`, `GraphicsProfile` | Validación local, perfiles y JSON filtrado. Lista oficial revisada el 15 de diciembre de 2026. |
| `DiagnosticLog`, `GraphicsReport`, `graphics.rules` | Diagnósticos de renderizado y filtro de señales de Logcat. |
| `FrameMath`, `Benchmark`, `MonitorService`, `Results` | FPS de SurfaceFlinger, frametime, percentiles bajos, historial y CSV. |
| `MusicService`, `ClipPlayer`, `AudioClip`, `PlaybackFocus`, `GameAudio`, `TransitionPlayback`, `EqualPower`, `StartupDetector` | Detección de Roblox, música de menú, transición cinematográfica, reducción, foco y fundidos. |
| `RobloxOrientationService`, `ExternalTools`, `HomeShortcut` | Superposición temporal de orientación, detección de FastStrap y acceso directo personalizable. |
| `desktop.py`, `graphics.py` | Herramienta complementaria de Linux mediante ADB y diagnóstico gráfico. |

El archivo de pruebas de Roblox es `/data/local/tmp/ClientAppSettings.json`. RbxGraphics conserva el respaldo inicial en las preferencias privadas para restaurar la configuración. El borrador importado se guarda tras confirmar la vista previa. Aplicarlo reemplaza el archivo activo. Los controles de perfil se guardan al aplicar o al crear el acceso directo. Los archivos de audio e iconos usan permisos persistentes del selector de documentos de Android. El archivo de preferencias se llama `settings`. La posición del monitor se guarda por separado. El código del APK de Roblox permanece ajeno al proyecto.

## Funciones y clasificación

| Función | Estado y evidencia disponible |
| --- | --- |
| Interfaz vertical, horizontal y automática, tres idiomas | Comprobados en el G54. Conserva las vistas montadas durante el giro. |
| Perfiles JSON, copiar y compartir, importación, respaldo | Comprobados en el G54. Se excluyen claves y valores incompatibles, datos personales y configuraciones contradictorias. No garantiza eficacia de una FastFlag ni ausencia de sanciones. |
| Shizuku, Vulkan/OpenGL, cielo gris, césped | Conexión y efectos observados en el G54 en pruebas anteriores. La cobertura de registros varía. |
| Texturas, MSAA y LOD CSG | **Experimentales**. Las pruebas no confirmaron una reducción reproducible de texturas ni de geometría mediante las claves investigadas. |
| Limitador de FPS | Retirado por falta de eficacia comprobada. Se conserva el monitor y la recuperación de Game Mode de versiones anteriores. |
| FPS flotante, benchmark 30/60/120 s, historial, CSV | Implementados. Las métricas de presentación pueden diferir del contador del motor. La comparación sistemática con el contador nativo sigue pendiente. |
| Música de menú, vista previa y acceso directo | Implementados y probados en el G54. El reproductor libera audio y foco al cerrar una visita. |
| Detección automática, reducción y retorno del menú | **Experimentales**, dependen de Shizuku y señales de Logcat y foco. Momentos puede carecer de una señal fiable. |
| Audio de transición cinematográfico y crossfade | **Experimentales**. Se probaron los fundidos y el control de foco con audio de prueba. |
| Orientación de Roblox | **Experimental**. Se observaron 0°, 90° y 270° en el menú del G54. Algunas experiencias o ROM pueden ignorarla. |
| FastStrap | Se detectaron sus paquetes conocidos. El modo de solo lectura bloquea cambios de JSON y reinicios asociados a perfiles. |

La batería a 45 °C activa la protección de las operaciones de escritura y los servicios que realizan mediciones, audio u orientación. Se mantienen los controles de Android. Los datos gráficos y pruebas anteriores se encuentran en `docs/` y, si están disponibles en el equipo, `capturas/`. Los registros y capturas privadas permanecen fuera del archivo de distribución.

## Compatibilidad y limitaciones pendientes

- Moto G54 5G, Android 15. Dispositivo de referencia. Revisar cada nueva versión de Roblox y Shizuku con una muestra corta antes de ampliar las pruebas.
- Tecno LJ6 POVA 7, Android 16. Shizuku 13.6.0 entregó el Binder y concedió permiso, pero su arranque de `GraphicsService` falló en `LoadedApk.makeApplicationInner`. Sigue pendiente comprobar la siguiente versión oficial de Shizuku o una solución oficial. El editor JSON y las vistas previas siguen disponibles localmente. [Diagnóstico](docs/shizuku-tecno.md).
- Android 8–16 y otras capas de fabricante. La app declara mínimo API 26, compila con SDK 35 y apunta a SDK 34. El resultado en otros equipos depende de permisos, servicios y disponibilidad de datos. Falta una matriz física más amplia.
- En Prison Life se observó desaparición aparente de patas de sillones con el JSON original. Falta controlar con la misma cámara el umbral de cada una de las cuatro claves CSG. No incorporar valores como optimizaciones verificadas hasta repetir original, variante y original.
- Verificar contador nativo, 1 % Low y 0,1 % Low en una escena estable. El resultado de 1 FPS en menú y picos por encima de la tasa real siguen siendo casos que merecen pruebas específicas.
- Pendientes una llamada real, Momentos con sonido y transiciones de menú en más experiencias. La pérdida de foco y el comportamiento del reproductor se pueden comprobar mediante el auxiliar aislado.
- La detección de audio utiliza el estado de reproducción que expone Android. No usa micrófono ni captura audio. No hay una medición energética de larga duración incluida en el proyecto.
- El acceso directo toma los valores de los controles guardados. El último JSON importado requiere aplicación separada. Revisar esta diferencia al unificar la gestión de perfiles.
- `GraphicsService.write` verifica el archivo después de escribirlo y conserva el respaldo de la app. Una interrupción durante la escritura directa puede dejar un JSON parcial. Investigar una sustitución atómica que preserve los permisos del archivo y funcione con el almacenamiento de Android.
- Si el usuario mantiene el monitor activo, sigue consultando cuadros y diagnósticos incluso fuera de Roblox. Queda pendiente medir su consumo y estudiar si conviene suspender las consultas al bloquear la pantalla.

## Verificación de esta sesión

- El cierre real de Roblox en el G54 produjo un fundido de 2 508 ms entre la orden de fundido y la pausa registrada. El servicio automático quedó esperando con cero reproductores, la música volvió al abrir Roblox y el botón de detención liberó el servicio.
- El auxiliar de audio aislado pasó, incluida la prueba nueva de cierre durante el crossfade, los dos fundidos simultáneos, la posición de reanudación y la pérdida temporal y permanente de foco. Las 25 pruebas automatizadas del proyecto pasaron. Gradle completó la compilación y Lint informó 0 errores y 17 advertencias.
- Shizuku se conectó en el G54. El JSON del borrador y el perfil de los controles conservaron sus huellas al cerrar y volver a iniciar el proceso. El archivo activo de Roblox conservó su SHA-256. Los flujos de compartir texto, exportar e importar archivo y modo de solo lectura están documentados en la prueba física anterior de `dist/0.1.8-alpha/perfiles-y-compatibilidad/PRUEBAS.md`.
- La compilación definitiva, que también identifica la detección del menú y el LOD como experimentales en pantalla y explica la diferencia posible entre los contadores de FPS, quedó instalada en el G54 con firma oficial, datos de instalación y permiso de Shizuku conservados.
- El Tecno no estaba conectado en esta sesión. La revisión de las publicaciones oficiales de Shizuku mantiene el diagnóstico previo. El problema corresponde al arranque del servicio de usuario en Shizuku 13.6.0. [Incidencia](https://github.com/RikkaApps/Shizuku/issues/2048).

### Recursos en segundo plano

Muestras de unos 15 segundos en el lanzador del G54, con pantalla activa y ausencia de reproductores de RbxGraphics. PSS es la mediana de tres lecturas por proceso. La memoria del servicio de Shizuku se incluye por separado.

| Estado | App PSS | Servicio gráfico PSS | CPU de la app y servicio | Batería |
| --- | ---: | ---: | ---: | --- |
| Detección desactivada | 30,24 MiB | 64,07 MiB | 39 ticks en 15,31 s | 34 °C |
| Detección esperando Roblox | 42,90 MiB | 66,66 MiB | 14 ticks en 15,22 s | 34 °C |

La diferencia conjunta observada es de 15,25 MiB. Las dos tomas incluyen el estado de caché de Android tras usar la interfaz y no estiman la asignación aislada del servicio. El tiempo de CPU se obtuvo de `/proc/<pid>/stat`, con 100 ticks por segundo, y las ventanas son demasiado cortas para deducir un ahorro o gasto energético a partir de la diferencia. El G54 cargaba por USB. El intento adicional de 60 segundos quedó interrumpido al encontrarse el teléfono bloqueado después del auxiliar. No hay una lectura concluyente en mAh. La pantalla volvió al tiempo de espera original de 60 segundos. El nuevo sondeo se suspende al apagar o bloquear la pantalla, y el receptor de pantalla vuelve a programarlo al encender o desbloquear.

### Referencias locales de pruebas anteriores

- `docs/json-persistencia-018.md`, `docs/shizuku-tecno.md` y `docs/moto-g54.md`.
- `docs/frecuencia-g54-android15.md` y `docs/faststrap-fps-android15.md`.
- `dist/0.1.8-alpha/deteccion-musica/PRUEBAS.md` y `dist/0.1.8-alpha/perfiles-y-compatibilidad/PRUEBAS.md`.
- `capturas/texturas018/INFORME_FINAL.md` y `capturas/prison-life-lod/INFORME.md` en el equipo de pruebas.

## Validación final del 16 de diciembre de 2026

Se verificó que el APK instalado en el Moto G54 coincide con el SHA-256 de la compilación de continuación. Se reutilizó el APK firmado, sin recompilar ni cambiar la versión. Las 25 pruebas automatizadas volvieron a pasar.

| Área | Resultado y alcance de la evidencia |
| --- | --- |
| Música personalizada, cierre y recuperación | Prueba física del cierre de Roblox y reapertura en un proceso nuevo con la compilación de esta sesión. Fundido medido de 2 508 ms y liberación de los reproductores. En la validación final, se observó audio activo en el menú, pausado en Prison Life y activo otra vez al regresar al menú con el control oficial de Roblox. |
| Crossfade, fundidos, posición y foco | Instrumentación aislada aprobada con el APK definitivo instalado. Incluyó cierre durante la mezcla y pérdidas de foco. Sigue pendiente una llamada real y comprobar Momentos en más dispositivos. |
| JSON y perfiles | Prueba física de importación y exportación de texto/archivo, exclusión de campos ajenos y confirmación antes de guardar en la compilación anterior de esta Alpha. Se comprobó la persistencia del borrador y de los controles en la última compilación. El validador pasó de nuevo todas sus pruebas. |
| Navegación y traducciones | Verificación física anterior de las seis secciones, ambas disposiciones y los tres idiomas. Las pruebas actuales comprueban los recursos y traducciones, incluidas las etiquetas experimentales. |
| Acceso directo | Se comprobó el registro de un acceso directo existente en Android. La prueba de aplicación real del perfil queda pendiente para una sesión dedicada, ya que reemplaza el JSON activo. El modo de solo lectura y la advertencia de FastStrap se verificaron en la prueba anterior. |
| Contador, benchmark y diagnóstico | Pruebas automatizadas actuales de cálculo, exclusión de muestras, percentiles bajos y análisis de registros. Shizuku conectado en el Moto G54. Se completó y guardó un benchmark físico de 30 segundos en Prison Life. El diagnóstico posterior identificó Vulkan y PowerVR BXM-8-256 en la última vista histórica. La resolución interna quedó desconocida. La comparación de métricas con el contador nativo sigue pendiente. |
| Compatibilidad | La incidencia del servicio de usuario de Shizuku 13.6.0 en el Tecno LJ6 se conserva como limitación conocida. En esta sesión solo estuvo disponible el Moto G54. |

### Repetición de la medición de RAM

Se alternó la detección desactivada, activada y desactivada, con pantalla activa, ocho segundos de estabilización en el lanzador y ventanas de 15 segundos. Se midió la mediana de tres muestras de PSS en cada proceso. La batería estaba cargando por USB y se mantuvo a 33 °C.

| Estado | App PSS | Servicio gráfico PSS | Total | CPU (ticks) | Reproductores |
| --- | ---: | ---: | ---: | ---: | ---: |
| Desactivada (A) | 35,42 MiB | 50,88 MiB | 86,30 MiB | 25 | 0 |
| Activada (B) | 36,10 MiB | 54,31 MiB | 90,41 MiB | 13 | 0 |
| Desactivada (A2) | 36,64 MiB | 55,25 MiB | 91,89 MiB | 19 | 0 |

La diferencia de B respecto a A fue 4,11 MiB, frente a los 15,25 MiB de la serie anterior. Después de detener la espera, el total subió otros 1,48 MiB. La prioridad `oom_score_adj` de la app cambió de 700 a 50 y volvió a 700. El heap Java visible de la app pasó de 3,71 a 3,78 MiB y se mantuvo en A2. El heap Java del proceso gráfico pasó de 27,88 a 30,17 y 30,84 MiB. Son compatibles con variaciones de caché y estado de procesos. Las muestras no atribuyen un coste fijo a la espera ni demuestran una fuga. Android registró cero reproductores de RbxGraphics durante las tres esperas. La batería sigue pendiente de una medición prolongada con descarga. [Medición de memoria con dumpsys](https://developer.android.com/tools/dumpsys).

### Benchmark físico guardado

Prison Life, 30 segundos, cámara quieta al aparecer en la experiencia. El historial estaba vacío al iniciar y guardó la nueva prueba. El registro de RbxGraphics mostró 59,99 FPS promedio, mínimos y máximos por ventana de 59,27 y 60,93 FPS, 1 % Low de 30,12 FPS, 0,1 % Low de 30,11 FPS y frametime medio de 16,668 ms sobre 1801 intervalos. Registró cero microtirones, batería máxima de 33 °C y RAM disponible mínima de 2795 MiB. Son valores del contador de presentaciones, sin validación simultánea con el motor de Roblox. La pantalla recuperó el tiempo de espera de 60 segundos y la rotación del sistema conservó sus valores originales.

## Compilación y pruebas con recursos limitados

Herramientas ya utilizadas en Linux Mint: JDK 17, Android SDK 35, build-tools 34.0.0, Gradle 8.9, Android Gradle Plugin 8.7.3, ADB y Python 3. El SDK de Shizuku es 13.1.5. El proyecto no incluye las herramientas, cachés Gradle ni la clave de firma.

Desde la raíz del código, ajusta las rutas locales si cambian. Usa Gradle en modo offline si las dependencias ya están en caché. Para una instalación nueva, se necesitará obtener las dependencias declaradas en `settings.gradle` y `app/build.gradle`.

```bash
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-amd64
export ANDROID_HOME="$HOME/Android/Sdk"
GRADLE="$HOME/Descargas/gradle-8.9/bin/gradle"
python3 -B -m unittest discover -s tests
"$GRADLE" --offline --max-workers=2 :app:test :app:assembleRelease :app:lintRelease
```

El APK sin firmar se genera en `app/build/outputs/apk/release/app-release-unsigned.apk`. Para firmar se necesita el contenedor PKCS#12 oficial y su archivo privado de contraseña. Define `RBX_SIGNING_DIR` con su ubicación privada externa al repositorio. Conserva una copia segura de la clave fuera del ZIP para poder actualizar instalaciones existentes.

```bash
BUILD_TOOLS="$ANDROID_HOME/build-tools/34.0.0"
UNSIGNED=app/build/outputs/apk/release/app-release-unsigned.apk
OUT=RbxGraphics-0.1.8-alpha.apk
"$BUILD_TOOLS/zipalign" -c 4 "$UNSIGNED"
"$BUILD_TOOLS/apksigner" sign --ks "$RBX_SIGNING_DIR/release.p12" \
  --ks-pass "file:$RBX_SIGNING_DIR/store.pass" --v4-signing-enabled false \
  --out "$OUT" "$UNSIGNED"
"$BUILD_TOOLS/apksigner" verify --print-certs "$OUT"
sha256sum "$OUT"
adb devices
adb install -r "$OUT"
```

Compara la huella del certificado con un APK oficial anterior antes de instalar. `adb install -r` reemplaza la aplicación y conserva sus datos si la firma y la versión son compatibles. Evita desinstalar para resolver una incompatibilidad de firma. Para probar los fundidos y el foco con un WAV silencioso separado de los datos de usuario, usa `bash tests/android/build-reduction-probe.sh` y el comando de instrumentación documentado en README.

La huella SHA-256 pública del certificado oficial verificado en esta sesión es `a530824b60cdac83b39763ed20f433a81d7fdb386cbbb6afcd60ca6a903c5e37`.

## Copia de continuación

Antes de publicar se añadió la confirmación explícita de riesgos del JSON personalizado en los tres idiomas. Se recompiló únicamente para incluir este cambio. Pasaron las 26 pruebas automatizadas, incluida la nueva comprobación de confirmación y la revisión de traducciones. Gradle terminó correctamente y Lint informó de 0 errores y 17 advertencias. El APK firmado conserva el certificado oficial. Se instaló como actualización en el Moto G54 y se verificó el SHA-256 instalado, la fecha de primera instalación y el permiso concedido de Shizuku. El aviso completo y los dos botones se comprobaron físicamente en español. Al cancelar se conservaron el JSON activo y el borrador guardado. Se restauró el tiempo de espera original de la pantalla de 60 segundos.

Los archivos de la publicación están en `dist/0.1.8-alpha/final/` y la copia anterior permanece en `dist/0.1.8-alpha/continuacion/`. El ZIP contiene el código actual, recursos, documentación, pruebas y este estado. El APK está firmado y separado del código fuente. `SHA256SUMS` permite comprobar el APK, el ZIP y `CHANGELOG.md` con `sha256sum -c SHA256SUMS` desde esa carpeta. Las claves, cachés, capturas personales, registros del teléfono y bases de preferencias están fuera de los artefactos. Las compilaciones anteriores permanecen en sus carpetas.

## Plan reservado para 0.1.9 Alpha

1. Resolver primero los errores pendientes de esta Alpha y verificar compatibilidad, restauración, seguridad de datos y precisión del benchmark.
2. Ampliar los efectos musicales a fundidos de hasta diez segundos, entrecortado, eco, radio y vinilo. Mantener el foco y evaluar coste en RAM y CPU.
3. Diseñar introducción cinematográfica, Visual Lab y rediseño artístico definitivo con identidad propia.
4. Investigar por separado resolución interna, MSAA y materiales mediante métodos autorizados y mediciones reproducibles. Registrar la lista oficial vigente de FastFlags.

Estos puntos son un plan. La versión permanece en 0.1.8 Alpha.
