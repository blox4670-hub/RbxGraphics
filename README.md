# RbxGraphics · 0.1.6-alpha (versionCode 7)
**Proyecto de Zertax para personalizar gráficos de Roblox y medir rendimiento.**

RbxGraphics permite comparar el renderizado de Roblox, consultar los FPS y probar ajustes gráficos en Android mediante Shizuku o desde Linux mediante ADB. La aplicación Android también reproduce audio local en el menú. Proyecto independiente, sin afiliación a Roblox. No modifica el APK de Roblox.

[Descargar 0.1.6 Alpha](https://github.com/blox4670-hub/RbxGraphics/releases/tag/v0.1.6-alpha) · [Notas de versión](CHANGELOG.md) · [Licencia MIT](LICENSE)

## Instalación y uso

1. En Android 8 o posterior, descarga `RbxGraphics-0.1.6-alpha.apk` y `SHA256SUMS`. En Linux, ejecuta `sha256sum --ignore-missing -c SHA256SUMS` en esa carpeta y confirma que el APK aparece como correcto. La instalación se probó en un Moto G54.
2. **Cambio de firma desde 0.1.5 Alpha.** Android no permite actualizar directamente entre firmas distintas. Antes de desinstalar la versión anterior, restaura los ajustes originales de Roblox desde esa versión y anota tus preferencias. La desinstalación borra los ajustes y el respaldo privado de RbxGraphics. Después instala el APK firmado de 0.1.6 Alpha.
3. Para usar las funciones que requieren acceso al sistema, inicia [Shizuku](https://shizuku.rikka.app/download/) mediante ADB sin root y pulsa **Conectar / autorizar Shizuku**. Concede superposición y notificaciones para el contador. La vista previa de música funciona sin Shizuku.
4. Guarda tu partida antes de aplicar cambios. RbxGraphics cierra Roblox al aplicar o restaurar. Conserva el primer respaldo hasta completar la restauración. No alternes entre Linux y Android durante esa operación.
5. Si la batería alcanza 45 °C, se bloquea la aplicación de ajustes y se detiene el monitor. Respeta las advertencias térmicas del teléfono incluso si no hay lectura disponible.

## Estado de los ajustes gráficos

| Estado | Ajustes | Evidencia y límites |
|---|---|---|
| Comprobado en el G54 | Preferir OpenGL ES, cielo gris y césped del terreno | Cambió la API al activar OpenGL. El cielo y el césped se comprobaron visualmente en pruebas anteriores. No se aisló cada distancia de césped por separado. |
| Comprobado en el G54 | Vulkan como API activa | Se observó en Logcat también en automático. El efecto adicional de pedir Vulkan queda sin aislar. |
| Experimental | MSAA, calidad de texturas y distancias LOD de CSG | El archivo admite esas opciones. Faltan mediciones que confirmen el resultado de cada ajuste en una experiencia. |
| Desconocido | Objetivo de FPS y nivel FRM efectivo | El cliente puede ignorar el límite solicitado. No se ofrece un control para forzar FRM. El valor de telemetría puede llegar tarde. |
| Restringido por el motor | HQ y SuperHQ | OpenGL excluyó ambos en el G54. Vulkan informó de falta de soporte HQ. No se intentan forzar. |

**Privacidad.** La copia del JSON, los ajustes del editor, el permiso de lectura del audio y el resumen previo del diagnóstico permanecen en el dispositivo. No se empaquetan pistas musicales. La herramienta local opcional de captura guarda eventos filtrados en `capturas/`. Mantén fuera de Git los archivos de diagnóstico, las identificaciones de dispositivos y las claves de firma.

## Icono de Android

El [logo Alpha](artwork/logo-alpha.png) conserva los píxeles del original y omite metadatos privados. Para regenerar los PNG de mdpi a xxxhdpi ejecuta `java -Djava.awt.headless=true tools/LauncherIcons.java` con JDK 17 en la raíz del proyecto. El generador conserva la imagen completa, toma el color del fondo original y comprueba que las cuatro esquinas quepan dentro del círculo seguro. Las entradas icon y roundIcon comparten el [icono adaptativo](app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml). El diseño ocupa hasta 46 dp de lado en una capa de 108 dp. La diagonal es menor que los 66 dp de la [zona segura de Android](https://developer.android.com/develop/ui/compose/system/icon_design_adaptive).

## Comparación en Android y prueba en el Moto G54

1. Conecta Shizuku y entra en una experiencia. Anota la posición de cámara, orientación y nivel manual del juego. Actualiza el diagnóstico para comprobar que hay datos.
2. Cambia un solo ajuste y pulsa **Aplicar y cerrar Roblox**. Antes de escribir, la app intenta guardar un resumen privado de la vista actual o la última cerrada. Si falta, avisa y descarta la comparación anterior. Restaurar borra la referencia.
3. Abre Roblox desde la app, repite la escena y pulsa **Actualizar diagnóstico**. El informe muestra la lectura actual y los campos que cambiaron. Un cambio desde o hacia «Desconocido» indica una diferencia de cobertura. El JSON se lee por separado. Se contrastan la API preferida, las muestras MSAA activas y la calidad de texturas cuando el motor aporta valores explícitos. Repite invirtiendo el ajuste y conserva constantes las demás opciones.
4. Para comparar el mínimo y el máximo del juego, mantén el JSON fijo y registra manualmente ambas lecturas en la misma escena. Comprueba resolución interna, nivel, HQ, SuperHQ y MSAA. Detén la prueba ante avisos térmicos. Sigue activo el límite preventivo de batería de 45 °C.

Guardar un ajuste no garantiza que Roblox lo aplique. MSAA, texturas y distancias de detalle CSG son experimentales y pueden no producir cambios visibles. Los perfiles no fuerzan el nivel global de calidad. El analizador nunca lo deduce de los FPS.

La [lista publicada por Roblox](https://devforum.roblox.com/t/allowlist-for-local-client-configuration-via-fast-flags/3966569/) incluye preferencias Vulkan/OpenGL, césped, cielo gris, MSAA, texturas y distancias CSG. No enumera `DFIntTaskSchedulerTargetFps`. La lista puede cambiar y no acredita que Android lea el archivo de pruebas. Una coincidencia con el valor predeterminado tampoco demuestra causalidad.

## Música de inicio en Android

Usa **Importar audio local** y activa **Reproducir al abrir**. RbxGraphics conserva el permiso de lectura sin copiar ni modificar el documento. Si se mueve o elimina, vuelve a seleccionarlo. Al cambiar de archivo, inicio y fin vuelven a cero.

En **Editar música**, indica segundos enteros de inicio y fin. El fin en 0 usa la duración completa. El reproductor valida el intervalo al preparar la pista. Ajusta el volumen y los fundidos de entrada y salida entre 0 y 5 segundos en pasos de 0,1 s (1 s por defecto). Los fundidos se superponen si el fragmento es muy corto. Puedes repetir el fragmento y elegir entre reiniciar al regresar al menú (predeterminado) o continuar desde la pausa. Los cambios se guardan automáticamente. **Vista previa** usa el mismo reproductor sin Shizuku y se detiene al salir de la pantalla.

Conecta Shizuku antes de pulsar **Abrir Roblox**. La música espera hasta 12 segundos a que Android confirme el primer plano. Al detectar carga se inicia el fundido de salida. Las señales de juego y teletransporte mantienen el fundido sin reiniciarlo. La parada manual de la vista previa y la del servicio esperan a que termine. La pista puede seguir oyéndose durante la transición hasta cinco segundos. Una lectura incierta, la pérdida del foco de audio o salir de la pantalla de vista previa pueden interrumpirla. El reproductor solicita el foco antes de iniciar el audio, pausa si lo pierde temporalmente y lo abandona al terminar. La ganancia usa una curva cuadrática. La entrada avanza según la posición del audio. El servicio termina si otra aplicación pasa al frente, cambia el PID, fallan tres consultas seguidas, se bloquea el puente o se pulsa **Detener música**. También hay un botón en la notificación.

No hay límite de duración de sesión ni de espera para volver al menú. La vigilancia consulta el estado cada 900 ms y cada 250 ms durante la confirmación del regreso, sin monitor de FPS. El reproductor suspende los temporizadores de volumen al pausar. Si no se activa el bucle, terminar el fragmento deja la pista en silencio hasta una nueva entrada y regreso al menú.

La detección sigue siendo experimental. Tras una carga sin confirmación de conexión, el detector espera al menos 650 ms de retorno estable. Cuando hay conexión o teletransporte confirmado, el cambio a vertical por sí solo no basta. Se busca una señal adicional de salida y se esperan al menos 200 ms. Estos intervalos se suman al tiempo de consulta y al fundido de entrada. Otra carga cancela el regreso pendiente. Los registros pueden rotar, faltar o cambiar según el cliente. Si no se identifica el menú, puede mantenerse el silencio.

### Pruebas de música

- Ejecuta `python3 -B -m unittest discover -s tests` para validar recortes, fundidos, reinicio, continuación, cambios de experiencia y sesiones simuladas de una hora.
- Para probar Android tras compilar debug con JDK 17, define `ANDROID_DEBUG_STORE_PASSWORD` en tu entorno local para la clave de pruebas y ejecuta `bash tests/android/build-probe.sh` con SDK 35 y build-tools 34.0.0. Instala la app y el APK auxiliar con `adb install -r -t app/build/audio-test/probe.apk`. Ejecuta `adb shell am instrument -w com.zertax.rbxgraphics.audioprobe/com.zertax.rbxgraphics.AudioProbe` y retira el auxiliar con `adb uninstall com.zertax.rbxgraphics.audioprobe`. La prueba usa un WAV silencioso temporal y preferencias separadas.
- Para medir el volumen de la aplicación y los canales del mezclador sin grabar audio, añade `-e measure true` después de `am instrument -w`. Solo si se desea escuchar las dos notas de prueba, añade también `-e audible true`. La prueba emite los valores temporales en el resultado de la instrumentación, sin añadir registros al APK de usuario. La respuesta del mezclador no demuestra que una persona perciba el cambio.
- Prueba manual pendiente en Roblox con un archivo M4A local. Entra en dos experiencias seguidas, espera más de dos minutos y vuelve al menú. Repite con reinicio desactivado. Pulsa Inicio y comprueba que MusicService desaparece de `adb shell dumpsys activity services com.zertax.rbxgraphics`.

## Diagnóstico gráfico avanzado

Conecta ADB en Linux o autoriza Shizuku en Android. Abre una experiencia, vuelve a RbxGraphics y pulsa **Actualizar diagnóstico**. En Linux detén antes el monitor. La consulta lee Logcat con el PID de Roblox sin limpiar el registro, escribir configuraciones ni cerrar el juego. Actualiza manualmente después de cada cambio. La aplicación no guarda una copia de Logcat.

El panel muestra la última evidencia disponible de la vista gráfica. En Android, si Roblox cierra la vista al pasar a segundo plano, el panel identifica los datos de esa vista como históricos siempre que sigan en el registro del mismo proceso. Una nueva vista empieza sin datos heredados. El panel distingue errores de Shizuku o permisos, proceso ausente, Logcat vacío, ausencia de mensajes gráficos y errores de análisis. Si faltan mensajes individuales, algunos datos pueden quedar como **Desconocido**. También ocurre con formatos que el analizador aún no reconoce. El botón original de consulta de API sigue disponible.

- API, GPU y versión de controlador proceden de los mensajes de inicialización. El JSON expresa preferencias y queda fuera del diagnóstico.
- HQ y SuperHQ se evalúan por separado. La ausencia de una exclusión no confirma que estén activos.
- La resolución interna corresponde a los objetivos principales de la escena. El porcentaje calculado es 100 × píxeles internos / píxeles de la superficie. Se descarta el tamaño interno anterior si cambia la superficie.
- La memoria en MiB es la reportada por Roblox. El número de shaders corresponde al último paquete cargado. El nivel interno solo se muestra cuando aparece explícitamente en el intervalo 1–21.
- El soporte de MSAA en textura, el máximo reportado y las muestras activas se presentan por separado. Una extensión por sí sola no indica el número de muestras.
- Conserva `graphics.py` y `app/src/main/assets/graphics.rules` junto al proyecto Linux. Las reglas también se empaquetan como recurso en Android.

Para comprobar la paridad entre Python y Java, ejecuta `python3 -B -m unittest discover -s tests` con JDK 17. Las pruebas incluyen datos sintéticos y no requieren archivos del teléfono. Los ejemplos reproducen los formatos observados en el G54.

## A. Probar desde Linux Mint (sin Android Studio)

1. Extrae el ZIP. Abre la carpeta `RbxGraphics` en la terminal.
2. Verifica `adb devices`. Debe aparecer exactamente un teléfono autorizado, en estado `device`. Python 3 y Tkinter deben estar instalados. Si falta Tkinter o ADB: `sudo apt install python3-tk adb`.
3. Ejecuta `python3 desktop.py --self-test` para verificar los cálculos locales y luego `python3 desktop.py`.
4. Pulsa **Conectar ADB**. El dispositivo debe estar frío y sin avisos térmicos. Selecciona un perfil o modifica tus ajustes. **Aplicar y cerrar Roblox** pide confirmación, guarda una copia privada del JSON anterior para ese teléfono, escribe el nuevo archivo y verifica su contenido. Luego **Abrir Roblox**.
5. Con un juego abierto, **Iniciar monitor** lee los fotogramas presentados usando SurfaceFlinger (detección automática de la capa) y la temperatura de batería. Es independiente del log de Roblox. **Detener monitor** antes de cambiar parámetros. Los valores son estimaciones sobre las últimas 25 marcas válidas, no FPS instantáneos exactos. La media/mín/máx son estadísticas de ventanas muestreadas.
6. **Restaurar copia original** devuelve los contenidos que había antes del primer cambio; si no había archivo, lo elimina. No elimina datos de la app ni sus partidas. La copia se conserva en `~/.config/rbxgraphics/` hasta una restauración exitosa.

La interfaz de Linux es un programa de escritorio, no una ventana flotante del teléfono. Se puede usar para investigar y validar la lógica antes de instalar Android Studio.

## B. Compilar Android desde el código fuente

Requisitos: Android Studio, JDK 17, Android SDK 35, Android Gradle Plugin 8.7.3 y Gradle 8.9. Android 8+ en teoría; Shizuku mediante depuración inalámbrica requiere Android 11+ (el Moto G54 cumple). Para obtener Android Studio: https://developer.android.com/studio . Shizuku: https://shizuku.rikka.app/download/ .

1. Abre la carpeta `RbxGraphics` desde Android Studio, no la subcarpeta `app`. Si solicita la ruta de Gradle, selecciona una instalación de Gradle 8.9. Usa la instalación local de Gradle 8.9. Con Gradle 8.9 instalado puedes generar el wrapper con `gradle wrapper --gradle-version 8.9`.
2. Deja que sincronice el proyecto y descargue las dependencias de Google y Maven Central. Instala Android SDK Platform 35 desde SDK Manager. Selecciona JDK 17 en Gradle JDK.
3. Build > Build APK(s), o `gradle :app:assembleDebug`. El APK de depuración debería estar en `app/build/outputs/apk/debug/app-debug.apk`. Si Android Studio reporta un error, guarda el mensaje exacto.
4. Instala el APK de depuración en tu propio dispositivo autorizado (`adb install -r app/build/outputs/apk/debug/app-debug.apk`). Inicia Shizuku sin root con su guía oficial. Autoriza RbxGraphics desde la app. No requiere desbloquear el bootloader, root ni desactivar las protecciones del teléfono.
5. Aplica los ajustes como en la versión PC. Para el contador flotante, concede el permiso de superposición y notificaciones al solicitarlo, luego vuelve a activar el monitor. La notificación persistente tiene botones Mostrar/Ocultar y Detener. El contador aparece encima de otras apps; puedes arrastrarlo desde su propio recuadro y su última posición se conserva. Solo su recuadro captura toques; fuera de él, se puede jugar normalmente. Ocultarlo mantiene el monitoreo; Detener lo finaliza. Si la superposición no aparece o el sistema no da acceso a los datos, usa el monitor ADB de Linux como alternativa.
6. Si el monitor se detiene por temperatura, cierra Roblox, desconecta el cable si está cargando y deja que el teléfono se enfríe. El umbral de 45 °C se usa como margen preventivo para la temperatura de batería; no mide la temperatura de la GPU ni sustituye los límites de Android. No se desactiva el control térmico del fabricante.

## Cómo funciona

- Interfaz de Android: `MainActivity.java` (perfiles, opciones, estado, temperatura y copia de seguridad). Diseño original oscuro con acentos verde menta.
- Permiso explícito: `Bridge.java` conecta con el UserService de Shizuku sin root. La interfaz AIDL solo expone operaciones fijas; no ejecuta comandos arbitrarios.
- Cambios: `GraphicsService.java` crea JSON con parámetros de prueba, escribe exclusivamente `/data/local/tmp/ClientAppSettings.json`, verifica y cierra `com.roblox.client`. El archivo puede ser ignorado por ciertas versiones/dispositivos. **Escribirlo no garantiza que el cliente aplique cada opción.**
- Monitor: `MonitorService.java` detecta cuándo aparecen cuadros nuevos, calcula FPS, frametime y estadísticas con `FrameMath.java`, y muestra una overlay que puede detenerse desde la notificación. Se detiene preventivamente cuando la batería llega a 45 °C.
- En Linux: `desktop.py` utiliza ADB con las mismas configuraciones, respaldo por dispositivo y cálculo de tiempos de presentación, sin dependencias extra fuera de Tkinter.

## Objetivo FPS (experimental)

La referencia RbxFPS 1.0.0 utiliza el campo numérico `DFIntTaskSchedulerTargetFps` en el mismo JSON. Implementación propia mediante el servicio existente, sin reflexión, root ni ejecución de código ajeno. Opciones: Original (omite la clave), 60, 90 y 120. Todos los perfiles vuelven a Original; es un ajuste explícito. Se mantienen el resto de las opciones y la copia de seguridad. La lista publicada por Roblox no incluye la clave: el cliente puede ignorarla. No se intenta eludir esa restricción. Verificar con el monitor y, si aparece en Roblox, preferir su ajuste oficial de máximo de FPS. Si el teléfono alcanza 45 °C de batería o se siente demasiado caliente, cerrar el juego y dejar enfriar. No usar la opción para forzar FPS mientras se carga o se sobrecalienta.

Referencia del método: RbxFPS 1.0.0, Lily Ross, licencia MIT (archivo fuente aportado por el usuario); no se ha copiado su implementación ni interfaz.

## Calidad geométrica CSG (LOD)

Roblox incluye cuatro parámetros CSG de distancia de detalle en su lista oficial publicada. Las opciones usan los siguientes valores propuestos (no son valores oficiales ni resultados comprobados):

| Selector | Base | L12 | L23 | L34 |
|---|---:|---:|---:|---:|
| Original | omitido | omitido | omitido | omitido |
| Reducción moderada | 125 | 250 | 375 | 500 |
| Reducción alta | 50 | 100 | 150 | 200 |

Los cuatro campos corresponden al prefijo `DFIntCSGLevelOfDetailSwitchingDistance`; los valores se escriben como enteros. Los perfiles mantienen LOD original por defecto. Se pretende probar si las uniones CSG se simplifican a menor distancia; no controla todos los MeshParts, terreno, texturas ni distancia de renderizado general. La semántica interna exacta y el efecto en Android requieren mediciones. Para volver atrás sin cambiar los demás ajustes, selecciona LOD Original y aplica.

Skyboxes: la vía oficial utiliza un objeto Sky en Lighting de una experiencia de Roblox Studio. No se encontró una opción global de texturas de skybox en la lista local oficial; RbxGraphics conserva el cielo gris, sin modificar recursos del cliente ni inyectar código. Documentación: https://create.roblox.com/docs/environment/skybox

## Perfiles
| Perfil | API | Césped máximo | Otros |
|---|---|---:|---|
| Rendimiento | Vulkan | 0 | Cielo gris activado; MSAA y texturas originales |
| Equilibrado | Vulkan | 40 studs (mín. 20) | Original |
| Original | Automática | Sin override | Sin overrides; no es igual a restaurar el respaldo |

Los perfiles son propuestas basadas en el Moto G54; no garantizan FPS en otros teléfonos. El regulador 0–300 genera mínimo = máximo/2; valor 0 desactiva el césped del terreno. No afecta mallas o vegetación personalizada de cada mapa.

## Alcance y resultados
- Pendiente o fuera del alcance: calidad FRM (nivel efectivo sin verificar), reflejos del agua, HQ/SuperHQ shaders y skyboxes personalizados en juegos ajenos. No se implementan bypasses ni modificaciones del APK.
- El monitor requiere permisos de shell. Algunos Android pueden denegar `dumpsys`, no exponer la capa o devolver ceros. No se fingirán mediciones cuando no hay datos.
- La configuración actual y el respaldo son independientes entre el escritorio y Android; no alternes ambos sin restaurar primero si quieres mantener una única copia de seguridad.

## Compilación de distribución

Con JDK 17, Android SDK 35 y Gradle 8.9, ejecuta `gradle :app:test :app:lintDebug :app:lintRelease :app:assembleDebug :app:assembleRelease`. El artefacto de distribución queda en `app/build/outputs/apk/release/app-release-unsigned.apk`. El responsable del proyecto firma fuera del repositorio con `apksigner`, verifica el certificado y genera la suma SHA-256. Las compilaciones de desarrollo se mantienen separadas.

## Pruebas
`python3 desktop.py --self-test` y `python3 tests/test_desktop.py` comprueban las opciones, selección de capa, cálculo FPS, copia/restauración y protección térmica mediante ADB simulado. No requieren un teléfono. Pruebas equivalentes para el cálculo Java están en `tests/FrameMathTest.java` (requieren `javac`).

## Referencias técnicas
- FastFlags: https://devforum.roblox.com/t/allowlist-for-local-client-configuration-via-fast-flags/3966569/
- API Shizuku: https://github.com/RikkaApps/Shizuku-API
- Overlay Android: https://developer.android.com/reference/android/Manifest.permission#SYSTEM_ALERT_WINDOW
- Compatibilidad de Gradle: https://developer.android.com/build/releases/about-agp
