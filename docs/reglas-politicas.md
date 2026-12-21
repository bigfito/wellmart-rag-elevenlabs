# Corpus de políticas para la base de conocimiento — Wellmart ROC

**Español (México)** · [English (US)](reglas-politicas.en.md)

Este documento detalla todos los requisitos del corpus de políticas de Wellmart. Los
requisitos RF-16 a RF-21 del documento base remiten a él. Complementa
[las reglas para las FAQs](reglas-faqs.md).

## Adaptaciones para este proyecto

El requerimiento original se ajustó en seis puntos, acordados para la demo:

- **Políticas propias de Wellmart.** Wellmart es una empresa ficticia. Las políticas son
  sintéticas y se redactan para este proyecto. Un comercio real del mismo giro sirve solo
  para orientar la selección de temas. No se copian sus textos, plazos ni nombres comerciales.
- **Las políticas son la fuente oficial.** No hay direcciones URL públicas. Cada política es el documento
  normativo de Wellmart, y las FAQs la citan como fuente (RF-14).
- **Un PDF por política individual**, en `src/main/resources/policies/`.
- **Metadatos dentro del PDF**, como campos etiquetados, igual que en las FAQs.
- **Alcance global y español general.** Hay un solo conjunto de políticas para todos los
  mercados (`market` = `global`, `locale` = `es`). Los campos de ámbito existen para poder
  agregar políticas por país más adelante.
- **Las tres prioridades entran en la primera versión** (sección 27).

Las reglas del agente (secciones 18 a 20) forman parte de las instrucciones del sistema y
se aplican por separado del corpus que se recupera para responder.

## 1. Objetivo

Construir un corpus documental de políticas que complemente el corpus de preguntas
frecuentes (FAQs) y sirva como fuente de conocimiento para un sistema basado en
Retrieval-Augmented Generation (RAG).

El corpus contiene las políticas y reglas oficiales de Wellmart que afectan a: productos;
proceso de compra; pedidos; pagos; envíos y entregas; recolección en tienda; devoluciones;
cambios; reembolsos; descuentos y promociones; programa de fidelidad; tarjetas de regalo;
seguridad y prevención de fraude; privacidad; accesibilidad; atención al cliente.

Las políticas se mantienen diferenciadas de las FAQs:

- Las **FAQs** son preguntas habituales expresadas desde la perspectiva del cliente.
- Las **políticas** son las reglas, condiciones, restricciones y criterios oficiales que
  determinan cómo debe resolverse una situación.

## 2. Fuentes de referencia

Wellmart emite las políticas, que son la fuente oficial del corpus. Cada una indica el área
de la empresa que la emite.

Los temas que debe cubrir el corpus son los habituales en un comercio del giro: devoluciones
y cambios; reembolsos y ajustes; envíos; estado y seguimiento de pedidos; compra en línea
con recolección en tienda; ofertas y promociones; tarjetas de regalo; programa de fidelidad;
uso de productos; privacidad y seguridad; términos de uso; accesibilidad; atención al
cliente.

## 3. Devoluciones, cambios y reembolsos

Documentación sobre: política general de devoluciones; devolución de compras en línea;
devolución de compras en tienda; devolución de compras a vendedores autorizados;
devoluciones con recibo, con recibo de regalo y sin recibo; cambios de producto; cambios de
fragancia; productos defectuosos, dañados o incorrectos; devolución por correo; devolución
en tienda; reembolsos; métodos para emitir reembolsos; ajustes de precio; tratamiento de
descuentos, de promociones y de artículos gratuitos durante un reembolso; restricciones y
excepciones.

Estas políticas permiten al RAG diferenciar entre `return`, `exchange`, `refund` y
`price_adjustment`.

## 4. Envíos, entregas y recolección

Documentación sobre: opciones de envío; condiciones de envío gratuito; destinos
disponibles; preparación y envío de pedidos; estado del pedido; seguimiento; modificación
de dirección; pedidos retrasados; pedidos perdidos; paquetes no recibidos; productos
faltantes; productos dañados durante el transporte; recolección en tienda; compra en línea con
recolección en tienda; condiciones para recoger un pedido; pedidos no recogidos; incidencias
de entrega.

Las políticas distinguen entre `shipping`, `delivery`, `tracking`, `store_pickup` y
`delivery_issue`.

## 5. Pedidos y proceso de compra

Documentación sobre: creación del pedido; carrito de compra; proceso de pago (checkout);
confirmación del pedido; cancelación; modificación del pedido; disponibilidad de productos;
problemas al realizar el pedido; pedidos incompletos; gestión de incidencias de pedidos.

No se asume que un pago autorizado equivale a un pedido completado, salvo que la política
lo establezca.

Las políticas de pedido se relacionan con las de pago, envío, promociones, fidelidad y
devolución.

## 6. Pagos

Documentación sobre: métodos de pago aceptados; tarjetas de crédito y de débito; tarjetas
de regalo; billeteras digitales; servicios de pago admitidos; pagos fraccionados, cuando
existan; autorización del pago; rechazo del pago; incidencias de facturación; restricciones
sobre métodos de pago; combinación de métodos de pago; problemas con el cobro; prevención
de fraude en pagos.

Nunca se infieren métodos de pago o mecanismos que la política no documente.

## 7. Descuentos, promociones y cupones

Documentación sobre: códigos promocionales; cupones; ofertas; descuentos; promociones por
cantidad; artículos gratuitos; promociones de combinación de productos; envío gratuito;
promociones exclusivas para miembros; requisitos mínimos de compra; productos elegibles y
excluidos; combinación de promociones; restricciones; aplicación incorrecta de una
promoción; códigos que no funcionan; caducidad; ámbito geográfico; promociones en línea;
promociones específicas de tienda.

Las promociones se tratan como información potencialmente temporal. Cada política
promocional permite identificar, cuando la política lo especifica: fecha de inicio; fecha
de finalización; productos elegibles; productos excluidos; canal; mercado; tipo de cliente;
requisitos; restricciones.

Una promoción temporal nunca se transforma en una regla permanente del producto.

## 8. Programa de fidelidad

Documentación sobre el programa de fidelidad de Wellmart: inscripción; elegibilidad;
gestión de la cuenta; acumulación de puntos; compras elegibles; compras que no generan
puntos; asociación de compras con la cuenta; puntos faltantes; historial de puntos;
recompensas; canje; recompensas de cumpleaños; ofertas exclusivas; cancelaciones y
devoluciones que afectan a puntos o recompensas; expiración; restricciones; suspensión y
cancelación de cuentas; modificaciones y terminación del programa.

La documentación separa cuatro conceptos:

1. Términos y condiciones jurídicos del programa.
2. Reglas operativas del programa.
3. FAQs explicativas del programa.
4. Promociones temporales para miembros.

Una promoción exclusiva para miembros no se considera automáticamente un beneficio
permanente del programa de fidelidad.

## 9. Tarjetas de regalo

Documentación sobre: compra de tarjetas de regalo; uso; restricciones; uso en línea; uso en
tienda; combinación con otros métodos de pago; saldo; tarjetas perdidas o robadas;
problemas durante su uso; prevención de estafas; reembolsos de compras pagadas con tarjeta
de regalo.

## 10. Productos: uso y seguridad

Documentación sobre: modo de uso; precauciones; advertencias; almacenamiento;
conservación; exposición al calor y al frío; productos recibidos derretidos o congelados;
productos dañados; uso adecuado; situaciones en las que corresponde comunicarse con atención
al cliente.

El sistema distingue entre la información descriptiva del producto y las políticas de
seguridad o de uso.

## 11. Productos: ingredientes y formulación

Documentación sobre: ingredientes; ingredientes destacados; formulación; cambios de
formulación documentados; afirmaciones sobre ingredientes excluidos; pruebas
dermatológicas; afirmaciones sobre ensayos con animales; información sobre sensibilidad o
alergias, cuando Wellmart la proporciona.

El corpus permite que el agente informe sobre los ingredientes y las declaraciones que
Wellmart publica. El sistema RAG no convierte esa información en: diagnóstico médico;
recomendación médica personalizada; garantía de ausencia de reacciones; garantía de
compatibilidad con una persona determinada.

## 12. Disponibilidad y ciclo de vida del producto

Documentación sobre: disponibilidad en línea y en tienda; productos exclusivos en línea;
productos de temporada; productos temporalmente agotados; productos descontinuados;
regreso de productos o fragancias; sustituciones; productos relacionados.

El inventario y la disponibilidad se consideran información dinámica.

## 13. Privacidad y datos personales

Políticas sobre: privacidad; recopilación y uso de datos personales; cookies; tecnologías
de seguimiento; preferencias de privacidad; comunicaciones comerciales; datos asociados a
la cuenta y al programa de fidelidad; acceso, corrección y eliminación de información
personal; derechos de privacidad aplicables.

Las políticas conservan el ámbito territorial en el que resultan aplicables.

## 14. Seguridad y prevención de fraude

Documentación sobre: protección de cuentas; fraude en pagos; fraude con tarjetas de regalo;
estafas; protección de credenciales; canales oficiales de soporte; notificación de
problemas de seguridad; situaciones que requieren comunicarse con atención al cliente.

Las políticas de seguridad tienen prioridad sobre las FAQs genéricas cuando existe un
conflicto entre ambas.

## 15. Términos de uso

Documentación aplicable al uso de: sitio web; aplicaciones; cuentas de usuario; servicios
digitales; propiedad intelectual; contenido aportado por usuarios; restricciones de uso;
responsabilidades; resolución de conflictos; actualizaciones de los términos.

El objetivo no es que el agente dé asesoría jurídica, sino que pueda localizar y resumir
la información publicada por Wellmart.

## 16. Accesibilidad

Documentación sobre: accesibilidad del sitio; compatibilidad documentada con tecnologías de
asistencia; canales de soporte de accesibilidad; mecanismos para solicitar asistencia;
incidencias de accesibilidad conocidas.

## 17. Atención al cliente y escalamiento

Documentación sobre los mecanismos oficiales de soporte. Debe ser posible determinar:

- cuándo puede resolverse una solicitud mediante autoservicio;
- cuándo corresponde usar soporte automatizado;
- cuándo corresponde comunicarse con atención al cliente;
- los canales oficiales disponibles;
- los tipos de incidencias atendidas;
- las rutas específicas de soporte.

Las rutas de escalamiento se relacionan con las demás políticas. Por ejemplo:

- `return` → `customer_support`
- `payment_issue` → `customer_support`
- `missing_reward` → `loyalty_support`
- `security_issue` → `security_support`

Las relaciones representan solo rutas documentadas en una política.

## 18. Reglas de comportamiento del agente

Además de las políticas comerciales, existe un conjunto separado de reglas que gobierna el
comportamiento del agente RAG. Son reglas del sistema y no deben confundirse con las
políticas comerciales de Wellmart.

Al iniciar, [CopilotoService](../src/main/java/cloud/bigfito/rag/service/copiloto/CopilotoService.java)
lee la [identidad del agente](../src/main/resources/prompts/identidad-agente.md) y las
[instrucciones del sistema](../src/main/resources/prompts/instrucciones-sistema.txt).
El saludo, la despedida y las consultas al modelo incluyen la identidad y las reglas comunes.
Solo las consultas añaden el bloque que comienza con `=== REGLAS PARA CONSULTAS ===`.
Los cambios en estos recursos requieren reiniciar la aplicación. Las reglas no se guardan
en MongoDB ni se recuperan por búsqueda.

### 18.1. Precedencia

Cuando varias fuentes dan información sobre una misma pregunta, se favorece la fuente
oficial que representa la regla aplicable y vigente. Orden de referencia, que también
define el campo `authority_level`:

1. políticas oficiales;
2. términos y condiciones específicos;
3. promociones y condiciones específicas;
4. documentación operativa;
5. FAQs;
6. documentación descriptiva de productos;
7. contenido histórico.

La precedencia efectiva se ajusta a la naturaleza de la pregunta y no solo a este orden.

### 18.2. No inferencia

El agente no inventa: plazos; importes; porcentajes; requisitos; excepciones;
elegibilidad; disponibilidad; fechas; promociones; canales de atención; condiciones de
devolución.

Si la información recuperada no contiene la respuesta, el sistema indica que no dispone de
información suficiente.

### 18.3. Ámbito

Cada política identifica su ámbito con estas dimensiones: `market`, `locale`, `channel`,
`customer_type`, `purchase_origin`, `product_category`, `effective_date`,
`expiration_date`.

No se usa una regla de un mercado para responder automáticamente sobre otro mercado.

## 19. Información temporal

Se consideran especialmente sensibles al tiempo: precios; promociones; inventario;
disponibilidad; envío gratuito; códigos promocionales; beneficios temporales; ofertas para
miembros; disponibilidad para recolección.

Los documentos con este conocimiento incluyen `effective_date`, `expiration_date`,
`last_verified` y `status`. Cuando la política no establece una fecha de inicio o de fin,
esos valores no se inventan.

## 20. Escalamiento

Situaciones en las que el RAG no debe intentar resolver la solicitud solo con conocimiento
documental:

- posible fraude;
- cargos desconocidos;
- problemas de seguridad;
- pedido que no puede localizarse;
- conflicto entre políticas;
- solicitud de excepción a una política;
- discrepancia con un reembolso;
- discrepancia con puntos o recompensas;
- situaciones de salud relacionadas con el uso de un producto;
- casos para los que la documentación recuperada no es suficiente.

La respuesta indica el canal oficial de escalamiento solo cuando ese canal puede
recuperarse de una política de atención al cliente.

## 21. Estructura de metadatos

Cada documento de política incluye metadatos suficientes para filtrado, recuperación,
trazabilidad y control de vigencia.

| Campo en el PDF | Metadato | Valores | Obligatorio |
|---|---|---|---|
| ID de política | `policy_id` | Identificador único (sección 31) | Sí |
| Nombre | `policy_name` | Nombre oficial de la política | Sí |
| Tipo | `policy_type` | `policy`, `terms`, `promotion`, `operational` | Sí |
| Categoría | `category` | Taxonomía de la sección 30 | Sí |
| Subcategoría | `subcategory` | Clasificación específica | No |
| Mercado | `market` | `global` en la demo | Sí |
| Idioma | `locale` | `es` en la demo | Sí |
| Canal | `channel` | `online`, `store`, `all` | No |
| Tipo de cliente | `customer_type` | Por ejemplo, miembro del programa | No |
| Origen de la compra | `purchase_origin` | `online`, `store`, `authorized_seller` | No |
| Categoría de producto | `product_category` | Cuando aplica a una sola | No |
| Vigente desde | `effective_date` | Fecha `AAAA-MM-DD` | No |
| Vigente hasta | `expiration_date` | Fecha `AAAA-MM-DD` | No |
| Última verificación | `last_verified` | Fecha `AAAA-MM-DD` | Sí |
| Versión | `version` | Número de versión | Sí |
| Sustituye a | `supersedes` | `policy_id` de la versión anterior | No |
| Fuente | `source` | Área de Wellmart que emite la política | Sí |
| Tipo de fuente | `source_type` | `official_policy` | Sí |
| Nivel de autoridad | `authority_level` | 1 a 4, según la sección 18.1 | Sí |
| Sensible al tiempo | `is_time_sensitive` | `sí`, `no` | Sí |
| Requiere escalamiento | `requires_human_escalation` | `sí`, `no` | Sí |
| Políticas relacionadas | `related_policy_ids` | Lista de `policy_id` | No |
| Estado | `status` | Sección 22 | Sí |

Los campos se dejan sin valor cuando la política no permite determinarlos. No se generan
valores por inferencia.

El tipo de política determina su nivel de autoridad: `policy` = 1, `terms` = 2,
`promotion` = 3 y `operational` = 4.

El metadato `related_faq_ids` no se escribe en el PDF: la carga lo calcula a partir del
campo Fuente de las FAQs, para no mantener la misma relación en dos lugares.

## 22. Estados documentales

| Estado | Significado |
|---|---|
| `active` | Vigente. Es el único estado que se recupera como respuesta actual. |
| `under_review` | En revisión. |
| `expired` | Venció su fecha de fin. |
| `superseded` | Sustituida por otra política. |
| `archived` | Retirada. |

Las políticas históricas no se eliminan automáticamente. Las sustituidas pueden conservarse
como conocimiento histórico, claramente diferenciadas de las vigentes para que no se
recuperen como respuesta actual.

Las FAQs usan su propio vocabulario de estado (`activo`, `revisión`, `obsoleto`). En ambos
corpus solo el estado vigente aparece en las búsquedas.

## 23. Relación entre FAQs y políticas

FAQs y políticas son colecciones lógicamente separadas pero relacionadas.

Ejemplo: la FAQ "¿Puedo devolver un producto que compré en línea?" se relaciona con la
política de devolución de compras en línea.

- La FAQ da una explicación orientada al cliente.
- La política da la regla normativa.

Cuando la pregunta requiere conocer condiciones, restricciones o excepciones, el RAG puede
recuperar ambos documentos.

La relación se define en un solo lugar: el campo Fuente de la FAQ, con el identificador de
la política y el número de sección. Ejemplo: `POL-DEVO-002, sección 3`.

## 24. Granularidad documental

Una política extensa no se convierte en un único fragmento vectorial. Los documentos se
segmentan por reglas semánticamente coherentes.

Ejemplo: una política de devoluciones produce unidades independientes sobre elegibilidad;
compra en línea; compra en tienda; devolución con recibo; devolución sin recibo; producto
defectuoso; método de reembolso; promociones durante el reembolso; excepciones.

Cada fragmento conserva los metadatos que identifican su política de origen.

## 25. Trazabilidad

Toda política conserva la relación **fragmento → documento de política → fuente oficial**.

Como mínimo: `policy_id`, `source`, `last_verified`, `version`, `status`.

El objetivo es poder determinar después por qué el RAG generó una respuesta y qué documento
usó como evidencia.

## 26. Requisitos de calidad documental

Antes de publicar un documento en la base de conocimiento se comprueba que:

- lo emite un área autorizada de Wellmart;
- corresponde al mercado correcto;
- su categoría es correcta;
- no duplica otra política;
- sus fechas se conservan correctamente;
- las promociones temporales no se convierten en reglas permanentes;
- no se añadieron condiciones por inferencia;
- conserva su fuente;
- su contenido puede comprenderse fuera del documento original;
- los fragmentos derivados conservan la trazabilidad hacia el documento padre.

## 27. Priorización

Las tres prioridades entran en la primera versión. El orden indica qué redactar primero.

**Prioridad 1:** devoluciones; cambios; reembolsos; envíos; seguimiento y problemas de
entrega; recolección en tienda; descuentos, promociones y cupones; programa de fidelidad;
pagos; cancelaciones de pedidos.

**Prioridad 2:** tarjetas de regalo; seguridad del producto; ingredientes; disponibilidad
y productos descontinuados; atención al cliente y escalamiento.

**Prioridad 3:** privacidad; términos de uso; seguridad y fraude; accesibilidad; demás
documentación normativa relevante.

## 28. Criterio de aceptación

El requerimiento se considera cumplido cuando:

- existe una taxonomía consistente para las políticas;
- las políticas están separadas de las FAQs;
- cada documento mantiene trazabilidad hacia su fuente oficial;
- puede distinguirse el conocimiento estable de la información temporal;
- pueden identificarse las políticas sustituidas u obsoletas;
- las promociones y los precios no se convierten en conocimiento permanente;
- las políticas pueden filtrarse por canal, origen de la compra y categoría de producto (el mercado y el idioma tienen un solo valor y no se filtran);
- los documentos pueden segmentarse para búsqueda vectorial sin perder su contexto;
- existe relación entre FAQs y políticas;
- el RAG puede recuperar la política usada como fundamento de una respuesta;
- existe una estrategia para las situaciones que requieren escalamiento;
- la ausencia de información no provoca que el sistema genere reglas inexistentes.

## 29. Resultado esperado

Una base de conocimiento con tres capas claramente diferenciadas:

| Capa | Contenido | Ubicación |
|---|---|---|
| 1. FAQs | Preguntas y respuestas en el lenguaje del cliente. | PDF en `faqs/`, cargados en MongoDB. |
| 2. Políticas | Reglas, condiciones, restricciones y excepciones oficiales. | PDF en `policies/`, cargados en MongoDB. |
| 3. Reglas del agente | Cómo el sistema selecciona fuentes, maneja información temporal, evita inferencias, resuelve conflictos y escala. | Identidad e instrucciones del sistema (sección 18). |

Las tres capas se relacionan mediante identificadores y metadatos, sin duplicar contenido.

## 30. Taxonomía y catálogo inicial de políticas

Catálogo propuesto a partir de los temas de las secciones 3 a 17. Hay un PDF por cada
fila. Puede ajustarse al redactar: la taxonomía de categorías se mantiene fija.

| Categoría | `category` | Prefijo | Prioridad |
|---|---|---|---|
| Devoluciones, cambios y reembolsos | `returns` | `POL-DEVO` | 1 |
| Envíos, entregas y recolección | `shipping` | `POL-ENVI` | 1 |
| Pedidos y proceso de compra | `orders` | `POL-PEDI` | 1 |
| Pagos | `payments` | `POL-PAGO` | 1 |
| Descuentos, promociones y cupones | `discounts` | `POL-PROM` | 1 |
| Programa de fidelidad | `loyalty` | `POL-FIDE` | 1 |
| Tarjetas de regalo | `gift_cards` | `POL-TARJ` | 2 |
| Productos: uso y seguridad | `product_safety` | `POL-USO` | 2 |
| Productos: ingredientes y formulación | `product_ingredients` | `POL-INGR` | 2 |
| Disponibilidad y ciclo de vida | `product_availability` | `POL-DISP` | 2 |
| Atención al cliente y escalamiento | `customer_care` | `POL-ATEN` | 2 |
| Privacidad y datos personales | `privacy` | `POL-PRIV` | 3 |
| Seguridad y prevención de fraude | `security` | `POL-SEGU` | 3 |
| Términos de uso | `terms` | `POL-TERM` | 3 |
| Accesibilidad | `accessibility` | `POL-ACCE` | 3 |

### Prioridad 1

| ID | Política |
|---|---|
| `POL-DEVO-001` | Política general de devoluciones |
| `POL-DEVO-002` | Devolución de compras en línea |
| `POL-DEVO-003` | Devolución de compras en tienda |
| `POL-DEVO-004` | Devolución de compras a vendedores autorizados |
| `POL-DEVO-005` | Devoluciones con recibo, con recibo de regalo y sin recibo |
| `POL-DEVO-006` | Cambios de producto y de fragancia |
| `POL-DEVO-007` | Productos defectuosos, dañados o incorrectos |
| `POL-DEVO-008` | Reembolsos y métodos de reembolso |
| `POL-DEVO-009` | Ajustes de precio |
| `POL-DEVO-010` | Descuentos, promociones y artículos gratuitos en un reembolso |
| `POL-ENVI-001` | Opciones, destinos y costos de envío |
| `POL-ENVI-002` | Preparación, estado y seguimiento del pedido |
| `POL-ENVI-003` | Cambio de dirección de entrega |
| `POL-ENVI-004` | Incidencias de entrega |
| `POL-ENVI-005` | Recolección en tienda |
| `POL-PEDI-001` | Creación y confirmación del pedido |
| `POL-PEDI-002` | Modificación y cancelación de pedidos |
| `POL-PEDI-003` | Disponibilidad e incidencias al realizar un pedido |
| `POL-PAGO-001` | Métodos de pago aceptados y su combinación |
| `POL-PAGO-002` | Autorización, rechazo y cobro del pago |
| `POL-PAGO-003` | Incidencias de facturación y cobro |
| `POL-PROM-001` | Reglas generales de promociones y descuentos |
| `POL-PROM-002` | Códigos promocionales y cupones |
| `POL-PROM-003` | Promociones por cantidad y artículos gratuitos |
| `POL-PROM-004` | Combinación, exclusiones y restricciones de promociones |
| `POL-PROM-005` | Promociones exclusivas para miembros |
| `POL-FIDE-001` | Términos y condiciones del programa de fidelidad |
| `POL-FIDE-002` | Inscripción, elegibilidad y gestión de la cuenta |
| `POL-FIDE-003` | Acumulación de puntos |
| `POL-FIDE-004` | Recompensas y canje |
| `POL-FIDE-005` | Efecto de cancelaciones y devoluciones en los puntos |
| `POL-FIDE-006` | Suspensión y cancelación de cuentas, y cambios al programa |

### Prioridad 2

| ID | Política |
|---|---|
| `POL-TARJ-001` | Compra y uso de tarjetas de regalo |
| `POL-TARJ-002` | Saldo, pérdida y robo de tarjetas de regalo |
| `POL-TARJ-003` | Reembolsos de compras pagadas con tarjeta de regalo |
| `POL-USO-001` | Uso, precauciones y advertencias de los productos |
| `POL-USO-002` | Almacenamiento y exposición al calor o al frío |
| `POL-INGR-001` | Ingredientes y formulación |
| `POL-INGR-002` | Declaraciones sobre pruebas, ingredientes excluidos y sensibilidad |
| `POL-DISP-001` | Disponibilidad en línea y en tienda |
| `POL-DISP-002` | Productos de temporada, agotados y descontinuados |
| `POL-ATEN-001` | Canales de atención y autoservicio |
| `POL-ATEN-002` | Rutas de escalamiento |

### Prioridad 3

| ID | Política |
|---|---|
| `POL-PRIV-001` | Aviso de privacidad y uso de datos personales |
| `POL-PRIV-002` | Cookies y preferencias de comunicación |
| `POL-PRIV-003` | Derechos sobre los datos personales |
| `POL-SEGU-001` | Protección de cuentas y credenciales |
| `POL-SEGU-002` | Fraude en pagos y en tarjetas de regalo |
| `POL-SEGU-003` | Reporte de incidentes de seguridad |
| `POL-TERM-001` | Términos de uso del sitio y de las aplicaciones |
| `POL-TERM-002` | Cuentas, contenido de usuarios y propiedad intelectual |
| `POL-ACCE-001` | Accesibilidad y canales de asistencia |

Total: 52 políticas (32 de prioridad 1, 11 de prioridad 2 y 9 de prioridad 3).

## 31. Formato de los archivos PDF

**Archivos.** Un PDF por política en `src/main/resources/policies/`. El nombre del archivo
es el identificador en minúsculas: `pol-devo-002.pdf`.

**Identificador.** Prefijo de la categoría y un número de tres dígitos: `POL-DEVO-002`. No
cambia aunque cambie el texto.

**Versiones.** Hay un solo archivo y un solo conjunto de documentos en MongoDB por
identificador. Una versión nueva se escribe en el mismo archivo, conserva el identificador
e incrementa el valor del campo Versión; al cargarla, sus secciones reemplazan a las anteriores. La base
no guarda dos versiones con el mismo identificador: el `_id` de una sección es el
identificador y el número de sección, sin la versión.

Cuando hace falta conservar el texto anterior para consulta o auditoría, se publica como
una política aparte, con su propio identificador y el estado `superseded`. La versión
vigente la identifica en "Sustituye a". Es el caso de `POL-DEVO-011`, que guarda la versión de
2025 de `POL-DEVO-001`.

**Encabezado.** El PDF empieza con los campos de la sección 21, uno por línea, con la
etiqueta, dos puntos y el valor. El encabezado aplica a todas las secciones del documento.

- Todos los campos aparecen siempre, en el orden de la sección 21. Un campo opcional que no
  aplica lleva la etiqueta y queda sin valor.
- "Políticas relacionadas" separa los identificadores con comas.
- "Sensible al tiempo" y "Requiere escalamiento" valen `sí` o `no`.
- "Requiere escalamiento" es del encabezado: vale para toda la política. Se marca `sí` solo
  cuando toda la política trata de un caso que se escala siempre (fraude, seguridad, salud).
  Una política mixta, en la que solo una sección ordena escalar, se marca `no`: ahí el
  escalamiento lo reconoce el agente al leer la sección (RF-21).

**Secciones.** Después del encabezado, el contenido se divide en secciones numeradas. Cada
sección:

- empieza con una línea `Sección N. Título`;
- contiene una sola regla o un grupo de condiciones sobre el mismo punto;
- se entiende sin leer las demás secciones.

El proceso de carga usa las líneas `Sección N.` para separar el documento: cada sección se convierte
en un fragmento, identificado por el `policy_id` y el número de sección.

**Importes por país.** Cuando una regla necesita un importe, se escribe como una lista con
una línea por país, por ejemplo `México (MXN): 99.00`. No se usan tablas.

**Reglas de extracción.** La aplicación extrae el texto del PDF y lo lee línea por línea,
por lo que el PDF debe cumplir los siguientes requisitos:

- texto seleccionable, no imágenes, con acentos y ñ correctos;
- una sola columna, de arriba hacia abajo;
- sin tablas, sin encabezados ni pies de página repetidos y sin números de página;
- sin división silábica al final de línea y sin ligaduras tipográficas;
- ninguna línea de contenido empieza con una etiqueta del encabezado seguida de dos puntos,
  ni con la palabra "Sección" seguida de un número.
