# Importación y persistencia de JSON en RbxGraphics 0.1.8 Alpha

## Causa

El APK instalado en el Moto G54 tenía el mismo nombre y código de versión que la compilación con el editor JSON. Su hash coincidía con el APK de audio de transición. En aquella compilación, la tarjeta JSON aún no existía. La prueba anterior se había efectuado en una app temporal con otro identificador. Por eso no demuestra que el editor estuviera instalado en la app habitual. No se observó una condición de interfaz o de permisos que ocultara la tarjeta en la compilación con el editor.

| APK | SHA-256 |
| --- | --- |
| Inicial en el Moto G54, compilación de audio | `be1459e248066d02a80aa9f1bf90dd4acf92599dcffa155ca0da5de24242be3c` |
| Compilación anterior con editor JSON | `33538b051e0ceb06be5ad48ed30b67d3dbc08e97605429e42a14fca3e5597c6c` |
| Compilación instalada con JSON persistente | `e19054d1a6cd9a3ab2370c4f668c3dc6ed12fedf8fb28edbf97696d845df306a` |

La actualización se instaló con ADB inalámbrico mediante reemplazo de la app existente. La fecha de primera instalación se mantuvo y el certificado se comparó con el del APK de la compilación anterior. Android confirmó `0.1.8-alpha` con `versionCode 9`.

## Cómo se guarda

Importar desde el selector de Android o pegar texto guarda en las preferencias privadas el último JSON válido y filtrado. Un documento rechazado no sustituye ese borrador. **Abrir JSON guardado** recupera el borrador después de cerrar y volver a iniciar la app. **Aplicar JSON** sigue siendo un paso explícito y afecta al archivo activo. **Restaurar copia original** recupera el archivo anterior y deja disponible el borrador. Se comprobó la persistencia al detener y reiniciar el proceso de la aplicación. No se reinició el teléfono.

## Revisión de FastFlags

La [lista pública de Roblox](https://devforum.roblox.com/t/allowlist-for-local-client-configuration-via-fast-flags/3966569/) se volvió a comprobar y las 18 claves de la copia local coinciden con el anuncio. En el archivo de prueba, `DFIntTaskSchedulerTargetFps`, `FFlagGameBasicSettingsFramerateCap5`, `FFlagEnableAndroidVsync` y `FFlagTaskSchedulerLimitTargetFpsTo2402` quedaron fuera de la lista y del resultado. `FFlagDebugGraphicsPreferD3D11` figura en la lista, pero es incompatible con Android. El valor `3` de `FIntDebugForceMSAASamples` se excluyó por estar fuera de los valores admitidos por el validador de RbxGraphics. La validación local no garantiza eficacia ni ausencia de sanciones.

## Verificación

Pasaron 25 pruebas automatizadas y la compilación de Android. Lint informó 0 errores y 16 advertencias. En el Moto G54 se importó un archivo mediante el selector oficial, se comprobó el filtrado, se forzó el cierre del proceso y se volvió a abrir el borrador. Se exportó el JSON mediante el selector oficial y se comparó su contenido con la vista previa.

La instalación habitual tenía una copia original pendiente. Se preservó esa copia y se hizo la prueba de escritura en una app temporal con identificador distinto, un archivo privado y sin cerrar Roblox. Se aplicó el JSON filtrado, se confirmó que seguía activo tras reiniciar el proceso y se restauraron los bytes originales desde la interfaz. La copia temporal se desinstaló. El SHA-256 del archivo activo en producción se mantuvo en `24eb8375bf1059cca352d9e36e9c9d6581a877ba1e204a3a30dc4516b789f7ff`.

Se verificó la lectura del archivo activo por Shizuku en la app oficial. El borrador final contiene los ajustes originales del usuario en formato filtrado. Se retiraron los archivos de prueba del teléfono. La batería terminó a 35 °C y se conservaron las protecciones térmicas.
