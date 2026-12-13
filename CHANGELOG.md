# Historial de cambios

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
