# Tally — muestra animada, fase 2

La fase 1 fue aprobada por el usuario con «aprueboi fase 1». Esta entrega prepara únicamente la muestra de movimiento; Android y Chrome no se modifican.

## Abrir y revisar

- Abre **tally-motion.html** directamente con Chrome o Edge. Es un único archivo autónomo de aproximadamente 5,6 MiB: no requiere internet, servidor ni instalación. Necesita aceleración gráfica/WebGL para la estela.
- Reproduce **exports/tally-movimiento.mp4** para ver la secuencia de 9,8 segundos, 1000 × 600 píxeles, 588 fotogramas a 60 fps. Se eligió MP4 para conservar la cadencia de 60 fps que el formato GIF no representa de forma uniforme.
- Los botones permiten inspeccionar cada emoción, la barra ajusta la velocidad de carrera, y el cursor dirige la mirada. Puedes pausar, repetir, cambiar a fondo claro o reducir el movimiento.
- **exports/tally-estudiando.mp4** muestra cinco segundos de la nueva pose: libro lavanda con detalles dorados, brazos sujetándolo, mirada hacia las páginas y una hoja que gira. Tiene 300 fotogramas a 60 fps.

La secuencia dedica 1,4 segundos a cada estado: REPOSO, FELIZ, HABLANDO, TRISTE, SORPRENDIDA, CORRIENDO y ESTUDIANDO. Las transiciones son continuas; en el HTML la secuencia se repite.

## Qué se animó

- Ocho articulaciones encadenadas para la estela, cada una con resorte, fase y retraso propios. La textura se une mediante una malla compartida para que las articulaciones no abran grietas.
- Tres huesos adicionales para los mechones. Sus influencias se desvanecen hacia las raíces, permitiendo movimiento independiente sin costuras.
- Cuerpo con flotación, respiración, inclinación y compresión sutil; cabeza con inercia; ambos brazos con ritmos distintos y raíces reconstruidas.
- Estrella con pulso y giro leve; ojos individuales, pupilas, reflejos, parpadeos desfasados, párpados de cansancio y mirada dirigida.
- Boca separada con dibujos feliz, neutro, triste, sorprendido y tres posiciones para hablar; mejillas y luces con intensidades propias.
- Chispas moradas con cantidad, longitud y velocidad ligadas al parámetro de carrera.
- Anticipación y salto de alegría, sacudida breve de sorpresa y caída de cansancio. La física usa pasos fijos de 1/120 s y los cambios de emoción usan resortes amortiguados.
- Estado ESTUDIANDO con libro independiente que sigue la flotación del cuerpo. Sus manos, mirada y hoja tienen movimientos separados. Las superficies antes ocultas por los brazos se reconstruyen con las placas de fase 1 y máscaras suaves.
- En lectura, ambos iris se desplazan hacia abajo y convergen hacia las páginas. Se conserva la silueta de los ojos y su iris original, con una franja clara superior para que la dirección se distinga incluso en pequeño; la cabeza se inclina suavemente hacia el libro.
- La mano derecha que sujeta el libro reutiliza la aleta delantera original reflejada, con silueta completa. Así se evita mostrar en primer plano la raíz rectangular oculta del brazo trasero.

Se conservan las piezas y el PNG de la fase 1. En esta fase se ampliaron sólo los solapes que quedaban expuestos al articular: cola bajo el brazo y raíz del brazo trasero. Se añadió un libro aislado generado para combinar con el acabado pintado de Tally; su prompt y referencia se conservan en assets/libro-estudio.prompt.json. El material visible procede de los recortes aprobados; las placas de reconstrucción ocultas mantienen su procedencia en la fase 1.

## Rendimiento y verificación

Se cargan y recortan las texturas una vez. El render final usa Canvas 2D; una superficie WebGL auxiliar dibuja la malla de la estela en una llamada. Los filtros de luz están precalculados en PNG y las partículas usan un conjunto acotado reutilizable.

La comprobación local en Chrome verificó los siete estados, botones, control de velocidad, pausa, mayor emisión al correr rápido, preferencias de movimiento reducido y ausencia de desbordamiento a 390 y 768 píxeles. El render medido en esta máquina tuvo p95 de aproximadamente 1,6 ms, por debajo de 16,67 ms. Esto mide el navegador de escritorio; aún no demuestra el rendimiento de Android, que corresponde a la fase 3.

`exports/verification.json` conserva las mediciones y poses. `exports/video-check.json` verifica que el MP4 real se decodifica en 588 fotogramas a 60 fps y contiene los hashes de los entregables. Se inspeccionaron las capturas sobre fondo oscuro y claro; la revisión independiente resolvió los dos defectos de uniones identificados. Su aprobación se limita a esas correcciones y no sustituye la aprobación visual del usuario.

## Reproducir la entrega

1. `node build-demo.mjs`: incorpora las piezas y el código al HTML autónomo.
2. `node verify-demo.mjs --record`: abre Chrome local sin ventana, verifica el comportamiento y exporta el MP4 con FFmpeg local.
3. `node check-video.mjs`: decodifica y comprueba el vídeo guardado.

No se instalan dependencias. Para repetir la exportación en otra máquina, define `CHROME_PATH` y `FFMPEG_PATH` con sus ejecutables locales; la ruta por defecto de FFmpeg corresponde a la herramienta ya disponible en este espacio de trabajo.

## Pendiente y decisión

Fase 2 preparada para feedback: decidir si la fluidez, amplitud de nado, expresiones y ritmo son los deseados, o qué ajustar.

La fase 3 requiere aprobación explícita de esta muestra. Entonces se implementará `Mascota(estado: EstadoMascota, velocidad: Float = 0f, modifier: Modifier = Modifier)` en Jetpack Compose y se verificará en Android. Su uso seguirá limitado a los casos ya autorizados: app o sitio bloqueado al intentar abrirlo durante una sesión, sesión completada, oferta de descanso y descanso activo.
