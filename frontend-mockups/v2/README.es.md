# Wellmart ROC · Maquetas v2

[English](README.md) · **Español (México)**

Propuesta v2 con las 23 vistas de v1 y un concepto de voz. Abre el [catálogo](index.html) en el navegador. No necesita servidor ni conexión.

La idea que organiza la interfaz es que **cada afirmación se lee junto a su prueba**. Al seleccionar una frase de la respuesta, el panel derecho muestra el pasaje que la respalda, con la cita textual marcada. Por debajo de 1024 px, la prueba se abre debajo de la frase.

| Grupo | Vistas | Qué cambia frente a v1 |
|---|---|---|
| Conversación | [Respuesta](home.html), [sin cliente](home-sin-cliente.html), [escalamiento](home-escalamiento.html), [información insuficiente](home-abstencion.html), [pedido ajeno](home-acceso-pedidos.html) | Una navegación estrecha y una línea de cliente sustituyen las tres franjas superiores. La pregunta encabeza el turno. Evidencia, Historial y Memoria comparten el panel |
| Actividad del agente | [Trabajando](home-actividad-trabajando.html), [pasos](home-actividad-expandido.html), [fallida](home-actividad-fallida.html), [cancelada](home-actividad-cancelado.html), [reconectando](home-actividad-reconectando.html) | El progreso ocupa el lugar de la respuesta que se está preparando |
| Clientes | [Pedidos](pedidos.html), [detalle](pedido-detalle.html), [historial](historial.html), [conversación anterior](historial-detalle.html) | El pedido empieza por el recorrido del envío. Una conversación anterior se lee con su evidencia |
| Conocimiento | [FAQs](faqs.html), [detalle de FAQ](faq-detalle.html), [políticas](politicas.html), [detalle de política](politica-detalle.html), [fuentes](fuentes.html) | La búsqueda es la acción principal. La sección citada se resalta al llegar |
| Acceso y errores | [Inicio de sesión](login.html), [credenciales incorrectas](login-error.html), [cuenta bloqueada](login-bloqueado.html), [error](error.html) | El acceso explica el producto con una afirmación y su política |
| Propuesta futura | [Concepto de voz](concepto-voz.html) | El backend actual no tiene voz y la maqueta no usa audio ni micrófono |

Los cambios que superan la guía de marca están en [AMPLIACIONES-MARCA.es.md](AMPLIACIONES-MARCA.es.md).

## Conexión con el backend

- **Se conservan** las rutas, los métodos, los campos de los formularios, los identificadores y los atributos `data-*` que usan los scripts.
- **Scripts de producción sin cambios:** `iconos`, `interfaz`, `fuentes-consulta`, `acceso`, `catalogo`, `identificar-cliente`, `clientes-pedidos`, `conexion-agente` y `memoria-cliente` son copias exactas de `src/main/resources/static/js/`. También lo es `css/wellmart.css`.
- **Script nuevo para la aplicación:** [evidencia.js](js/evidencia.js). Lee los datos que ya emiten las plantillas y no llama al servidor. Si falta, la cita abre el diálogo actual.
- **Solo para las maquetas:** [estatico.js](js/estatico.js) detiene los envíos y [voz.js](js/voz.js) mueve el concepto de voz.

`chat.js` e `historial.js` necesitan el servidor y no se cargan aquí. Su comportamiento con v2 debe probarse al integrar.

## Qué implicaría la integración

1. Cambiar las plantillas Thymeleaf: el contenedor `carril`, el contenedor `lateral`, la pestaña Evidencia, el menú de cuenta y el formulario desplegable para identificar al cliente. Este debe abrirse cuando el servidor devuelva un error o varias coincidencias.
2. Sustituir las hojas de estilo de las pantallas y añadir `evidencia.js`.
3. Actualizar las pruebas que fijan estilos, como `ColoresChatTests` y `MargenesFuentesTests`.

No requiere cambios en controladores, servicios ni bases de datos.

## Datos

Los datos son sintéticos. Las afirmaciones de las respuestas se redactaron para la maqueta y sus citas son frases literales de `POL-DEVO-001` y `POL-ENVI-004` en la [base de conocimiento](../../knowledge-base/README.es.md). Los catálogos muestran filas reales de ese corpus: 55 políticas y 87 preguntas frecuentes. Solo `POL-DEVO-001` y `FAQ-DEVO-001` tienen página de detalle. Las posiciones y los puntajes de las fuentes son de ejemplo.

Las fuentes tipográficas y los iconos conservan sus licencias: [Source Sans 3](assets/fonts/SourceSans3-OFL.md), [Fraunces](assets/fonts/Fraunces-OFL.txt), [IBM Plex Mono](assets/fonts/IBMPlexMono-OFL.txt) y [Tabler Icons](assets/icons/LICENSE).
