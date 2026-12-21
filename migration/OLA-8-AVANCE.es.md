# RF-64 · Avance de la ola 8

[English](OLA-8-AVANCE.md) · **Español (México)**

**14 de diciembre de 2026.** El trabajo de 8A y 8B comenzó en `codex/roc8-atlas` a partir de `4b03e76`. La [referencia local v1.0.2](../docs/historico/estabilizacion-v1.0.2/README.es.md) sigue vigente. La [ficha de RF-64](../docs/rf-64-mongodb-atlas.es.md) define los criterios de cierre.

**Ola 8 cerrada.** El [corte y la verificación de 8H](8H-VERIFICACION.es.md#resultado-del-corte) conciliaron 366 documentos en Atlas. RF-41 pasó de 28/30 en [8E](8E-EVALUACION.es.md) a 30/30 en 8H. Los apartados siguientes documentan el estado de cada etapa en su fecha.

## 8A · Destino y límites

| Control | Resultado |
|---|---|
| Destino autorizado | M10 dedicado a Wellmart ROC en GCP, región `CENTRAL_US`. MongoDB 8.0.40. |
| Inspección inicial | Se verificaron el M10 y el host de conexión. Antes de la primera carga, `wellmart` y `wellmart_prueba` tenían cero colecciones visibles. |
| Acceso | Se verificó una entrada en la lista de acceso, se definieron dos roles personalizados y se comprobaron los permisos efectivos en 8D. |
| Datos | Solo el campo `content` de `faq` y `policy`, a partir de los 60 PDF sintéticos. Para historial y memoria se evaluó la opción B con vectores locales. Los mensajes de chat y las credenciales quedan excluidos de la vectorización. |
| Modelo | `voyage-4` mediante `autoEmbed`. La preparación local en este modo genera documentos sin vectores manuales. |
| Alcance | Se conservó el nivel del clúster. No se invocó a Claude. |

**Almacenamiento.** El responsable confirmó que mantuvo activo *Storage Scaling*, [requerido por MongoDB para Automated Embedding](https://www.mongodb.com/docs/vector-search/crud-embeddings/automated-embedding/) en un M10.

**Cómputo.** El responsable desactivó *Cluster Tier Scaling* antes de la carga. El conector confirmó el nivel M10 y la región de destino.

El tamaño del corpus en bytes no indica la cantidad de tokens. Las llamadas a Claude requieren un presupuesto independiente.

## 8B · Implementación local

| Frente | Entrega | Evidencia |
|---|---|---|
| MongoDB | [Validadores e índices](../data-models/mongodb-model/01-colecciones-e-indices.js) y [consultas](../data-models/mongodb-model/02-consultas-busqueda.js) para los modos local y Atlas. El modo Atlas usa `content` y `query.text`. | [Pruebas del catálogo simulado](../data-models/mongodb-model/tests/conocimiento.test.cjs) |
| Java | [Perfil atlas](../src/main/resources/application-atlas.yml) con [validación del destino](../src/main/java/cloud/bigfito/rag/config/ValidacionAtlas.java). El chat y los dos catálogos conservan la modalidad por texto. Las consultas semánticas e híbridas de conocimiento prescinden del vectorizador local en Atlas. | [Consultas](../src/test/java/cloud/bigfito/rag/repository/busqueda/BusquedaAtlasTests.java) y [conexiones](../src/test/java/cloud/bigfito/rag/config/ValidacionAtlasTests.java) |
| Carga | [Preparación del corpus](../knowledge-base/README.es.md#preparar-el-corpus-para-atlas-sin-subir-datos) y verificación. En Atlas, la carga inicial exige que las dos colecciones de conocimiento estén vacías. La repetición se reserva para `wellmart_prueba`. | [Pruebas Python](../knowledge-base/carga/tests/test_carga.py) y [carga simulada](../knowledge-base/carga/tests/carga.test.js) |

### Comprobaciones locales

- PDFBox extrajo 87 FAQ y 227 secciones, con identificadores únicos por colección. Los 314 campos `content` suman 208 481 bytes UTF-8. El modo `atlas_autoembed` produjo cero vectores manuales y cero peticiones de vectorización.
- Pasaron 42 pruebas de interfaz con Node.js, 16 de scripts MongoDB y carga con Node.js y 11 de Python. En una copia temporal se alteraron por separado el nombre del modelo, el envío de `queryVector` y la protección de la carga inicial. Cada alteración provocó fallos. Al restaurar el código pasaron las 16 pruebas.
- La regresión Java final pasó 1063/1063 casos en 88 clases de Surefire, incluidos los 17 controles de configuración de Atlas.
- En Docker se aisló una copia con volúmenes y puertos propios, operadores sintéticos y un modelo local de solo lectura. Pasaron RF-47 y el verificador del corpus, incluidas 18 consultas con filtros. La segunda carga reprodujo exactamente 87/87 FAQ y 227/227 secciones.
- Failsafe pasó 131/131 casos de integración local en 17 clases con la selección de v1.0.2. Esta ejecución usó la primera entrega integrada de 8B, con 1046 casos en Surefire. Las comprobaciones adicionales de URI de Atlas se probaron después en la regresión Java final y en Python.
- RF-41 local completó las 30 preguntas en simulación con 30 aciertos y cero omisiones. No hubo peticiones a Claude. Sobre las 19 preguntas con fuentes puntuables, se reprodujeron los resultados de v1.0.2.

| Modalidad local | Recall@3 | MRR |
|---|---:|---:|
| Texto | 14/19 | 0,5132 |
| Semántica | 17/19 | 0,7412 |
| Híbrida | 19/19 | 0,8026 |

Comandos de comprobación local desde la raíz, sin ejecutar cargas remotas:

```powershell
.\mvnw.cmd -o -B verify
node --test src/test/js/actividad-agente.test.js src/test/js/chat.test.js
node --test data-models/mongodb-model/tests/conocimiento.test.cjs knowledge-base/carga/tests/carga.test.js
python -B -m unittest discover -s knowledge-base/carga/tests
```

Para las comprobaciones con servicios se usa el [protocolo aislado](../docs/historico/estabilizacion-v1.0.2/README.es.md#repetición-en-una-copia-desechable). Los totales de Java de distintas ejecuciones se traslapan.

## 8C Carga y verificación en Atlas

El cargador leyó los 60 PDF sintéticos, preparó los documentos sin vectores manuales y confirmó la transacción en la base de datos definitiva `wellmart`. Insertó 314 documentos sin reemplazar ni eliminar ninguno. La verificación en esta base se ejecutó con `--skip-repeat`.

| Colección | Cargados | Vigentes | Resultado |
|---|---:|---:|---|
| `faq` | 87 | 85 | Cinco PDF, texto y vectores de `content` |
| `policy` | 227 | 215 | 55 políticas, texto y vectores de `content` |
| `usuario`, `session`, `session_event`, `customer_memory` | 0 | No aplica | Se creó la estructura. Los datos operativos permanecen en el origen. |

Se comprobaron los seis validadores, 14 índices ordinarios explícitos y siete índices de búsqueda en estado `READY` y consultables. Los índices vectoriales de conocimiento declaran `autoEmbed` con `voyage-4`. Historial y memoria conservan la definición local de vectores manuales para esta etapa.

Se compararon los 314 documentos completos con una segunda extracción de PDFBox y se confirmaron los 161 vínculos en ambos sentidos. Para reproducir las huellas SHA-256, ordena los documentos por `_id` y serializa cada lista con Python mediante `json.dumps(lista, ensure_ascii=False, separators=(',', ':'), sort_keys=True)` en UTF-8.

| Colección | SHA-256 del contenido y los metadatos |
|---|---|
| `faq` | `623abe41eabe985d05e6c360104cc31205be5a17d235fd95c0f04eafbe2bb74b` |
| `policy` | `71a5e4937f64f666268e5433e344976d3e3d877626d6efceb85b7ce052b301da` |

### Recuperación y relevancia

Se usaron las diez preguntas de [verificar_mongodb.py](../knowledge-base/carga/verificar_mongodb.py). Cada medición incluye el tiempo de consulta de las dos colecciones desde el equipo de pruebas. Los 19 casos documentales de RF-41 pertenecen a una evaluación diferente.

| Modalidad | Local v1.0.2 | M10 | Media en M10 | Máximo en M10 |
|---|---:|---:|---:|---:|
| Texto | 8/10 | 8/10 | 349,5 ms | 740 ms |
| Semántica | 10/10 | 9/10 | 536,9 ms | 1203 ms |
| Híbrida | 9/10 | 9/10 | 619 ms | 1532 ms |

Pasaron las búsquedas exactas, las 18 consultas con filtros y las 42 sondas de documentos no vigentes. No se recuperaron fuentes no vigentes. Las modalidades semántica e híbrida alcanzaron el mínimo de 9/10. En la pregunta 4 del verificador, sobre un paquete marcado como entregado que el cliente no recibió, la política esperada quedó fuera de los tres primeros resultados. Una consulta ampliada situó `POL-ENVI-004#3` en las posiciones 5 y 9, respectivamente. Revisa el caso en la evaluación integral.

Se midió el mejor puntaje semántico de cada consulta de RF-08 en dos recorridos, con las diez preguntas del negocio y las diez ajenas de [Fase1IntegracionIT](../src/test/java/cloud/bigfito/rag/Fase1IntegracionIT.java). En la modalidad híbrida se usó la contribución semántica de cada resultado. El puntaje mínimo de las preguntas del negocio fue 0,66803 y el puntaje máximo de las preguntas ajenas fue 0,66544. El [perfil Atlas](../src/main/resources/application-atlas.yml) usa 0,667 en ambas modalidades y conserva el umbral de texto. En la muestra de cada modalidad pasaron 10/10 preguntas del negocio y se bloquearon 10/10 preguntas ajenas. El margen es pequeño y debe comprobarse con consultas nuevas. La suite Java posterior al ajuste pasó 1063/1063 pruebas.

### Repetición y actualización automática

En `wellmart_prueba` se reprodujeron 87/87 FAQ y 227/227 secciones idénticas al repetir la carga. Se sustituyó temporalmente el contenido de la copia de `FAQ-DEVO-001`. Las búsquedas semántica e híbrida devolvieron la copia en primer lugar para el texto nuevo y la excluyeron de los tres primeros para el texto anterior en 5,275 s. La restauración se observó en 8,030 s. Estos tiempos incluyen el sondeo y la latencia de la red. La aplicación no calculó vectores.

Antes de retirar las dos colecciones temporales se comprobó que sus documentos coincidían con el destino. Quedaron cero colecciones de prueba y se conservaron las seis de `wellmart`.

### Presupuesto del piloto

Se utilizó el M10 existente. Hubo una carga del corpus en `wellmart` y dos cargas en la base desechable, equivalentes a 625 443 bytes UTF-8 de contenido de origen antes de la edición de prueba. El volumen en bytes no indica la cantidad de tokens. Como referencia presupuestaria, incluso un escenario de un millón de tokens de inferencia a tarifa base equivale a 0,06 USD. El cargo real de Atlas, con posibles créditos, transferencia y almacenamiento, requiere consultar la facturación. No se hicieron solicitudes a Claude.

## 8D Roles y datos operativos

### Inventario antes de las pruebas

Se examinó una copia temporal del origen local en memoria, con el volumen original montado en solo lectura. Se registraron totales, sin exportar nombres, mensajes, hashes ni credenciales.

| Colección | Local | Atlas antes de 8D |
|---|---:|---:|
| `usuario` | 12 | 0 |
| `session` | 4 | 0 |
| `session_event` | 22 | 0 |
| `customer_memory` | 1 | 0 |

**Opción B para historial y memoria.** Los cuatro historiales y la memoria estaban vigentes al medir. Para el corte hay que repetir el inventario porque la caducidad puede cambiar esas cifras. Los vectores de títulos y memorias aprobadas se calculan con el servicio local. Se reserva `autoEmbed` para el contenido de `faq` y `policy`. No se trasladaron los datos operativos del origen.

### Permisos y cuentas de prueba

Se crearon los dos roles personalizados en el proyecto Atlas y se comparó la lista de acciones con RF-09. El acceso se limita a estas colecciones de `wellmart`.

| Rol | Colecciones | Acciones permitidas |
|---|---|---|
| `wellmart_app` | `faq`, `policy`, `usuario` | `find` |
| `wellmart_app` | `session`, `session_event`, `customer_memory` | `find`, `insert`, `update`, `remove` |
| `wellmart_alta` | `usuario` | `find`, `insert`, `update` |

Se configuraron tres usuarios SCRAM temporales con caducidad de seis horas y alcance limitado al M10. Los dos primeros recibieron los roles personalizados. El tercero recibió `readWrite` y `dbAdmin` exclusivamente en `wellmart_prueba`.

En el primer intento, Atlas devolvió `AuthenticationFailed` (código 18). La prueba inicial de RF-09 pasó 3 de 7 casos. Los otros cuatro no pudieron validar permisos en MongoDB. Un rechazo de autenticación no acredita una denegación de permisos (código 13). Se retiraron los tres usuarios y se verificó su ausencia. La aplicación no recibió la identidad administrativa.

### Reintento con el conector de Atlas

El responsable autorizó cuentas sin caducidad automática para esta ejecución, con generación de contraseñas en el conector y revocación al terminar. El conector rechazó el alta de `wellmart_app` porque no recibió su confirmación interactiva. No se generaron credenciales ni se iniciaron las pruebas contra el M10 en este reintento. Se consultó el inventario de usuarios y se confirmó que ninguna de las tres cuentas de prueba estaba presente.

Al repetir el alta el 14 de diciembre a las 15:11 (Ciudad de México), el conector devolvió el mismo mensaje en unos tres segundos. El resultado no permite saber si Codex mostró la solicitud de confirmación. El inventario posterior siguió sin cuentas de prueba.

### Verificación con las cuentas creadas en la consola de Atlas

El 14 de diciembre de 2026 el responsable creó las tres cuentas de prueba. El proyecto tenía un único clúster, el M10 de Wellmart. Las cuentas mostraban `All Resources` y las pruebas se dirigieron solo a ese M10. Las contraseñas se introdujeron en una ventana local con campos ocultos y se transmitieron en memoria. No se escribieron en el repositorio, los informes ni la línea de comandos. Spring Boot usó el perfil `atlas` con PostgreSQL y el servicio de vectores locales en un entorno aislado. No se invocó a Claude.

| Prueba en Atlas | Resultado |
|---|---|
| Autenticación y permisos | Las tres cuentas se autenticaron. Atlas rechazó con código 13 que la cuenta de alta consultara conversaciones o eliminara operadores, y que la de pruebas leyera FAQ o eliminara sesiones en `wellmart`. |
| Seguridad RF-09 | 7/7 casos de `SeguridadRf09IT`. |
| Alta de operadores | Se insertaron dos operadores sintéticos y se modificó uno en una transacción. Se revirtió la transacción y se verificó que no se hubiera guardado ningún operador. |
| Historial | 10/10 casos de `HistorialIntegracionIT`. |
| Memoria de cliente | 5/5 casos entre `MemoriaClienteIntegracionIT` y `MemoriaClienteMedicionIT`. |
| Conversaciones y persistencia | 70/70 casos entre `MemoriaIntegracionIT`, `MongoSessionRepositoryContractIT` y `MemoriaClienteRepositoryIT`. Incluyen aislamiento entre operadores, expiración previa al barrido TTL y privacidad de los eventos. |
| Pruebas de humo | 122/122 controles en `wellmart_prueba`. Pasaron 36 de índices, 66 de memoria y 20 de operadores. Cada script dejó cero colecciones. |
| Borrado transaccional RF-33 | Se ejecutó una copia en memoria de `10-eliminar-datos-cliente.js` con el destino ajustado a `wellmart_prueba` y la ruta de la biblioteca adaptada al contenedor. El primer cliente quedó sin conversaciones, eventos ni memorias. El segundo conservó uno de cada tipo. Al retirar los datos sintéticos quedaron cero colecciones. |

**Resultado de 8D.** Pasaron los 92 casos Java seleccionados, sin omisiones ni abortos. Los 122 controles de MongoDB se contabilizaron por separado. El alta transaccional y RF-33 fueron comprobaciones adicionales. Los resultados de la réplica local se presentan aparte para evitar contar dos veces los mismos casos.

**Observación de red.** En la salida de los tres bloques Java de historial y memoria apareció `java.net.SocketTimeoutException`. No falló ningún caso. El resumen no identifica el extremo afectado ni la causa. En la evaluación de latencia se deben correlacionar los tiempos de espera con las operaciones y servicios, sin registrar credenciales ni contenidos del chat.

**Cierre del entorno.** Se retiraron las cuentas `wellmart_app`, `wellmart_alta` y `wellmart_pruebas`. Se verificó su ausencia en la consola y mediante el conector. Se conservaron los roles personalizados y la cuenta administrativa. El inventario final de `wellmart` mostró 87 FAQ, 227 secciones, seis validadores y siete índices de búsqueda en estado `READY`. Las cuatro colecciones operativas quedaron vacías. La base desechable quedó sin colecciones y se retiraron los recursos locales del ensayo.

### Control local en réplica desechable

- La misma batería de autorización `SeguridadRf09IT` pasó 7/7 en local. Los scripts de humo `03`, `06` y `09` pasaron 36, 66 y 20 comprobaciones, respectivamente. Cada ejecución dejó vacía `wellmart_prueba`.
- Con las 87 FAQ y las 227 secciones cargadas, pasaron 85/85 pruebas de historial, memoria, repositorios y aislamiento. La ejecución inicial, empezada sin el corpus completo, había pasado 77/85. Junto con RF-09, la verificación final de Java sumó 92/92.
- El usuario de alta insertó dos operadores ficticios y actualizó uno dentro de una transacción. Tras revertirla, la colección volvió a quedar vacía.
- Para RF-33 se prepararon dos clientes sintéticos con un operador, una conversación, un evento y una memoria cada uno. La eliminación transaccional dejó cero documentos del primero y conservó los tres del segundo. Después se retiraron los registros de control.

## 8E Evaluación integral

### Preparación local del 14 de diciembre

- En una copia aislada pasaron 1063 pruebas Java en 88 clases, 58 pruebas de JavaScript y 11 de Python. La ejecución local no requirió credenciales de Atlas ni llamadas a Claude.
- Las [preguntas](../src/test/resources/evaluacion/preguntas.json) y la [configuración](../src/test/resources/evaluacion/configuracion.json) coinciden con la etiqueta `v1.0.2` al normalizar los saltos de línea. Las 30 preguntas están numeradas de Q01 a Q30, sin dependencias omitidas. Diecinueve requieren fuentes documentales para calcular Recall@3 y MRR.
- El [estimador de RF-41](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionAplicacion.java) prevé 72 solicitudes. Se cuentan 60 para respuestas y veredictos, 11 por herramientas y una por un turno previo. Con la configuración del proyecto la estimación inicial es de 6,336 USD. El responsable autorizó hasta 100 solicitudes en total y 6,50 USD estimados para RF-41. Se incluyen juez, herramientas y reintentos. La estimación no garantiza el importe facturado.
- El presupuesto incremental de Atlas es independiente y acumulativo para toda la ola. La consola no presentó un desglose de cargos atribuibles al piloto.

### Resultado y seguimiento

La [evaluación de 8E](8E-EVALUACION.es.md) compara las modalidades con la referencia local y documenta los [tiempos de recuperación](8e-latencias.csv) y los [30 resultados de RF-41](8e-rf41.csv). Se utilizaron 63 solicitudes y 3,870280 USD estimados para Claude. Se verificaron manualmente cinco dictámenes.

Los controles de catálogo pasaron con el servicio local de vectores apagado. En la búsqueda híbrida se recuperaron todas las fuentes esperadas entre las tres primeras en 18/19 casos. El [análisis de Q06](8E-EVALUACION.es.md#recuperación-y-vigencia) explica la diferencia entre las tres primeras secciones y el conjunto que recibe el copiloto. Los dos fallos de respuesta fueron Q13 y Q19. Los tiempos de espera observados en 8D no se reprodujeron en la primera ejecución completa de RF-41.

### Comprobación posterior a los ajustes

- En la copia local aislada pasaron **1084/1084** pruebas Java en 91 clases, **58/58** de JavaScript y **11/11** de Python. Se conserva el [resultado inicial](8E-EVALUACION.es.md#resultado-con-claude-opus-55) para comparar las ejecuciones.
- Se corrigió el acceso a herramientas con evidencia documental débil, se priorizaron identificadores exactos en híbrida y se unificó la fecha del catálogo con la del filtro. Se añadieron controles de recuperación y diagnóstico de esperas, sin alterar los umbrales ni los permisos.
- Los [siete controles de integración](8E-EVALUACION.es.md#recuperación-ante-fallas) pasaron en ambos entornos. En Atlas se observaron dos esperas del monitor de conexión. Se comprobó el reintento desde la pantalla de FAQ después de una interrupción controlada del cliente.
- La repetición dirigida obtuvo 3/3 con respaldo para las ocho afirmaciones. El consumo acumulado de Claude fue de **73 solicitudes y 4,456952 USD estimados**. En esta repetición se detectó una espera adicional del monitor. Ningún comando superó el tiempo de espera. Se retiró la cuenta de prueba.

## 8F Ensayo de reversión

El [informe de reversión](8F-REVERSION.es.md) recoge los tres frentes de trabajo simultáneos, el ensayo en una réplica desechable y los controles previos al traslado. Se mantiene la opción B. Atlas genera los vectores del conocimiento y el servicio local conserva los de historial y memoria.

El ensayo con cambios concilió **319 documentos** en seis colecciones. Se conservaron las altas, las ediciones y la baja del escenario. Una inserción inválida abortó la transacción completa. Pasaron 30 pruebas Python, 13 de integración Java y cuatro consultas de control vectorial. Se comprobaron los siete índices de búsqueda. Las modificaciones ocurrieron solo en el laboratorio. El inventario del M10 antes y después siguió en 87 FAQ, 227 secciones y cero documentos operativos.

La [segunda restauración](8F-REVERSION.es.md#segunda-restauración-del-corpus-original) verificó los 314 documentos sin cambios de control frente a los PDF. Cero errores del verificador. Texto 8/10, semántica 10/10 e híbrida 9/10, igual que la referencia local.

El responsable aprobó el cierre de 8F el 14 de diciembre de 2026 y autorizó exclusivamente la preparación del traslado.

## 8G Preparación del traslado

La [preparación de 8G](8G-PREPARACION.es.md) incluyó un ensayo transaccional en una réplica local en memoria. El inventario mostró 314 documentos de conocimiento coincidentes y 39 altas operativas previstas. Se conciliaron 353 documentos en el laboratorio. No hubo escrituras en Atlas ni cambios de perfil. Se requiere autorización posterior para el corte.

Pasaron 56/56 pruebas de migración en Python y 1089/1089 pruebas Java. La [prevalidación de Spring Boot](8G-CONFIGURACION.es.md) no sustituye la comprobación de identidades y privilegios con las cuentas definitivas.

### Preparación operativa de 8G

El [ensayo entre réplicas](8G-OPERACION.es.md) comprobó la transacción, el rechazo de identidades incorrectas, el fallo sin escrituras parciales y una segunda planificación sin altas. Se preparó la [verificación de 8H](8H-VERIFICACION.es.md). Pasaron 90 pruebas de migración y 1094 Java, incluidas las 33 de configuración. No se activó el perfil de corte ni se transfirieron registros operativos al M10.

### Ajuste de alcance de 8G · versión 0.57

El responsable retiró las copias de seguridad del alcance del laboratorio. Se eliminó el paso de generación de archivos cifrados y custodia de claves. La herramienta compara las lecturas de ambas bases en memoria. Pasaron **82/82** pruebas de migración en el entorno aislado sin conexión a los servidores.

### Plan de solo lectura del 14 de diciembre de 2026

El comando `python -B -m migration.traslado plan --indices-atlas-stdin` terminó con código 0. En esa primera ejecución el responsable aprobó la [lectura separada de los índices de búsqueda](8G-OPERACION.es.md#índices-de-búsqueda-con-el-conector) exclusivamente para planificar. La lectura del conector comenzó a las 18:48 CST (00:48 UTC del 15 de diciembre). Se comprobó el identificador del clúster y el destino SRV. Las tres identidades conservaron sus roles por colección y su restricción al M10.

| Colección | Local | Atlas antes y después | Altas previstas |
|---|---:|---:|---:|
| `faq` | 87 | 87 | 0 |
| `policy` | 227 | 227 | 0 |
| `usuario` | 12 | 0 | 12 |
| `session` | 6 | 0 | 6 |
| `session_event` | 32 | 0 | 32 |
| `customer_memory` | 2 | 0 | 2 |
| **Total** | **366** | **314** | **52** |

La previsión se actualizó de 39 altas en el ensayo a 52 en el plan. Coincidieron los 314 documentos de conocimiento según la opción B. Se comprobaron siete índices de búsqueda con el conector y tres índices TTL con la cuenta temporal. Se leyó el origen detenido desde una réplica efímera en memoria, con el directorio original montado en solo lectura. Se retiraron la réplica y su red. No cambiaron los tamaños ni las fechas de los archivos de origen. No hubo escrituras en Atlas ni activación del perfil de corte.

Pasaron **90/90 pruebas de migración**, incluidas ocho de [plan con conector](tests/test_plan_conector.py). En esa versión, aplicar y verificar aún requerían la lectura directa.

### Ensayo aislado de los tres modos

El responsable aprobó extender la [lectura de índices del conector](8G-OPERACION.es.md#índices-de-búsqueda-con-el-conector) a `aplicar` y `verificar`, manteniendo los permisos por colección. Pasaron **97/97** pruebas de migración, incluidas 15 de la interfaz con el conector. En ese momento aún no se había autorizado el corte.

El 14 de diciembre de 2026 se ensayaron los tres modos sobre dos réplicas de un nodo de MongoDB Community 9.0.8, con almacenamiento en memoria y sin red externa. Se usaron documentos e índices de búsqueda sintéticos. Las conexiones se dirigieron a los dos puertos internos del laboratorio y se sustituyó solo allí la comprobación del host remoto por una de identidad de la réplica local. La autenticación, los permisos de la cuenta de migración, las consultas de TTL, las transacciones y el cotejo de datos se probaron con MongoDB. No hubo conexiones al M10 ni al entorno habitual.

| Control | Resultado |
|---|---|
| Plan inicial | 7 documentos en origen, 2 en destino y 5 altas previstas. |
| Verificación antes de insertar | Rechazó el destino incompleto. |
| Índice de búsqueda no disponible para consultas | Detuvo la operación sin insertar. |
| Rechazo de eventos por el validador | La transacción revirtió todas las altas del lote. |
| Lectura vencida dentro de la transacción | Se simuló un avance de seis minutos antes de confirmar. Solo quedaron los 2 documentos iniciales. |
| Aplicación y verificación con lecturas nuevas | Se insertaron 5 documentos y se conciliaron los 7 en las seis colecciones. |
| Segunda aplicación y nuevo plan | Cero altas y ningún duplicado. |

## Cierre de 8G y 8H

El responsable autorizó la ventana de mantenimiento, el traslado definitivo y la evaluación posterior. Se confirmaron las cuentas y se aplicaron las 52 altas previstas en una transacción. La aplicación usa Atlas. El [informe de 8H](8H-VERIFICACION.es.md) recoge las comprobaciones, la eliminación del usuario y del rol temporal `wellmart_migracion`. La ola 8 queda sin tareas pendientes.
