# M5 · Políticas

Ejecutar **96 casos**. Por cada `T` de `texto`, `semantica` e `hibrida`, repetir la serie completa. Usar `P` de `politicas` con ID `POL-DEVO-001`, su sección con `numero=2` y `Q01` de `preguntas`.

| T | Radio | Consulta del dataset |
|---|---|---|
| `texto` | Texto completo | `P.nombre` |
| `semantica` | Semántica | `Q01.texto` |
| `hibrida` | Híbrida | Título de la sección 2 de P |

## Búsqueda y páginas

- **M5-T-buscar**. Ir a `/politicas`, elegir el radio y comparar la ayuda. Buscar en blanco debe enfocar Consulta y mostrar el aviso sin envío. Escribir la consulta de la tabla y buscar. Comprobar selección persistente, resumen, relevancia inicial, posiciones, fragmentos y sección del resultado. Verificar relación con plazos de devolución, sin fijar el primer puesto. Registrar origen híbrido cuando aparezca. Un aviso de vectores impide acreditar la modalidad afectada.
- **M5-T-pagina-N**. Un caso por tamaño `25`, `50` y `100`. Elegir Nombre, Descendente y el tamaño. Tras cada cambio esperar el envío automático y la recarga. Comprobar reinicio en página 1, límite, rango y total. Usar los enlaces numerados de v2 para cambiar y regresar, sin exigir flechas. Comparar página activa, IDs no repetidos y límites. Si solo hay una, no ofrecer otra.
- En cada tamaño abrir el nombre de una fila en la última página disponible. Comparar nombre, versión y número de secciones con el dataset. Usar **Volver a políticas**. Debe conservar `consulta`, `tipo`, `orden`, `direccion`, `tamano`, `pagina` y las filas. Repetir sin consulta en `/politicas?tipo=T`. Las 55 políticas ocupan 3, 2 y 1 páginas respectivamente, con 5, 5 y 55 filas finales. Incluir el retorno desde página 2 si existe.

## Orden

**M5-T-C-D** cruza cada código de [OrdenPolitica](../../src/main/java/cloud/bigfito/rag/model/catalogo/OrdenPolitica.java) con `asc` y `desc` para las tres búsquedas. Son 24 casos por tipo. En la búsqueda activa, elegir cada criterio y dirección, esperar página 1 y verificar orden efectivo y parámetros. Usar una misma consulta con varias filas para ambos sentidos. Si todas empatan, consignar el empate y verificar ID ascendente.

| C | Valor que comparar en pantalla |
|---|---|
| `id` | Identificador |
| `titulo` | Nombre |
| `categoria` | Categoría y subcategoría traducidas |
| `tipo` | Etiqueta de tipo de documento, distinta del radio de búsqueda |
| `version` | Versión numérica |
| `desde` | Inicio de vigencia |
| `hasta` | Fin de vigencia, vacíos al final en las dos direcciones |
| `verificacion` | Fecha de verificación |
| `secciones` | Número de secciones |
| `tamano` | Caracteres como número |
| `estado` | Etiqueta de vigencia |
| `relevancia` | Orden de recuperación |

Comparar fechas cronológicamente y textos en español. En relevancia, v2 permite cambiar Dirección en Políticas, pero el servicio conserva las posiciones de recuperación en los dos sentidos. Si no hay suficiente variedad en estado, repetir además sobre las 55 filas del catálogo.

**M5-T-sinConsulta-D**. Abrir `/politicas?tipo=T&orden=relevancia&direccion=D` para cada dirección. El selector omite Relevancia y aplica Identificador. Comprobar los extremos de la lista en el sentido pedido.

## Vigencia y evidencia

**M5-T-vigencia**. Limpiar y comprobar el catálogo sin consulta a 100 filas. Verificar que los campos de mercado, categoría y vigencia no ofrecen facetas adicionales en v2. Contar por ID y abrir cada excepción. Debe advertir que no sirve para responder. Repetir como búsqueda por su nombre literal usando T y comprobar que cada una queda excluida aunque aparezcan otras vigentes.

| ID | Estado editorial | Insignia |
|---|---|---|
| `POL-DEVO-011` | `superseded` | Obsoleta |
| `POL-PROM-006` | `expired` | Obsoleta |
| `POL-ENVI-006` | `under_review` | En revisión |

Las otras 52 tienen estado `active`. Contrastar también `desde` y `hasta` inclusivos con la fecha de Ciudad de México. Si la instalación está fuera del periodo de la semilla, anotar la diferencia entre estado editorial y vigencia efectiva.

**M5-T-ancla**. Repetir la consulta. Pulsar el enlace de Sección de un resultado y cotejar el fragmento `#seccion-N` con `secciones[].ancla` del documento enlazado. El título y número deben coincidir, la sección debe quedar a la vista con fondo destacado y borde interior izquierdo de `.detalle-bloque:target`. Capturar el resaltado. Elegir otra sección en el índice, verificar desplazamiento y que el realce cambia. Volver al listado comprobando parámetros. Cubrir además `POL-DEVO-001#seccion-2` desde su índice si el motor eligió otra sección.
