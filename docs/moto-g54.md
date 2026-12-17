# Diagnóstico del Moto G54 · 0.1.6-alpha

El 12 de diciembre de 2026 se probó Roblox 2.749.1427 por ADB en un Moto G54 5G. El procesador se identifica como MT6855V/AZA y la GPU como PowerVR BXM-8-256. Las dos primeras series corresponden al menú de Roblox. No se deben extrapolar a los FPS ni a la calidad de una experiencia.

## Comparación reproducible

Se leyó el JSON original, se comprobó que Roblox estaba cerrado y se inició cada muestra en un proceso nuevo. Cada fila cambia una única clave respecto a la anterior. Se tomó Logcat del PID después de unos 11 segundos, sin borrar el búfer. Se cerró el proceso entre muestras y se comprobó la restauración byte por byte. Se interrumpiría la serie con una alerta térmica o batería a 43 °C. La aplicación conserva su protección de 45 °C. Las mediciones de batería de la primera serie fueron de 37 °C.

| Paso | Único cambio | API observada | Objetivo de escena | Shaders del paquete |
|---|---|---|---|---|
| A | Configuración inicial | Vulkan | 965 × 2146 | 1607 |
| B | DFIntTextureQualityOverride de 0 a 3 | Vulkan | 965 × 2146 | 1607 |
| C | DFIntTextureQualityOverride de 3 a 0 | Vulkan | 965 × 2146 | 1607 |
| D | FIntDebugForceMSAASamples en 4 | Vulkan | 965 × 2146 | 1607 |
| E | Retirar FIntDebugForceMSAASamples | Vulkan | 965 × 2146 | 1607 |
| F | FFlagDebugGraphicsPreferVulkan de True a False | Vulkan | 965 × 2146 | 1607 |
| G | FFlagDebugGraphicsPreferOpenGL de False a True | OpenGL ES 3.2 | 965 × 2146 | 1335 |

Al inicio, Vulkan estaba solicitado, OpenGL desactivado y DFFlagTextureQualityOverrideEnabled en True con nivel 0. En A se cerró la vista después de la inicialización. Sus valores son históricos. Las repeticiones C y E confirman esos datos. La superficie vertical observada en ambos motores fue de 1080 × 2400. El objetivo usa el 79,9 % de sus píxeles, equivalente a cerca del 89,4 % por eje. La captura anterior en horizontal fue de 2146 × 965 sobre 2400 × 1080.

## Segunda serie con texturas originales

Tras restaurar la configuración inicial, se cambió únicamente DFFlagTextureQualityOverrideEnabled a False. Se hicieron cuatro arranques con Vulkan. El primero sirvió de referencia sin nivel forzado. En los siguientes se cambió únicamente DFIntDebugFRMQualityLevelOverride a 1, 21 y 1 respectivamente. Esta prueba temporal usa una clave de la lista publicada y no añade un control FRM a la aplicación.

En los cuatro casos se observó la misma superficie (1080 × 2400), objetivo interno (965 × 2146), atlas de terreno (4096 × 2048) y paquete de 1607 shaders. No apareció el nivel interno efectivo, la calidad activa de textura ni el número de muestras MSAA. No se puede distinguir entre una clave ignorada y un cambio que no afecta a estos indicadores del menú. La batería osciló entre 37 y 38 °C. Al terminar, la huella SHA-256 del JSON volvió a coincidir con la del archivo inicial. Android indicó estado térmico 0.

## Límites observados

- Vulkan 1.1.170, controlador 1.473.1398 (6133110). El perfil PowerVR del motor indica `supportsHQShaders=false` y `supportsTextureMSAA=false`. SuperHQ no se declaró. El número de muestras activo sigue sin conocerse.
- OpenGL ES 3.2, compilación 1.15@6133110. El motor excluyó explícitamente HQ y SuperHQ para este modelo y GPU. Las extensiones de renderizado multimuestreo a textura indican capacidad. Falta un contador de muestras activo.
- En Vulkan, `adb shell cmd gpu vkjson` devuelve 15 para framebufferColorSampleCounts, framebufferDepthSampleCounts y sampledImageColorSampleCounts. Según [Khronos](https://docs.vulkan.org/refpages/latest/refpages/source/VkSampleCountFlagBits.html) la máscara contiene 1, 2, 4 y 8 muestras. Hay restricciones por formato y uso. También se observaron maxImageDimension2D de 16384 y maxSamplerAnisotropy de 16. Son límites de la implementación.
- La [arquitectura PowerVR](https://www.imaginationtech.com/products/gpu/graphics-architecture/) renderiza por bloques. No hay una medición que atribuya el problema a falta de potencia, ancho de banda o temperatura. Vulkan reportó memoria unificada y fijó caps.videoMemory en 67108864 bytes. Esos 64 MiB son un valor del motor y no miden la memoria física disponible.
- El atlas del terreno observado en Vulkan fue de 4096 × 2048. Las dimensiones de un atlas, los shaders cargados y la resolución interna no determinan la calidad efectiva de cada textura. El número de shaders tampoco sirve para elegir la API más rápida.

## FastFlags y decisión de uso

- **Efecto observado**. Con ambas preferencias inicialmente en False, activar únicamente FFlagDebugGraphicsPreferOpenGL cambió la API. Vulkan ya era la elección automática en F. No se aisló un efecto adicional de FFlagDebugGraphicsPreferVulkan en esta serie.
- **Pruebas anteriores**. El proyecto documenta resultados visuales para FFlagDebugSkyGray y el césped. Queda por separar el efecto individual de FIntFRMMinGrassDistance y FIntFRMMaxGrassDistance en esta versión.
- **Ignorada según la lista publicada**. DFIntTaskSchedulerTargetFps no aparece en la [lista de Roblox](https://devforum.roblox.com/t/allowlist-for-local-client-configuration-via-fast-flags/3966569/). Roblox indica que ignora claves fuera de ella. No se comprobó un rechazo explícito de esta clave en el registro de Android.
- **Sin confirmación de aplicación**. DFFlagTextureQualityOverrideEnabled, DFIntTextureQualityOverride, FIntDebugForceMSAASamples y las cuatro distancias DFIntCSGLevelOfDetailSwitchingDistance (base, L12, L23 y L34). No basta con que el JSON se escriba correctamente o que no cambie la resolución. Las distancias CSG solo se pueden contrastar en geometría pertinente.

## Comparación manual en una experiencia

Durante una sesión con Vulkan se alternó la calidad manual de Roblox. Se tomaron tres intervalos de 60 segundos desde los avisos del usuario, con 57 muestras de SurfaceFlinger por tramo.

| Selector manual | FPS promedio | Mediana | Batería |
|---|---:|---:|---:|
| Mínimo | 24,77 | 24,66 | 38–39 °C |
| Máximo | 9,94 | 10,00 | 39 °C |
| Mínimo | 24,92 | 24,94 | 39 °C |

El usuario percibió más nitidez en el avatar y la vegetación, sin cambios claros en el césped o la iluminación. Los FPS se recuperaron al regresar al mínimo. No se registró un nuevo tamaño interno en esos intervalos. Esto no demuestra que la resolución se mantuviera constante. Los valores periódicos de `qualityLevel` fueron 18 y 17 en el primer tramo y 16 en el último. No hubo un nuevo valor identificable en el tramo máximo. No se puede convertir esa telemetría en la posición del selector.

Para repetir la comparación, usa el [modo manual de Roblox](https://en.help.roblox.com/hc/en-us/articles/203314310-Graphics-Quality), la misma cámara y un único cambio cada vez. Los resultados se limitan a esa sesión. La aplicación no incluye un benchmark integrado.
