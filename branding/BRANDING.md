# Wellmart ROC — Guía de imagen corporativa

**Español (México)** · [English (US)](BRANDING.en.md)

**Versión:** 1.4 · **Idioma de interfaz:** español o inglés · **Modo:** claro únicamente

Las reglas de esta guía son obligatorias. Los valores en píxeles se basan en `1 rem = 16 px`. No se redondean ni se sustituyen por aproximaciones. Las variables CSS se consolidan en la sección 17.

## 1. Propósito y alcance

Esta guía define la identidad visual y verbal de **Wellmart ROC (Retail Operations Copilot)**, el sitio interno donde el equipo de Atención al Cliente consulta pedidos, políticas y preguntas frecuentes mediante un copiloto de IA que cita sus fuentes.

- **Aplica a:** plantillas Thymeleaf, CSS propio con variables y componentes actuales y futuros de Wellmart ROC.
- **Dirigida a:** los equipos de diseño, desarrollo, contenido y QA, así como a cualquier agente que implemente pantallas.
- **Usuarios:** operadores de soporte que trabajan jornadas completas, y dividen su atención entre la pantalla y las llamadas, el chat o el correo electrónico.
- **Fuera de alcance:** tienda pública, comunicación comercial, modo oscuro, aplicaciones nativas y materiales impresos.
- **Prioridad:** localizar y comprobar datos sin errores. La identidad de marca debe preservar la legibilidad, la densidad de información útil y la trazabilidad.

## 2. Esencia de marca

### Atributos

| Atributo | Significa | Evita |
|---|---|---|
| **Cálida** | Los tonos marfil, tierra y terracota crean un entorno acogedor para el operador y evitan la frialdad de un ambiente clínico. | Fondos estridentes, exceso de naranja o lenguaje comercial. |
| **Botánica** | Los verdes suaves, la tipografía editorial con remates y las curvas moderadas evocan cuidado y fragancia. | Hojas decorativas, texturas, gotas o ilustraciones que compitan con los datos. |
| **Clara** | Una jerarquía clara, frases directas y cifras alineadas facilitan la lectura rápida. | Ambigüedad, metáforas, texto justificado y titulares promocionales. |
| **Operativa** | Una densidad equilibrada, acciones previsibles y estados persistentes facilitan el uso prolongado. | Animaciones ornamentales, tarjetas innecesarias y grandes espacios vacíos. |
| **Confiable** | Fuentes visibles, incertidumbre declarada y escalamiento inequívoco. | Inventar datos, ocultar el origen de una respuesta o presentar IA como autoridad humana. |

### Principios para decidir

1. **Legible antes que vistoso.** Si un recurso visual reduce contraste o velocidad de lectura, se elimina.
2. **Primero la respuesta, con la evidencia siempre disponible.** Presentar la conclusión antes de las condiciones y las citas. Incluir siempre las citas de forma explícita.
3. **Una acción principal por contexto.** El verde primario identifica la acción que hace avanzar la tarea; las demás se jerarquizan.
4. **Densidad sin saturación.** Agrupar por significado, alinear columnas y usar separadores antes que añadir tarjetas.
5. **Estado = color + icono + texto.** Ninguna condición de negocio se comunica solo mediante color, posición o animación.
6. **Una interfaz serena responde de inmediato.** Los controles responden al instante y las transiciones son breves. Evitar simular la escritura carácter por carácter.
7. **Los datos mandan.** No alterar folios, importes, fechas, estados ni el vocabulario de las políticas para hacerlos más atractivos.
8. **Escalar forma parte de la solución.** El aviso de escalamiento explica el motivo, el destino si se conoce y el siguiente paso sin culpar al operador.

## 3. Voz y tono de la interfaz

**Personalidad verbal:** humana, precisa y serena. Dirigirse al operador de **tú** en español y de **you** en inglés. Usar el idioma activo de la interfaz (`es` o `en`) y expresar una sola idea por oración. La respuesta destinada a leerse al cliente puede citarse como bloque independiente, sin cambiar los hechos.

| Contexto | Regla | Correcto | Incorrecto |
|---|---|---|---|
| Títulos | Sustantivo o pregunta concreta; mayúscula solo inicial. | `Resumen del pedido` | `GESTIÓN INTEGRAL DE TU EXPERIENCIA` |
| Botones | Verbo + objeto cuando no sea evidente; máximo 4 palabras. | `Buscar pedido`, `Copiar respuesta` | `Hacer clic aquí`, `Enviar información` |
| Ayuda | Explica formato o consecuencia, sin repetir la etiqueta. | `Escribe el folio, correo o teléfono del titular.` | `Introduce un valor válido.` |
| Error de campo | Qué ocurre + cómo corregirlo; junto al campo. | `Escribe un folio como WM-0010.` | `Dato incorrecto.` |
| Error de sistema | Conserva el trabajo y explica cómo continuar sin culpar al operador. | `No pudimos consultar el pedido. Tu consulta se conservó; inténtalo de nuevo.` | `Fallo crítico del servidor.` |
| Vacío inicial | Orienta la primera acción. | `Busca un pedido o escribe la consulta del cliente para comenzar.` | `Aquí aparecerán tus resultados.` |
| Sin resultados | Declara el criterio y ofrece una acción. | `No encontramos pedidos para “WM-0099”. Revisa el folio o busca por correo.` | `0 resultados.` |
| Sin información | Reconoce el límite; no sugiere una política inexistente. | `No tengo información suficiente para confirmar esta condición.` | `Probablemente no sea posible.` |
| Escalamiento | Motivo + acción humana + destino solo si consta. | `Este caso debe escalarse por una discrepancia en el reembolso.` | `La IA no puede hacer nada.` |
| Confirmación | Describe el resultado, sin entusiasmo artificial. | `Respuesta copiada.` | `¡Perfecto! Lo lograste.` |

**Reglas adicionales:** no usar jerga de bases de datos (`orden_id`, `NULL`) en texto visible; no anteponer “Wellmart” a cada mensaje; no usar emojis como sustitutos de iconos; no prometer plazos, disponibilidad o reembolsos no respaldados por una fuente vigente. Mostrar valores internos solo en detalles técnicos y siempre junto a su etiqueta en el idioma activo.

## 4. Logotipo

El logotipo es **exclusivamente tipográfico**. No se crea un símbolo nuevo ni un archivo de imagen.

| Versión | Composición exacta | Uso |
|---|---|---|
| **Completa** | `Wellmart` en Fraunces 600, `--wm-tamano-logotipo` (24 px), `--wm-interlineado-logotipo` (28 px), `--wm-color-primario-800`; separación de `--wm-espacio-2` (8 px); `ROC` en Source Sans 3 700, 16 px/24 px, `--wm-tracking-mayusculas`, `--wm-color-acento-700`. Altura total 32 px; ancho automático. | Acceso y pantallas por debajo de 1024 px, sobre `--wm-color-fondo-superficie`. |
| **Reducida** | `W` en Fraunces 600, 24 px/28 px, centrada en 32 × 32 px; fondo `--wm-color-primario-900`, letra `--wm-color-texto-invertido`, radio `--wm-radio-md`. | Carril de escritorio (`≥ 1024 px`), favicon tipográfico o espacios que no admitan la marca completa. |

- **Proporción:** conservar métricas tipográficas; no fijar una relación ancho/alto distinta ni estirar. En la versión completa, `ROC` equivale a 2/3 del tamaño de `Wellmart` y comparte su línea base.
- **Zona de respeto:** `--wm-espacio-2` (8 px) libres como mínimo en los cuatro lados; de preferencia, `--wm-espacio-4` (16 px). Ningún borde, icono o texto puede invadirla.
- **Tamaño mínimo:** completa, 24 px de alto; reducida, 24 × 24 px. Si el logotipo es un control, su zona interactiva sigue siendo de 44 × 44 px.
- **Fondos permitidos:** completa únicamente sobre blanco `--wm-color-neutro-0`; reducida inversa únicamente con el contenedor `--wm-color-primario-900`. No se coloca sobre fotografías, degradados, alertas ni fondos semánticos.
- **Usos incorrectos:** añadir hojas o gotas; cambiar familias o pesos; usar todo mayúsculas; inclinar, rotar, contornear o sombrear; alterar colores; reconstruir con tipografía del sistema; separar `Wellmart` y `ROC` en dos líneas; usar `WM` como versión reducida.

## 5. Paleta de colores

Usar los tonos 50–400 para fondos, ilustraciones o elementos de apoyo no textuales. Evitar estos tonos en texto sobre blanco. Los tonos 500 se reservan para iconos grandes o elementos no textuales. Las acciones y textos de marca usan las combinaciones verificadas en la sección 16.

### 5.1 Primario — Verde hoja

**Justificación:** verde bosque apagado para identidad y acciones principales; transmite cuidado sin parecer un indicador de éxito.

| Tono | HEX | Variable | Uso |
|---|---|---|---|
| 50 | `#F1F6F2` | `--wm-color-primario-50` | Botones secundarios al pasar y superficies de apoyo. |
| 100 | `#DFEDE2` | `--wm-color-primario-100` | Etiqueta de envío y superficies destacadas suaves. |
| 200 | `#C0DCC6` | `--wm-color-primario-200` | Ilustración botánica secundaria. |
| 300 | `#96BEA1` | `--wm-color-primario-300` | Indicador de la sección activa del carril y gráficas no críticas; nunca texto. |
| 400 | `#6A9B79` | `--wm-color-primario-400` | Iconografía decorativa grande. |
| 500 | `#4B7D5C` | `--wm-color-primario-500` | Iconos grandes sobre blanco; no texto pequeño. |
| 600 | `#39654A` | `--wm-color-primario-600` | Botón primario normal y controles seleccionados. |
| 700 | `#2D523D` | `--wm-color-primario-700` | Botón al pasar, enlaces y sección activa del carril. |
| 800 | `#254232` | `--wm-color-primario-800` | Botón presionado, logotipo, pregunta del operador y texto sobre primario 100. |
| 900 | `#1F362A` | `--wm-color-primario-900` | Carril de escritorio, versión reducida del logotipo y superficie de marca oscura. |
| 950 | `#102018` | `--wm-color-primario-950` | Solo ilustración de alto contraste; no fondo de pantalla. |

### 5.2 Secundario — Salvia

**Justificación:** verde grisáceo que organiza información y fuentes sin competir con las acciones primarias.

| Tono | HEX | Variable | Uso |
|---|---|---|---|
| 50 | `#F7F8F1` | `--wm-color-secundario-50` | Fondo de citas y grupos de metadatos. |
| 100 | `#EDF1E2` | `--wm-color-secundario-100` | Etiquetas de recogida y devoluciones reembolsadas. |
| 200 | `#DCE4C9` | `--wm-color-secundario-200` | Ilustración y separación ornamental no esencial. |
| 300 | `#C2D0A6` | `--wm-color-secundario-300` | Gráficas no críticas; nunca texto. |
| 400 | `#A4B782` | `--wm-color-secundario-400` | Iconografía decorativa grande. |
| 500 | `#879C67` | `--wm-color-secundario-500` | Apoyo de ilustración; no texto ni controles. |
| 600 | `#697E4E` | `--wm-color-secundario-600` | Iconos grandes; no botón primario. |
| 700 | `#52633D` | `--wm-color-secundario-700` | Texto destacado sobre blanco solo en titulares grandes. |
| 800 | `#434F34` | `--wm-color-secundario-800` | Texto e icono sobre secundario 100. |
| 900 | `#38422D` | `--wm-color-secundario-900` | Detalle de ilustración de alto contraste. |
| 950 | `#1C2217` | `--wm-color-secundario-950` | Solo ilustración; no fondo general. |

### 5.3 Acento — Terracota

**Justificación:** nota cálida inspirada en arcilla y especias; se dosifica para no confundirse con advertencia o error.

| Tono | HEX | Variable | Uso |
|---|---|---|---|
| 50 | `#FDF5EE` | `--wm-color-acento-50` | Fondo puntual de bienvenida, no alertas. |
| 100 | `#F9E5D5` | `--wm-color-acento-100` | Preparación, mostrador y reembolso parcial. |
| 200 | `#F1C7A8` | `--wm-color-acento-200` | Selección de texto e ilustración. |
| 300 | `#E6A277` | `--wm-color-acento-300` | Detalle decorativo; nunca texto. |
| 400 | `#D77E4F` | `--wm-color-acento-400` | Iconografía decorativa grande. |
| 500 | `#C26337` | `--wm-color-acento-500` | Marca gráfica no textual; no botones. |
| 600 | `#A74E2D` | `--wm-color-acento-600` | Iconos grandes; no advertencias. |
| 700 | `#863E26` | `--wm-color-acento-700` | `ROC`, foco visible y detalles de marca sobre blanco. |
| 800 | `#6B3322` | `--wm-color-acento-800` | Texto e icono sobre acento 100. |
| 900 | `#552A1E` | `--wm-color-acento-900` | Detalle de ilustración de alto contraste. |
| 950 | `#2E160F` | `--wm-color-acento-950` | Solo ilustración; no fondo general. |

### 5.4 Neutros cálidos y roles funcionales

**Justificación:** marfil y marrón carbón reducen la dureza del blanco puro sin sacrificar contraste.

| Nombre | HEX | Variable | Uso |
|---|---|---|---|
| Blanco 0 | `#FFFFFF` | `--wm-color-neutro-0` | Superficies, texto inverso y anillo interior de foco. |
| Marfil 25 | `#FCFBF8` | `--wm-color-neutro-25` | Fondo general de página. |
| Arena 50 | `#F7F4EE` | `--wm-color-neutro-50` | Superficie suave y rastro técnico. |
| Arena 100 | `#EEE9E0` | `--wm-color-neutro-100` | Estados neutros y deshabilitados. |
| Arena 200 | `#DCD4C7` | `--wm-color-neutro-200` | Separadores decorativos y texto secundario inverso. |
| Arena 300 | `#C4B9A8` | `--wm-color-neutro-300` | Esqueletos de carga; no bordes de control. |
| Piedra 400 | `#9B8E7C` | `--wm-color-neutro-400` | Borde de tarjetas; contraste no textual AA sobre blanco. |
| Piedra 500 | `#7B6F60` | `--wm-color-neutro-500` | Borde de campos; no texto deshabilitado. |
| Piedra 600 | `#62574B` | `--wm-color-neutro-600` | Texto secundario, de ejemplo y de controles deshabilitados. |
| Piedra 700 | `#4B4239` | `--wm-color-neutro-700` | Texto e icono sobre neutro 100. |
| Carbón 800 | `#352F29` | `--wm-color-neutro-800` | Iconos y texto de apoyo de alta jerarquía. |
| Carbón 900 | `#25211D` | `--wm-color-neutro-900` | Texto principal y fondo invertido. |
| Carbón 950 | `#171411` | `--wm-color-neutro-950` | Base de sombras; no texto sobre blanco. |

| Rol | Valor | Variable | Uso |
|---|---|---|---|
| Fondo de página | `#FCFBF8` | `--wm-color-fondo-pagina` | Área completa de trabajo. |
| Superficie | `#FFFFFF` | `--wm-color-fondo-superficie` | Barra superior, formularios, tarjetas y modales. |
| Superficie suave | `#F7F4EE` | `--wm-color-fondo-suave` | Rastro, metadatos y agrupaciones sin interacción. |
| Fondo invertido | `#25211D` | `--wm-color-fondo-invertido` | Mensajes emergentes oscuros. |
| Texto principal | `#25211D` | `--wm-color-texto` | Contenido y cifras. |
| Texto secundario | `#62574B` | `--wm-color-texto-secundario` | Metadatos y ayuda; nunca bajar opacidad. |
| Texto inverso | `#FFFFFF` | `--wm-color-texto-invertido` | Sobre primario 600–900, carbón 900 o error fuerte. |
| Texto deshabilitado | `#62574B` | `--wm-color-texto-deshabilitado` | Controles deshabilitados sobre neutro 100. |
| Borde | `#9B8E7C` | `--wm-color-borde` | Tarjetas, paneles y modales. |
| Borde suave | `#DCD4C7` | `--wm-color-borde-suave` | Separadores redundantes; nunca único límite de un control. |
| Borde de control | `#7B6F60` | `--wm-color-borde-control` | Campos, casillas y opciones. |
| Foco | `#863E26` | `--wm-color-foco` | Anillo exterior de foco. |
| Enlace | `#2D523D` | `--wm-color-enlace` | Enlaces y acciones terciarias. |
| Selección, fondo | `#F1C7A8` | `--wm-color-seleccion-fondo` | Texto seleccionado. |
| Selección, texto | `#25211D` | `--wm-color-seleccion-texto` | Texto seleccionado. |
| Velo modal | `rgba(23, 20, 17, 0.56)` | `--wm-color-velo` | Fondo detrás de modal; no contiene texto. |

### 5.5 Semánticos

**Justificación:** los cuatro significados se mantienen constantes; cada fondo se acompaña de borde, texto e icono para evitar depender solo del color.

| Significado | Fondo HEX / variable | Borde HEX / variable | Texto e icono HEX / variable | Uso |
|---|---|---|---|---|
| Éxito | `#E5F3E8` / `--wm-color-exito-fondo` | `#568365` / `--wm-color-exito-borde` | `#205632` / `--wm-color-exito-texto` | Operación completada, vigencia o cobro confirmado. |
| Advertencia | `#FFF0D4` / `--wm-color-advertencia-fondo` | `#93600F` / `--wm-color-advertencia-borde` | `#62400A` / `--wm-color-advertencia-texto` | Pendiente, revisión, retraso o escalamiento. |
| Error | `#FBE8E5` / `--wm-color-error-fondo` | `#AC5148` / `--wm-color-error-borde` | `#832A23` / `--wm-color-error-texto` | Error, rechazo o acción destructiva. |
| Información | `#E7EFF7` / `--wm-color-info-fondo` | `#5B7FA4` / `--wm-color-info-borde` | `#294F72` / `--wm-color-info-texto` | Datos contextuales, recepción o autorización. |
| Error al pasar | — | — | `#6E211C` / `--wm-color-error-hover` | Fondo de botón destructivo al pasar, con texto blanco. |
| Error presionado | — | — | `#521914` / `--wm-color-error-presionado` | Fondo de botón destructivo presionado, con texto blanco. |

### 5.6 Proporción en pantalla

En una pantalla de trabajo representativa, medir el área visible sin contar el texto.

| Grupo | Objetivo | Rango permitido | Regla |
|---|---:|---:|---|
| Neutros cálidos | 80 % | 75–90 % | Predominio de página, superficies y espacio entre datos. |
| Primario + secundario | 16 % | 8–20 % | Carril de 80 px, acciones y etiquetas. El carril es la única superficie verde continua de navegación. |
| Acento terracota | 2 % | 0–4 % | Foco, logotipo y énfasis breve; nunca fondo de página. |
| Semánticos | 2 % | 0–5 % | Solo cuando existe un estado real; no usarlos decorativamente. |

## 6. Colores de estado del negocio

Todas las etiquetas usan icono Tabler de 16 px, trazo 2 px, texto visible de 12 px/16 px y peso 600. El borde es `1 px solid currentColor`. Dentro de cada grupo, **cada etiqueta tiene texto e icono únicos**. Reutilizar un fondo conserva toda la información. No abreviar los valores ni mostrar guiones bajos al operador.

### 6.1 Pedido

| Valor interno | Texto visible | Fondo | Texto e icono | Icono Tabler |
|---|---|---|---|---|
| `recibida` | Recibida | `--wm-color-info-fondo` | `--wm-color-info-texto` | `inbox` |
| `pagada` | Pagada | `--wm-color-exito-fondo` | `--wm-color-exito-texto` | `credit-card` |
| `preparando` | Preparando | `--wm-color-acento-100` | `--wm-color-acento-800` | `package` |
| `enviada` | Enviada | `--wm-color-primario-100` | `--wm-color-primario-800` | `truck-delivery` |
| `lista_para_recoger` | Lista para recoger | `--wm-color-secundario-100` | `--wm-color-secundario-800` | `shopping-bag` |
| `entregada` | Entregada | `--wm-color-exito-fondo` | `--wm-color-exito-texto` | `circle-check` |
| `cancelada` | Cancelada | `--wm-color-neutro-100` | `--wm-color-neutro-700` | `circle-x` |
| `parcialmente_devuelta` | Parcialmente devuelta | `--wm-color-advertencia-fondo` | `--wm-color-advertencia-texto` | `arrow-back-up` |
| `devuelta` | Devuelta | `--wm-color-neutro-100` | `--wm-color-neutro-700` | `rotate-2` |

### 6.2 Pago

| Valor interno | Texto visible | Fondo | Texto e icono | Icono Tabler |
|---|---|---|---|---|
| `pendiente` | Pendiente | `--wm-color-advertencia-fondo` | `--wm-color-advertencia-texto` | `clock` |
| `autorizado` | Autorizado | `--wm-color-info-fondo` | `--wm-color-info-texto` | `shield-check` |
| `capturado` | Capturado | `--wm-color-exito-fondo` | `--wm-color-exito-texto` | `credit-card` |
| `parcialmente_reembolsado` | Parcialmente reembolsado | `--wm-color-acento-100` | `--wm-color-acento-800` | `arrow-back-up` |
| `reembolsado` | Reembolsado | `--wm-color-neutro-100` | `--wm-color-neutro-700` | `rotate-2` |

### 6.3 Devolución

| Valor interno | Texto visible | Fondo | Texto e icono | Icono Tabler |
|---|---|---|---|---|
| `solicitada` | Solicitada | `--wm-color-info-fondo` | `--wm-color-info-texto` | `file-description` |
| `aprobada` | Aprobada | `--wm-color-exito-fondo` | `--wm-color-exito-texto` | `circle-check` |
| `rechazada` | Rechazada | `--wm-color-error-fondo` | `--wm-color-error-texto` | `circle-x` |
| `reembolsada` | Reembolsada | `--wm-color-secundario-100` | `--wm-color-secundario-800` | `cash` |

### 6.4 Tipo de entrega

| Valor interno | Texto visible | Fondo | Texto e icono | Icono Tabler |
|---|---|---|---|---|
| `envio` | Envío a domicilio | `--wm-color-primario-100` | `--wm-color-primario-800` | `truck-delivery` |
| `recogida` | Recogida en tienda | `--wm-color-secundario-100` | `--wm-color-secundario-800` | `shopping-bag` |
| `mostrador` | Entrega en mostrador | `--wm-color-acento-100` | `--wm-color-acento-800` | `building-store` |

### 6.5 Canal

| Valor interno | Texto visible | Fondo | Texto e icono | Icono Tabler |
|---|---|---|---|---|
| `ecommerce` | Tienda en línea | `--wm-color-info-fondo` | `--wm-color-info-texto` | `world` |
| `pos` | Tienda física | `--wm-color-neutro-100` | `--wm-color-neutro-700` | `building-store` |

### 6.6 Vigencia de una fuente

| Valor interno | Texto visible | Fondo | Texto e icono | Icono Tabler |
|---|---|---|---|---|
| `vigente` | Vigente | `--wm-color-exito-fondo` | `--wm-color-exito-texto` | `circle-check` |
| `en_revision` | En revisión | `--wm-color-advertencia-fondo` | `--wm-color-advertencia-texto` | `eye` |
| `obsoleta` | Obsoleta | `--wm-color-neutro-100` | `--wm-color-neutro-700` | `archive` |

**Mapeo documental:** `active` se presenta como `Vigente`; `under_review` y `revisión`, como `En revisión`; `expired`, `superseded`, `archived` y `obsoleto`, como `Obsoleta`, conservando el estado original en el detalle de la fuente. Una fuente no vigente no se presenta como respaldo de una respuesta actual.

> El icono `archive` todavía no está en `src/main/resources/static/assets/icons/`. Actualmente, la aplicación no muestra el estado `Obsoleta` ni la cita deshabilitada porque las fuentes que perdieron vigencia nunca llegan a la pantalla (RF-43). Antes de mostrar ese estado hay que agregar el SVG.

### 6.7 Forma de pago y motivo de devolución

Estos datos se muestran solo como texto, sin color ni icono propios, ya que no representan estados. La interfaz nunca muestra el valor interno.

| Dato | Valor interno | Texto en la interfaz |
|---|---|---|
| Forma de pago | `tarjeta` | Tarjeta |
| Forma de pago | `paypal` | PayPal |
| Forma de pago | `gift_card` | Tarjeta de regalo |
| Forma de pago | `efectivo_tienda` | Efectivo en tienda |
| Motivo de devolución | `cambio_de_opinion` | Cambio de opinión |
| Motivo de devolución | `producto_defectuoso` | Producto defectuoso |
| Motivo de devolución | `producto_equivocado` | Producto equivocado |
| Motivo de devolución | `dano_en_transito` | Daño en tránsito |

## 7. Tipografía

### Familias, disponibilidad y licencia

Las fuentes se alojan localmente en `src/main/resources/static/assets/fonts/`. No se solicitan a una CDN. Conservar cada archivo de licencia junto a la fuente. Usar WOFF2 con subconjunto latino que incluya español, sin quitar glifos de folios o símbolos monetarios.

| Familia | Función y justificación | Pesos | Disponibilidad y licencia verificadas |
|---|---|---|---|
| **Source Sans 3** | Texto de interfaz, formularios y tablas; formas abiertas para lectura prolongada. | 400, 500, 600, 700 | [Repositorio oficial](https://github.com/adobe-fonts/source-sans) y [distribución](https://github.com/google/fonts/tree/main/ofl/sourcesans3). **SIL OFL 1.1**; nombre reservado `Source`. |
| **Fraunces** | Logotipo, portada, pregunta del operador y h1–h3; tipografía con remates y curvas suaves que refuerza el carácter botánico. Se reserva para texto grande. | 600 | [Proyecto](https://github.com/undercasetype/Fraunces) y [distribución](https://github.com/google/fonts/tree/main/ofl/fraunces). **SIL OFL 1.1**. |
| **IBM Plex Mono** | Folios, SKU, guías, referencias y código; evita confusiones entre caracteres. | 400, 500 | [Proyecto](https://github.com/IBM/plex) y [distribución](https://github.com/google/fonts/tree/main/ofl/ibmplexmono). **SIL OFL 1.1**; nombre reservado `Plex`. |

La licencia permite alojar y redistribuir las fuentes con el software siempre que se conserven copyright y licencia. No vender los archivos por separado ni reutilizar nombres reservados en versiones modificadas.

### Familias de respaldo

| Variable | Secuencia exacta de fuentes |
|---|---|
| `--wm-fuente-texto` | `"Source Sans 3", "Segoe UI", Arial, sans-serif` |
| `--wm-fuente-titulo` | `Fraunces, Georgia, "Times New Roman", serif` |
| `--wm-fuente-mono` | `"IBM Plex Mono", "Cascadia Mono", Consolas, monospace` |

Aplicar `font-display: swap`; no ocultar texto mientras carga. Los pesos disponibles son `--wm-peso-regular: 400`, `--wm-peso-medio: 500`, `--wm-peso-seminegrita: 600` y `--wm-peso-negrita: 700`; no sintetizar pesos intermedios.

### Escala completa

| Nivel | Familia | Tamaño | Peso | Interlineado | Espaciado entre letras |
|---|---|---|---|---|---|
| Portada | `--wm-fuente-titulo` | `--wm-tamano-portada` = 40 a 64 px | 600 | `--wm-interlineado-portada` = 1.08 | `--wm-tracking-titulo` = −0.02 em |
| h1 | `--wm-fuente-titulo` | `--wm-tamano-h1` = 32 px | 600 | `--wm-interlineado-h1` = 40 px | `--wm-tracking-titulo` = −0.02 em |
| h2 | `--wm-fuente-titulo` | `--wm-tamano-h2` = 26 px | 600 | `--wm-interlineado-h2` = 34 px | `--wm-tracking-ajustado` = −0.01 em |
| h3 | `--wm-fuente-titulo` | `--wm-tamano-h3` = 22 px | 600 | `--wm-interlineado-h3` = 30 px | `--wm-tracking-ajustado` = −0.01 em |
| h4 | `--wm-fuente-texto` | `--wm-tamano-h4` = 18 px | 600 | `--wm-interlineado-h4` = 26 px | `--wm-tracking-normal` = 0 |
| h5 | `--wm-fuente-texto` | `--wm-tamano-h5` = 16 px | 600 | `--wm-interlineado-h5` = 24 px | `--wm-tracking-normal` = 0 |
| h6 | `--wm-fuente-texto` | `--wm-tamano-h6` = 14 px | 700 | `--wm-interlineado-h6` = 20 px | `--wm-tracking-etiqueta` = 0.01 em |
| Conclusión | `--wm-fuente-texto` | `--wm-tamano-conclusion` = 20 px | 400 | `--wm-interlineado-conclusion` = 30 px | `--wm-tracking-normal` = 0 |
| Cuerpo | `--wm-fuente-texto` | `--wm-tamano-cuerpo` = 16 px | 400 | `--wm-interlineado-cuerpo` = 24 px | `--wm-tracking-normal` = 0 |
| Cuerpo pequeño | `--wm-fuente-texto` | `--wm-tamano-cuerpo-sm` = 14 px | 400 | `--wm-interlineado-cuerpo-sm` = 20 px | `--wm-tracking-normal` = 0 |
| Auxiliar | `--wm-fuente-texto` | `--wm-tamano-auxiliar` = 12 px | 500 | `--wm-interlineado-auxiliar` = 16 px | `--wm-tracking-etiqueta` = 0.01 em |
| Etiqueta | `--wm-fuente-texto` | `--wm-tamano-etiqueta` = 14 px | 600 | `--wm-interlineado-etiqueta` = 20 px | `--wm-tracking-etiqueta` = 0.01 em |
| Dato numérico | `--wm-fuente-mono` | `--wm-tamano-dato` = 14 px | 500 | `--wm-interlineado-dato` = 20 px | `--wm-tracking-normal` = 0 |
| Código | `--wm-fuente-mono` | `--wm-tamano-codigo` = 13 px | 400 | `--wm-interlineado-codigo` = 20 px | `--wm-tracking-normal` = 0 |
| Logotipo | `--wm-fuente-titulo` | `--wm-tamano-logotipo` = 24 px | 600 | `--wm-interlineado-logotipo` = 28 px | `--wm-tracking-normal` = 0 |

**Portada:** el titular de 40 a 64 px se usa solo en el inicio de sesión y la bienvenida. Las pantallas de trabajo conservan el h1 de 32 px.

**Pregunta del operador:** Fraunces 26 px/34 px en `--wm-color-primario-800`. Por debajo de 768 px, 22 px/30 px.

**Conclusión:** la respuesta directa del copiloto usa 20 px/30 px. El resto del cuerpo permanece en 16 px/24 px.

**Mayúsculas breves:** solo categorías auxiliares de hasta 20 caracteres y `ROC`; 12 px/16 px, peso 700 y `--wm-tracking-mayusculas` = 0.08 em. No usar mayúsculas sostenidas en botones, encabezados o mensajes.

### Reglas de composición

- Un h1 por pantalla; no saltar niveles semánticos aunque se necesite otro tamaño.
- Longitud máxima de línea: **65 caracteres (`65ch`)** en lectura continua; respuestas del copiloto, **72ch**. Tablas y formularios se rigen por la retícula.
- Alinear texto a la izquierda; nunca justificar ni centrar párrafos largos. Centrado solo en vacíos de hasta 3 líneas.
- Cifras en tablas: alineación derecha, `font-variant-numeric: tabular-nums lining-nums`; mismo número de decimales por columna. Cantidades enteras también se alinean a la derecha.
- Folios, SKU, guías y referencias: mono 500, `white-space: nowrap`; no insertar espacios ni traducir caracteres.
- Negrita 600 solo para el dato o condición que deba localizarse; no destacar párrafos completos. Cursiva solo para citas textuales breves, nunca para ayuda o errores.

## 8. Espaciado y retícula

### Escala espacial

Base de 4 px. No introducir valores fuera de esta escala, salvo bordes, iconos y dimensiones funcionales explícitas.

| Variable | rem | px | Uso típico |
|---|---:|---:|---|
| `--wm-espacio-0` | 0 | 0 | Reinicio de separación. |
| `--wm-espacio-1` | 0.25 | 4 | Icono–texto compacto y separadores internos. |
| `--wm-espacio-2` | 0.5 | 8 | Etiquetas, botones y zona mínima del logotipo. |
| `--wm-espacio-3` | 0.75 | 12 | Campos compactos y grupos de metadatos. |
| `--wm-espacio-4` | 1 | 16 | Relleno de controles y separación de grupo. |
| `--wm-espacio-5` | 1.25 | 20 | Relleno de tarjetas densas y hueco de retícula intermedia. |
| `--wm-espacio-6` | 1.5 | 24 | Relleno de panel y retícula de escritorio. |
| `--wm-espacio-8` | 2 | 32 | Separación de secciones y margen amplio. |
| `--wm-espacio-10` | 2.5 | 40 | Separación mayor y vacíos. |
| `--wm-espacio-12` | 3 | 48 | Cabecera de página y vacíos amplios. |
| `--wm-espacio-16` | 4 | 64 | Separación excepcional entre regiones. |
| `--wm-espacio-20` | 5 | 80 | Vacío de bienvenida en pantalla amplia. |
| `--wm-espacio-24` | 6 | 96 | Solo composición inicial sin datos. |

### Dimensiones funcionales

| Variable | Valor | Uso |
|---|---:|---|
| `--wm-ancho-maximo` | 90 rem / 1440 px | Ancho máximo del área de trabajo centrada. |
| `--wm-ancho-lectura` | 46.25 rem / 740 px | Contenedor de lectura; el texto conserva su límite en `ch`. |
| `--wm-ancho-carril` | 5 rem / 80 px | Carril vertical de escritorio. |
| `--wm-ancho-nav` | 15 rem / 240 px | Reserva histórica de la navegación expandida. |
| `--wm-ancho-nav-compacta` | 4.5 rem / 72 px | Reserva histórica; la navegación vigente usa el carril de 80 px. |
| `--wm-ancho-evidencia` | 27 rem / 432 px | Ancho máximo del panel lateral `.lateral`. |
| `--wm-ancho-panel` | 22.5 rem / 360 px | Reserva histórica del panel de pedido o fuentes. |
| `--wm-ancho-campo` | 32 rem / 512 px | Ancho máximo de campo de formulario. |
| `--wm-ancho-tabla-min` | 48 rem / 768 px | Mínimo antes de desplazamiento horizontal. |
| `--wm-ancho-modal` | 36 rem / 576 px | Modal estándar, limitado también a `calc(100vw - 32px)`. |
| `--wm-ancho-toast` | 24 rem / 384 px | Mensaje emergente, limitado a `calc(100vw - 32px)`. |
| `--wm-alto-topbar` | 4 rem / 64 px | Reserva histórica. Por debajo de 1024 px la barra mide 56 px. |
| Buscador de catálogo | 3.5 rem / 56 px | Buscador principal de FAQs, Políticas y Fuentes. Radio `--wm-radio-xl`. |
| `--wm-alto-control` | 2.75 rem / 44 px | Botones y campos estándar. |
| `--wm-toque-min` | 2.75 rem / 44 px | Tamaño mínimo del área interactiva en ambos ejes. |
| `--wm-logo-completo-min` | 7.5 rem / 120 px | Reserva mínima horizontal, sin forzar el ancho natural del logotipo. |
| `--wm-logo-reducido` | 2 rem / 32 px | Lado estándar de la marca reducida. |

### Retícula y puntos de quiebre

Las variables de punto de quiebre documentan los valores. CSS no admite variables en `@media`, por lo que se debe escribir el número directamente en la consulta.

| Nombre | Variable y valor | Margen | Columnas / hueco | Composición |
|---|---|---|---|---|
| Móvil | `--wm-bp-sm`: 640 px | 16 px | 4 / 16 px | `< 768 px`: una columna, navegación en cajón verde, evidencia debajo de la frase. |
| Tableta | `--wm-bp-md`: 768 px | 24 px | 8 / 20 px | `768–1023 px`: barra de 56 px y cajón verde; el panel `.lateral` se abre sobre el contenido. |
| Escritorio | `--wm-bp-lg`: 1024 px | 24 px | 12 / 24 px | `≥ 1024 px`: carril de 80 px y panel `.lateral` de hasta 432 px. |
| Amplio | `--wm-bp-xl`: 1280 px | 32 px | 12 / 24 px | `≥ 1280 px`: el mismo carril y el panel de evidencia junto al hilo. |
| Máximo | `--wm-bp-2xl`: 1536 px | 32 px | 12 / 24 px | Contenido limitado a 1440 px; no estirar líneas de lectura. |

### Estructura de pantalla

1. **Carril de escritorio:** desde 1024 px, columna fija de 80 px en `--wm-color-primario-900`. Arriba, la marca reducida `W`. Debajo, icono y etiqueta de cada área. Abajo, el selector `ES | EN` y la cuenta del operador. No contiene promociones.
2. **Navegación:** elementos con icono 20 px y etiqueta. Orden: `Conversación`, `Pedidos`, `FAQs`, `Políticas`, `Historial`. En el carril, el texto inactivo usa `--wm-color-neutro-200`; la sección activa usa fondo `--wm-color-primario-700`, texto blanco e indicador de 3 px en `--wm-color-primario-300`. Por debajo de 1024 px, una barra blanca de 56 px muestra el logotipo completo y abre un cajón verde de 16 rem.
3. **Área de trabajo:** fondo de página; cabecera con h1, descripción y acciones; contenido con hueco de 24 px. Máximo 1440 px, sin limitar tablas a 65ch.
4. **Panel lateral:** `.lateral` de hasta 432 px (`--wm-ancho-evidencia`) en pantalla amplia, fondo `--wm-color-fondo-suave`, borde izquierdo 1 px, relleno 24 px. En `/home` reúne Evidencia, Historial y Memoria. Por debajo de 1024 px se abre sobre el contenido o, en la conversación, la prueba aparece debajo de la frase.
5. **Orden en el diseño adaptable:** primero tarea y conversación, luego evidencia, pedido y metadatos. El desplazamiento horizontal se limita a tablas; la página no debe desplazarse lateralmente a 320 px de ancho.

### Capas

| Variable | z-index | Uso |
|---|---:|---|
| `--wm-z-nav` | 20 | Navegación y cajones. |
| `--wm-z-fija` | 30 | Barra superior y encabezados fijos. |
| `--wm-z-modal` | 1000 | Velo y ventana modal. |
| `--wm-z-toast` | 1100 | Mensajes emergentes. |

## 9. Formas y elevación

Las curvas son moderadas: amables en controles y tarjetas, nunca orgánicas ni irregulares.

| Recurso | Variable y valor | Uso |
|---|---|---|
| Radio XS | `--wm-radio-xs`: 4 px | Casillas, indicadores y pequeños contenedores de código. |
| Radio SM | `--wm-radio-sm`: 6 px | Miniaturas y campos compactos. |
| Radio MD | `--wm-radio-md`: 8 px | Botones, campos, etiquetas y logotipo reducido. |
| Radio LG | `--wm-radio-lg`: 12 px | Tarjetas, mensajes y paneles. |
| Radio XL | `--wm-radio-xl`: 16 px | Modales, alertas y vacíos destacados. |
| Radio píldora | `--wm-radio-pill`: 999 px | Paginación compacta y etiquetas solo si no contienen icono largo. |
| Borde fino | `--wm-borde-1`: 1 px | Controles, tarjetas, tablas y separadores. |
| Borde grueso | `--wm-borde-2`: 2 px | Indicadores de error y líneas laterales de alerta. |
| Elevación 1 | `--wm-sombra-sm`: `0 1px 2px rgba(23,20,17,0.08)` | Tarjeta interactiva al pasar; no necesaria en reposo. |
| Elevación 2 | `--wm-sombra-md`: `0 4px 12px rgba(23,20,17,0.10)` | Cajones, menús y elementos fijos. |
| Elevación 3 | `--wm-sombra-lg`: `0 16px 40px rgba(23,20,17,0.16)` | Modales; nunca en cada tarjeta. |
| Foco | `--wm-sombra-foco`: `0 0 0 2px #FFFFFF, 0 0 0 4px #863E26` | Doble anillo exterior, sin cambiar dimensiones. |

**Reglas:** no usar sombra como único foco; no anidar más de dos niveles de elevación; no aplicar radios mayores a la mitad del lado menor salvo píldoras; bordes suaves son redundantes y nunca sustituyen al borde de control.

## 10. Iconografía

**Conjunto:** [Tabler Icons](https://github.com/tabler/tabler-icons), variante **outline**, verificada bajo **licencia MIT**. Alojar solo los SVG necesarios en `src/main/resources/static/assets/icons/` y conservar el aviso de copyright y la licencia. Su retícula de 24 px y trazo redondeado encajan con la calidez de la interfaz.

| Variable | Valor | Uso |
|---|---:|---|
| `--wm-icono-sm` | 16 × 16 px | Etiquetas, metadatos, ayuda y estado en línea. |
| `--wm-icono-md` | 20 × 20 px | Botones, navegación, campos y alertas. |
| `--wm-icono-lg` | 24 × 24 px | Vacíos, encabezados de panel y acciones destacadas. |
| `--wm-icono-trazo` | 2 px | Todos los tamaños; extremos y uniones redondeados. |

- Usar `currentColor`, SVG en línea o archivo local, sin fuentes de iconos, emojis, pictogramas de marcas de pago ni mezcla con otro conjunto.
- Icono + texto: separación 8 px; en etiquetas densas, 4 px. Alinear al centro óptico de la primera línea.
- Un icono junto a texto lleva `aria-hidden="true"`; un botón de solo icono requiere nombre accesible y ayuda visible al pasar o enfocar.
- No girar, deformar, rellenar ni cambiar el trazo. No usar iconos como única señal de error, éxito, canal, vigencia o escalamiento.
- Reserva de nombres funcionales: `search`, `x`, `chevron-down`, `chevron-left`, `chevron-right`, `copy`, `external-link`, `alert-triangle`, `alert-circle`, `info-circle`, `loader-2`, `send`, `paperclip`, `bookmark`, `brain`, `tool`, `book-2`, `arrow-up-right`, `user`, `sparkles`, `message-circle`, `package`, `help-circle`, `clock` y los definidos en la sección 6. `sparkles` identifica al copiloto, nunca “respuesta correcta” por sí mismo.
- El icono `microphone` queda fuera de la versión 1.3. Pertenece al concepto futuro de voz y se documenta como propuesta pendiente de esa fase.

## 11. Imágenes e ilustración

- **Origen:** solo recursos producidos o encargados por Wellmart con derechos documentados. No usar fotografías, texturas, ilustraciones ni logotipos de terceros.
- **Fotografía de producto propia:** fondo `--wm-color-neutro-0` o `--wm-color-neutro-50`, luz difusa, color fiel, una sola pieza, envase completo y sin manos o modelos. Recorte cuadrado para miniaturas de pedido de 48 × 48 px, `--wm-radio-sm`, borde `--wm-color-borde-suave`.
- **Tratamiento:** no aplicar filtros cálidos que alteren el producto, transparencias sobre datos, degradados ni sombras duras. La imagen nunca sustituye nombre, SKU, tamaño o cantidad.
- **Texto alternativo:** `Producto [nombre], presentación [tamaño]`; si la miniatura repite información adyacente, `alt=""`. No describir fragancias que no se puedan verificar visualmente.
- **Ilustración:** líneas de 2 px, geometría botánica simple y abstracta, máximo tres colores de las escalas primaria, secundaria y acento. Tamaño máximo 160 × 160 px en estados vacíos; nunca detrás de texto ni como marca de agua.
- **Evitar:** imágenes de bancos de fotos, estilos fotorrealistas generados para fingir producto real, resultados médicos, personas, comparativas corporales, etiquetas ilegibles, llamas animadas, hojas decorativas alrededor de cada panel y cualquier imagen que retrase la tarea.

## 12. Componentes

### 12.1 Contrato común

- Toda área interactiva mide al menos `--wm-toque-min` (44 × 44 px), aunque su icono sea menor.
- `:focus-visible` usa `--wm-sombra-foco`; no se elimina el contorno sin sustituto. El foco nunca depende de `:hover`.
- `Sobre` solo se aplica en dispositivos que detectan el paso del puntero. `presionado` mantiene los elementos en su lugar. Aplicar las transiciones de la sección 15.
- `Deshabilitado`: fondo `--wm-color-neutro-100`, texto `--wm-color-texto-deshabilitado`, borde `--wm-color-neutro-100`, sin opacidad adicional, con atributo nativo `disabled` y explicación próxima cuando el motivo no sea evidente.
- `Cargando`: conserva el ancho, muestra `loader-2` + verbo en curso y `aria-busy="true"`; bloquea solo la acción que podría duplicarse. No usa el estilo deshabilitado ni oculta el contenido previo.
- `Error`: icono + texto concreto en `role="alert"`; mantiene los datos válidos y ofrece reintento. Nunca se comunica únicamente cambiando un borde a rojo.
- Los componentes estáticos marcan como **N/A** los estados que no tienen sentido; si se vuelven interactivos adoptan el contrato completo.

### 12.2 Carril, barra y navegación

**Para qué sirven:** mantener orientación y acceso a las cinco áreas sin restar espacio a la consulta.

**Anatomía:** desde 1024 px, carril `.carril` de `--wm-ancho-carril` (80 px) en `--wm-color-primario-900`, con marca reducida `W`, icono de 20 px y etiqueta de 12 px/16 px. Por debajo de 1024 px, barra blanca de 56 px con logotipo completo, disparador del menú y cuenta; el cajón verde mide 16 rem. Variables: `--wm-ancho-carril`, `--wm-color-primario-900`, `--wm-color-neutro-200`, `--wm-color-primario-700`, `--wm-color-primario-300`, `--wm-espacio-4`, `--wm-radio-md`, `--wm-z-fija` y `--wm-z-nav`.

### 12.2.1 Selector de idioma `ES | EN`

**Para qué sirve:** cambiar el idioma de la interfaz sin alterar la marca, la navegación ni la cuenta.

**Anatomía:** un formulario `.selector-idioma` con dos botones nativos `ES` y `EN`, separados por `|`. Cada botón `.selector-idioma-opcion` mide al menos `--wm-espacio-8` de ancho (`32 px`) y `--wm-toque-min` de alto (`44 px`), es decir `32 × 44 px`, usa `--wm-tamano-auxiliar` (12 px/16 px) y peso 600, y declara `aria-pressed`. El envío es `POST /idioma` con CSRF. Los estilos viven en `base.css` y usan solo tokens `--wm-*`.

| Superficie | Dónde aparece | Relación con el resto |
|---|---|---|
| `.home-topbar` | `/login` | A la derecha de la marca completa, sobre fondo de superficie. Texto `--wm-color-enlace`; al pasar, fondo `--wm-color-primario-50`; activo, fondo `--wm-color-primario-100`. |
| `.carril` (`80px`) | Escritorio `≥ 64rem` | Encima de `.cuenta`, con `margin-top: auto`. Texto `--wm-color-neutro-200`; al pasar, fondo `--wm-color-primario-600`; activo, fondo `--wm-color-primario-700` y texto invertido. Solo el selector, la marca y `.cuenta` capturan el puntero. |
| `.app-topbar` | Móvil `< 64rem` | En la barra superior, entre la marca y `.cuenta`, con hueco compacto. |

El selector no forma parte de `.app-nav` ni de `.cuenta`. No usa colores literales. El idioma activo se refleja también en `<html lang="es">` o `<html lang="en">`.

| Estado | Especificación |
|---|---|
| Normal | Carril verde; texto e icono `--wm-color-neutro-200`. En pantallas estrechas, barra blanca y el mismo cajón verde. |
| Al pasar el puntero | Elemento con fondo `--wm-color-primario-800` y texto `--wm-color-texto-invertido`. |
| Foco | Doble anillo `--wm-sombra-foco`, recortado solo dentro del elemento, nunca eliminado por `overflow`. |
| Presionado | Fondo `--wm-color-primario-800`; el cajón conserva su posición. |
| Activo | Fondo `--wm-color-primario-700`, texto blanco, indicador de 3 px en `--wm-color-primario-300` y `aria-current="page"`. |
| Deshabilitado | Solo para funciones no disponibles; neutro 100 + explicación. No se deshabilita la página actual. |
| Cargando | La navegación ya conocida permanece usable. |
| Error | Alerta de error en el área de trabajo, sin borrar la navegación ni la consulta. |

**Variantes:** carril de 80 px desde 1024 px; cajón modal bajo 1024 px. El cajón se cierra con `Escape`, devuelve foco al disparador y no pierde la sección activa. El logotipo completo queda en el acceso y por debajo de 1024 px.

### 12.3 Botones

**Anatomía:** altura 44 px; relleno horizontal 16 px; hueco 8 px; radio `--wm-radio-md`; etiqueta 14 px/20 px, peso 600; icono opcional de 20 px. Máximo una acción primaria por grupo.

| Variante | Normal | Al pasar el puntero | Presionado |
|---|---|---|---|
| Primario | Fondo `--wm-color-primario-600`, texto `--wm-color-texto-invertido`, sin borde. | Fondo primario 700. | Fondo primario 800. |
| Secundario | Fondo blanco, texto `--wm-color-enlace`, borde 1 px primario 600. | Fondo primario 50. | Fondo primario 100. |
| Terciario | Fondo transparente, texto en el color de los enlaces, sin borde; subrayado solo en enlaces dentro del texto. | Fondo primario 50. | Fondo primario 100. |
| Destructivo | Fondo `--wm-color-error-texto`, texto blanco. | Fondo `--wm-color-error-hover`. | Fondo `--wm-color-error-presionado`. |
| De icono | 44 × 44 px, fondo transparente, icono 20 px en `--wm-color-enlace`, nombre accesible obligatorio. | Fondo primario 50. | Fondo primario 100. |

**Estados comunes a las cinco variantes:** foco con `--wm-sombra-foco`; deshabilitado según contrato común; cargando con indicador giratorio del color de texto y etiqueta como `Buscando…`, `Copiando…` o `Enviando…`; error de acción conserva la variante, restaura el control y presenta una alerta concreta. El botón destructivo exige confirmación cuando la consecuencia sea irreversible; no se usa para `Cancelar` una edición sin efectos destructivos.

### 12.4 Campos de formulario

**Anatomía común:** etiqueta visible 14 px/20 px, peso 600; hueco de 4 px; control de 44 px; ayuda de 14 px/20 px a 4 px; borde `--wm-borde-1`; radio `--wm-radio-md`; ancho máximo `--wm-ancho-campo`. Etiqueta, ayuda y error se relacionan con `for`, `aria-describedby` y, en error, `aria-invalid="true"`.

| Tipo | Anatomía y variantes |
|---|---|
| Texto | Fondo blanco, relleno 10 px 12 px, texto 16 px/24 px; texto de ejemplo en color secundario. La etiqueta siempre debe estar visible. Variantes: estándar, obligatorio con `obligatorio` textual y opcional con `opcional`. |
| Búsqueda | Icono `search` a 12 px del borde izquierdo, texto con sangría de 40 px, botón `x` para limpiar con nombre accesible. Admite folio, correo o teléfono; esperar al menos 300 ms después de cada pulsación antes de buscar. En FAQs, Políticas y Fuentes, el buscador principal mide 56 px de alto, usa radio `--wm-radio-xl` (16 px) y texto de 18 px. Los demás campos conservan 44 px y radio 8 px. |
| Selección | Elemento `select` nativo preferido, icono `chevron-down`, 44 px; el texto de ejemplo no es una opción válida. Variantes: simple y con grupo de opciones. |
| Casilla | Caja visual 20 × 20 px dentro de un área interactiva de 44 px; seleccionada con fondo primario 600, icono `check` blanco, texto de etiqueta en carbón 900. Variantes: marcada, no marcada e indeterminada con línea blanca y significado textual. |
| Opción | Círculo visual 20 × 20 px dentro de un área interactiva de 44 px; seleccionado con anillo primario 600 y punto central primario 600. Siempre en grupo con `fieldset` y `legend`. |
| Área de texto | Altura mínima 96 px, relleno 12 px, redimensionado solo vertical hasta 40vh; contador solo si existe límite real. Variantes: consulta del operador y nota interna. |

| Estado | Texto, búsqueda, selección y área | Casilla y opción |
|---|---|---|
| Normal | Borde `--wm-color-borde-control`, texto `--wm-color-texto`. | Borde de control, fondo blanco y etiqueta visible. |
| Al pasar el puntero | Borde `--wm-color-neutro-800`. | Fondo primario 50 y borde primario 700. |
| Foco | Borde primario 700 + `--wm-sombra-foco`; cursor visible en texto. | Doble anillo alrededor del control visible. No basta con resaltar la etiqueta. |
| Presionado | Campo activo sin cambio de tamaño; selección desplegada conserva foco. | Fondo primario 100; al marcar, icono o punto blanco/verde según corresponda. |
| Deshabilitado | Neutro 100, texto deshabilitado y valor legible; no sustituir el valor por texto de ejemplo. | Neutro 100, marca neutro 600 y etiqueta neutro 600. |
| Cargando | Búsqueda con indicador de carga a la derecha y `aria-busy`; demás campos permanecen editables salvo dependencia real. | Grupo con mensaje `Cargando opciones…` y esqueleto, sin casillas falsas. |
| Error | Borde 2 px `--wm-color-error-texto`, icono `alert-circle` y mensaje debajo; conservar entrada. | Mensaje de error bajo el grupo y `aria-describedby` en el grupo; no depender del borde individual. |

### 12.5 Etiquetas de estado

**Para qué sirven:** mostrar los 26 valores de negocio y la vigencia sin depender del color.

**Anatomía:** altura mínima 28 px; relleno 4 px 8 px; hueco 4 px; icono 16 px; texto 12 px/16 px, peso 600; radio `--wm-radio-md`; borde 1 px `currentColor`. Colores e iconos exactos de la sección 6. No truncar `Parcialmente reembolsado`: permitir salto de línea o ampliar el contenedor.

**Variantes:** solo lectura (predeterminada) y enlace a detalle (con `chevron-right` y texto `Ver detalle` accesible). **Estados:** normal según tabla; texto subrayado al pasar el puntero solo en la variante de enlace; foco con doble anillo; presionado con `box-shadow: inset 0 0 0 2px currentColor`; deshabilitado en neutro 100 + texto neutro 600 + icono `minus` + etiqueta original; cargando con `loader-2` + `Actualizando estado`; error en fondo error + icono `alert-circle` + `Estado no disponible`. En los tres últimos no se inventa ni se conserva visualmente un estado anterior como si fuera actual.

### 12.6 Tablas de datos

**Para qué sirven:** comparar pedidos, líneas, pagos y devoluciones con alta densidad y cifras inequívocas.

**Anatomía:** contenedor con borde `--wm-color-borde`, radio `--wm-radio-lg`, fondo blanco; encabezado fijo de 40 px, fondo `--wm-color-fondo-suave`, texto 12 px/16 px peso 700; filas de 44 px en escritorio y 52 px en móvil; celdas con 8 px 12 px; texto 14 px/20 px; separador inferior `--wm-color-borde-suave`. Ancho mínimo `--wm-ancho-tabla-min` y desplazamiento dentro del contenedor.

- Primera columna: folio o identificador principal en mono 500; nunca toda la fila en mono.
- Cifras e importes: derecha, `--wm-fuente-mono`, `tabular-nums`; texto: izquierda; estados: izquierda; acciones: derecha.
- Ordenar con un botón en el encabezado, icono `chevron-up` o `chevron-down`, texto `Ordenar por…` accesible y `aria-sort`. Filtros permanecen visibles sobre la tabla y sus valores se anuncian como texto.
- Selección múltiple con casilla y conteo `3 pedidos seleccionados`; no usar solo cambio de fondo.

| Estado | Especificación |
|---|---|
| Normal | Filas blancas, sin cebra; separadores suaves y cabecera suave. |
| Al pasar el puntero | Fila `--wm-color-primario-50`, sin elevarla ni mover celdas. |
| Foco | Celda o enlace con doble anillo; fila enfocada mediante `:focus-within` con contorno de 2 px primario 700. |
| Presionado | Fila primario 100 si abre un pedido; conserva el contexto al volver. |
| Seleccionada | Fondo primario 100 + casilla seleccionada + `aria-selected="true"`. |
| Deshabilitada | Fondo neutro 100, texto deshabilitado y motivo textual; sus acciones no reciben foco. |
| Cargando | Mantener datos previos con aviso `Actualizando…`; carga inicial con 5 filas de esqueleto neutro 300 y texto accesible `Cargando pedidos`. |
| Error | Alerta sobre la tabla con causa y `Reintentar`; conservar datos anteriores etiquetados `Datos no actualizados`. |
| Vacía | Fila única de 160 px con el patrón de vacío, sin cabeceras falsas ni `0` como importe. |

### 12.7 Tarjetas y paneles

**Para qué sirven:** agrupar un pedido, una respuesta o un conjunto de acciones relacionadas; no convertir cada dato en una tarjeta.

**Anatomía:** fondo blanco, borde 1 px `--wm-color-borde`, radio `--wm-radio-lg`; tarjeta densa con relleno 20 px y panel con 24 px; cabecera con h2/h3, metadatos y acciones; cuerpo con hueco 16 px. Variables: `--wm-espacio-5`, `--wm-espacio-6`, `--wm-ancho-evidencia`, `--wm-sombra-sm`.

**Variantes:** tarjeta estática; tarjeta interactiva completa (un solo enlace que cubre la tarjeta); panel lateral; panel de metadatos con fondo suave. **Estados:** normal con borde; sombra `--wm-sombra-sm` al pasar el puntero solo si es interactiva; foco con doble anillo en el enlace completo; presionado con fondo primario 50; deshabilitado con neutro 100 y explicación; cargando con esqueleto interno y título estable; error con alerta dentro del panel y contenido válido conservado. Los paneles estáticos no responden al paso del puntero, al foco ni a la pulsación (**N/A**).

### 12.8 Alertas y avisos

**Anatomía:** radio `--wm-radio-xl`, borde 1 px del color semántico, borde izquierdo de 2 px, relleno 16 px; icono 20 px; título 16 px/24 px peso 600; cuerpo 14 px/20 px; hueco de icono a texto 12 px; acciones a 12 px del cuerpo.

| Variante | Colores e icono | Uso |
|---|---|---|
| Éxito | `--wm-color-exito-fondo`, `--wm-color-exito-borde`, `--wm-color-exito-texto`; `circle-check`. | Confirmación no bloqueante. |
| Advertencia | `--wm-color-advertencia-fondo`, `--wm-color-advertencia-borde`, `--wm-color-advertencia-texto`; `alert-triangle`. | Riesgo, retraso o información incompleta. |
| Error | `--wm-color-error-fondo`, `--wm-color-error-borde`, `--wm-color-error-texto`; `alert-circle`. | Fallo que requiere corrección o reintento. |
| Información | `--wm-color-info-fondo`, `--wm-color-info-borde`, `--wm-color-info-texto`; `info-circle`. | Contexto que no exige acción. |
| **Escalamiento** | Advertencia con icono `arrow-up-right` y borde izquierdo 2 px. | Título exacto: **Este caso debe escalarse**. |

El aviso de escalamiento contiene, en este orden: **motivo**, **datos comprobados**, **destino** solo si una política lo documenta, **siguiente paso** y **fuentes**. No muestra un botón de `Resolver` ni permite descartar el motivo sin dejar nota.

**Estados:** normal como tabla; al pasar el puntero y al presionar **N/A** salvo en sus botones; foco en enlaces/acciones con doble anillo; deshabilitado **N/A** para el aviso, sus acciones siguen el contrato; cargando añade `loader-2` + `Comprobando fuentes…` sin sustituir el aviso previo; error usa la variante error con `No pudimos comprobar el estado del caso. Conserva la consulta y escala con la información disponible.` Los avisos nuevos usan `role="status"`; errores bloqueantes, `role="alert"`.

### 12.9 Ventanas modales y mensajes emergentes

**Modal:** para confirmación destructiva o tarea breve que exige contexto bloqueado; no para leer pedidos extensos.

- **Anatomía:** velo `--wm-color-velo`; contenedor blanco, ancho `--wm-ancho-modal`, radio `--wm-radio-xl`, sombra `--wm-sombra-lg`, relleno 24 px; título h2, descripción, contenido y pie con acciones a 16 px. Máximo `calc(100vh - 32px)` con desplazamiento interno.
- **Comportamiento:** `role="dialog"`, `aria-modal="true"`, título asociado, foco inicial en el primer campo o acción segura, foco contenido, fondo inerte, cierre con `Escape` salvo operación irreversible en curso, retorno de foco al disparador. Botón `x` de 44 px.
- **Estados:** normal como anatomía; al pasar el puntero sobre las acciones; foco con doble anillo; presionado en acciones; deshabilitado solo en acciones con motivo; cargando con indicador giratorio y cierre bloqueado solo si con ello se evita duplicar la operación; error en alerta superior sin cerrar ni borrar campos.

**Mensaje emergente (toast):** confirmación breve no esencial; ancho `--wm-ancho-toast`, fondo `--wm-color-fondo-invertido`, texto inverso y metadatos `--wm-color-neutro-200`, radio `--wm-radio-lg`, relleno 16 px, icono 20 px y acción de 44 px. Se ubica inferior derecha en escritorio e inferior centrada en móvil, con `--wm-z-toast`.

- **Variantes:** éxito con `circle-check`; información con `info-circle`; error con `alert-circle` y superficie `--wm-color-error-fondo`, texto `--wm-color-error-texto` en vez del fondo invertido.
- **Estados:** normal/sombra `--wm-sombra-md`; al pasar el puntero se pausa el temporizador; foco pausa el temporizador y muestra anillo; presionado solo en acción; deshabilitado **N/A**; cargando con indicador giratorio + `Procesando…`; error persistente con `Reintentar`. Éxito e información duran 6 s, se pausan con el paso del puntero o al recibir el foco y también quedan en el historial de actividad si contienen información útil; errores no desaparecen automáticamente.

### 12.10 Paginación y pestañas

**Paginación:** para recorrer resultados sin perder filtros. Anatomía: `Anterior`, páginas numeradas, `Siguiente`, resumen `1–25 de 248`; botones de 44 × 44 px, iconos 20 px, hueco 4 px. Página actual con fondo primario 600, texto blanco y `aria-current="page"`; puntos suspensivos no interactivos con texto accesible `Páginas omitidas`.

**Pestañas:** para alternar vistas del mismo contexto, como `Resumen`, `Pagos`, `Envío`, `Devoluciones`. Altura 44 px; relleno 8 px 16 px; texto 14 px/20 px peso 600; lista con borde inferior `--wm-color-borde`; pestaña activa con texto primario 800, indicador inferior 3 px primario 600 y `aria-selected="true"`. Flechas de teclado recorren pestañas; `Home`/`End` van a extremos; el panel se asocia con `aria-controls`.

| Estado | Paginación | Pestañas |
|---|---|---|
| Normal | Fondo transparente, texto en el color de los enlaces. | Texto secundario, indicador transparente. |
| Al pasar el puntero | Fondo primario 50. | Fondo primario 50 y texto primario 800. |
| Foco | Doble anillo sin cambiar tamaño. | Doble anillo; indicador activo permanece visible. |
| Presionado | Fondo primario 100. | Fondo primario 100. |
| Deshabilitado | Neutro 100, icono neutro 600 y `disabled`; no ocultar `Anterior` en la primera página. | Solo si la vista no está disponible, con motivo accesible. |
| Cargando | Controles conservados, `aria-busy` en resultados y `Cargando página…`. | Pestaña estable; indicador giratorio en su panel, no en todas las etiquetas. |
| Error | Alerta sobre resultados, página y filtros sin cambios. | Alerta dentro del panel activo; las demás pestañas siguen disponibles. |

### 12.11 Estados de vacío, carga y error

| Patrón | Anatomía | Variantes y estados |
|---|---|---|
| Vacío inicial | Icono 24 px o ilustración propia de hasta 160 px, h2, explicación de máximo 3 líneas, una acción primaria; relleno 48 px 24 px. | Normal; foco/presionado en acción; cargando **N/A**; deshabilitado solo si la acción no está disponible; error se sustituye por patrón de error. |
| Sin resultados | Icono `search`, título `No encontramos resultados`, criterio textual, `Limpiar filtros` o `Revisar búsqueda`. | Conserva filtros; error de consulta no se presenta como cero resultados. |
| Carga inicial | Cabecera real + esqueletos neutro 300 sobre neutro 100, sin brillo ni barras infinitas; texto accesible `Cargando…`. | Esqueleto de tabla, tarjeta y conversación. Si tarda más de 10 s, añadir `La consulta está tardando más de lo habitual` + `Reintentar` cuando sea seguro. |
| Carga incremental | Indicador giratorio `loader-2` + verbo en curso en el control o extremo de lista. | No duplicar solicitudes; conservar posición y contenido previo. |
| Error recuperable | Alerta error, explicación, `Reintentar`; datos válidos permanecen. | Normal, foco en reintento solo si el usuario lo solicitó, cargando durante el reintento, deshabilitado mientras exista una operación incompatible. |
| Error sin pedido | Panel con `No pudimos consultar el pedido`, consulta preservada y acciones `Reintentar` y `Buscar otro pedido`. | Nunca equivale a `pedido inexistente`; este último usa vacío de resultados. |

## 13. Componentes propios del copiloto

### 13.1 Conversación

**Para qué sirve:** resolver una consulta conservando pregunta, respuesta, evidencia y acciones en un mismo hilo. Es la región principal, no una ventana de chat flotante.

**Estructura:** línea del cliente, cabecera con título y estado de conexión en texto, historial en una sola columna y campo de texto al final. Hueco vertical 16 px, relleno 24 px, ancho de lectura máximo 72ch. Si el operador está leyendo mensajes anteriores, mantener la posición al recibir mensajes nuevos y mostrar `Hay una respuesta nueva` con botón `Ir a la respuesta`.

| Elemento | Anatomía y variables | Variantes y estados |
|---|---|---|
| Pregunta del operador | Titular Fraunces 26 px/34 px, peso 600, `--wm-tracking-ajustado`, color `--wm-color-primario-800`, máximo 34em. Por debajo de 768 px, 22 px/30 px. Metadatos 12 px/16 px en `--wm-color-texto-secundario`. | Normal; foco en acciones con doble anillo; deshabilitado **N/A**; cargando `Enviando consulta…`; error conserva el mensaje y muestra `No se envió. Reintentar`. |
| Respuesta del copiloto | Alineada a la izquierda, sin burbuja. La conclusión directa usa `--wm-tamano-conclusion` (20 px/30 px). El resto del cuerpo permanece en 16 px/24 px y `--wm-color-texto`. Cada frase con prueba puede resaltarse junto a su cita. | Normal; acciones `Copiar respuesta`, `Guardar` siempre visibles; foco/presionado en acciones; deshabilitado solo si una acción no aplica; cargando según abajo; error conserva pregunta y fuentes válidas. |
| Respuesta en generación | Misma superficie, icono `loader-2`, texto `Consultando pedidos y fuentes…`, etapa actual textual y `aria-live="polite"`. | No animar texto carácter por carácter ni inventar porcentaje. Si tarda más de 10 s: `La consulta está tardando más de lo habitual`; ofrecer `Cancelar consulta` solo si la operación lo permite. |
| Campo para escribir | `textarea` con etiqueta visible `Consulta del cliente`, altura mínima 96 px y máxima 40vh; ayuda `No incluyas contraseñas, CVV ni números completos de tarjeta.`; botón primario `Enviar consulta` con `send`. | Normal/foco/error según formulario; `Enter` envía y `Shift+Enter` añade línea, excepto durante la composición con un IME; vacío deshabilita envío con nombre accesible `Escribe una consulta para enviar`; cargando conserva el texto; error lo restaura íntegro. |
| Error de conversación | Alerta error después de la pregunta, nunca como respuesta del copiloto. | `No pudimos generar una respuesta. Tu consulta se conservó.` + `Reintentar`; si hubo fuentes parciales, marcarlas como tales y no redactar conclusión definitiva. |

**Orden de la respuesta:** **respuesta directa → detalles → condiciones o límites → fuentes → acciones**. Listas con hueco 8 px; párrafos separados 16 px; tablas solo para datos comparables. No presentar al copiloto como persona ni usar `creo`, `probablemente` o afirmaciones sin respaldo.

### 13.2 Cita de fuente

**Para qué sirve:** identificar la política, FAQ o ficha que respalda cada afirmación.

**Anatomía:** las citas se colocan inmediatamente después del párrafo o condición que respaldan. Cada una es un enlace de al menos 44 px de alto con el identificador `POL-DEVO-002, sección 3` o `FAQ-DEVO-001`. El identificador usa `--wm-fuente-mono`; el enlace usa `--wm-color-enlace` y subrayado.

**Hilo de evidencia:** al seleccionar una frase con prueba, la frase activa usa fondo `--wm-color-primario-100`. En escritorio, una línea de 2 px en `--wm-color-primario-600` une la frase con el pasaje del panel `.lateral`. El pasaje muestra la cita marcada con `mark` sobre `--wm-color-primario-100`. Por debajo de 1024 px, el pasaje se abre debajo de la frase con borde izquierdo de 3 px en `--wm-color-primario-600`. La ficha completa conserva el diálogo actual.

Al abrir la ficha completa, el diálogo muestra:

1. **Título oficial** de la fuente.
2. **Identificador y sección** exactos; no renumerar secciones.
3. **Fragmento citado**, diferenciado con borde izquierdo 2 px secundario 600 y fondo `--wm-color-secundario-50`, texto `--wm-color-secundario-800`.
4. **Metadatos disponibles:** tipo, versión, mercado, idioma, última verificación y etiqueta de vigencia. Campo ausente: `No registrado`, nunca una fecha inferida.
5. **Enlace de retorno** `Volver a la respuesta` que restaura foco y posición.

**Variantes:** política, FAQ y ficha de producto por SKU. **Estados:** normal; subrayado al pasar el puntero; foco con doble anillo; frase activa con fondo primario 100; deshabilitado con icono `archive` + `Fuente no disponible`; cargando `Abriendo fuente…`; error `No pudimos abrir la fuente. El identificador citado es…`. Una fuente `En revisión` u `Obsoleta` muestra su etiqueta y una advertencia; no se presenta como fundamento vigente. Si falta `evidencia.js`, la cita abre el diálogo de la ficha completa.

### 13.3 Rastro de la respuesta

**Para qué sirve:** auditar las operaciones realizadas sin exponer razonamiento interno, instrucciones privadas ni contenido sensible completo.

**Anatomía:** elemento `details` bajo la respuesta, fondo `--wm-color-fondo-suave`, radio `--wm-radio-md`, relleno 12 px 16 px. Su `summary` es `Cómo se obtuvo la respuesta`, icono `chevron-right` que gira 90° al abrir. Los pasos son una lista ordenada con hora y estado textual:

| Paso | Texto y datos visibles |
|---|---|
| Memoria | `Memoria consultada` + alcance real (`historial de esta conversación`); si no existe, `Sin memoria previa disponible`. |
| Herramienta | `Herramienta usada: consulta de pedido` + folio ofuscado cuando corresponda + resultado (`1 pedido encontrado`, `sin resultados` o `error`). Icono `tool`. |
| Fuentes | `Fuentes consultadas` + identificadores y secciones; cada una enlaza a su cita. Icono `book-2`. |
| Comprobación | `Vigencia comprobada` solo si se realizó la comprobación; mostrar fecha de verificación de la fuente, no fingir una validación jurídica. |

**Reglas:** registrar operaciones observables, no una cadena de pensamiento; no mostrar prompts, claves, SQL completo, tokens, direcciones, correos o teléfonos. **Estados:** normal contraído; al pasar el puntero, texto primario 800 en el `summary`; foco con anillo; presionado abre/cierra; deshabilitado **N/A**; cargando `Registrando pasos…`; error `El rastro no está disponible; las fuentes citadas siguen visibles`. Si no hay rastro, mostrar ese texto y no reconstruirlo.

### 13.4 Resumen de pedido

**Para qué sirve:** contrastar la respuesta con los datos transaccionales sin abandonar la conversación.

**Anatomía:** en la ficha de pedido, el resumen usa el ancho disponible de la página; `--wm-ancho-panel` queda como reserva histórica. En pantallas pequeñas, el resumen sigue al contenido principal. Fondo blanco, borde `--wm-color-borde`, radio `--wm-radio-lg`; secciones separadas por 16 px.

1. **Cabecera:** h2 `Pedido` + folio mono 500, botón `Copiar folio`, etiqueta de estado y fecha del pedido.
2. **Contexto:** canal, tipo de entrega, país y moneda con sus etiquetas en español; tienda solo cuando exista.
3. **Cliente:** nombre visible; correo y teléfono solo si son necesarios para la tarea. Dirección completa dentro de `details` cerrado titulado `Mostrar dirección de entrega`; no incluirla en citas, rastro ni acción de copiar respuesta.
4. **Líneas:** tabla con producto, SKU, tamaño, cantidad, precio unitario, descuento e importe. Miniatura propia opcional de 48 px; nunca reemplaza el nombre.
5. **Totales:** subtotal, descuento, costo de envío y total, alineados a la derecha; fila total con peso 700 y borde superior 2 px primario 600. Nota `Impuestos incluidos`; no crear fila de impuesto ni recalcular con otra fórmula.
6. **Pagos:** forma, estado, monto, fecha y referencia; nunca PAN, CVV ni vencimiento.
7. **Envío:** paquetería, guía mono, fecha de envío, entrega estimada y entrega real; valores ausentes como `No registrado`. Guía con `Copiar guía`.
8. **Devoluciones:** producto, motivo traducido, cantidad, estado, importe reembolsado y fechas. Si no hay: `No hay devoluciones registradas`.

**Variantes:** completo, compacto para conversación y solo lectura para historial. **Estados:** normal; las acciones y filas responden al paso del puntero, al foco y a la pulsación; deshabilitado para acciones no disponibles con explicación; cargando conserva folio y muestra esqueleto en secciones pendientes; error parcial identifica la sección (`No pudimos actualizar los pagos`) sin ocultar las demás; pedido no encontrado usa vacío, no un pedido con valores vacíos.

### 13.5 Información insuficiente y escalamiento

**Respuesta sin información suficiente:** panel de advertencia con icono `info-circle`, título `No tengo información suficiente`, explicación del dato que falta, fuentes consultadas y una acción adecuada (`Añadir el folio del pedido`, `Precisar el país` o `Reformular la consulta`). No incluir una respuesta provisional como si fuera válida.

- **Texto base:** `No tengo información suficiente para confirmar [condición]. Las fuentes consultadas no documentan [dato].`
- **Estados:** normal; foco/presionado en la acción; deshabilitado solo si falta un requisito; cargando al consultar de nuevo; error si la nueva consulta falla, conservando el aviso original.

**Respuesta que escala:** alerta de escalamiento de la sección 12.8 seguida de un resumen copiable con `Consulta`, `Pedido relacionado` si existe, `Datos comprobados`, `Motivo`, `Fuentes` y `Datos que faltan`.

- **Texto base:** `Este caso debe escalarse porque [motivo documentado]. No confirmes al cliente una excepción, plazo o importe que no conste en las fuentes.`
- **Destino:** mostrar equipo y canal solo si aparecen en la política vigente consultada. Si no constan: `Canal de escalamiento no disponible en las fuentes consultadas` y no inventar correo ni horario.
- **Acciones:** `Copiar resumen para escalar` (primario) y `Ver fuentes` (secundario). No usar `Resolver automáticamente`.
- **Estados:** normal persistente; las acciones responden al paso del puntero, al foco y a la pulsación; acción deshabilitada mientras no exista contenido que copiar; cargando `Preparando resumen…`; error `No se pudo copiar. Selecciona el resumen manualmente.` El aviso no desaparece al copiar.

## 14. Formato de datos

| Dato | Regla exacta | Ejemplo |
|---|---|---|
| Fecha | `D MMM AAAA`, día sin cero inicial y mes abreviado en minúsculas; encabezado o ayuda accesible con `AAAA-MM-DD`. | `10 dic 2026` (`2026-12-10`) |
| Fecha y hora | Instante almacenado en UTC y convertido a `America/Mexico_City`; fecha + hora de 24 h + etiqueta fija `CST (UTC−06:00)`. | `10 dic 2026, 14:35:08 CST (UTC−06:00)` |
| Fecha sin hora | No convertir zonas ni añadir hora; conservar el día de negocio almacenado. | `fecha_entrega`: `12 dic 2026` |
| Rango | Repetir año si cambia; usar `a` textual y espacios. | `10 dic 2026 a 2 ene 2027` |
| Importe | Número con separador de miles `,` y decimales `.`, espacio de no separación antes del código ISO 4217; conservar siempre dos decimales. | `1,234.56 MXN` |
| Decimales | MXN, COP, PEN, CLP, ARS y EUR: siempre 2. No redondear antes del cálculo total. | `12,000.00 COP`, `3,990.00 CLP` |
| Negativo | Signo menos tipográfico U+2212 delante del importe; no usar paréntesis ni solo rojo. | `−349.00 MXN` |
| Cero | Mostrar el cero real y su moneda; no sustituirlo por `Gratis` en tablas contables. | `0.00 EUR`, `0.00 CLP` |
| Folio | Valor exacto en IBM Plex Mono 500, sin justificar ni dividir. | `WM-0010` |
| SKU | Igual que folio; conservar mayúsculas y guiones. | `WM-CC-2401` |
| Guía | Cadena exacta, mono 500, sin espacios añadidos; botón de copia independiente. | `CE-00042` |
| Cantidad | Entero con separador de miles `,` si aplica, alineado a la derecha; unidad visible cuando no esté en la cabecera. | `1,250 unidades` |
| Porcentaje | Decimal con punto y espacio antes de `%`; no inferir precisión adicional. | `10 %`, `2.5 %` |
| Valor ausente | `No registrado` en detalle; `—` en tabla con nombre accesible `Sin dato`. Nunca convertir ausencia en cero. | `Paquetería: No registrado` |

**Monedas permitidas:** `MXN`, `COP`, `PEN`, `CLP`, `ARS`, `EUR`; no mostrar símbolos ambiguos `$`, `S/` o `€` como sustitutos del código. No convertir moneda ni combinar importes de pedidos distintos. La fórmula visible del total es `subtotal − descuento + costo de envío`, con impuestos incluidos.

**Zonas horarias:** toda la aplicación usa `America/Mexico_City`, sin distinciones por país, tienda o usuario. Los instantes se almacenan en UTC y se convierten a esa zona al mostrarlos, siempre con la etiqueta `CST (UTC−06:00)`. La Ciudad de México no tiene horario de verano. Las fechas sin hora (`date`) se conservan tal cual y no se convierten.

## 15. Movimiento

El movimiento confirma cambios y ayuda a mantener la orientación. Evitar que retrase la lectura o que solo sirva de adorno durante la espera.

| Variable | Valor | Uso |
|---|---|---|
| `--wm-duracion-rapida` | 120 ms | Color, borde, icono y fondo al pasar. |
| `--wm-duracion-base` | 180 ms | Botones, pestañas, acordeones y foco. |
| `--wm-duracion-lenta` | 240 ms | Cajones, modales y paneles. |
| `--wm-duracion-giro` | 800 ms | Una vuelta del indicador giratorio `loader-2`. |
| `--wm-duracion-pulso` | 1200 ms | Cambio de opacidad opcional en esqueleto, entre 1 y 0.75, sin desplazamiento. |
| `--wm-curva-estandar` | `cubic-bezier(0.2, 0, 0, 1)` | Cambios de estado. |
| `--wm-curva-entrada` | `cubic-bezier(0, 0, 0.2, 1)` | Aparición de cajón, modal o mensaje emergente. |
| `--wm-curva-salida` | `cubic-bezier(0.4, 0, 1, 1)` | Salida de cajón, modal o mensaje emergente. |
| `--wm-curva-lineal` | `linear` | Indicador giratorio únicamente. |

- Animar solo `opacity`, `color`, `background-color`, `border-color`, `box-shadow` y `transform`; no animar dimensiones de tablas ni saltos de texto.
- Entrada de modal: opacidad 0→1 y `translateY(8px)`→0 en 240 ms; salida inversa. Mensaje emergente: `translateY(8px)`→0; cajón lateral: desplazamiento máximo 16 px.
- No usar efecto de paralaje, rebote, zoom automático, carrusel, confeti, máquina de escribir ni desplazamiento suave obligatorio. No animar cifras ni estados de pedido.
- **`prefers-reduced-motion: reduce`:** eliminar transiciones y transformaciones no esenciales, pulso y desplazamiento suave; cambios de estado inmediatos. Sustituir indicador giratorio por icono estático `loader-2` + texto `Cargando…`; no ocultar información ni alterar tiempos de espera funcionales.

## 16. Accesibilidad

**Objetivo mínimo:** WCAG 2.2 AA. El contraste se calculó con luminancia relativa WCAG y `(L1 + 0.05) / (L2 + 0.05)`, sin opacidad ni mezcla de colores.

### 16.1 Contraste de texto

Las 37 combinaciones de texto superan 4.5:1. El cálculo incluye el estado deshabilitado, aunque las WCAG lo eximen. La razón mínima es **5.82:1**.

| # | Texto / fondo | HEX texto | HEX fondo | Razón |
|---:|---|---|---|---:|
| 1 | Principal / página | `#25211D` | `#FCFBF8` | 15.44:1 |
| 2 | Principal / superficie | `#25211D` | `#FFFFFF` | 15.98:1 |
| 3 | Principal / superficie suave | `#25211D` | `#F7F4EE` | 14.56:1 |
| 4 | Secundario / página | `#62574B` | `#FCFBF8` | 6.80:1 |
| 5 | Secundario / superficie | `#62574B` | `#FFFFFF` | 7.04:1 |
| 6 | Secundario / superficie suave | `#62574B` | `#F7F4EE` | 6.41:1 |
| 7 | Enlace / superficie | `#2D523D` | `#FFFFFF` | 8.80:1 |
| 8 | Enlace o terciario / primario 50 | `#2D523D` | `#F1F6F2` | 8.05:1 |
| 9 | Blanco / primario 600 | `#FFFFFF` | `#39654A` | 6.70:1 |
| 10 | Blanco / primario 700 | `#FFFFFF` | `#2D523D` | 8.80:1 |
| 11 | Blanco / primario 800 | `#FFFFFF` | `#254232` | 11.03:1 |
| 12 | Blanco / primario 900 | `#FFFFFF` | `#1F362A` | 12.97:1 |
| 13 | Blanco / carbón 900 | `#FFFFFF` | `#25211D` | 15.98:1 |
| 14 | Neutro 200 / carbón 900 | `#DCD4C7` | `#25211D` | 10.87:1 |
| 15 | Primario 800 / primario 100 | `#254232` | `#DFEDE2` | 9.11:1 |
| 16 | Primario 700 / primario 100 | `#2D523D` | `#DFEDE2` | 7.27:1 |
| 17 | Secundario 800 / secundario 100 | `#434F34` | `#EDF1E2` | 7.60:1 |
| 18 | Acento 800 / acento 100 | `#6B3322` | `#F9E5D5` | 8.10:1 |
| 19 | Neutro 700 / neutro 100 | `#4B4239` | `#EEE9E0` | 8.12:1 |
| 20 | Deshabilitado / neutro 100 | `#62574B` | `#EEE9E0` | 5.82:1 |
| 21 | Selección / acento 200 | `#25211D` | `#F1C7A8` | 10.26:1 |
| 22 | Éxito texto / fondo | `#205632` | `#E5F3E8` | 7.51:1 |
| 23 | Advertencia texto / fondo | `#62400A` | `#FFF0D4` | 8.27:1 |
| 24 | Error texto / fondo | `#832A23` | `#FBE8E5` | 7.66:1 |
| 25 | Información texto / fondo | `#294F72` | `#E7EFF7` | 7.37:1 |
| 26 | Blanco / error destructivo | `#FFFFFF` | `#832A23` | 9.05:1 |
| 27 | Blanco / error al pasar | `#FFFFFF` | `#6E211C` | 11.07:1 |
| 28 | Blanco / error presionado | `#FFFFFF` | `#521914` | 13.93:1 |
| 29 | Primario 800 / primario 50 | `#254232` | `#F1F6F2` | 10.09:1 |
| 30 | Texto de fila / primario 50 | `#25211D` | `#F1F6F2` | 14.62:1 |
| 31 | Texto de fila / primario 100 | `#25211D` | `#DFEDE2` | 13.20:1 |
| 32 | Cita / secundario 50 | `#434F34` | `#F7F8F1` | 8.17:1 |
| 33 | Enlace de cita / secundario 50 | `#2D523D` | `#F7F8F1` | 8.24:1 |
| 34 | Titular secundario 700 / blanco | `#52633D` | `#FFFFFF` | 6.54:1 |
| 35 | Bienvenida / acento 50 | `#25211D` | `#FDF5EE` | 14.82:1 |
| 57 | Neutro 200 / primario 900 | `#DCD4C7` | `#1F362A` | 8.82:1 |
| 58 | Primario 800 / superficie | `#254232` | `#FFFFFF` | 11.03:1 |

### 16.2 Contraste de elementos no textuales

Las 22 combinaciones esenciales de interfaz superan 3:1; la mínima es **3.10:1**.

| # | Elemento / fondo | HEX elemento | HEX fondo | Razón |
|---:|---|---|---|---:|
| 36 | Borde de control / superficie | `#7B6F60` | `#FFFFFF` | 4.90:1 |
| 37 | Borde de control / página | `#7B6F60` | `#FCFBF8` | 4.74:1 |
| 38 | Borde de tarjeta / superficie | `#9B8E7C` | `#FFFFFF` | 3.20:1 |
| 39 | Borde de tarjeta / página | `#9B8E7C` | `#FCFBF8` | 3.10:1 |
| 40 | Foco y `ROC` / superficie | `#863E26` | `#FFFFFF` | 7.69:1 |
| 41 | Foco / página | `#863E26` | `#FCFBF8` | 7.43:1 |
| 42 | Borde de error / superficie | `#832A23` | `#FFFFFF` | 9.05:1 |
| 43 | Control seleccionado / superficie | `#39654A` | `#FFFFFF` | 6.70:1 |
| 44 | Indicador activo / primario 50 | `#39654A` | `#F1F6F2` | 6.13:1 |
| 45 | Borde al pasar / superficie | `#352F29` | `#FFFFFF` | 13.21:1 |
| 46 | Éxito borde / fondo | `#568365` | `#E5F3E8` | 3.79:1 |
| 47 | Advertencia borde / fondo | `#93600F` | `#FFF0D4` | 4.76:1 |
| 48 | Error borde / fondo | `#AC5148` | `#FBE8E5` | 4.42:1 |
| 49 | Información borde / fondo | `#5B7FA4` | `#E7EFF7` | 3.61:1 |
| 50 | Éxito borde / página | `#568365` | `#FCFBF8` | 4.20:1 |
| 51 | Advertencia borde / página | `#93600F` | `#FCFBF8` | 5.18:1 |
| 52 | Error borde / página | `#AC5148` | `#FCFBF8` | 5.04:1 |
| 53 | Información borde / página | `#5B7FA4` | `#FCFBF8` | 4.05:1 |
| 54 | Icono primario 500 / blanco | `#4B7D5C` | `#FFFFFF` | 4.79:1 |
| 55 | Icono secundario 600 / blanco | `#697E4E` | `#FFFFFF` | 4.47:1 |
| 56 | Icono acento 600 / blanco | `#A74E2D` | `#FFFFFF` | 5.57:1 |
| 59 | Indicador activo / primario 900 | `#96BEA1` | `#1F362A` | 6.28:1 |

**Total verificado: 59 combinaciones; razón mínima global 3.10:1.** Los separadores `--wm-color-borde-suave` y los esqueletos son decorativos o redundantes: no delimitan por sí solos un control ni transmiten estado.

### 16.3 Requisitos de interacción y lectura

- **Teclado:** orden lógico, enlace `Saltar al contenido`, sin atrapar el foco fuera de una ventana modal; `Escape` cierra cajones y modales permitidos. Toda acción con el mouse tiene un equivalente de teclado.
- **Foco:** doble anillo de 2 px + 2 px, siempre visible aunque haya contenedores fijos; al abrir/cerrar paneles se mueve y restaura de forma previsible.
- **Áreas interactivas:** mínimo 44 × 44 px y 8 px de separación entre áreas adyacentes; supera el mínimo WCAG 2.2 de 24 × 24 px.
- **Zoom y reflujo:** 200 % sin pérdida y 400 % a 1280 px de ventana (equivalente a 320 CSS px) sin desplazamiento horizontal de página; solo tablas y código pueden desplazarse dentro de su región.
- **Semántica:** `header`, `nav`, `main`, `aside`, encabezados ordenados, listas reales, `table` con `caption` y `scope`; no simular botones con `div`.
- **Formularios:** etiqueta persistente, ayuda asociada, errores específicos, `aria-invalid` y resumen de errores con enlaces cuando haya más de uno. No borrar datos válidos al validar.
- **Actualizaciones:** `aria-live="polite"` para generación y resultados; `role="alert"` solo para errores urgentes. No anunciar cada fragmento de una respuesta en generación.
- **Estados:** color + icono + texto; selección además con casilla o `aria-selected`; enlaces subrayados en texto continuo.
- **Movimiento:** respetar sección 15; nada parpadea más de tres veces por segundo.
- **Contenido:** idioma `lang="es"` o `lang="en"` según el idioma activo, nombres accesibles que coinciden con la etiqueta visible, instrucciones sin depender de posición, forma o sonido.
- **Privacidad:** lectores de pantalla reciben los mismos datos visibles necesarios, pero el rastro no expone secretos ni información personal oculta. Botones `Copiar` anuncian el resultado sin leer datos sensibles completos.
- **Verificación obligatoria al implementar:** teclado, zoom, reflujo, contraste real del navegador y áreas táctiles. Los cálculos de esta guía no sustituyen esas pruebas.

## 17. Variables CSS

Este es el bloque `:root` congelado de `wellmart.css`. Copiarlo completo en esa hoja; no crear variables con otros prefijos ni redefinir colores por pantalla. Las dimensiones en `rem` equivalen a los píxeles documentados con raíz de 16 px. Las ampliaciones de la versión 1.3 se declaran en `base.css` y se listan después de este bloque.

```css
:root {
  /* Color: primario */
  --wm-color-primario-50: #F1F6F2;
  --wm-color-primario-100: #DFEDE2;
  --wm-color-primario-200: #C0DCC6;
  --wm-color-primario-300: #96BEA1;
  --wm-color-primario-400: #6A9B79;
  --wm-color-primario-500: #4B7D5C;
  --wm-color-primario-600: #39654A;
  --wm-color-primario-700: #2D523D;
  --wm-color-primario-800: #254232;
  --wm-color-primario-900: #1F362A;
  --wm-color-primario-950: #102018;

  /* Color: secundario */
  --wm-color-secundario-50: #F7F8F1;
  --wm-color-secundario-100: #EDF1E2;
  --wm-color-secundario-200: #DCE4C9;
  --wm-color-secundario-300: #C2D0A6;
  --wm-color-secundario-400: #A4B782;
  --wm-color-secundario-500: #879C67;
  --wm-color-secundario-600: #697E4E;
  --wm-color-secundario-700: #52633D;
  --wm-color-secundario-800: #434F34;
  --wm-color-secundario-900: #38422D;
  --wm-color-secundario-950: #1C2217;

  /* Color: acento */
  --wm-color-acento-50: #FDF5EE;
  --wm-color-acento-100: #F9E5D5;
  --wm-color-acento-200: #F1C7A8;
  --wm-color-acento-300: #E6A277;
  --wm-color-acento-400: #D77E4F;
  --wm-color-acento-500: #C26337;
  --wm-color-acento-600: #A74E2D;
  --wm-color-acento-700: #863E26;
  --wm-color-acento-800: #6B3322;
  --wm-color-acento-900: #552A1E;
  --wm-color-acento-950: #2E160F;

  /* Color: neutros */
  --wm-color-neutro-0: #FFFFFF;
  --wm-color-neutro-25: #FCFBF8;
  --wm-color-neutro-50: #F7F4EE;
  --wm-color-neutro-100: #EEE9E0;
  --wm-color-neutro-200: #DCD4C7;
  --wm-color-neutro-300: #C4B9A8;
  --wm-color-neutro-400: #9B8E7C;
  --wm-color-neutro-500: #7B6F60;
  --wm-color-neutro-600: #62574B;
  --wm-color-neutro-700: #4B4239;
  --wm-color-neutro-800: #352F29;
  --wm-color-neutro-900: #25211D;
  --wm-color-neutro-950: #171411;

  /* Color: roles */
  --wm-color-fondo-pagina: #FCFBF8;
  --wm-color-fondo-superficie: #FFFFFF;
  --wm-color-fondo-suave: #F7F4EE;
  --wm-color-fondo-invertido: #25211D;
  --wm-color-texto: #25211D;
  --wm-color-texto-secundario: #62574B;
  --wm-color-texto-invertido: #FFFFFF;
  --wm-color-texto-deshabilitado: #62574B;
  --wm-color-borde: #9B8E7C;
  --wm-color-borde-suave: #DCD4C7;
  --wm-color-borde-control: #7B6F60;
  --wm-color-foco: #863E26;
  --wm-color-enlace: #2D523D;
  --wm-color-seleccion-fondo: #F1C7A8;
  --wm-color-seleccion-texto: #25211D;
  --wm-color-velo: rgba(23, 20, 17, 0.56);

  /* Color: semánticos */
  --wm-color-exito-fondo: #E5F3E8;
  --wm-color-exito-borde: #568365;
  --wm-color-exito-texto: #205632;
  --wm-color-advertencia-fondo: #FFF0D4;
  --wm-color-advertencia-borde: #93600F;
  --wm-color-advertencia-texto: #62400A;
  --wm-color-error-fondo: #FBE8E5;
  --wm-color-error-borde: #AC5148;
  --wm-color-error-texto: #832A23;
  --wm-color-info-fondo: #E7EFF7;
  --wm-color-info-borde: #5B7FA4;
  --wm-color-info-texto: #294F72;
  --wm-color-error-hover: #6E211C;
  --wm-color-error-presionado: #521914;

  /* Tipografía */
  --wm-fuente-texto: "Source Sans 3", "Segoe UI", Arial, sans-serif;
  --wm-fuente-titulo: Fraunces, Georgia, "Times New Roman", serif;
  --wm-fuente-mono: "IBM Plex Mono", "Cascadia Mono", Consolas, monospace;
  --wm-peso-regular: 400;
  --wm-peso-medio: 500;
  --wm-peso-seminegrita: 600;
  --wm-peso-negrita: 700;
  --wm-tamano-h1: 2rem;
  --wm-tamano-h2: 1.625rem;
  --wm-tamano-h3: 1.375rem;
  --wm-tamano-h4: 1.125rem;
  --wm-tamano-h5: 1rem;
  --wm-tamano-h6: 0.875rem;
  --wm-tamano-cuerpo: 1rem;
  --wm-tamano-cuerpo-sm: 0.875rem;
  --wm-tamano-auxiliar: 0.75rem;
  --wm-tamano-etiqueta: 0.875rem;
  --wm-tamano-dato: 0.875rem;
  --wm-tamano-codigo: 0.8125rem;
  --wm-tamano-logotipo: 1.5rem;
  --wm-interlineado-h1: 2.5rem;
  --wm-interlineado-h2: 2.125rem;
  --wm-interlineado-h3: 1.875rem;
  --wm-interlineado-h4: 1.625rem;
  --wm-interlineado-h5: 1.5rem;
  --wm-interlineado-h6: 1.25rem;
  --wm-interlineado-cuerpo: 1.5rem;
  --wm-interlineado-cuerpo-sm: 1.25rem;
  --wm-interlineado-auxiliar: 1rem;
  --wm-interlineado-etiqueta: 1.25rem;
  --wm-interlineado-dato: 1.25rem;
  --wm-interlineado-codigo: 1.25rem;
  --wm-interlineado-logotipo: 1.75rem;
  --wm-tracking-titulo: -0.02em;
  --wm-tracking-ajustado: -0.01em;
  --wm-tracking-normal: 0;
  --wm-tracking-etiqueta: 0.01em;
  --wm-tracking-mayusculas: 0.08em;

  /* Espaciado */
  --wm-espacio-0: 0;
  --wm-espacio-1: 0.25rem;
  --wm-espacio-2: 0.5rem;
  --wm-espacio-3: 0.75rem;
  --wm-espacio-4: 1rem;
  --wm-espacio-5: 1.25rem;
  --wm-espacio-6: 1.5rem;
  --wm-espacio-8: 2rem;
  --wm-espacio-10: 2.5rem;
  --wm-espacio-12: 3rem;
  --wm-espacio-16: 4rem;
  --wm-espacio-20: 5rem;
  --wm-espacio-24: 6rem;

  /* Dimensiones y retícula */
  --wm-ancho-maximo: 90rem;
  --wm-ancho-lectura: 46.25rem;
  --wm-ancho-nav: 15rem;
  --wm-ancho-nav-compacta: 4.5rem;
  --wm-ancho-panel: 22.5rem;
  --wm-ancho-campo: 32rem;
  --wm-ancho-tabla-min: 48rem;
  --wm-ancho-modal: 36rem;
  --wm-ancho-toast: 24rem;
  --wm-alto-topbar: 4rem;
  --wm-alto-control: 2.75rem;
  --wm-toque-min: 2.75rem;
  --wm-logo-completo-min: 7.5rem;
  --wm-logo-reducido: 2rem;
  --wm-bp-sm: 40rem;
  --wm-bp-md: 48rem;
  --wm-bp-lg: 64rem;
  --wm-bp-xl: 80rem;
  --wm-bp-2xl: 96rem;
  --wm-z-nav: 20;
  --wm-z-fija: 30;
  --wm-z-modal: 1000;
  --wm-z-toast: 1100;

  /* Formas y elevación */
  --wm-radio-xs: 0.25rem;
  --wm-radio-sm: 0.375rem;
  --wm-radio-md: 0.5rem;
  --wm-radio-lg: 0.75rem;
  --wm-radio-xl: 1rem;
  --wm-radio-pill: 999px;
  --wm-borde-1: 1px;
  --wm-borde-2: 2px;
  --wm-sombra-sm: 0 1px 2px rgba(23, 20, 17, 0.08);
  --wm-sombra-md: 0 4px 12px rgba(23, 20, 17, 0.10);
  --wm-sombra-lg: 0 16px 40px rgba(23, 20, 17, 0.16);
  --wm-sombra-foco: 0 0 0 2px #FFFFFF, 0 0 0 4px #863E26;

  /* Iconografía */
  --wm-icono-sm: 1rem;
  --wm-icono-md: 1.25rem;
  --wm-icono-lg: 1.5rem;
  --wm-icono-trazo: 2px;

  /* Movimiento */
  --wm-duracion-rapida: 120ms;
  --wm-duracion-base: 180ms;
  --wm-duracion-lenta: 240ms;
  --wm-duracion-giro: 800ms;
  --wm-duracion-pulso: 1200ms;
  --wm-curva-estandar: cubic-bezier(0.2, 0, 0, 1);
  --wm-curva-entrada: cubic-bezier(0, 0, 0.2, 1);
  --wm-curva-salida: cubic-bezier(0.4, 0, 1, 1);
  --wm-curva-lineal: linear;
}
```

**Ampliaciones 1.3 en `base.css`.** Estas seis variables no forman parte del bloque congelado de `wellmart.css`. No añaden colores.

```css
:root {
  --wm-tamano-portada: clamp(2.5rem, 1.5rem + 2.6vw, 4rem);
  --wm-interlineado-portada: 1.08;
  --wm-tamano-conclusion: 1.25rem;
  --wm-interlineado-conclusion: 1.875rem;
  --wm-ancho-evidencia: 27rem;
  --wm-ancho-carril: 5rem;
}
```

## 18. Usos correctos e incorrectos

| Tema | Correcto | Incorrecto |
|---|---|---|
| Color | Fondo marfil, superficie blanca, carril de 80 px y un botón primario verde por contexto. | Página verde completa o varios botones primarios compitiendo. |
| Acento | Terracota en foco y `ROC`, con área pequeña. | Terracota como fondo de error o en todos los encabezados. |
| Tipografía | Fraunces en portada, pregunta del operador y h1–h3; Source Sans 3 en lectura operativa; conclusión en 20/30 px. | Fraunces en tablas o texto de 12 px; más de dos familias de interfaz. |
| Datos | `1,234.56 MXN`, alineado a la derecha y con cifras tabulares. | `$1.234,56`, alineado a la izquierda o sin moneda. |
| Encabezados | Un h1 y niveles consecutivos, aunque cambie el estilo visual. | Elegir h4 solo por su tamaño o usar texto en negrita como encabezado. |
| Espaciado | Secciones separadas 32 px y grupos internos 16 px con la escala. | Valores arbitrarios de 7 px, 19 px o 31 px. |
| Formas | Controles con radio 8 px y tarjetas con 12 px. | Formas orgánicas, puntas o una tarjeta por cada dato. |
| Iconos | Tabler outline, 20 px, trazo 2 px, `currentColor` y texto. | Emoji, mezcla de familias o icono solo para un estado crítico. |
| Etiquetas | `Enviada` + `truck-delivery` + colores definidos. | Un punto verde sin texto o el valor `lista_para_recoger`. |
| Tablas | Cabecera visible, folio mono, cifras a la derecha y filas densas. | Convertir filas en tarjetas apiladas en escritorio o ocultar encabezados. |
| Formularios | Etiqueta persistente, ayuda concreta y error junto al campo. | Texto de ejemplo como etiqueta o `Campo inválido` sin explicación. |
| Respuesta | Conclusión, condiciones, fuentes y acciones; límite explícito. | Respuesta comercial extensa o una condición sin cita. |
| Citas | `POL-DEVO-002, sección 3` enlazado al fragmento exacto; hilo de evidencia entre la frase y el pasaje. | `Fuente: documento interno` o una lista de citas no relacionada con el texto. |
| Rastro | Herramienta, alcance de memoria y fuentes consultadas. | Mostrar prompts, SQL completo o una cadena de pensamiento. |
| Escalamiento | Motivo, datos comprobados, siguiente paso y destino documentado. | Inventar un correo, prometer una excepción o esconder el aviso. |
| Vacío | Explica el criterio y ofrece revisar folio o filtros. | Presentar un fallo de conexión como `0 pedidos`. |
| Movimiento | Cambios de 120–240 ms y indicador giratorio acompañado de texto. | Máquina de escribir, cifras animadas o movimiento que no respeta reducción. |
| Accesibilidad | Foco doble, áreas interactivas de 44 px y estado por color + icono + texto. | `outline: none`, áreas interactivas de 20 px o contraste comprobado “a ojo”. |
| Imágenes | Miniatura propia que acompaña nombre y SKU. | Fotografía de terceros o producto identificado solo por imagen. |
| Privacidad | Dirección bajo detalle y rastro sin datos personales completos. | Copiar automáticamente dirección o teléfono en un resumen para escalar. |

## 19. Decisiones pendientes

No quedan decisiones visuales abiertas. Las siguientes dependen de información o acuerdos ajenos a esta guía:

| Pendiente | Responsable necesario | Regla segura mientras tanto |
|---|---|---|
| **Matriz oficial de navegadores y tecnologías de asistencia para QA.** No se especifican versiones ni lectores de pantalla objetivo. | Producto + QA + Accesibilidad. | Implementar HTML semántico y WCAG 2.2 AA; no declarar compatibilidad certificada hasta ejecutar la matriz. |
| **Producción y propiedad de fotografías de producto.** No se proporcionó un banco de imágenes propio ni su cobertura por SKU. | Marca + Catálogo + Legal. | No mostrar miniaturas ni usar imágenes de terceros; nombre, SKU y tamaño permanecen completos. |
| **Icono `microphone` y concepto de voz.** El backend actual no tiene voz. | Producto + Marca. | No incorporar `microphone` a la reserva de iconos de la versión 1.3; `concepto-voz.html` permanece como propuesta futura sin backend. |

## 20. Historial de versiones

| Versión | Fecha | Cambio |
|---|---|---|
| 1.2 | Anterior a v2 | Guía vigente antes de integrar el frontend v2: barra superior, navegación de 72 o 240 px y panel de 360 px. |
| 1.3 | 19 dic 2026 | Incorpora las ocho ampliaciones aprobadas: carril de 80 px, marca reducida en escritorio, portada de 40 a 64 px, pregunta del operador, conclusión en 20/30 px, hilo de evidencia, panel `.lateral` de hasta 432 px y buscador de catálogo de 56 px. `microphone` queda fuera. |
| 1.4 | 20 dic 2026 | Documenta el selector `ES \| EN` en `.home-topbar`, `.carril` (`80px`) y `.app-topbar`, con tokens `--wm-*` y sin interferir con `.app-nav` ni `.cuenta`. La interfaz admite español e inglés. |
