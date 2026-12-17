# Frecuencia de juegos en el Moto G54 con Android 15

14 de diciembre de 2026. Investigación para RbxGraphics 0.1.8 Alpha. Moto G54 5G con Android 15, API 35. Se consultó el estado existente y se midió la capa de Roblox sin cambiar la opción de FPS ni la frecuencia del dispositivo.

## Opción oficial y lectura desde RbxGraphics

Verifiqué en el APK de Ajustes instalado en el Moto G54 que `development_settings.xml` declara el interruptor `disable_game_default_frame_rate`. Su título inglés es **Disable default frame rate for games**. El recurso para español latinoamericano dice **Inhabilitar fotogr. predeterm.** El controlador de Motorola `GameDefaultFrameRatePreferenceController` lee `debug.graphics.game_default_frame_rate.disabled`, con valor predeterminado `false`, y usa el resultado para marcar el interruptor. Cuando el usuario lo cambia, el controlador llama a `IGameManagerService.toggleGameDefaultFrameRate`. Esta llamada de sistema actualiza la política aplicada a los juegos. La lectura y la escritura del interruptor están separadas en el código. [GameManagerService de Android 15](https://github.com/aosp-mirror/platform_frameworks_base/blob/android-15.0.0_r1/services/core/java/com/android/server/app/GameManagerService.java#L2094-L2128)

La propiedad valía `true` en el teléfono. En esta compilación equivale a que la limitación **predeterminada de Android** está inhabilitada. El valor base de la plataforma, `ro.surface_flinger.game_default_frame_rate_override`, seguía siendo `60`. La lectura no identifica qué aplicación o persona cambió el valor ni indica que el juego haya dejado de aplicar su propio máximo. La opción depende de la disponibilidad en la compilación del fabricante. [Frecuencia predeterminada para juegos](https://developer.android.com/games/optimize/display-refresh-rate-change?hl=es-419)

RbxGraphics puede exponer un estado informativo de solo lectura a través del servicio Shizuku existente en modo ADB, que ya opera con UID de shell. La operación debe consultar únicamente la propiedad fija y devolver **Inhabilitado**, **Predeterminado activo** o **No verificable**. La lectura explícita de `true` y `false` se puede contrastar con el controlador de este Moto G54. Sin Shizuku, con una propiedad inaccesible o sin soporte identificado en otra ROM, corresponde **No verificable**. No se encontró un getter público y portable del estado del interruptor. Una propiedad ausente usa el valor predeterminado en el controlador estudiado, pero por sí sola no acredita que otra ROM ofrezca la opción.

## Accesos a las pantallas oficiales

| Botón posible | Acción pública | Resolución comprobada en el G54 |
| --- | --- | --- |
| Opciones para desarrolladores | `Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS` | `com.android.settings/.Settings$DevelopmentSettingsActivity` |
| Ajustes de pantalla | `Settings.ACTION_DISPLAY_SETTINGS` | `com.android.settings/.Settings$DisplaySettingsActivity` |

Android documenta ambas acciones como entradas a secciones de Ajustes. La acción pública de desarrolladores no recibe un parámetro para situar el foco en un interruptor. El botón debería abrir la sección y mostrar el nombre de la opción, con respaldo a la pantalla general de Ajustes si el fabricante no ofrece la actividad. Abrirla no requiere Shizuku. Dentro de la sección Pantalla, Motorola documenta **Frecuencia de actualización de pantalla**. [Acciones públicas de Ajustes](https://developer.android.com/reference/android/provider/Settings#ACTION_APPLICATION_DEVELOPMENT_SETTINGS) · [Guía del Moto G54, pantalla, página 205](https://help.motorola.com/hc/3454/15/pdf/help-moto-g54-5g-15-global-en-us.pdf#page=215)

## Medición física

Durante la muestra las preferencias de frecuencia mínima y máxima eran 120 Hz y el ahorro de batería estaba desactivado. Android anunció modos de 30, 60, 90 y 120 Hz en el panel interno. Se midió la capa de Roblox con la app en primer plano. Había un evento de entrada a una experiencia en el proceso y la orientación observada era horizontal al volver a consultar. No se identificó la escena ni se usó esta muestra como benchmark comparativo.

| Señal | Lectura |
| --- | ---: |
| Modo activo del panel interno | 120 Hz en las siete consultas |
| Período informado para la capa de SurfaceFlinger | 8,333 ms, equivalente a 120 Hz |
| Presentaciones de la capa de Roblox | 59,93 FPS |
| Tiempo medio entre presentaciones | 16,687 ms |
| Cobertura de la muestra | 1166 intervalos, 19,457 s, sin huecos detectados |
| Temperatura de batería | 33 °C durante toda la muestra |

El panel refrescaba aproximadamente dos veces por cada fotograma nuevo presentado por Roblox durante la muestra. Presentaciones de SurfaceFlinger y FPS internos del motor son medidas independientes. La media cercana a 60 FPS no identifica si el límite vino del cliente, la escena u otra política. Tampoco se hizo una comparación con el interruptor activado y desactivado en la misma escena, por lo que no se midió su efecto causal. Motorola advierte que el ahorro de batería puede llevar el refresco a 60 Hz. Android también puede ajustar el modo en función de la carga, la batería y la temperatura. [API de modo activo del panel](https://developer.android.com/reference/android/view/Display#getMode()) · [Frecuencia de juegos en Android](https://developer.android.com/games/optimize/display-refresh-rate-change?hl=es-419) · [Guía del Moto G54](https://help.motorola.com/hc/3454/15/pdf/help-moto-g54-5g-15-global-en-us.pdf#page=215)

Para una futura integración, las tres lecturas pertenecen a campos distintos. **Política de juegos** se puede leer por Shizuku. **Hz del modo activo** se pueden obtener mediante `Display.getMode().getRefreshRate()` y actualizar con un `DisplayListener`. **FPS presentados por Roblox** deben corresponder al muestreo de su capa con el juego en primer plano. Para medir el posible efecto del interruptor en otro turno, se necesita una escena repetible y contrastar estado, Hz del panel, FPS y frametime antes y después en ese orden.

## Restauración

La opción **Mantener pantalla activa** se aplicó solo durante cada comprobación USB. `stay_on_while_plugged_in` pasó de `0` a `2`, con `mStayOn=true` confirmado. Se restauró a `0` y se verificó mediante lectura después de ambas pruebas. Se comprobó el umbral de 45 °C antes y durante la medición y la batería se mantuvo por debajo. Se conservó el sistema de audio. Esta investigación no incluyó una implementación, compilación ni publicación. [Opción Stay awake de Android](https://developer.android.com/studio/debug/dev-options#general)
