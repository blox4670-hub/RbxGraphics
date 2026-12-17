# Shizuku en el Tecno con Android 16

El equipo conectado por ADB se identifica como TECNO LJ6 (POVA 7), con Android 16 (API 36). El diagnóstico inicial se hizo con RbxGraphics 0.1.7-alpha y Shizuku 13.6.0 iniciado por ADB. Shizuku envió el Binder a RbxGraphics, el cliente se adjuntó al servidor y Android informó que el permiso estaba concedido. El manifiesto fusionado declara `ShizukuProvider`, su permiso de acceso y la compatibilidad con la API V3.

Al intentar iniciar `GraphicsService`, Logcat registró `ShizukuServiceStarter: unable to start service` y una `NullPointerException` en `android.app.LoadedApk.makeApplicationInner`. El servicio gráfico quedó sin iniciar. La misma excepción se ha reportado en [dispositivos Transsion con Shizuku 13.6.0](https://github.com/RikkaApps/Shizuku/issues/2048) y [otros equipos con Android 16](https://github.com/RikkaApps/Shizuku/issues/2561).

RbxGraphics 0.1.8-alpha distingue el Binder ausente, la espera de respuesta, el permiso pendiente, la conexión al servicio gráfico y los errores. Si el Binder de Shizuku responde y el permiso está concedido, la app espera diez segundos a que llegue el Binder del servicio gráfico. Si el intento caduca, indica que Shizuku está activo pero que el servicio gráfico no respondió. El botón **Conectar / autorizar Shizuku** permite volver a intentarlo. Las funciones que usan el servicio gráfico requieren que este arranque.

Para comprobar una nueva versión se pueden consultar las etiquetas `RbxShizuku`, `ShizukuServiceStarter` y `UserServiceManager` en Logcat. La versión más reciente disponible al revisar las [publicaciones oficiales de Shizuku](https://github.com/RikkaApps/Shizuku/releases) era 13.6.0.

## Verificación de 0.1.8-alpha

La compilación firmada oficialmente (`versionCode 9`) se instaló en el Tecno mediante ADB inalámbrico como actualización. Se conservaron la fecha de primera instalación y el permiso de Shizuku, y el SHA-256 instalado coincidió con el APK local. Se verificó en pantalla el aviso de servicio gráfico sin respuesta. Al pulsar **Conectar**, Logcat registró un nuevo arranque del servicio y la misma excepción de Shizuku. La batería estaba a 38 °C al consultar la pantalla.

Pasaron las 25 pruebas automatizadas del proyecto y una simulación de la recepción del Binder, permisos, expiración, respuestas tardías y reconexión. La compilación terminó y Lint informó 0 errores y 16 advertencias. El Moto G54 no estaba conectado para una comprobación física de esta compilación.

## Revisión del 16 de diciembre de 2026

La página oficial de publicaciones sigue identificando 13.6.0 como la versión más reciente y la incidencia de Transsion describe el mismo fallo. No se ha confirmado una corrección publicada. Las funciones de revisión y exportación local de JSON, las preferencias, el historial y las vistas previas de audio están disponibles sin el servicio gráfico. El arranque de `GraphicsService`, el monitor, la aplicación de ajustes, los diagnósticos y la detección del menú requieren un Shizuku compatible. [Publicaciones oficiales de Shizuku](https://github.com/RikkaApps/Shizuku/releases).
