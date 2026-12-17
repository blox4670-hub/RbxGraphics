# Historial de cambios

## 0.1.8-alpha · Android · versión 9 · prerelease

- Validación local de la compilación firmada. Se comprobó el retorno de música desde Prison Life, el benchmark de 30 segundos guardado y el diagnóstico histórico de Vulkan. Las pruebas recientes del audio, preferencias y JSON se conservan junto con el informe de RAM y las limitaciones de compatibilidad en `ESTADO_PROYECTO.md`.
- Confirmación explícita antes de aplicar JSON personalizado, con aviso de riesgos y opciones Cancelar y Aceptar y aplicar en los tres idiomas.
- Corrección del audio al salir de Roblox. El servicio conserva el fundido de salida configurado y libera ambos reproductores al terminar. La detección en espera suspende el sondeo con la pantalla apagada o bloqueada.
- Orientación de Roblox independiente y experimental, con cuatro modos y restauración al salir del juego.
- Detección de FastStrap y modo de solo lectura para evitar conflictos al escribir el JSON o reiniciar Roblox.
- Perfiles compartibles como texto y archivos JSON. La vista previa filtrada aparece antes de guardar el borrador importado.
- Detección opcional de Roblox al abrirlo desde su propio icono. La notificación permite detener la espera. Entre aperturas se liberan el reproductor y el foco de audio.
- Navegación adaptable en seis secciones. La app guarda la orientación elegida y ofrece un modo automático. Los controles abiertos se conservan al girar la pantalla.
- Importación y exportación de configuraciones JSON en Android, con revisión local y detección de duplicados. Lista oficial revisada el 15 de diciembre de 2026. El último borrador guardado se puede volver a abrir después de reiniciar la app.
- Se retiran el objetivo experimental de FPS de Linux y el cambio temporal a Game Mode estándar de Android. Se conservan contador, benchmark e historial.
- La conexión con Shizuku distingue la espera del Binder, la autorización y los fallos de comunicación. Si Shizuku responde y el servicio gráfico no arranca, la app informa de ese estado y permite reintentar. [Diagnóstico en Tecno con Android 16](docs/shizuku-tecno.md).

- Audio de transición experimental al entrar en una experiencia. El editor permite usar un fragmento de la canción del menú o importar otro archivo, elegir inicio, fin, volumen y fundidos, y escuchar una vista previa.
- Fundido cruzado experimental de potencia constante, configurable entre 0 y 5 segundos, con 2 segundos de inicio. La transición se prepara por adelantado y comparte el foco de audio con la música del menú. Los fundidos del fragmento siguen respetando el inicio y el fin elegidos.
- Los ajustes de textura siguen siendo experimentales. Las mediciones en Moto G54 no demostraron una reducción visible reproducible.

## 0.1.7-alpha · Android · versión 8

- Reducción automática experimental durante la carga, configurable del 0 al 100 % con 20 % inicial. Fundido completo al entrar, pausa inmediata ante llamadas y control manual para Momentos desde la notificación.
- En Momentos, Android puede mantener el reproductor activo durante las pausas. La reducción automática depende de señales de foco o de carga y puede no activarse al reproducir un video.
- Confirmación más rápida del regreso al menú mediante eventos filtrados de Logcat. La actividad de audio de Roblox complementa Logcat.
- Acceso directo personalizable con nombre, imagen y sonido de hasta tres segundos para aplicar el perfil guardado y abrir Roblox.
- Benchmark de 30, 60 o 120 segundos con pausa táctil y exclusión de cargas detectadas. FPS, tiempos entre fotogramas, 1 % Low, 0,1 % Low, microtirones, batería y RAM.
- Gráfica comparativa, historial local de 20 pruebas y exportación de resúmenes CSV.
- Selector de español, inglés y portugués de Brasil.
- Reconocimiento de variantes de OpenGL ES y Vulkan. Conservación temporal de señales gráficas durante el monitoreo.
- Se retira el selector de FPS. En el Moto G54 no se aplicaron en caliente los límites de 30 y 40 FPS. Los de 60 y 120 FPS siguen sin confirmar. Texturas y MSAA siguen sin evidencia concluyente. La opción sin límite adicional permite usar y restaurar temporalmente el modo estándar de Android.
- Extremos de FPS por ventanas, distinción de registros antiguos en el historial y CSV, confirmación manual cuando falta la señal de entrada y exclusión mutua entre monitor y benchmark.

## 0.1.6-alpha · versión 7 · prepublicación

### Novedades

- Música local al abrir Roblox, con vista previa, selección del inicio y fin, volumen, bucle, fundidos de 0 a 5 segundos y opción de reiniciar o continuar al volver al menú.
- Detección experimental de carga, entrada y regreso mediante Shizuku. Botón de parada y acción en la notificación.
- Icono Alpha adaptativo y recursos por densidad que conservan el distintivo dentro de la zona segura.
- Comparación del diagnóstico antes y después de aplicar cambios. Se distinguen ajustes guardados y datos observados.

### Correcciones

- Lectura de la superficie Vulkan, las capacidades HQ y MSAA, el atlas del terreno y los valores explícitos de calidad. El analizador extrae el nivel numérico de la telemetría sin guardar la consulta completa.
- El contador Android descarta marcas de presentación repetidas, antiguas y no válidas.
- La vista previa y la reproducción de inicio comparten el manejo del foco de audio y los fundidos. Se eliminó el límite fijo de espera para volver al menú.
- Las pruebas de escritorio y Java incluyen ejemplos sintéticos independientes de los registros privados.

### Compatibilidad y limitaciones

- Se mantienen los perfiles, el respaldo y restauración de ajustes, el monitor flotante y la protección térmica de batería a 45 °C.
- Los FPS dependen de SurfaceFlinger. La disponibilidad de datos de Logcat y los ajustes que acepta Roblox varían por versión y dispositivo. Consulta la [clasificación de ajustes](README.md#estado-de-los-ajustes-gráficos).
- La detección del menú puede fallar en experiencias verticales o si faltan eventos. La pérdida de foco puede interrumpir un fundido.
- **Cambio de firma desde 0.1.5 Alpha.** Android no permite actualizar directamente entre firmas distintas. Antes de desinstalar la versión anterior, restaura los ajustes originales de Roblox desde esa versión y anota tus preferencias. La desinstalación borra los ajustes y el respaldo privado de RbxGraphics. Después instala el APK firmado de 0.1.6 Alpha.
- MSAA, calidad de texturas y distancias LOD de CSG son experimentales. Guardar un valor no confirma que el motor lo aplique. El objetivo de FPS puede ignorarse.
