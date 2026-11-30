# Tally — preparación de piezas, fase 1

Entrega estática para revisión. No contiene animación ni cambios en Android o Chrome.

Abre `review.html` para comparar el PNG original con el reensamblado y ver cada pieza ampliada. Los archivos de `layers/` son PNG transparentes con un lienzo común de 525 × 336 píxeles. Las ampliaciones de la página no cambian la resolución de los archivos.

## Qué contiene

- 27 piezas independientes en la pose feliz: cuerpo, cabeza, brazos, estrella, rasgos faciales y estela.
- Estela dividida en ocho segmentos encadenados y tres mechones independientes.
- Ojos, pupilas, reflejos, párpados y mejillas separados.
- Variantes de boca feliz, neutra, triste, sorprendida y tres posiciones para hablar; ojos cerrados y felices.
- Luces adicionales y tres partículas opcionales, apagadas en la pose original.
- Pivotes, jerarquía y orden de composición en `manifest.json`. Las guías agrupadas son alternativas de consulta y no deben duplicarse en la composición.

## Fidelidad y reconstrucción

`source/tally_comet.png` es la copia intacta del original; SHA-256: `26be8f940adf37f858126593ff0e10773064f77419fa03ef7b2693cd34455e59`.

Los núcleos visibles se extraen del original. La piel bajo los rasgos, las uniones de los brazos y los solapes de la cola necesitan relleno, porque el PNG no contiene esa información. Las placas generadas de `raw/` se utilizan únicamente para estas zonas ocultas; los prompts se conservan en `prompts.json`. Los bordes suaves se separan con una máscara alfa y compensación de color respecto a la piel reconstruida.

El validador independiente recompone los PNG guardados: la transparencia coincide con el original y la desviación máxima de color premultiplicado es 1,051 sobre 255. El contador de píxeles opacos modificados aplica una tolerancia de redondeo de 1,1 por canal; no significa identidad binaria de todos los PNG. Consulta `validation.json`.

La coincidencia de la pose estática no demuestra que las uniones sean invisibles durante una deformación. Los recortes conservan bordes luminosos del original; deben revisarse sobre fondo claro y oscuro y, tras aprobar esta fase, en movimiento. Las expresiones nuevas son reconstrucciones, no dibujos originales del model sheet.

## Reproducir la preparación

Desde esta carpeta: `node build-layers.mjs`, `node validate-layers.mjs` y `node make-review.mjs`. El exportador usa Chrome local y Canvas; el validador usa exclusivamente módulos estándar de Node. No instala dependencias.

## Pendiente y decisión

Fase 1: piezas candidatas preparadas para aprobar o corregir su apariencia.

Fase 2, solo después de aprobación: prueba independiente de 5–10 segundos en HTML Canvas y GIF o MP4, con articulación, inercia y transiciones. Todavía no se ha medido rendimiento a 60 fps.

Fase 3, solo después de aprobar la prueba: integración en los casos ya autorizados: app o sitio bloqueado al intentar abrirlo durante una sesión, sesión completada, oferta de descanso y descanso activo. No se añadirá la mascota a otras pantallas.

