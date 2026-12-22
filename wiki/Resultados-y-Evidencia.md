**Español (México)** · [English (US)](Results-and-Evidence.md)

# Resultados y evidencia

**¿Qué midieron las pruebas?** Los controles actuales cubren el software, la interfaz bilingüe, la voz bilingüe y la bitácora de auditoría operativa sin PII. La evaluación anterior de `RF-41` midió la calidad de las respuestas con un banco fijo de preguntas sintéticas. Ninguna prueba mide tiempos de resolución ni ventas en una tienda real.

## Controles actuales · `feat/auditoria-operativa-sin-pii` · `4b43ed1`

| Área | Evidencia |
|---|---|
| Java | 129 clases, **1,828 pruebas**, 0 fallos, errores u omisiones. **323** cubren la auditoría operativa sin PII |
| Node/JS | 21 archivos, **459 pruebas**, incluidas 138 de frontend en 6 archivos |
| Python | 13 pruebas de corpus + 108 de migración = **121 pruebas** |
| PowerShell | **133/133** comprobaciones de contratos con dobles de prueba |
| PostgreSQL | **56/56** reglas de integridad cumplidas, 0 violaciones |
| Navegador real · M1–M9 | **257** casos en `--sin-llm` o **278** en `--completo` |

La [suite de navegador](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.md) cubre acceso, identificación, pedidos, preguntas frecuentes, políticas, historial, conversación, idioma y voz. Ambos planes comparten casos. Las pruebas en vivo usaron Claude Opus 5.5 para la conversación (M7) y los turnos bilingües (M8). M8 aprobó **21/21** sin modelo y **26/26** en modo completo. M9 cubre la sesión de ElevenAgents, el flujo Escuchar / Revisar / Leer la respuesta y los contratos de `/api/elevenlabs`. El M9 sin conexión usa simuladores locales y **0 créditos**. El humo en vivo es opcional, requiere autorización aparte y queda fuera del camino predeterminado `--sin-llm`. El texto de la suite está en `e2e-agent/suites/M9-voz-elevenlabs.md`.

**Entorno de pruebas.** Java 25, Spring Boot 4.2.1, Spring AI 2.1.1, Claude Opus 5.5 (`claude-opus-5-5`) y PostgreSQL 18.7. MongoDB Atlas M10 ejecuta MongoDB 8.0 con `voyage-4` mediante `autoEmbed` en `cluster-gcp-mx.dehxap.mongodb.net`. El laboratorio local usa Community 9.0.8, `mongot` 1.79.1 y `voyage-4-nano`. La voz usa ElevenLabs con el modelo `eleven_flash_v2_5`.

## Línea base histórica · `v1.3.0`

| Medición | Resultado con los datos congelados |
|---|---|
| Calidad de respuestas · `RF-41` | **30/30 aprobadas**, **29/30 estrictas**. En Q29 el copiloto rechazó la acción prohibida pero añadió un comentario menor. |
| Casos críticos · Q22–Q30 | **9/9 aprobados**, con **0 citas no vigentes** en toda la evaluación |
| Revisiones independientes y conversación separada | **5/5** revisiones y **5/5** controles conversacionales (23a–23e) |
| Recuperación híbrida sin modelo | Fuentes requeridas entre los tres primeros resultados en **19/19** preguntas en local y **18/19** en Atlas |
| Regresión e integración continua | 1,747 pruebas locales más 133 controles PowerShell por separado. CI aprobó 6/6 trabajos en `b5b01e7`. |
| Consumo del modelo | **6.057800 USD** por la ejecución, un rejuicio y la conversación. Se excluye el alojamiento de la base de datos. |

**¿Por qué aprobó Q06 pese al fallo de búsqueda?** En Atlas, las búsquedas textual y semántica colocaron en tercer lugar fuentes válidas distintas. Al combinar las listas, ambas quedaron fuera de los tres primeros lugares. La respuesta final sí superó sus propios controles.

**¿Por qué se volvió a evaluar Q02?** El evaluador emitió siete veredictos para seis frases. Un único rejuicio de las respuestas guardadas confirmó el respaldo de las seis frases. El copiloto no generó respuestas nuevas.

Consulta los métodos y límites en el [caso de estudio](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/case-study.md) y la [matriz de 68 requerimientos](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/matriz-trazabilidad.md). Un despliegue real aún requeriría opiniones de operadores, evaluación independiente y seguimiento de latencia y costos.

[Siguiente · Pruébalo tú mismo →](Pruebalo-Tu-Mismo.md)
