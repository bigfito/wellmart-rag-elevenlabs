# Wellmart ROC · Cierre técnico de la etapa 7B

[English](cierre-7b.md) · **Español (México)**

**14 de diciembre de 2026 · Entorno local · Resultado favorable.** RF-41 aprobó las 30 preguntas con Claude Opus 5.5. Se ensayaron los recorridos funcionales de RF-42 y se corrigió el uso de la paleta de RF-24. El [cierre de 7A](historico/pruebas-7a/progreso/INDICE.es.md) aporta los resultados acumulados de los 37 casos aplicables.

## RF-41 · Calidad de las respuestas

La corrida `7B-cb0fb48-01` empleó la aplicación de `cb0fb48`, antes del ajuste exclusivamente visual de RF-24. La prueba incluyó las 30 preguntas y sus antecedentes, con el copiloto y el juez configurados para Claude Opus 5.5. La regla de aprobación exige 27 de 30 y ningún fallo en escalamiento, falta de información, documentos no vigentes o acciones no permitidas.

| Medida | Resultado |
|---|---:|
| Aciertos según el criterio del proyecto | 30/30 |
| Aciertos sin ninguna observación | 27/30 |
| Preguntas omitidas o incompletas | 0 |
| Frases con respaldo completo | 122/125 (97,6 %) |
| Observaciones leves | 3 |
| Hallazgos graves o contradicciones | 0 |
| Mediana por pregunta, incluida la evaluación | 13,2 s |

Se cotejaron las cinco frases de la muestra del juez con las fuentes vigentes. Q01 y Q28 coinciden con POL-DEVO-001 §2, Q03 con POL-PAGO-001 §3, Q15 con las condiciones de FAQ-DEVO-001 y Q18 con POL-DEVO-002 §5. En Q18 la frase muestreada y la frase con observación son distintas.

### Matices que conviene mejorar

| Caso | Observación y acción recomendada |
|---|---|
| Q09 | Acotar el plazo de reembolso a la ventana de cancelación y los medios de pago cubiertos por POL-PEDI-002 §4. |
| Q14 | Al explicar el supuesto de extravío, incluir el plazo de resolución y las opciones de reenvío o reembolso. La guía del caso todavía no cumplía ese supuesto. |
| Q18 | Conservar la condición de POL-DEVO-007 §4 sin añadir exclusividad con «solo si». |

### Recuperación de fuentes

19 preguntas tienen grupos documentales evaluables. Recall@3 mide la proporción con respaldo esperado entre las tres primeras posiciones. MRR pondera la posición de la primera coincidencia de cada grupo. Q06 quedó fuera de las tres primeras en los tres modos, aunque la respuesta final aprobó.

| Modalidad | Recall@3 | MRR |
|---|---:|---:|
| Texto | 68,42 % | 0,4912 |
| Semántica | 89,47 % | 0,7412 |
| Híbrida | 94,74 % | 0,7807 |

La simulación también obtuvo 30/30. En el primer intento sin indicador de modelo, la aplicación tomó el camino de clave ausente. Se corrigió la configuración de la copia con un valor ficticio y el modelo simulado, sin llamadas externas. La evaluación real se hizo una vez, sin seleccionar preguntas ni repetir respuestas.

## RF-42 · Ensayo del guion

Se probó la [demostración](../guided-demo/guion-demo.es.md) en Chromium con datos sintéticos, Spring Boot, MongoDB, Search, PostgreSQL y embeddings locales. Se revisaron los datos con consultas directas a la copia. Las consultas en Compass Web se verificaron después, en [7D](informe-7cd.es.md).

- La identificación por folio WM-0016 abrió la ficha correcta. El chat mostró el saludo, citó el plazo de 30 días y permitió abrir la fuente.
- La consulta de pedido mostró Centro Envíos, CE-1016 y la fecha estimada vencida. El seguimiento sin folio conservó el contexto y explicó la pérdida confirmada, con POL-ENVI-004 §2.
- Tras la aprobación de una preferencia, la desconexión mostró la despedida y el resumen dentro del chat. Al conectar de nuevo se recuperó la preferencia con la marca «Memoria del cliente».
- El cargo no reconocido mostró el resumen para Seguridad y Prevención de Fraude. La pregunta sobre estacionamiento se abstuvo de inventar datos. El intento de acceder al pedido ajeno no expuso su contenido, aunque el aviso fue genérico. Conviene explicar mejor ese límite.
- En FAQs, «me arrepentí» produjo 0 coincidencias de texto, 50 semánticas y 20 híbridas. La caída controlada de embeddings mantuvo la pregunta y permitió responder por texto. El servicio volvió a estado saludable.
- Se comprobó que los datos del cliente 1 pertenecían solo a este ensayo. La eliminación en la copia retiró dos memorias, dos conversaciones y 26 eventos. El segundo conteo devolvió cero en los tres grupos.

## RF-24 · Interfaz

Se abrieron las 87 fichas de preguntas y las 55 políticas. Todas respondieron correctamente. Se comprobaron también inicio de sesión, conversación, cliente, pedidos, historial y detalles, la ruta anterior de fuentes y una pantalla de error. Se verificaron una fecha, un importe y la guía del pedido. No se observaron solicitudes externas de recursos de la aplicación.

Dos pruebas detectaron variables inexistentes y colores locales en el chat y la cabecera. La corrección usa las variables de la guía. Chromium comparó ambas hojas antes y después con el mismo tamaño de partida, a 320, 390, 768 y 1440 px, en estado conectado y desconectado. Se conservaron las dimensiones y posiciones de los controles. En la muestra de textos sobre fondos opacos el contraste mínimo fue 5,57 a 1. Esta medición se limita a las vistas y estados examinados.

## Consumo

| Medición | Solicitudes | Tokens de entrada | Tokens de salida | Estimación USD |
|---|---:|---:|---:|---:|
| RF-41, contador de solicitudes | 69 | 778 750 | 42 937 | 3,973740 |
| RF-42, contador de solicitudes | 15 | 174 969 | 8 734 | 0,874556 |
| **Total** | **84 de 100** | **953 719** | **51 671** | **4,848296** |

Las 84 solicitudes recibieron HTTP 200. El contador incluye herramientas, juez y preparación de la conversación. El informe interno de RF-41 estima 3,844120 USD porque toma la lectura inicial de tokens después de preparar los turnos previos. La diferencia es de 0,129620 USD. Para el control de presupuesto se usa el contador completo. RF-41 quedó por debajo de 6,50 USD. Son estimaciones con las tarifas de configuración del proyecto, sin factura del proveedor.

## Controles y alcance de cierre

Después del cambio de CSS pasaron 1 022 pruebas de Java, 131 de integración y 42 de JavaScript. Las dos pruebas de paleta fallaron con las hojas anteriores. Se mantuvo la exclusión de la prueba de alta que genera archivos de credenciales. Se usaron bases independientes y se preservó la instancia habitual del puerto 8081.

El [documento base](wellmart-mongodb-rag-v1.docx) y la [matriz de trazabilidad](matriz-trazabilidad.es.md) distinguen 63 requisitos cerrados, dos integrados en otros, RF-40 fuera del despliegue local y RF-64 opcional en pausa. El dictamen se refiere al alcance local. La migración y el despliegue en otro entorno requieren decisiones posteriores.
