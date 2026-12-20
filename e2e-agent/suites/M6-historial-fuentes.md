# M6 · Historial y fuentes

**M6-fuentes**. Con sesión, abrir `/fuentes` en el navegador. Verificar en red redirección a `/faqs` y en pantalla el catálogo de FAQs con su enlace activo.

**M6-sinCliente**. Sin selección, abrir `/historial`. Volver a `/home` y pulsar Historial en `.lateral`. Ambos deben pedir identificación, sin mostrar conversaciones de otra sesión.

## Matriz de historial

Identificar al cliente 1 como en [M2](M2-clientes-identificacion.md). Disponer de conversaciones de prueba con títulos conocidos, fechas distintas y al menos una con citas. Usar como consulta un fragmento distintivo de un título realmente visible, por ejemplo el folio de `Q14` solo si aparece en ese título. Anotar la referencia al hilo sin copiar contenido personal. Si falta historial, documentar el estado vacío y marcar los casos dependientes BLOQUEADA. No generar turnos para preparar datos en `--sin-llm`.

Ejecutar 36 casos **M6-V-T-N-fecha-D** cruzando todos los valores.

| Eje | Valores | Control |
|---|---|---|
| V | `pagina`, `panel` | `/historial` y pestaña Historial de `/home` en `#panel-historial` |
| T | `texto`, `semantica`, `hibrida` | Tipo de búsqueda |
| N | `50`, `75`, `100` | Por página |
| D | `desc`, `asc` | Enlaces Fecha descendente y Fecha ascendente |

1. Empezar sin consulta. En la lista elegir Fecha en el sentido indicado. Comprobar `orden=fecha-desc` o `orden=fecha-asc`, enlace activo y tiempos de creación en orden. No debe viajar `direccion`. El orden predeterminado es descendente.
2. Con JavaScript activo, tanto en `/historial` como en `#panel-historial` de `/home`, cambiar `#tamano-historial` recarga automáticamente la página 1 mediante `fetch` a `/historial/panel` con `pagina=1`. Esperar `aria-busy="false"` en el contenedor del historial antes de escribir. Con la consulta vacía, comprobar el máximo de filas y, si hay más, avanzar y retroceder verificando que no hay solapamiento y se mantienen los parámetros.
3. Elegir el tipo, escribir el fragmento del título y pulsar Buscar. En ambas superficies, buscar, ordenar y paginar actualizan el fragmento mediante `fetch` sin cambiar la barra de direcciones. Tras cada acción esperar `aria-busy="false"`. Para la búsqueda, verificar en la petición de red `/historial/panel?...` los valores de `consulta`, `tipo`, `tamano` y `orden`, la ausencia de `direccion` y, en pantalla, el título «Resultados de la búsqueda». En `/home` comprobar además que se conserva el chat. Verificar `/historial?...` en la barra de direcciones solo al navegar directamente por URL o sin JavaScript.
4. Revisar correspondencia de títulos y cliente. Durante la búsqueda se ocultan los enlaces de orden y se usa la clasificación del buscador. No exigir orden cronológico a las coincidencias. Probar paginación cuando exista. Si aparece aviso de vectores, registrar el bloqueo y probar el enlace de texto por separado.
5. Pulsar Limpiar. Deben reaparecer la lista y el sentido de fecha anterior, conservando el tamaño. Contrastar página y panel para la misma combinación.

## Lectura y Hilo de Evidencia

**M6-lectura**. Desde cada superficie pulsar el mismo título y verificar `/historial/{id}`, marca Solo lectura, orden de turnos, horas y rastros. No hay compositor, conexión, decisiones de memoria ni acciones para modificar el hilo. Se puede leer una propuesta histórica. Aplicar el protocolo de evidencia de abajo y pulsar Volver al historial. Comprobar el cliente seleccionado.

### Hilo de Evidencia

Aplicar aquí y en [M7](M7-conversacion-ia.md) sobre cada respuesta con citas. En escritorio pulsar una por una **todas** las citas `.cite-inline[data-cite]` de cada turno. Contar las abiertas y las existentes. Según [evidencia.js](../../src/main/resources/static/js/evidencia.js), la cita activa lleva `aria-current=true`, la afirmación se destaca y `#panel-evidencia` muestra identificador, vigencia, título o sección, verificación y pasaje. Cotejar el texto marcado con la afirmación y la fuente. Abrir Ver ficha completa, revisar la referencia y volver.

Comprobar que la selección previa se limpia y que la línea une los extremos visibles. Al desplazar uno fuera de vista puede ocultarse. En móvil la cita se expande en línea y otro toque la cierra. Verificar que una referencia de un turno nunca se sustituye por la de otro. Si falta una cita requerida en una respuesta generada, registrar FALLA. Si el historial preparado carece de un hilo con citas, la comprobación de lectura queda BLOQUEADA.
