# Estabilización local de Wellmart ROC v1.0.2

[English](README.md) · **Español (México)**

**14 de diciembre de 2026.** Referencia técnica de la instalación local antes de las migraciones propuestas. Se probó el código de [`d4242f7`](https://github.com/bigfito/wellmart-roc/commit/d4242f70fb7ba0319953e2a4df62919180404fdd). La entrega añade las evidencias, la referencia en el documento base y exclusiones locales de Git. Los artefactos de aplicación, el corpus, las pruebas, los scripts y la configuración versionada de los servicios permanecen iguales a los probados.

La referencia se preparó para comparar un motor a la vez y repetir las mismas preguntas y el ensayo de reversión. La ola 8 mantiene PostgreSQL en el entorno local. [RF-68](../../matriz-trazabilidad.es.md#rf-68-migración-opcional-a-cloud-sql) pasó a ser opcional tras la estabilización. Esta etapa no creó servicios en la nube.

## Qué se ejecutó

| Control | Resultado | Cómo se comprobó |
|---|---|---|
| Corpus local | 60 PDF sin errores | `python -B knowledge-base/verificar_corpus.py` con PDFBox y comparación independiente con los TXT |
| Repetición de la carga | 87/87 FAQ y 227/227 secciones idénticas | Segunda carga en la copia desechable tras las mediciones, con la aplicación detenida |
| Integridad RF-47 | Datos, validadores, permisos e índices sin cambios | [Controles de datos](datos.es.md) antes y después de ejecutar el verificador |
| Java, RF-45 | 1037/1037 en 86 clases | Informes Surefire del perfil de integración |
| Integración local, RF-45 | 131/131 en 17 clases | Failsafe contra ambas bases y el servicio de vectores aislados |
| JavaScript | 42/42 | Dos archivos de pruebas con Node.js |
| Navegador | 84/84 con y sin JavaScript a 320 y 1440 px | [Recorridos completos en Chromium](interfaz.es.md) |
| RF-41 | 30/30 en simulación | Recuperación real en los tres modos y respuestas simuladas |
| Rendimiento | 270 mediciones y 15 planes SQL | [Tiempos por operación](#rendimiento-local) y planes de PostgreSQL |

Al igual que en [7A](../pruebas-7a/PLAN.es.md), se excluyó un método de alta que escribe contraseñas temporales en disco. El total de integración corresponde a los casos seleccionados. Los cuatro operadores de demostración se prepararon como datos sintéticos con BCrypt de costo 12. Las pruebas del navegador usaron el formulario real de acceso.

## Entorno y aislamiento

- Windows 11, Java 25.0.5.1, wrapper Maven 3.10.3 en modo sin conexión, Node 24.23.0 y Docker Desktop con motor 29.10.1 y Compose 5.8.1. El equipo tenía un Intel Core i9-13950HX. El motor de Docker informó 32 CPU lógicas y 31,19 GiB de memoria.
- Copia del árbol versionado, proyecto Compose exclusivo `roc102lab` y volúmenes nuevos para MongoDB, MongoDB Search y PostgreSQL. Se montaron en modo de solo lectura los archivos de configuración, los scripts necesarios y una copia del modelo local. El entorno de trabajo del operador quedó separado.
- MongoDB Community Server 9.0.8, mongot 1.79.1, PostgreSQL 18.7 y servicio de fechas. Se usó llama.cpp b13151 con el modelo local `voyage-4-nano` Q8_0. Huella SHA-256 del modelo `c6ed6cc898d50ae1a4492809affadc6c0d023f8ac05c07a37abe20c563152560`.
- Tráfico de la aplicación en bucle local. Puertos 18081 para Spring Boot, 18082 para vectores, 37017 para MongoDB, 19946 para métricas de mongot y 15432 para PostgreSQL. Se usaron credenciales efímeras de laboratorio. El verificador lee un archivo con marcadores de presencia y los procesos reciben las credenciales de las bases por variables de entorno.
- Se reservó `wellmart_prueba` para los scripts 03, 06 y 09. La prueba RF-47 se ejecutó antes de la integración, sin otra prueba que escribiera al mismo tiempo. Para el proveedor de lenguaje se comprobó la presencia de la variable mediante un marcador sin valor de autenticación. No se verificaron una clave real, la disponibilidad del proveedor ni el costo de llamadas en vivo.

## Repetición en una copia desechable

Sigue la [guía de operación](../../operacion-y-decisiones.es.md) y la [preparación del proyecto](../../guia-tecnica.es.md#-puesta-en-marcha) en una instancia exclusiva. Confirma el destino de Compose y los montajes antes de usar los scripts. Un worktree por sí solo no aísla los datos ni los puertos. Toma las huellas antes de RF-47 y de nuevo inmediatamente después. Detente ante cualquier fallo. Los comandos de evaluación reutilizan la compilación ya probada.

```powershell
python -B knowledge-base/verificar_corpus.py
node --test src/test/js/actividad-agente.test.js src/test/js/chat.test.js
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\verificar-entorno.ps1
.\mvnw.cmd -o -B -Pintegracion verify '-Dit.test=*IT,!AccesoIntegracionIT#altaSeedDosVecesLoginRealYEquivalenciaDeTiemposSinTocarOperadoresDeDemostracion'
.\mvnw.cmd -o -B -Pevaluacion -DskipTests '-Devaluacion.modo=recuperacion' verify
.\mvnw.cmd -o -B -Pevaluacion -DskipTests '-Devaluacion.modo=simulado' verify
```

El modo sin conexión de Maven necesita dependencias ya disponibles en la caché. Después de las suites, usa el JAR generado para los recorridos y mediciones. Ejecuta los casos de interfaz antes de medir y deja el proceso sin otro tráfico de prueba.

## Calidad y recuperación

Las 30 preguntas se procesaron sin omisiones. De ellas, 19 tienen referencias documentales puntuables. Recall@3 exige recuperar al menos una fuente de cada grupo esperado entre las tres primeras. MRR pondera mejor las primeras posiciones. Los tres resultados coinciden a cuatro decimales con el [cierre de RF-41](../../cierre-rf41.es.md#búsqueda-de-fuentes).

| Modalidad | Recall@3 | MRR | Preguntas fuera de los tres primeros puestos |
|---|---:|---:|---|
| Texto | 14/19 (73,68 %) | 0,5132 | Q08, Q15, Q18, Q23, Q29 |
| Semántica | 17/19 (89,47 %) | 0,7412 | Q05, Q06 |
| Híbrida | 19/19 (100,00 %) | 0,8026 | Ninguna |

La [evaluación anterior con Claude](../../cierre-rf41.es.md) se conserva como antecedente, con 30 de 30 resultados consolidados y 28 estrictos. Esta corrida no vuelve a certificar las respuestas del modelo real. No se usaron solicitudes de pago.

El [verificador de MongoDB](../../../knowledge-base/carga/verificar_mongodb.py) usa otro juego de diez búsquedas. Obtuvo 8/10 por texto, 10/10 en semántica y 9/10 en híbrida. Pasaron todos sus controles obligatorios, incluida la repetibilidad. Estos aciertos se calculan sobre preguntas y criterios distintos de los 19 casos de RF-41. Ejecuta la prueba de repetibilidad únicamente en una base aislada y desechable porque la prueba vuelve a cargar el corpus.

## Rendimiento local

Se midieron 270 operaciones HTTP en una sesión autenticada, tras tres rondas de calentamiento descartadas. Se alternó la primera modalidad de búsqueda de cada ronda. Se procesó una sola solicitud a la vez. La medición incluye la descarga del HTML y excluye el análisis posterior y la representación en pantalla. La identificación incluye la redirección a la conversación.

| Operación | Muestras | P50 (ms) | P95 (ms) | Máximo (ms) |
|---|---:|---:|---:|---:|
| Identificación de cliente | 30 | 8,80 | 10,99 | 11,28 |
| Lista de pedidos | 30 | 6,87 | 8,11 | 8,75 |
| Detalle del pedido | 30 | 10,78 | 12,37 | 12,99 |
| FAQ · texto | 30 | 13,99 | 16,61 | 21,01 |
| FAQ · semántica | 30 | 35,64 | 40,50 | 46,95 |
| FAQ · híbrida | 30 | 40,03 | 48,05 | 50,22 |
| Políticas · texto | 30 | 17,69 | 22,25 | 43,85 |
| Políticas · semántica | 30 | 46,05 | 60,07 | 61,07 |
| Políticas · híbrida | 30 | 62,08 | 71,87 | 77,61 |

La consulta de referencia fue «devoluciones». Cada ronda también identifica al cliente sintético 1, consulta sus pedidos y abre el detalle de WM-0010. Se verificaron el contenido de la ficha, la modalidad y los resultados. Los [tiempos individuales](tiempos.csv) permiten recalcular los percentiles. P50 y P95 usan el rango entero superior. Los [15 planes SQL](planes.json) conservan operaciones y nombres técnicos sin predicados ni valores de clientes. Se recogieron con EXPLAIN sin costos, sin ejecutar las consultas, en una transacción de lectura con el rol del copiloto a partir de [04-consultas-copiloto.sql](../../../data-models/postgresql-model/04-consultas-copiloto.sql).

Los tiempos varían con la caché, el equipo y la carga. Para comparar un piloto, mide de nuevo la referencia en la misma ventana, mantén el orden y el tamaño de la muestra y publica las diferencias por operación. Comprueba también la calidad y los permisos. El percentil 95 con 30 muestras corresponde al valor 29 en orden ascendente y no constituye un límite contractual.

## Límites y cierre

Se ejercitaron la autenticación, las consultas, la navegación y la retirada del cliente. No se hizo una conversación en vivo con Claude. Las pruebas del controlador y la simulación cubren el turno sin verificar al proveedor externo. La muestra HTTP utiliza una carga secuencial caliente y un término de búsqueda, insuficientes para extrapolar capacidad bajo concurrencia.

Al terminar, se eliminó el entorno desechable. El laboratorio habitual permanece apagado. La preparación no autoriza gastos ni activa el piloto de [Atlas](../../rf-64-mongodb-atlas.es.md).
