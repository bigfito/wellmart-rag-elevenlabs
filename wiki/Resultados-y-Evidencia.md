[English](Results-and-Evidence.md) · **Español (México)**

# Resultados y evidencia

Probamos Wellmart ROC como si fuera una auditoría — midiendo por separado **encontrar la fuente correcta**, **dar la respuesta correcta**, **mantener la seguridad** y **registrar el costo real de IA**, sin esconder todo detrás de una sola cifra.

> **Nota importante de alcance:** Todos los resultados siguientes se midieron con **datos sintéticos** de una tienda ficticia. Demuestran rigor de ingeniería en un entorno controlado; **no** son cifras de tráfico real ni de impacto comercial en producción.

## Resumen de resultados

| Qué comprobamos | Resultado verificado | Qué significa en palabras simples |
|---|---|---|
| **Examen de 30 preguntas (`RF-41`)** | **30/30 aprobadas** (`29/30` estrictas) | Los 30 escenarios sintéticos aprobaron; hubo una observación leve de redacción en `Q29`, manteniendo el rechazo a la acción prohibida. |
| **Preguntas críticas de seguridad (`Q22–Q30`)** | **9/9 aprobadas** | Pasaron todas las pruebas de escalamiento, información faltante, reglas vencidas e inyección de prompt. |
| **Citas a políticas no vigentes** | **0** | El asistente nunca citó una regla reemplazada o vencida. |
| **Recorrido conversacional (`23a–23e`)** | **5/5 controles aprobados** | Prueba aparte que confirmó saludos, aislamiento de historial, recuperación de memoria aprobada, rechazo de resumen y limpieza de cliente. |
| **Encontrar el documento correcto (19 preg.)** | **19/19** local · **18/19** Atlas (híbrida, top 3) | Sin llamar al modelo de IA, la búsqueda híbrida colocó todas las fuentes esperadas en los 3 primeros resultados 19 veces en local y 18 en Atlas. |
| **Pruebas automáticas de software** | **1 747** pruebas locales + **133** controles PowerShell | Amplia cobertura automatizada sobre la instantánea congelada de cierre. |
| **Integración continua (CI)** | **6/6 en verde en `main`** | GitHub Actions revisa Java, Node, Python, enlaces documentales y contratos Windows en cada actualización. |
| **Costo total final de IA (Claude Opus 5.5)** | **6,06 USD** (`6,057800 USD` exacto) | Cubre los tokens de la corrida inicial de 30 casos, el único rejuicio y el recorrido de 5 pasos *(excluye hospedaje de la base en la nube)*. |

## Dos historias honestas detrás de las cifras

### 1. Por qué la búsqueda en Atlas sacó 18/19 — y por qué sirvió revisarlo
En una pregunta (`Q06`), la búsqueda por palabras en Atlas colocó una alternativa válida en posición 3, mientras que la búsqueda por significado colocó *otra* alternativa válida también en posición 3. Al combinar ambas listas con el mismo peso, las dos quedaron apenas fuera del top 3. Investigar ese único caso enseñó cómo se comporta la mezcla híbrida en el límite. Aun así, en el examen final de 30 preguntas el asistente **aprobó `Q06`**, confirmando que búsqueda y respuesta final deben medirse por separado.

### 2. Por qué una pregunta (`Q02`) se recalificó una vez — sin regenerar respuestas
Durante la corrida inicial de 30 preguntas, nuestro verificador automático ya había validado `Q02` (`6/6` oraciones respaldadas). Sin embargo, el juez automático dividió un párrafo de dos oraciones en **7 calificaciones para 6 oraciones**. En vez de repetir en silencio al asistente hasta obtener una nota más cómoda, nos detuvimos, preservamos las respuestas originales y se autorizó **un solo rejuicio** sobre esas mismas respuestas guardadas (**cero** regeneraciones). Confirmó `6/6` oraciones respaldadas y `30/30` aprobadas.

## ¿Qué faltaría para una tienda real?
Antes de llevar este enfoque a clientes reales, una empresa añadiría:
- Mediciones con tráfico real de operadores y tiempos reales de atención.
- Revisión humana o una segunda familia independiente de modelos de IA como evaluador.
- Políticas de borrado en respaldos y bitácoras de producción más allá de MongoDB.
- Monitoreo continuo de costos, disponibilidad y latencia de la base en la nube.

¿Quieres ver el respaldo completo? Consulta el [Caso de estudio](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/docs/case-study.es.md) o la [Matriz de trazabilidad (68 requerimientos)](https://github.com/bigfito/rag-mongodb-atlas-11labs/blob/main/docs/matriz-trazabilidad.es.md).

Siguiente: [Pruébalo tú mismo →](Pruebalo-Tu-Mismo.md)
