# Tally — integración Android, fase 3

La muestra de fase 2 recibió «me gusta» después de corregir la mano del libro. La integración conserva ese diseño, su mirada de lectura y la aleta derecha completa.

Se usa Canvas nativo de Jetpack Compose, con una malla articulada para la estela y capas PNG para cuerpo, cabeza, brazos y cara.
Rive no aporta una ventaja clara a este rig ya aprobado: añadiría otra reconstrucción y una dependencia, por lo que se conserva el arte y la física existentes.

## Interfaz y archivos

```kotlin
@Composable
fun Mascota(
    estado: EstadoMascota,
    velocidad: Float = 0f,
    modifier: Modifier = Modifier,
)
```

La interfaz está en `apps/android/src/main/java/com/jp/freedom/mascot/TallyMascot.kt`. `CometRig.kt` contiene el motor, la caché de texturas y las constantes con nombre de `RigConfig`: paso físico, frecuencia objetivo, malla, amplitudes, mirada, salto, partículas y colocación de la mano.

Estados: REPOSO, FELIZ, HABLANDO, TRISTE, SORPRENDIDA, CORRIENDO, ESTUDIANDO y DURMIENDO. `velocidad` acepta de 0 a 2; entradas negativas o no finitas se normalizan. El `@Preview` incluye botones para cambiar de estado y un control de velocidad. Una actividad equivalente existe únicamente en `src/debug`; no aparece en el manifiesto de lanzamiento.

El adaptador `TallyMascot` mantiene la interfaz de las pantallas existentes y el historial de eventos. La celebración se reclama una sola vez por sesión; tocar la mascota saluda sin ejecutar acciones de dominio; durante el sueño el saludo está deshabilitado.

## Rig y fidelidad

Las 59 texturas de `apps/android/src/main/assets/tally` se exportan del HTML aprobado. `rig.json` conserva su SHA-256 y los pivotes. No se modifica el PNG original de fase 1. La estela usa ocho huesos encadenados y tres huesos de mechones con influencias suaves; `drawBitmapMesh` mantiene sus uniones continuas.

Cuerpo y cabeza tienen transformaciones y resortes separados. Los brazos, estrella, pupilas, reflejos, párpados, bocas, mejillas y luces se componen como piezas independientes. Las emociones se mezclan con resortes amortiguados; hay anticipación y salto feliz, sacudida de sorpresa, cansancio, respiración y seguimiento. Las chispas aumentan en número, longitud y rapidez con la velocidad.

Estudio conserva el libro lavanda, la hoja animada, ambos iris orientados hacia las páginas y la mano derecha reflejada del original, sin la raíz rectangular que señaló el usuario. Sus superficies ocultas usan las reconstrucciones ya preparadas en fase 1.

## Ubicaciones

La mascota se conserva únicamente en bloqueo de app o sitio durante una sesión, sesión completada, oferta de descanso y descanso activo. El bloqueo normal usa ESTUDIANDO tras su breve entrada; la finalización celebra; la oferta flota en reposo; el descanso cierra los ojos y despierta al terminar.

Las pruebas comprueban que no aparece en inicio, preparación, confirmación, temporizador activo ni resumen diario. La vista de controles es una herramienta de desarrollo, no una página añadida al producto.

## Rendimiento y accesibilidad

La decodificación ocurre una vez por proceso en `Dispatchers.IO`. Las texturas RGBA ocupan aproximadamente 6,76 MiB, sin contar el resto de memoria de la app o del compositor. Se reutilizan matrices, vértices, pinturas, rutas y un conjunto acotado de partículas. Los ojos de lectura se componen en GPU usando bitmaps inmutables, sin reescribir una textura en cada fotograma.

La ventana solicita 60 Hz mientras la mascota está visible y reanudada, y restaura su preferencia previa al salir; no modifica el ajuste global de frecuencia del teléfono. El reloj se detiene al ocultarse, al pasar a segundo plano o al activar «Quitar animaciones». En ese último caso conserva la expresión y el libro en una pose estática.

En la galería nativa del moto g24, la escena de estudio registró 308 fotogramas en aproximadamente 5,1 segundos: 60,35 fps, cadencia p95 de 16,60 ms y 0 fotogramas marcados como jank por Android. La latencia de finalización se registra aparte de la cadencia: incluye el pipeline y no debe interpretarse como intervalo entre fotogramas. Con movimiento reducido se registraron 0 fotogramas durante el segundo de reposo observado.

La fuente 1,3 se confirmó sobre texto visible: la etiqueta pasó de 134 × 35 a 178 × 47 píxeles. La captura de movimiento reducido usa la fuente original 1,0. Ambos ajustes se restauraron tras verificar. Las mediciones corresponden a ese teléfono y a esa escena de desarrollo; no son una promesa de rendimiento universal.

## Verificación y entrega

- `verify-assets.mjs`: origen de las texturas, formato RGBA, archivos y presupuesto de memoria.
- `CometRigTest`: carga las texturas reales, dibuja los ocho estados nativamente y conserva el libro con animaciones desactivadas.
- `TallyMascotTest`: expresiones, saludo, sueño y celebración sin repetirse al volver a la pantalla.
- `MascotPlacementTest`: presencia en los cuatro contextos y ausencia en las demás rutas.
- 71 pruebas unitarias y 6 de instrumentación aprobadas; compilaciones debug y release y lint vital aprobados.
- Revisión visual nativa independiente: `ship`, incluyendo las recapturas de fuente grande y movimiento reducido.

El bloqueo se verificó con el componente real y datos de prueba en instrumentación, sin crear ni alterar una sesión de bloqueo del usuario. La instalación se hace con actualización (`adb install -r`) y exige abrir la pantalla principal después. El APK personal se firma con la clave local de desarrollo compatible con la instalación existente; no es una publicación en una tienda.

Los informes, capturas del dispositivo y el APK se guardan en `artifacts/puppet-phase3`. Los scripts aceptan `ANDROID_SERIAL`, `ADB_PATH` y `CHROME_PATH` para repetir la comprobación en otro entorno. No añaden dependencias de ejecución.
