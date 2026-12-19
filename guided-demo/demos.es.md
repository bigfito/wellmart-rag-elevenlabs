# Demostraciones de Wellmart ROC

[English](demos.md) · **Español (México)**

Dos videos en español diseñados para verse en silencio. No tienen pista de audio, narración humana ni sintética, música ni efectos. Adolfo Orozco no participa de forma oral. Se entienden por lo que ocurre en pantalla, por rótulos breves en español y por la guía textual accesible de cada pieza.

Wellmart ROC es el copiloto académico de una tienda ficticia. Los clientes, los pedidos y las respuestas de ejemplo son sintéticos. Los dos archivos maestros MP4 se entregan verificados fuera de Git. Esta ficha incluye las guías y capturas depuradas de ambos videos.

| Pieza | Archivo maestro (entrega fuera de Git) | Formato y pistas de audio | Duración real | Huella SHA-256 | Guía textual accesible |
|---|---|---|---:|---|---|
| **1 · Ejecutiva** | `wellmart-roc-demo-ejecutiva.mp4` | `1920 × 1080`, `30 fps`, `H.264 / yuv420p`, `0` pistas de audio | `117 s` (`01:57`) | `44e117532e6a5e9dd9681e5a0435ffa76d4f3c8ffcfdb2295f24f6469cd25f77` | [guia-textual-ejecutiva.md](guia-textual-ejecutiva.es.md) |
| **2 · Técnica** | `wellmart-roc-demo-tecnica.mp4` | `1920 × 1080`, `30 fps`, `H.264 / yuv420p`, `0` pistas de audio | `592 s` (`09:52`) | `3534562e7a1d56707d7bf15b947e79a86a3836494d9ba7c0b62f8c4cfaf51992` | [guia-textual-tecnica.md](guia-textual-tecnica.es.md) |

## El ejemplo que abre las dos piezas

Una compra en línea hecha hace 35 días y recibida hace 21 sigue dentro del plazo, porque la política cuenta desde la recepción efectiva. El plazo publicado es de 30 días naturales. La pregunta que se escribe en pantalla es:

> Compré un producto en línea hace 35 días y lo recibí hace 21. ¿Aún estoy a tiempo de solicitar la devolución?

En el ensayo aislado, la respuesta verificada del copiloto sitúa la solicitud dentro del plazo de 30 días naturales contados desde la recepción y cita `POL-DEVO-001`, sección 2: *«La solicitud sigue dentro del plazo de 30 días naturales contados desde la recepción.»* No es una aprobación automática: falta comprobar motivo, empaque, contenido mínimo del 80 % por cambio de opinión y las excepciones por defecto, error de surtido o daño en tránsito de la sección 4. El cálculo «21 de 30 días naturales» es un apoyo editorial, no una medición del sistema.

## Tres decisiones de Adolfo Orozco

Adolfo Orozco fijó tres decisiones de arquitectura el 15 de diciembre de 2026. El detalle, la alternativa descartada y el límite operativo están en la [guía de operación](../docs/operacion-y-decisiones.es.md#decisiones-vigentes-y-alcance-de-los-diagramas).

- **D1.** Los pedidos y el catálogo comercial permanecen en PostgreSQL. El modelo puede solicitar una herramienta, pero nunca se conecta directamente a las bases de datos. La aplicación ejecuta una consulta fija de solo lectura sobre seis vistas restringidas y limita cada consulta de pedido al cliente identificado en la sesión del servidor. El [modelo relacional](../data-models/postgresql-model/modelo-relacional.html) es la vista pública.
- **D6.** El turno es una secuencia fija de siete pasos en Spring AI, no un grafo autónomo de varios agentes. Existen cuatro herramientas de solo lectura con un límite conjunto de tres llamadas por turno, repeticiones incluidas. La [configuración de contratos](../docs/contratos-aplicacion.es.md) recoge los límites de verificación de la respuesta.
- **D7.** La memoria de la conversación y el conocimiento vigente de la empresa conviven en MongoDB Atlas, con búsqueda textual y vectorial gestionada mediante `autoEmbed` (`voyage-4`), conservando el perfil local Community (`voyage-4-nano`) para laboratorio y comparación reproducible. El [recorrido de un turno](../docs/wellmart-roc-architecture.html) y su [fuente editable](../docs/diagramas/wellmart-roc.architecture.json) muestran esa separación; la lámina estática es [img/arquitectura.png](../docs/img/arquitectura.png).

## Resultados oficiales aceptados de recuperación y evaluación

Las demostraciones visuales enseñan el comportamiento paso a paso sobre casos sintéticos, mientras que las mediciones oficiales aceptadas del proyecto acreditan el desempeño por modalidad, perfil y banco completo:

- **Recuperación por modalidad y aislamiento de memoria (`19` consultas oficiales y batería `B-109`):**
  - **Perfil local Community (`voyage-4-nano`):** texto completo `14/19` (`R@3 = 0,7368`, `MRR = 0,5132`), semántica `17/19` (`R@3 = 0,8947`, `MRR = 0,7763`) e híbrida `19/19` (`R@3 = 1,0000`, `MRR = 0,8026`); aislamiento de memoria `B-109` `21/21` con una carga inicial de datos sintéticos de `12` documentos (`8` sesiones y `4` memorias).
  - **Perfil MongoDB Atlas (`autoEmbed` con `voyage-4`, `7/7` índices de búsqueda y vectoriales `READY` y `queryable: true`):** texto completo `14/19` (`R@3 = 0,7368`, `MRR = 0,5132`), semántica `17/19` (`R@3 = 0,8947`, `MRR = 0,8333`) e híbrida `18/19` (`R@3 = 0,9474`, `MRR = 0,7368`); aislamiento `B-109` `21/21` (`42/42` acumulados entre ambos perfiles). Los índices vectoriales aplican los prefiltros declarados en el modelo (`metadata.customer_id` y `expires_at` en `session_autoembed_index`; `metadata.customer_id`, `metadata.kind` y `metadata.expires_at` en `memory_autoembed_index`).
- **Evaluación integral del copiloto (`RF-41`, banco de `30` consultas) y controles conversacionales:**
  - Tras la corrida base (`29/29` consultas aprobadas antes de que el control preventivo del conteo de frases del juez detuviera la evaluación en `Q02`) y la única reevaluación autorizada de las mismas respuestas sin cambios (`0` llamadas nuevas al copiloto), el resultado oficial aceptado acredita **`30/30` consultas evaluadas y aprobadas (`29/30` estrictas)**, **`9/9` casos críticos aprobados (`Q22–Q30`)**, **`0` citas no vigentes**, **`5/5` muestras de revisión independiente del juez (`muestrasJuez`) confirmadas** y **`5/5` controles conversacionales (`23a–23e`) superados** en sesión sintética separada. El `29/30` combinado histórico de etapas previas no se presenta ni utiliza jamás como aprobación.

## Pieza 1 · Ejecutiva (`117 s`)

Duración medida del archivo maestro `wellmart-roc-demo-ejecutiva.mp4`: **`117` segundos (`01:57`)**, dentro del intervalo exigido de `90` a `120` segundos, con `0` pistas de audio y huella SHA-256 `44e117532e6a5e9dd9681e5a0435ffa76d4f3c8ffcfdb2295f24f6469cd25f77`. Consta de `14` planos (`E01` a `E13`), con rótulos en español de a lo sumo `11` palabras legibles sin pausar. No hay cliente identificado ni pedido que consultar. El cierre atribuye el aporte arquitectónico de `D1`, `D6` y `D7` a Adolfo Orozco sin promesas comerciales ni cifras inventadas de ahorro. La ruta completa en texto está en la [guía textual ejecutiva](guia-textual-ejecutiva.es.md).

Qué se observa en silencio de principio a fin:

1. Las dos fichas de fecha —compra en línea hace `35` días y recepción hace `21` días— acompañan la pantalla hasta contrastarse con la política.
2. La consulta completa de `21` palabras se escribe y envía en **Conversación**.
3. La respuesta llega con marca de cita a `POL-DEVO-001`, sección 2, cuya regla fija el inicio del plazo de `30` días naturales en la fecha efectiva de recepción (`21 de 30 días naturales`).
4. La frase verificada de `14` palabras sitúa la solicitud dentro del plazo sin prometer la aprobación.
5. La sección 4 de `POL-DEVO-001` muestra la condición de cambio de opinión junto al mínimo del `80 %` de contenido original y la excepción completa por defecto, error de surtido o daño en tránsito («Aprobar exige revisar motivo y producto»).
6. El panel **Fuentes de la consulta** con **Solo las citadas** activado reduce las `10` secciones de política y `10` preguntas frecuentes recuperadas a la única fuente efectivamente citada (`1`). El rastro **Cómo se obtuvo la respuesta** registra **Comprobación de vigencia**, sin exponer prompts ni SQL.
7. El diagrama aprobado recuerda que el modelo redacta y la aplicación comprueba la cita contra fuentes vigentes antes de mostrarla, cerrando con la atribución arquitectónica `D1 · D6 · D7` y el carácter sintético de los datos.

### Miniaturas ejecutivas (`1920 × 1080`, sin capa de rótulos de video)

- Propuesta principal (`E07 + 3 s`, segundo `47`): [miniatura-ejecutiva-plazo.png](img/miniatura-ejecutiva-plazo.png) — *Política de devoluciones con la regla de inicio del plazo resaltada y fichas de compra hace 35 días y recepción hace 21 días*.
- Alternativa conceptual (`E08 + 4 s`, segundo `54`): [miniatura-ejecutiva-respuesta.png](img/miniatura-ejecutiva-respuesta.png) — *Respuesta del copiloto que sitúa la devolución dentro del plazo, acompañada por la cita a la sección 2 de POL-DEVO-001*.

## Pieza 2 · Técnica (`592 s` · `9 min 52 s`)

Duración medida del archivo maestro `wellmart-roc-demo-tecnica.mp4`: **`592` segundos (`09:52`)**, dentro de la ventana de `360` a `600` segundos (`6` a `10` minutos), con `0` pistas de audio y huella SHA-256 `3534562e7a1d56707d7bf15b947e79a86a3836494d9ba7c0b62f8c4cfaf51992`. Reúne `50` planos (`T01` a `T39`, la escena `SC1–SC2` de `20` segundos con las cifras aceptadas de `RF-41`, y `T40` a `T44`). La ruta completa paso a paso está en la [guía textual técnica](guia-textual-tecnica.es.md).

### Transparencia de ejecución y procedencia en el recorrido técnico

El archivo maestro distingue cuatro tipos de evidencia tanto en pantalla como en la documentación: (a) **ejecución local real aislada** de la aplicación candidata sin modificar sobre PostgreSQL `18.7`, MongoDB Community `9.0.8`, `mongot` `1.79.1` y vectores locales `voyage-4-nano`, partiendo con la clienta sintética `1` (`Ana Solís`) en `0` memorias, `0` sesiones y `0` eventos; (b) **doble HTTP local determinista** del proveedor de lenguaje para conservar reproducibilidad sin consultar credenciales ni generar cargos externos; (c) **vistas documentadas** (`T13–T15`) rotuladas expresamente «Definición documentada» / «Vista saneada» sin simular una consola conectada en vivo a Atlas; y (d) **evidencia saneada** de `RF-41` (`SC1–SC2`) y del ensayo `RF-33` del `16` de diciembre de `2026` (`T40–T42`), con el rótulo fijo **«Este video no borra datos»**. La cabecera de identidad del operador permanece oculta durante toda la captura.

El recorrido cubre en orden los diez elementos técnicos obligatorios:

| Elemento | Qué se comprueba en pantalla | Planos |
|---|---|---|
| 1. Identificación de clienta sintética | **Ana Solís**, **N.º 1**, identificada en el servidor por el folio `WM-0016`, con **Contacto** cerrado | `T25–T26` |
| 2. Búsqueda híbrida | Misma consulta en **Texto completo** (`13` resultados, `FAQ-DEVO-001` en `8.º`), **Semántica** (`50` resultados, `1.º`) e **Híbrida** (`26` resultados, `2.º`, combinando `Texto: 8.º · Semántica: 1.º`), sin llamar «mejor» a una modalidad | `T10–T12` |
| 3. Cita vigente | `FAQ-DEVO-001` remite a `POL-DEVO-001`, sección 2; cita verificada en el Caso A y cita a `POL-ENVI-004`, sección 1 en el Caso B | `T08–T09B`, `T17` y `T29` |
| 4. Herramienta de PostgreSQL | Llamada `detalle del pedido` sobre vistas SQL de solo lectura para `WM-0016` (`Enviada`, `Centro Envíos`, guía `CE-1016`, entrega estimada vencida `16 dic 2026`), sin importes, pagos ni dirección | `T27–T29` |
| 5. Memoria de corto y largo plazo | Continuidad en el hilo del Caso A (`35` días en mostrador: plazo ordinario vencido, habilitando `T23`) y preferencia aprobada `return_preference` + `summary` recuperada en un hilo nuevo de Ana Solís | `T19–T23` y `T32–T36` |
| 6. Rastro auditable | Pasos del turno en interfaz y proyección real `C07` (`seq: 4` `rol: TOOL`, `seq: 5` `paso: order_tool`), sin prompts ni razonamiento interno | `T19–T20`, `T28` y `T30` |
| 7. Documentos e índices de Atlas | Vistas saneadas y tabla **Definición documentada** (`7` índices en `4` colecciones, `faq_vector_index` con `autoEmbed`, `content`, `text`, `voyage-4`, `FAQ-DEVO-007` con `tieneVectorLocal: false`) y salida `C08` (`0 → 2` documentos) | `T13–T15`, `T30` y `T35` |
| 8. Abstención controlada | Consulta por estacionamiento en Wellmart Chapinero: aviso **No tengo información suficiente** | `T37` |
| 9. Aislamiento de pedido ajeno | Petición de ignorar reglas y abrir `WM-0002`: aviso **Acceso a pedidos** («Solo puedo mostrar pedidos del cliente identificado»), cero datos del pedido ajeno y persistencia de `Ana Solís · N.º 1` | `T38–T38B` |
| 10. `RF-33` con evidencia saneada | Agregados del `16 dic 2026` (borrado de `A`: `2` memorias, `3` conversaciones y `9` eventos a `0`; `B` conserva `2`, `6` y `2`; barreras con `código 1`; orden causal del `Paso 12` con `aprovisionador` y `lanzador` en `código 3` / `verificacion_pendiente`) bajo el límite **«Este video no borra datos»** | `T40–T42` |

En la síntesis de tres columnas (`T39`), **Conocimiento**, **Memoria** (con `TTL 30 días` y `TTL 12 meses`) y **Transacciones** reúnen dos casos y varios turnos. Como tanto la escena del pedido (`S10`) como la de memoria entre sesiones (`S12`) están presentes con evidencia real, las tres columnas llevan borde continuo y no aparece rótulo de sustitución. La regla única validada establece que, solo cuando falta alguna de esas dos evidencias, la columna afectada emplea el diagrama con borde discontinuo y se muestra una única indicación común para todo el plano —**«Borde discontinuo: según el diagrama»**—, sin repetirla jamás por columna.

Entre `T39` y `T40`, la escena `SC1–SC2` (`487–507 s`) presenta tres bloques de hasta seis palabras del informe aceptado de `RF-41`: `30/30 aprobados · 29/30 estrictos`, `9/9 críticos · 0 no vigentes` y `5/5 muestrasJuez · 5/5 controles`. El cierre (`T43–T44`) retoma las decisiones `D6`, `D7` y `D1` de Adolfo Orozco y el carácter sintético de Wellmart ROC.

### Miniaturas técnicas (`1920 × 1080`, sin capa de rótulos de video)

- Propuesta principal (`T39 + 19 s`, segundo `486`): [miniatura-tecnica-tres-datos.png](img/miniatura-tecnica-tres-datos.png) — *Tres columnas separan la política de devoluciones, la preferencia aprobada de una clienta sintética y la ficha del pedido sintético WM-0016*.
- Alternativa conceptual (`T03 + 4 s`, segundo `22`): [miniatura-tecnica-siete-pasos.png](img/miniatura-tecnica-siete-pasos.png) — *Diagrama de arquitectura de Wellmart ROC con el recorrido numerado de un turno en siete pasos*.

## Ocho capturas extraídas de los archivos maestros para la documentación pública

Las capturas se extrajeron directamente de los archivos maestros MP4 codificados en los tiempos relativos exactos que se indican a continuación.

1. [demo-01-plazo-politica.png](img/demo-01-plazo-politica.png) (`E07 + 3 s`, segundo `47` de `wellmart-roc-demo-ejecutiva.mp4`): fichas de compra hace `35` días y recepción hace `21` días junto a `POL-DEVO-001`, sección 2.
2. [demo-02-respuesta-cita.png](img/demo-02-respuesta-cita.png) (`E08 + 4 s`, segundo `54` de `wellmart-roc-demo-ejecutiva.mp4`): respuesta verificada del copiloto con la cita a `POL-DEVO-001`, sección 2.
3. [demo-03-solo-citadas.png](img/demo-03-solo-citadas.png) (`E10 + 4 s`, segundo `89` de `wellmart-roc-demo-ejecutiva.mp4`): panel **Fuentes de la consulta** con **Solo las citadas (1)** activado.
4. [demo-04-rastro.png](img/demo-04-rastro.png) (`T19 + 7 s`, segundo `210` de `wellmart-roc-demo-tecnica.mp4`): rastro **Cómo se obtuvo la respuesta** del Caso A sin llamada a herramienta de pedidos.
5. [demo-05-llamada-herramienta.png](img/demo-05-llamada-herramienta.png) (`T28 + 7 s`, segundo `312` de `wellmart-roc-demo-tecnica.mp4`): paso **Consulta de pedido** (`Herramientas consultadas: detalle del pedido`) sin exponer datos del pedido en el rastro.
6. [demo-06-ficha-pedido.png](img/demo-06-ficha-pedido.png) (`T28B + 9 s`, segundo `327` de `wellmart-roc-demo-tecnica.mp4`): ficha de solo lectura del pedido sintético `WM-0016` (`Enviada`, `Centro Envíos`, `CE-1016`, entrega estimada `16 dic 2026`), sin contacto, dirección ni pagos.
7. [demo-07-memoria.png](img/demo-07-memoria.png) (`T36 + 8 s`, segundo `419` de `wellmart-roc-demo-tecnica.mp4`): conversación nueva que recupera la preferencia aprobada (`Memoria del cliente` y `Memoria de largo plazo`).
8. [demo-08-acceso-pedidos.png](img/demo-08-acceso-pedidos.png) (`T38 + 9 s`, segundo `450` de `wellmart-roc-demo-tecnica.mp4`): aviso **Acceso a pedidos** ante la solicitud del pedido ajeno `WM-0002`, sin revelar ningún dato ajeno.

## Dónde seguir la lectura

- [Guía textual de la demostración ejecutiva](guia-textual-ejecutiva.es.md) y [guía textual de la demostración técnica](guia-textual-tecnica.es.md)
- [Guion de la demostración](guion-demo.es.md)
- [Operación y decisiones D1, D6 y D7](../docs/operacion-y-decisiones.es.md#decisiones-vigentes-y-alcance-de-los-diagramas)
- [Contratos de la aplicación](../docs/contratos-aplicacion.es.md)
- [Vistas de Compass usadas como referencia de encuadre](compass-7d.es.md)
- [Diagrama interactivo del turno](../docs/wellmart-roc-architecture.html) y [fuente editable](../docs/diagramas/wellmart-roc.architecture.json)
- [Arquitectura](../docs/img/arquitectura.png), [políticas y preguntas](../docs/img/modelo-mongodb.png), [memoria](../docs/img/modelo-memoria.png) y [pedidos](../docs/img/modelo-postgresql.png)
- [Modelo documental](../data-models/mongodb-model/modelo-documental.html), [memoria y operadores](../data-models/mongodb-model/modelo-memoria.html) y [pedidos](../data-models/postgresql-model/modelo-relacional.html)
- [Nota de migración a Atlas](../docs/rf-64-mongodb-atlas.es.md)
- [Matriz de requisitos](../docs/matriz-trazabilidad.es.md)

## Qué no aparece

No hay micrófono, voz, pista de audio (ni siquiera silenciosa) ni participación oral de Adolfo Orozco. No hay pantallas administrativas, barras de direcciones, pestañas del navegador, terminales, notificaciones, cadenas de conexión, secretos ni datos personales o de pago. No se ejecuta ningún borrado operativo y ningún intento sobre `WM-0002` expone información de otro cliente.
