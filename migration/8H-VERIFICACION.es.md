# 8H · Verificación posterior al traslado de RF-64

[English](8H-VERIFICACION.md) · **Español (México)**

**8H completada el 14 de diciembre de 2026.** Se cumplieron los [criterios de RF-64](../docs/rf-64-mongodb-atlas.es.md#criterios-de-aceptación).

```mermaid
flowchart LR
    A[Capturas estables] --> B[Conciliación de datos e índices]
    C[RF-41 en copia aislada] --> D[Contraste de dictámenes con fuentes]
    B --> E[Decisión del responsable]
    D --> E
    F[Permisos y recorridos de aplicación] --> E
```

## Resultado del corte

El 14 de diciembre de 2026 se autorizó el corte de la opción B. La ventana de 45 minutos comenzó a las 19:00:52, hora de la Ciudad de México. La verificación de los datos terminó a las 19:09:44. Antes de las 19:11:26, la aplicación ya atendía solicitudes en la interfaz local por el puerto 8081 con el perfil `atlas`. El origen Community quedó detenido. PostgreSQL 18, el manejo de fechas y el servicio de vectores para títulos y memorias de clientes siguieron en el entorno local.

| Colección | Documentos previos en Atlas | Altas | Total conciliado |
|---|---:|---:|---:|
| `faq` | 87 | 0 | 87 |
| `policy` | 227 | 0 | 227 |
| `USUARIO` | 0 | 12 | 12 |
| `session` | 0 | 6 | 6 |
| `session_event` | 0 | 32 | 32 |
| `customer_memory` | 0 | 2 | 2 |
| **Total** | **314** | **52** | **366** |

Se leyó el origen en un conjunto de réplicas temporal en memoria con el directorio original montado en modo de solo lectura. La transacción insertó los 52 documentos previstos, sin actualizaciones ni eliminaciones. Las lecturas de verificación conciliaron los tipos BSON, las relaciones, los identificadores, la caducidad y el contenido según la opción B. Se verificó que siete índices de búsqueda estuvieran en estado `READY` y se revisaron tres índices TTL. En cada modo se obtuvo una lectura nueva de los índices de búsqueda mediante el conector del M10 con los permisos mínimos de 8G. El conteo final en Atlas volvió a dar 366.

### Controles de servicio y aislamiento

- Se comprobaron los permisos efectivos de aplicación, alta y migración. Con la cuenta de aplicación en Atlas se recuperaron los seis títulos por texto y por vector, y las dos memorias de clientes por vector. El inicio de sesión devolvió HTTP 200 en el servicio operativo.
- El verificador del corpus pasó sin errores con `--skip-repeat`. En diez consultas acertó ocho por texto, nueve por semántica y nueve por híbrida. Para el ensayo se suministró la conexión por entrada estándar y se usó la lectura del conector en lugar de la consulta directa de índices que Atlas restringe.
- RF-33 se limitó a contar documentos en Atlas. En una copia desechable y aislada se verificó el borrado de dos memorias de clientes, seis conversaciones y 32 eventos. En ese entorno pasaron 61 pruebas de integración y de fallas. Dos operadores con clientes distintos iniciaron sesión, consultaron pedidos, historial y catálogos, y cerraron sesión en paralelo.
- Se retiraron los conjuntos de réplicas y las redes de prueba. El laboratorio conserva sus datos originales. Para volver a operar en el entorno anterior, primero hay que conciliar las escrituras posteriores al corte conforme al [plan de reversión](MIGRATION-TO-ATLAS.es.md#5-estrategia-de-reversión-al-entorno-local-sin-pérdida-de-cambios).

### RF-41 después del corte

La evaluación real con Claude Opus 5.5 recuperó las FAQ y las políticas del M10 mediante el repositorio de la aplicación. El entorno de prueba dirigió las escrituras de conversaciones y memorias de clientes al conjunto de réplicas local aislado. Las preguntas sintéticas quedaron fuera de la base de datos operativa. Tanto la simulación como la corrida real aprobaron 30 de 30 casos. En la corrida real se aprobaron los nueve casos críticos, sin omisiones ni citas de fuentes no vigentes. Las 128 frases evaluadas tuvieron respaldo. Se cotejaron Q01, Q05, Q14, Q18 y Q27 con sus fuentes, reglas o resultados de herramientas. El validador de RF-41 aceptó el informe, las entradas del juez y las cinco revisiones.

De las 19 preguntas con referencia documental, la búsqueda por texto acertó en 14, la semántica en 17 y la híbrida en 18. Los valores respectivos de MRR fueron 0,5132, 0,7982 y 0,7368. La búsqueda híbrida dejó fuera la referencia de Q06. La mediana del tiempo por pregunta fue de 15,49 s y el percentil 95 fue de 23,87 s.

El [desglose por pregunta](8h-rf41.csv) suma 793 590 tokens de entrada, 45 140 de salida y 4,077160 USD estimados. El contador independiente incluyó también las solicitudes auxiliares. Registró **69 de 100 solicitudes**, 823 861 tokens de entrada y 46 002 de salida, por **4,215484 USD estimados** de los 6,50 USD autorizados. Los dos importes se solapan. El informe completo y las entradas del juez se mantienen privados.

### Configuración y cierre

Pasaron 97 pruebas de migración en Python y 1101 pruebas de Java distribuidas en 93 clases, incluidas 40 de configuración. El [lanzador de Atlas](../scripts/iniciar-atlas.ps1) solicita la contraseña si falta en la plantilla del archivo de entorno de la raíz del proyecto. Se verificó que el lanzador impidiera el arranque si el puerto estaba ocupado y se comprobó la transmisión de credenciales ficticias con un proceso de prueba. Después de la integración se verificaron el arranque desde la raíz sin un perfil explícito, la autenticación en Atlas y la lectura de las seis colecciones. El perfil `local` se reserva para el laboratorio.

**Cierre de RF-64 · 14 de diciembre de 2026.** Se eliminó de Atlas el usuario temporal `wellmart_migracion`. Tras confirmar que ningún usuario tenía asignado el rol personalizado del mismo nombre, también se eliminó ese rol. Se verificó que las demás cuentas conservaron sus asignaciones y su alcance. Los dos roles personalizados restantes, `wellmart_app` y `wellmart_alta`, mantuvieron sus permisos. El M10 volvió al estado `IDLE` y la página de inicio de sesión respondió con HTTP 200.

El presupuesto de Claude se contabilizó por separado.

## Procedimiento de verificación

### Controles antes de reanudar escrituras

**Verificación con los permisos actuales.** Tras el traslado, obtener una lectura nueva de los índices de búsqueda del M10 y enviarla por entrada estándar a `python -B -m migration.traslado verificar --indices-atlas-stdin`. Seguir el [procedimiento del conector](8G-OPERACION.es.md#índices-de-búsqueda-con-el-conector). Mantener la identidad temporal para verificar los TTL y los documentos. No reutilizar la lectura de `plan` o `aplicar`.

La [verificación de solo lectura](verificacion_posterior.py) recibe clientes distintos para las dos bases de datos `wellmart`. Quien ejecute el traslado debe confirmar el M10, el origen local, la configuración de TLS y los permisos conforme a la [guía de configuración](8G-CONFIGURACION.es.md). La identidad de lectura necesita el permiso `find` sobre las seis colecciones de ambas bases y debe poder enumerarlas con `authorizedCollections`. En el destino se requiere `listIndexes`. Para los índices de búsqueda se admite la lectura del conector o el acceso directo con `listSearchIndexes`. Mantener estos permisos separados de la identidad habitual de la aplicación.

- Tanto la consulta directa como la lectura del conector exigen siete índices de búsqueda que se puedan consultar y estén en estado `READY`. El verificador comprueba el uso de `autoEmbed` de texto con `voyage-4` sobre `content` en las FAQ y las políticas. Los vectores de títulos y memorias de clientes conservan 1024 dimensiones y usan la similitud del coseno. El verificador rechaza índices de búsqueda adicionales y comprueba que haya tres índices TTL sin filtros parciales y con caducidad absoluta. El estado de los índices no garantiza que se haya indexado la actualización del último documento.
- El modo `verificar` exige dos lecturas coincidentes de cada base de datos, repite la revisión de los índices y aplica los [criterios de aceptación de la opción B](aceptacion_traslado.py). Devuelve únicamente los seis conteos conciliados. Mantener suspendidas las escrituras, ya que la doble lectura no inmoviliza el origen ni detiene la caducidad automática.
- Si una comprobación falla, detener la aceptación. Conciliar las diferencias antes de repetir la lectura. Mantener disponible el origen local según el [plan de reversión](MIGRATION-TO-ATLAS.es.md#5-estrategia-de-reversión-al-entorno-local-sin-pérdida-de-cambios).

## Evidencia independiente de RF-41

Ejecutar las treinta preguntas después del traslado, sobre una copia aislada y con presupuesto autorizado. Conservar en privado los archivos `real.json` y `real-entradas-juez.json` generados por [EvaluacionAplicacion](../src/test/java/cloud/bigfito/rag/evaluacion/EvaluacionAplicacion.java). Identificar en el acta la ejecución, la copia de origen y quién hizo la revisión. No publicar los archivos del juez.

Para cada elemento de `muestrasJuez`, cotejar la frase y su dictamen con la fuente correspondiente o con el evento de herramienta del turno. Registrar en campos separados la huella que devuelve `huella_muestra(muestra)`, el valor booleano `confirmado` y una `justificacion` escrita por quien hizo la revisión. Registrar cinco filas distintas. Resolver cualquier discrepancia antes de continuar. El validador no genera confirmaciones.

```python
from migration.verificacion_posterior import verificar_rf41

resultado = verificar_rf41(informe_real, entradas_juez, acta["revisiones"])
```

Los dos primeros argumentos son los objetos JSON completos. Se cotejan los identificadores Q01 a Q30, el texto y los grupos del [banco de preguntas](../src/test/resources/evaluacion/preguntas.json), las respuestas, posiciones, herramientas y citas. Se recalculan los aciertos y se exigen al menos 27, los nueve críticos Q22 a Q30 correctos, cero citas no vigentes y las cinco revisiones vinculadas. Un informe parcial, simulado o sin acta no acredita el cierre. La huella vincula una revisión al contenido de la muestra. Acreditar su autoría, el origen de los archivos y que corresponden al traslado actual requiere control independiente.

## Controles en el entorno autorizado

1. Comprobar el acceso y las restricciones de cada rol. Verificar el corpus con [verificar_mongodb.py](../knowledge-base/carga/verificar_mongodb.py) y `--skip-repeat` tras confirmar el perfil y el destino. Consultar [RF-33](../data-models/mongodb-model/10-eliminar-datos-cliente.js) solo en modo conteo, sin `WELLMART_CONFIRMAR`.
2. En la copia aislada, comprobar el acceso de dos operadores y el manejo de dos clientes. Revisar los pedidos, las conversaciones, la memoria del cliente, el historial, las vigencias, la eliminación y la recuperación ante fallas. Verificar cada modalidad de búsqueda y el contenido recuperado después de la sincronización.
3. Registrar recuentos, resultados, incidencias y decisión del responsable. Los controles de lectura y las pruebas unitarias por sí solos no autorizan el corte ni el cierre.

## Pruebas sin conexión

Con las [dependencias de migración](requirements.txt) instaladas, ejecutar el siguiente comando en PowerShell desde la raíz del proyecto.

```powershell
target/venv8f/Scripts/python.exe -B -m unittest migration.tests.test_verificacion_posterior
```
