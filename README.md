# RbxGraphics · 0.1.5 alpha
**Proyecto de Zertax para personalizar gráficos de Roblox y medir rendimiento.**

Dos formas de probar la misma idea. La versión de Linux usa los comandos ADB que ya funcionaron en el Moto G54; la versión nativa Android usa Shizuku (UID del shell) y una superposición opcional. El código Android aún debe compilarse y probarse en un teléfono real. No se incluye APK. No se modifica el cliente ni se instala un ejecutor. No es un producto oficial de Roblox.

## Diagnóstico gráfico avanzado · 0.1.5 Alpha

Conecta ADB en Linux o autoriza Shizuku en Android. Abre una experiencia, vuelve a RbxGraphics y pulsa **Actualizar diagnóstico**. En Linux detén antes el monitor. La consulta lee Logcat con el PID de Roblox sin limpiar el registro, escribir configuraciones ni cerrar el juego. Actualiza manualmente después de cada cambio. La aplicación no guarda una copia de Logcat.

El panel muestra la última evidencia disponible de la vista gráfica. En Android, si Roblox cierra la vista al pasar a segundo plano, el panel identifica los datos de esa vista como históricos siempre que sigan en el registro del mismo proceso. Una nueva vista empieza sin datos heredados. El panel distingue errores de Shizuku o permisos, proceso ausente, Logcat vacío, ausencia de mensajes gráficos y errores de análisis. Si faltan mensajes individuales, algunos datos pueden quedar como **Desconocido**. También ocurre con formatos que el analizador aún no reconoce. El botón original de consulta de API sigue disponible.

- API, GPU y versión de controlador proceden de los mensajes de inicialización. El JSON expresa preferencias y queda fuera del diagnóstico.
- HQ y SuperHQ se evalúan por separado. La ausencia de una exclusión no confirma que estén activos.
- La resolución interna corresponde a los objetivos principales de la escena. El porcentaje calculado es 100 × píxeles internos / píxeles de la superficie. Se descarta el tamaño interno anterior si cambia la superficie.
- La memoria en MiB es la reportada por Roblox. El número de shaders corresponde al último paquete cargado. El nivel interno solo se muestra cuando aparece explícitamente en el intervalo 1–21.
- El soporte de MSAA en textura, el máximo reportado y las muestras activas se presentan por separado. Una extensión por sí sola no indica el número de muestras.
- Conserva `graphics.py` y `app/src/main/assets/graphics.rules` junto al proyecto Linux. Las reglas también se empaquetan como recurso en Android.

Para comprobar la paridad entre Python y Java, ejecuta `python3 -B -m unittest discover -s tests` con JDK 17 y la captura local `diagnostico.txt`. La prueba de Vulkan usa registros simulados.

## A. Probar desde Linux Mint (sin Android Studio)

1. Extrae el ZIP. Abre la carpeta `RbxGraphics` en la terminal.
2. Verifica `adb devices`. Debe aparecer exactamente un teléfono autorizado, en estado `device`. Python 3 y Tkinter deben estar instalados. Si falta Tkinter o ADB: `sudo apt install python3-tk adb`.
3. Ejecuta `python3 desktop.py --self-test` para verificar los cálculos locales y luego `python3 desktop.py`.
4. Pulsa **Conectar ADB**. El dispositivo debe estar frío y sin avisos térmicos. Selecciona un perfil o modifica tus ajustes. **Aplicar y cerrar Roblox** pide confirmación, guarda una copia privada del JSON anterior para ese teléfono, escribe el nuevo archivo y verifica su contenido. Luego **Abrir Roblox**.
5. Con un juego abierto, **Iniciar monitor** lee los fotogramas presentados usando SurfaceFlinger (detección automática de la capa) y la temperatura de batería. Es independiente del log de Roblox. **Detener monitor** antes de cambiar parámetros. Los valores son estimaciones sobre las últimas 25 marcas válidas, no FPS instantáneos exactos. La media/mín/máx son estadísticas de ventanas muestreadas.
6. **Restaurar copia original** devuelve los contenidos que había antes del primer cambio; si no había archivo, lo elimina. No elimina datos de la app ni sus partidas. La copia se conserva en `~/.config/rbxgraphics/` hasta una restauración exitosa.

La interfaz de Linux es un programa de escritorio, no una ventana flotante del teléfono. Se puede usar para investigar y validar la lógica antes de instalar Android Studio.

## B. Aplicación Android (proyecto fuente; aún no compilado en este entorno)

Requisitos: Android Studio, JDK 17, Android SDK 35, Android Gradle Plugin 8.7.3 y Gradle 8.9. Android 8+ en teoría; Shizuku mediante depuración inalámbrica requiere Android 11+ (el Moto G54 cumple). Para obtener Android Studio: https://developer.android.com/studio . Shizuku: https://shizuku.rikka.app/download/ .

1. Abre la carpeta `RbxGraphics` desde Android Studio, no la subcarpeta `app`. Si solicita la ruta de Gradle, selecciona una instalación de Gradle 8.9. No se incluye `gradlew` porque el entorno no tenía Gradle ni SDK y no se pudieron generar los archivos oficiales del wrapper. Con Gradle 8.9 instalado puedes generar el wrapper con `gradle wrapper --gradle-version 8.9`.
2. Deja que sincronice el proyecto y descargue las dependencias de Google y Maven Central. Instala Android SDK Platform 35 desde SDK Manager. Selecciona JDK 17 en Gradle JDK.
3. Build > Build APK(s), o `gradle :app:assembleDebug`. El APK de depuración debería estar en `app/build/outputs/apk/debug/app-debug.apk`. No está precompilado ni validado en hardware; si Android Studio reporta un error, guarda el mensaje exacto.
4. Instala el APK de depuración en tu propio dispositivo autorizado (`adb install -r app/build/outputs/apk/debug/app-debug.apk`). Inicia Shizuku sin root con su guía oficial. Autoriza RbxGraphics desde la app. No requiere desbloquear el bootloader, root ni desactivar las protecciones del teléfono.
5. Aplica los ajustes como en la versión PC. Para el contador flotante, concede el permiso de superposición y notificaciones al solicitarlo, luego vuelve a activar el monitor. La notificación persistente tiene botones Mostrar/Ocultar y Detener. El contador aparece encima de otras apps; puedes arrastrarlo desde su propio recuadro y su última posición se conserva. Solo su recuadro captura toques; fuera de él, se puede jugar normalmente. Ocultarlo mantiene el monitoreo; Detener lo finaliza. Si la superposición no aparece o el sistema no da acceso a los datos, usa el monitor ADB de Linux como alternativa.
6. Si el monitor se detiene por temperatura, cierra Roblox, desconecta el cable si está cargando y deja que el teléfono se enfríe. El umbral de 45 °C se usa como margen preventivo para la temperatura de batería; no mide la temperatura de la GPU ni sustituye los límites de Android. No se desactiva el control térmico del fabricante.

## Cómo funciona

- Interfaz de Android: `MainActivity.java` (perfiles, opciones, estado, temperatura y copia de seguridad). Diseño original oscuro con acentos verde menta.
- Permiso explícito: `Bridge.java` conecta con el UserService de Shizuku sin root. La interfaz AIDL solo expone operaciones fijas; no ejecuta comandos arbitrarios.
- Cambios: `GraphicsService.java` crea JSON con parámetros permitidos, escribe exclusivamente `/data/local/tmp/ClientAppSettings.json`, verifica y cierra `com.roblox.client`. El archivo puede ser ignorado por ciertas versiones/dispositivos. **Escribirlo no garantiza que el cliente aplique cada opción.**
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
- Confirmado en pruebas ADB anteriores del Moto G54: selección Vulkan/OpenGL, cielo gris, distancia de césped, eliminación del césped, lectura de FPS y frametime.
- Experimental: MSAA y texturas. No se pudo confirmar que se apliquen, por eso aparecen separados y no se activan por defecto.
- Pendiente o fuera del alcance: calidad FRM (no produjo el nivel solicitado), reflejos del agua, HQ/SuperHQ shaders y skyboxes personalizados en juegos ajenos. No se implementan bypasses ni modificaciones del APK.
- Lecturas observadas en Realistic Landscape: Vulkan con césped ~12,46 FPS; OpenGL sin césped ~13,31 FPS; Vulkan sin césped ~20,38 FPS, con pocas muestras y sin un benchmark controlado definitivo. Monitor ADB: 16,4–30,1 FPS. La prueba se interrumpió por temperatura de 50 °C (sensor no confirmado).
- El monitor requiere permisos de shell. Algunos Android pueden denegar `dumpsys`, no exponer la capa o devolver ceros. No se fingirán mediciones cuando no hay datos.
- La configuración actual y el respaldo son independientes entre el escritorio y Android; no alternes ambos sin restaurar primero si quieres mantener una única copia de seguridad.

## Pruebas
`python3 desktop.py --self-test` y `python3 tests/test_desktop.py` comprueban las opciones, selección de capa, cálculo FPS, copia/restauración y protección térmica mediante ADB simulado. No requieren un teléfono. Pruebas equivalentes para el cálculo Java están en `tests/FrameMathTest.java` (requieren `javac`).

## Referencias técnicas
- FastFlags: https://devforum.roblox.com/t/allowlist-for-local-client-configuration-via-fast-flags/3966569/
- API Shizuku: https://github.com/RikkaApps/Shizuku-API
- Overlay Android: https://developer.android.com/reference/android/Manifest.permission#SYSTEM_ALERT_WINDOW
- Compatibilidad de Gradle: https://developer.android.com/build/releases/about-agp
