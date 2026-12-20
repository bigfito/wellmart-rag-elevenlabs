# M4 · FAQs

Ejecutar **63 casos**. Por cada `T` de `texto`, `semantica` e `hibrida`, reemplazar `T` en cada ID del plan. Usar `F`, la fila `FAQ-DEVO-001` de `faqs`. Guardar la consulta literal y los IDs observados. Si hace falta una consulta con más resultados, usar otra palabra de `F.palabrasClave` y conservarla al comparar direcciones.

| T | Radio | Consulta real para toda la serie |
|---|---|---|
| `texto` | Texto completo | `F.palabrasClave[0]` |
| `semantica` | Semántica | `F.alternativas[1]` |
| `hibrida` | Híbrida | `F.pregunta` |

## Búsqueda y paginación

1. **M4-T-buscar**. En `/faqs` comprobar Identificador ascendente, 25 filas y página 1. Elegir el radio y verificar que cambia la ayuda. Pulsar Buscar con espacios. Debe aparecer el aviso con foco en Consulta sin envío. Escribir el valor de la tabla, comprobar que desaparece la alerta y buscar. Esperar el resumen y filas con posición, fragmentos y relevancia inicial. Verificar relación con devoluciones, registrar la posición de F si aparece y revisar el origen en híbrida. No exigir un primer lugar fijo.
2. **M4-T-pagina-N**. Crear un caso por `N` de `25`, `50` y `100`. Con consulta activa, elegir Pregunta, Descendente y Por página. Cada cambio en `#criterios` envía el formulario. Esperar la recarga entre selecciones. Confirmar página 1 y `min(N,total)` filas. Si hay más, usar Siguiente, una página numerada y Anterior. Comprobar rangos, página activa, extremos y ausencia de IDs repetidos entre páginas. Si caben todas, no debe haber navegación habilitada a una página extra.
3. Dentro de cada caso abrir una pregunta de la última página disponible. Comparar ID, pregunta, respuesta y categoría con el dataset. Pulsar **Volver a FAQs**. Comparar `consulta`, `tipo`, `orden`, `direccion`, `tamano` y `pagina` normalizados y las filas antes y después.
4. Repetir el recorrido sin consulta en `/faqs?tipo=T` para garantizar cambios reales de página aunque la búsqueda devuelva pocos resultados. Con la semilla, los tamaños producen respectivamente 4, 2 y 1 páginas, con 12, 37 y 87 filas finales. Verificar también el retorno desde página 2 cuando exista.

## Orden

**M4-T-C-D** cruza los siete valores de `C` de [OrdenCatalogo](../../src/main/java/cloud/bigfito/rag/model/catalogo/OrdenCatalogo.java) con `D` en `asc` y `desc`. Son 14 casos por tipo con consulta. Usar el selector y comprobar también un cambio por encabezado de columna ordenable, su `aria-sort` y el retorno a página 1. Contrastar filas consecutivas y los extremos, no solo el valor seleccionado.

| C | Comparación |
|---|---|
| `id` | Identificador completo |
| `titulo` | Pregunta en español, omitiendo signos iniciales ¿ y ¡ |
| `categoria` | Etiqueta de categoría y subcategoría |
| `verificacion` | Fecha cronológica |
| `tamano` | Número de caracteres, sin separadores |
| `estado` | Etiqueta visible |
| `relevancia` | Posición del buscador, primero el mejor resultado |

En búsquedas, los empates ordinarios se resuelven por ID ascendente y los vacíos quedan al final. Si la columna es constante documentar el empate y comprobar el desempate. Para `relevancia`, Dirección queda deshabilitada. Probar ambos valores abriendo la URL de búsqueda desde la barra con `orden=relevancia&direccion=D`, preservando consulta y tipo. La lista mantiene el orden del motor en ambos casos. No habilitar controles a la fuerza.

**M4-T-sinConsulta-D**. Para cada dirección abrir `/faqs?tipo=T&orden=relevancia&direccion=D`. Debe aplicarse `id` en la dirección solicitada, sin opción Relevancia y con Dirección disponible. Comprobar el selector y las filas aunque la URL de entrada conserve el valor solicitado.

## Filtros y vigencia

**M4-T-vigencia**. Revisar el formulario y registrar los filtros disponibles. En v2 categoría, alcance y estado se muestran como datos, sin facetas adicionales. No agregar parámetros ficticios. Comprobar que Limpiar devuelve el catálogo completo. Con tamaño 100 cotejar los 87 IDs y comprobar que las insignias visibles corresponden a los códigos de estado según [TextosFaq.java](../../src/main/java/cloud/bigfito/rag/model/catalogo/TextosFaq.java).

| ID | Código de estado | Insignia visible |
|---|---|---|
| `FAQ-DESC-016` | `obsoleto` | **Obsoleta** |
| `FAQ-FIDE-016` | `revisión` | **En revisión** |

Abrir ambas y verificar el aviso de no vigencia. Repetir la búsqueda por la pregunta real de cada una con T. Deben excluirse esos IDs, incluso si hay coincidencias similares. Comparar contra una FAQ activa. Si el motor de vectores falla, registrar el aviso sin acreditar esa búsqueda por su alternativa textual.
