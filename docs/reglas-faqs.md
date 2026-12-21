# Reglas de estructura para documentos FAQ — Wellmart ROC

**Español (México)** · [English (US)](reglas-faqs.en.md)

Este documento contiene las reglas completas que deben cumplir las preguntas frecuentes
(FAQs) de Wellmart. Los requisitos RF-12 a RF-15 del documento base remiten a estas reglas.
Las políticas que las FAQs citan como fuente se describen en
[las reglas para las políticas](reglas-politicas.md).

## Adaptaciones para este proyecto

Las reglas originales se ajustaron en cinco puntos, acordados para la demo:

- **Contenido sintético.** Wellmart es una empresa ficticia. Los productos, plazos y
  condiciones se inventaron para el proyecto. No se usa contenido de comercios reales.
- **Fuentes internas.** No hay direcciones URL públicas. La fuente de cada FAQ es una referencia
  interna: el documento de políticas y su sección, o la ficha del producto en el catálogo.
- **Cinco documentos PDF.** Hay un PDF por categoría en `src/main/resources/faqs/`, con un
  máximo de 20 FAQs cada uno.
- **Metadatos dentro del PDF.** Cada FAQ lleva sus campos etiquetados en el texto del PDF,
  según la plantilla maestra (sección 19). El formato exacto está en la sección 20.
- **Español general.** Las FAQs se escriben en español neutro, válido para todos los países
  hispanohablantes (`locale` = `es`). Cada FAQ incluye, cuando es necesario,
  los valores de cada país (tarifas, umbrales, monedas). No cubren el portugués.

Los nombres de producto de los ejemplos son ilustrativos. Los productos que citen las FAQs
reales deben existir en el catálogo de PostgreSQL.

## 1. Objetivo

Los documentos FAQ representan conocimiento reutilizable sobre:

1. Producto
2. Proceso de compra
3. Devoluciones
4. Descuentos y promociones
5. Programa de fidelidad

Cada FAQ responde a una intención principal del cliente y contiene suficiente contexto para
entenderse de manera independiente.

El contenido está diseñado para:

- ser leído directamente por clientes y por operadores de soporte;
- poder indexarse en un buscador tradicional;
- poder dividirse en fragmentos para búsqueda semántica;
- funcionar como fuente documental para sistemas RAG y agentes de IA;
- permitir identificar con claridad la categoría, el producto, la política o el proceso
  relacionado.

## 2. Principio fundamental: una intención principal por FAQ

Cada FAQ resuelve una pregunta concreta.

Correcto:

- ¿Cuáles son los beneficios de esta crema corporal?
- ¿Qué ingredientes contiene?
- ¿Cómo puedo pagar mi pedido?
- ¿Cómo funciona una promoción "Compra 3 y llévate 1 gratis"?
- ¿Cómo puedo devolver un producto?

Evitar:

- ¿Cuáles son los beneficios, ingredientes, precio, formas de pago y política de devolución?

Cuando varias preguntas comparten contexto pueden pertenecer al mismo documento, pero se
mantienen como FAQs independientes.

## 3. Unidad documental

La unidad básica es: **Categoría → Intención → Pregunta → Respuesta**.

Cada FAQ usa esta estructura conceptual:

| Elemento | Descripción |
|---|---|
| Categoría | Clasificación principal del conocimiento. |
| Subcategoría | Clasificación opcional que precisa el tema. |
| Pregunta | Expresada con el lenguaje que probablemente usaría un cliente. |
| Respuesta breve | Respuesta directa a la pregunta. |
| Detalles | Información adicional necesaria para comprender la respuesta. |
| Condiciones o excepciones | Restricciones aplicables, cuando existan. |
| Fuente | Referencia interna de la que se obtuvo la información. |

## 4. Metadatos mínimos

Cada FAQ contiene metadatos independientes del texto de la respuesta.

| Campo | Descripción |
|---|---|
| `faq_id` | Identificador único. |
| `category` | Categoría principal. |
| `subcategory` | Clasificación secundaria. |
| `intent` | Intención normalizada de la pregunta. |
| `question` | Pregunta principal. |
| `keywords` | Términos importantes para la búsqueda. |
| `product_name` | Cuando la FAQ corresponde a un producto específico. |
| `source` | Referencia interna usada como fuente. |
| `scope` | Producto, categoría o política general. |
| `locale` | Mercado e idioma del contenido. En la demo, `es`. |
| `last_verified` | Fecha de la última verificación del contenido. |
| `status` | Activo, pendiente de revisión u obsoleto. |

Los valores que cambian con frecuencia, como precios, promociones, disponibilidad o
condiciones comerciales, se identifican como información sensible al tiempo y se verifican
periódicamente.

## 5. Categoría: Producto

**Propósito.** Resolver preguntas sobre las características, propiedades, composición y uso
de un producto.

**Subcategorías recomendadas:** descripción; beneficios; características; fragancia;
ingredientes; modo de uso; tamaño o presentación; disponibilidad; recomendaciones de uso;
productos relacionados.

**Estructura:**

- Producto: nombre oficial del producto.
- Pregunta: pregunta concreta sobre el producto.
- Respuesta breve: respuesta directa.
- Detalles: información complementaria.
- Fuente: ficha del producto en el catálogo.

**Ejemplos de intenciones:** `product_description`, `product_benefits`,
`product_fragrance`, `product_ingredients`, `product_usage`, `product_size`,
`product_availability`.

Una ficha de producto bien estructurada separa beneficios, fragancia, ingredientes y modo de uso.
Las FAQs de producto siguen esa misma separación.

## 6. Categoría: Proceso de compra

**Propósito.** Responder preguntas sobre el proceso que sigue el cliente desde que elige el
producto hasta que completa y recibe su compra.

**Subcategorías recomendadas:** carrito; proceso de pago (checkout); métodos de pago; tarjetas de regalo;
envío; recolección en tienda; disponibilidad; seguimiento del pedido; modificación o
cancelación.

**Estructura:**

- Proceso: etapa del proceso de compra.
- Pregunta: acción que desea realizar el cliente.
- Respuesta breve: qué puede hacer.
- Pasos: solo cuando la respuesta requiere una secuencia.
- Condiciones: requisitos o restricciones existentes.
- Fuente: política o procedimiento correspondiente.

**Ejemplos de intenciones:** `add_to_cart`, `checkout`, `payment_methods`,
`gift_card_payment`, `shipping`, `store_pickup`, `order_tracking`, `order_cancellation`.

No se mezclan las instrucciones de compra con políticas de devolución ni con ofertas
comerciales, aunque estén relacionadas con la misma transacción.

## 7. Categoría: Devoluciones

**Propósito.** Resolver preguntas sobre devoluciones, cambios y reembolsos.

**Subcategorías recomendadas:** elegibilidad; devolución; cambio; reembolso; método de
devolución; compra en línea; compra en tienda; excepciones.

**Estructura:**

- Pregunta: situación concreta del cliente.
- Respuesta breve: política aplicable.
- Condiciones: requisitos necesarios.
- Procedimiento: pasos, solo cuando la política fuente los documenta.
- Excepciones: situaciones en las que la regla general no aplica.
- Fuente: política correspondiente.

**Ejemplos de intenciones:** `return_eligibility`, `return_process`, `exchange`, `refund`,
`online_return`, `store_return`, `return_exception`.

No se inventan plazos, excepciones ni procedimientos. Una FAQ no puede afirmar algo que su
política fuente no diga. Si una condición no está documentada, la FAQ lo indica o remite a
la política correspondiente.

## 8. Categoría: Descuentos y promociones

**Propósito.** Explicar promociones, códigos, descuentos y condiciones comerciales.

**Subcategorías recomendadas:** promoción; código promocional; descuento; oferta por
cantidad; envío gratuito; elegibilidad; restricciones; combinación de promociones.

**Estructura:**

- Promoción: nombre o tipo.
- Pregunta: duda concreta del cliente.
- Respuesta breve: funcionamiento general.
- Elegibilidad: productos o usuarios a los que aplica.
- Condiciones: requisitos de la promoción.
- Exclusiones: cuando están especificadas.
- Vigencia: solo cuando la política fuente la establece.
- Fuente: política de la promoción.

**Ejemplos de intenciones:** `promotion_details`, `promotion_eligibility`, `promo_code`,
`free_shipping`, `multi_buy_offer`, `promotion_exclusions`, `promotion_combination`.

Las promociones se tratan como información dinámica. Nunca se supone que una promoción
vigente hoy continúa vigente indefinidamente.

## 9. Categoría: Programa de fidelidad

**Propósito.** Resolver preguntas sobre el programa de fidelidad y sus beneficios.

**Subcategorías recomendadas:** inscripción; cuenta; acumulación; recompensas; canje;
elegibilidad; promociones para miembros; problemas con puntos o recompensas.

**Estructura:**

- Pregunta: acción o duda del miembro.
- Respuesta breve: regla aplicable.
- Requisitos: condiciones para acceder al beneficio.
- Funcionamiento: explicación del mecanismo.
- Restricciones: límites o exclusiones documentados.
- Fuente: política del programa.

**Ejemplos de intenciones:** `loyalty_enrollment`, `earn_rewards`, `redeem_rewards`,
`member_benefits`, `member_promotions`, `missing_rewards`, `reward_eligibility`.

Las promociones exclusivas para miembros se distinguen de las reglas permanentes del
programa de fidelidad.

## 10. Reglas para redactar preguntas

Las preguntas deben:

- estar formuladas desde la perspectiva del cliente;
- expresar una sola intención principal;
- usar lenguaje natural;
- poder entenderse sin leer otras FAQs;
- evitar terminología interna del sistema;
- incluir el nombre del producto cuando haga falta para eliminar ambigüedad.

Preferir "¿Qué ingredientes contiene la Crema Corporal Hidratación Intensa Vainilla
Dorada?" frente a "Ingredientes del producto".

También se guardan preguntas alternativas para mejorar la recuperación semántica:

- ¿Qué contiene esta crema?
- ¿Cuáles son sus ingredientes?
- ¿Tiene manteca de karité?
- ¿Qué ingredientes usa la crema Vainilla Dorada?

Todas esas variantes apuntan a la misma intención, `product_ingredients`.

## 11. Reglas para redactar respuestas

Cada respuesta sigue el principio: **respuesta directa → detalles → condiciones → fuente**.

Procura responder la pregunta en la primera oración para que el lector no tenga que leer todo el documento.

Las respuestas deben:

- basarse solo en información verificable en su fuente;
- mantener separadas las afirmaciones permanentes y las variables;
- evitar información promocional innecesaria;
- conservar unidades, cantidades y nombres oficiales;
- señalar explícitamente las restricciones relevantes;
- evitar repetir información que corresponde a otra intención.

## 12. Reglas para información dinámica

Este contenido se considera dinámico:

- precios;
- promociones;
- disponibilidad;
- inventario;
- condiciones de envío;
- tiempos de recolección;
- códigos promocionales;
- beneficios promocionales para miembros.

Una FAQ no debe convertir por accidente un estado temporal en una regla permanente. Una
promoción vigente se guarda como una promoción asociada a una fuente y a una fecha de
verificación, no como una característica permanente del producto.

## 13. Granularidad para RAG y búsqueda vectorial

Cada FAQ produce un fragmento semánticamente autosuficiente. Un fragmento ideal responde por
sí mismo a una pregunta, sin necesidad de recuperar el fragmento anterior.

Evitar: "Sí. También incluye ácido hialurónico.", porque depende del contexto anterior.

Preferir: "La Crema Corporal Hidratación Intensa Vainilla Dorada incluye manteca de karité y
ácido hialurónico entre sus ingredientes destacados."

Regla general: **1 FAQ = 1 intención recuperable**.

Así una búsqueda vectorial encuentra directamente la información sobre ingredientes, uso,
devoluciones o promociones, sin recuperar toda la documentación del producto.

## 14. Relación entre documentos

Las FAQs relacionadas se vinculan mediante metadatos y conservan sus respuestas por
separado.

Un producto puede relacionarse con: beneficios; fragancia; ingredientes; modo de uso;
disponibilidad; promociones aplicables; proceso de compra; política de devolución.

De esta forma, un agente recupera varios fragmentos solo cuando la pregunta del usuario
necesita combinar información.

## 15. Taxonomía

La clasificación principal se limita a cinco valores normalizados:

| Valor | Categoría |
|---|---|
| `product` | Producto |
| `purchase` | Proceso de compra |
| `returns` | Devoluciones |
| `discounts` | Descuentos y promociones |
| `loyalty` | Programa de fidelidad |

Las subcategorías y las intenciones dan el nivel adicional de precisión. La jerarquía es
**category → subcategory → intent → FAQ**.

Ejemplo: `product` → `ingredients` → `product_ingredients` → "¿Qué ingredientes contiene la
Crema Corporal Hidratación Intensa Vainilla Dorada?"

## 16. Regla de trazabilidad

Toda afirmación factual debe poder rastrearse hasta una fuente. Cada FAQ conserva como
mínimo: **FAQ → fuente → última verificación**.

Cuando una respuesta combina información de varios documentos, se conservan todas las
fuentes. Esta regla es especialmente importante para políticas, promociones, devoluciones y
beneficios de fidelidad.

Formato de la fuente:

- Para políticas: identificador de la política y número de sección, según
  [las reglas para las políticas](reglas-politicas.md). Ejemplo: `POL-DEVO-002, sección 3`.
- Para productos: ficha del producto, por su SKU. Ejemplo: `Ficha de producto WM-CC-2401`.

El catálogo de PostgreSQL solo tiene el nombre, la línea, el tamaño y la categoría de cada
producto. La ficha lo amplía con descripción, fragancia, ingredientes destacados y modo de
uso. Las fichas son material fuente: se guardan en `knowledge-base/` y no se cargan en la
base de conocimiento.

## 17. Regla de no duplicación

Dos FAQs no deben contener esencialmente la misma respuesta bajo identificadores distintos.

Las distintas formas en que los clientes hacen una pregunta se tratan como **una intención
con varias formulaciones**, no como varias FAQs independientes. Esto reduce duplicados y
evita que un sistema RAG recupere varios fragmentos casi idénticos.

## 18. Conocimiento estable y conocimiento temporal

El repositorio distingue dos tipos de conocimiento.

Relativamente estable:

- descripción de productos;
- beneficios;
- ingredientes;
- instrucciones de uso;
- funcionamiento general de los procesos;
- reglas generales del programa de fidelidad.

Dinámico:

- precios;
- inventario;
- promociones;
- disponibilidad;
- condiciones comerciales temporales;
- ofertas exclusivas.

Los documentos dinámicos se actualizan con mayor frecuencia y no se usan como evidencia de
condiciones futuras.

## 19. Plantilla maestra

Toda FAQ se representa con esta plantilla. La columna "Metadato" indica el campo con el que
se guarda al cargar la FAQ.

| Campo en el PDF | Metadato | Valores | Obligatorio |
|---|---|---|---|
| ID | `faq_id` | Identificador único (ver sección 20) | Sí |
| Categoría | `category` | `product`, `purchase`, `returns`, `discounts`, `loyalty` | Sí |
| Subcategoría | `subcategory` | Clasificación específica | Sí |
| Intención | `intent` | Intención normalizada | Sí |
| Ámbito | `scope` | `general`, `categoría`, `producto` | Sí |
| Producto | `product_name` | Nombre del producto | Solo si el ámbito es producto |
| Pregunta | `question` | Pregunta principal | Sí |
| Preguntas alternativas | `alt_questions` | Formulaciones equivalentes | No |
| Respuesta | `answer` | Respuesta directa y autosuficiente | Sí |
| Condiciones | `conditions` | Restricciones aplicables | No |
| Palabras clave | `keywords` | Conceptos relevantes | Sí |
| Fuente | `source` | Referencia interna (ver sección 16) | Sí |
| Sensible al tiempo | `is_time_sensitive` | `sí`, `no` | Sí |
| Última verificación | `last_verified` | Fecha, formato `AAAA-MM-DD` | Sí |
| Estado | `status` | `activo`, `revisión`, `obsoleto` | Sí |

Reglas de escritura de los campos:

- Todos los campos de la tabla aparecen siempre, en ese orden. Un campo opcional que no
  aplica lleva la etiqueta y queda sin valor.
- "Sensible al tiempo" es `sí` cuando la respuesta contiene precios, promociones,
  disponibilidad, costos o plazos de envío, o beneficios temporales (sección 12).
- "Preguntas alternativas" separa cada formulación con una barra vertical: ` | `.
- "Palabras clave" separa los términos con comas.
- Un valor puede ocupar varias líneas. Termina donde empieza la siguiente etiqueta.

Cada categoría puede agregar los campos propios de su estructura (secciones 5 a 9), como
Detalles, Pasos, Elegibilidad, Exclusiones, Vigencia, Requisitos, Funcionamiento,
Procedimiento, Restricciones o Excepciones. Van después de "Respuesta" y antes de
"Condiciones", solo cuando se usan, y forman parte del texto de la respuesta al cargar la
FAQ.

## 20. Formato de los archivos PDF

**Archivos.** Cinco documentos en `src/main/resources/faqs/`, con un máximo de 20 FAQs cada
uno:

| Archivo | Categoría | Prefijo de ID |
|---|---|---|
| `faq-producto.pdf` | `product` | `FAQ-PROD` |
| `faq-proceso-de-compra.pdf` | `purchase` | `FAQ-COMP` |
| `faq-devoluciones.pdf` | `returns` | `FAQ-DEVO` |
| `faq-descuentos.pdf` | `discounts` | `FAQ-DESC` |
| `faq-programa-de-fidelidad.pdf` | `loyalty` | `FAQ-FIDE` |

**Identificador.** Prefijo de la categoría y un número de tres dígitos: `FAQ-DEVO-001`. El
identificador no cambia aunque cambie el texto de la FAQ.

**Encabezado del documento.** Antes de la primera FAQ, el PDF tiene dos líneas: el título
del documento y la línea `Idioma: es`. El idioma es un dato del documento completo y aplica
a todas sus FAQs.

**Bloques.** Cada FAQ es un bloque de texto que:

- empieza con una línea `ID:` seguida del identificador;
- contiene cada campo de la plantilla en su propia línea, con la etiqueta, dos puntos y el
  valor, en el orden de la sección 19;
- termina donde empieza el siguiente `ID:` o el final del documento.

El proceso de carga usa la línea `ID:` para separar las FAQs: cada bloque se convierte en un fragmento.
Por eso las etiquetas deben escribirse exactamente como en la plantilla.

**Reglas de extracción.** La aplicación extrae el texto del PDF y lo lee línea por línea,
por lo que el PDF debe cumplir los siguientes requisitos:

- texto seleccionable, no imágenes, con acentos y ñ correctos;
- una sola columna, de arriba hacia abajo;
- sin tablas, sin encabezados ni pies de página repetidos y sin números de página;
- sin división silábica al final de línea y sin ligaduras tipográficas;
- ninguna línea de contenido empieza con una etiqueta de la plantilla seguida de dos puntos.
