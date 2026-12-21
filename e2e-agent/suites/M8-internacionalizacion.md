# M8 · Internacionalización ES ↔ EN

Seguir el [contrato de ejecución](../AGENTS.md) y el [arranque](../README.es.md#arranque). Generar el dataset y preparar una corrida nueva con `node e2e-agent/scripts/preparar-corrida.mjs idiomas-01 --sin-llm M8`. Son 21 casos comunes. Con autorización expresa para el proveedor y las decisiones de memoria, preparar otra corrida con `--completo` para los 26. Ejecutar en orden a 1440×900 salvo los dos casos móviles a 390×844.

Para cada ID guardar el JSON y la captura saneada. Anotar ruta pública, idioma del documento, controles observados, referencias del dataset y resultado de cada paso. Revisar consola y red sin conservar cabeceras, cookies ni datos privados. Límites de espera de 30 s para interfaz y 180 s para modelo. Sin una precondición comprobable marcar BLOQUEADA la verificación afectada.

## Detección, selector y sesión

Cada detección empieza en un perfil nuevo sin cookie, configurado antes de navegar a `/login`. Usar la configuración de idioma del navegador o un perfil de laboratorio preparado para omitir la cabecera. No sustituir la ausencia de cabecera por una cadena vacía ni por otro idioma. Leer `lang` en el elemento raíz y cotejar título, etiquetas, botón y mensajes de validación. En cada cambio verificar ruta conservada, una sola opción con `aria-pressed=true`, nombres accesibles, foco visible al tabular y ausencia de solapamientos.

| ID | Acción y aceptación |
|---|---|
| M8-deteccion-en-US | Con `Accept-Language: en-US` exigir `<html lang="en">` y acceso en inglés. |
| M8-deteccion-sinCabecera | Sin `Accept-Language` exigir `<html lang="es">` y acceso en español. |
| M8-deteccion-fr-FR | Con solo `fr-FR` exigir `<html lang="es">` y acceso en español. |
| M8-selector-login-raton | En `.home-topbar` de `/login` pulsar EN y ES con ratón. Verificar ambos formularios localizados. |
| M8-selector-login-teclado | Alcanzar EN con Tab y activar con Entrar. Volver a ES con Mayús+Tab y Espacio, sin ratón. Iniciar sesión de prueba. |
| M8-selector-escritorio-raton | En `/home` alternar ES → EN → ES desde `.carril` con clic. Repetir M1-04 en ambos idiomas. |
| M8-selector-escritorio-teclado | Repetir en `.carril` con Tab, Mayús+Tab, Entrar y Espacio. Completar M1-04 con teclado. |
| M8-selector-movil-raton | A 390×844 cambiar EN y ES con puntero desde `.app-topbar`. Abrir y cerrar navegación y comprobar acceso al chat. |
| M8-selector-movil-teclado | Con el mismo viewport alternar ambos idiomas por teclado. Verificar recorrido de foco, menú y compositor sin desbordamiento horizontal. |
| M8-persistencia | En perfil de preferencia española seleccionar EN. Recargar, visitar Pedidos, FAQs, Políticas e Historial y cerrar sesión. Comprobar que `wellmart_lang` prevalece por el comportamiento en cada destino, incluido `/login` y el siguiente acceso. Repetir con ES sobre preferencia inglesa y terminar en EN. |

[M1-04](M1-acceso-sesion.md) exige recorrer los cinco destinos del carril, un único `aria-current=page` correcto y abrir y cerrar `.cuenta` sin desconectar. Comprobar estado y acción de cierre en la cuenta.

## Catálogos ingleses y pedidos

Usar `faqsEn` y `politicasEn`. F es `FAQ-DEVO-001` y P es `POL-DEVO-001`. En cada modalidad empezar y terminar sin consulta, con 100 por página. Comparar el conjunto completo de IDs únicos y textos con la referencia inglesa, incluidos los registros no vigentes. Los IDs son comunes a los dos idiomas, por lo que hay que contrastar preguntas, nombres, categorías y fragmentos. Con consulta exigir resultados relevantes no vacíos, todos dentro del catálogo EN, sin duplicados, sin mezcla ES y sin fijar posición ni exigir que una búsqueda limitada devuelva el catálogo entero. Anotar consulta, tipo, total, IDs y detalle abierto. Verificar retorno, paginación y ausencia de `@en` en enlaces.

| ID | Acción y aceptación |
|---|---|
| M8-faqs-catalogo | En `/faqs` cotejar exactamente 87 FAQs, 85 activas. Abrir `/faqs/FAQ-DEVO-001`, contrastar pregunta, respuesta y alternativas. Cambiar a ES y volver a EN sobre el mismo ID. |
| M8-faqs-texto | Elegir texto, buscar `F.palabrasClave[0]`, comprobar la coincidencia y abrir una pregunta sobre devoluciones. |
| M8-faqs-semantica | Elegir semántica, buscar `F.alternativas[1]` y contrastar el significado de la respuesta con la pregunta. |
| M8-faqs-hibrida | Elegir híbrida, buscar `F.pregunta` y revisar origen y fragmentos en inglés. |
| M8-politicas-catalogo | En `/politicas` cotejar exactamente 55 políticas, 52 activas y 227 secciones en total. Abrir General Returns Policy y seguir `/politicas/POL-DEVO-001#seccion-2`. Cotejar título y sección. Cambiar a ES y volver a EN sobre el mismo ID. |
| M8-politicas-texto | Elegir texto y buscar `P.nombre`. Comprobar términos y abrir la sección enlazada. |
| M8-politicas-semantica | Elegir semántica y buscar `F.alternativas[1]`. Contrastar el pasaje y el ancla con la política devuelta. |
| M8-politicas-hibrida | Elegir híbrida y buscar `F.pregunta`. Revisar origen, vigencia, fragmento y sección de devolución. |
| M8-pedidos | Repetir [M3-02 y M3-03](M3-pedidos.md) en inglés con cliente 1. Cotejar lista, detalle y pago con la semilla y las referencias siguientes. |

Para texto e híbrida contrastar además con las pruebas de índices y repositorios que la ruta inglesa usa `multi: "en"` con `lucene.english` y filtro `metadata.locale=en`. La semántica debe prefiltrar el mismo idioma. La interfaz por sí sola no demuestra el analizador elegido.

En `WM-0016` esperar Shipped, `CE-1016`, 395.10 MXN y país Mexico. Unir cada línea por SKU con `productosEn` y país por código con `paisesEn`. Para `WM-FR-3101` exigir Market Amber, Perfumed Mist y 236 ml. Revisar insignias de entrega y pago, fechas `MMM d, uuuu` y hora de los instantes según la zona configurada (por defecto `America/Mexico_City`). Volver a ES y comprobar que cambian los textos y se conservan importes, moneda, guía y folio. Evitar capturar domicilios o referencias de pago.

## Conversación activa en ambos modos

En `--sin-llm` usar únicamente el [servicio de conexión local](../scripts/conexion-local.mjs) aislado según la guía. Si no se puede garantizar el aislamiento, bloquear ambos casos. Usar cliente sintético 1 identificado según [M2](M2-clientes-identificacion.md), sin enviar consultas ni guardar resúmenes. Cambiar en reposo desde `/home`. Verificar mismo cliente, hilo, saludo histórico intacto, estado conectado y compositor habilitado sin saludo duplicado tras recargar. Desconectar una sola vez y verificar compositor inactivo.

| ID | Acción y aceptación |
|---|---|
| M8-conversacion-es-en | Conectar en ES y observar saludo en español. Cambiar a EN y verificar controles, estado y despedida en inglés. |
| M8-conversacion-en-es | Abrir otro hilo en EN, observar saludo en inglés. Cambiar a ES y verificar controles, estado y despedida en español. |

## Solo `--completo`

Aplicar [M7](M7-conversacion-ia.md) y el [recorrido de evidencia de M6](M6-historial-fuentes.md) a cada turno. Abrir todas las citas, comprobar pasaje, atribución, ficha y retorno al hilo. Registrar cantidad abierta y total, sin inventar fuentes para respuestas privadas. Empezar en EN sin cliente para M8-sinCliente; después identificar un titular sintético antes de conectar para los casos restantes. Usar un titular sintético sin preferencia previa para los últimos dos casos. No repetir envíos o decisiones tras una espera agotada.

| ID | Acción y aceptación |
|---|---|
| M8-sinCliente | Equivalente de M7-sinCliente en EN. Revisar el compositor antes de identificar: Connect agent y Send bloqueados, aviso en inglés pidiendo identificación, sin envíos ni apertura de SSE. |
| M8-Q13 | Equivalente de M7-Q13. Identificar cliente sintético 1, conectar en EN y preguntar “What is the list price of Night Cedar WM-CC-2402 in Mexico?” Verificar 349.00 MXN, producto de `productosEn` y fuente navegable en inglés. Desconectar sin guardar resumen. |
| M8-turnos | Identificar cliente 1 y conectar en ES. Preguntar “¿Dónde está el pedido WM-0016?”. Cambiar a EN y preguntar “What is its tracking number?” sin repetir folio. Exigir CE-1016, Centro Envíos y cita propia. Volver a ES y preguntar “¿Con qué paquetería viene?”. Verificar respuestas nuevas en el idioma activo, historial intacto, mismo hilo y cliente. Desconectar sin guardar resumen. |
| M8-aprobar | En EN conectar con el titular de prueba y enviar “I prefer to return items in store.” Revisar la propuesta, cancelar, comprobar que sigue sin guardarse y aprobar una vez con autorización. Verificar una sola preferencia. Desconectar sin guardar resumen. |
| M8-recuerdo | Equivalente de M7-recuerdo. Reconectar al mismo cliente en EN y preguntar “How do I prefer to return items?” Comprobar devolución en tienda, atribución a memoria del cliente y preferencia en el panel Memory, independiente del historial. Revisar cualquier cita navegable. Desconectar sin guardar resumen. |
