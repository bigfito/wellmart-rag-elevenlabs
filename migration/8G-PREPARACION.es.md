# RF-64 · Preparación del traslado a MongoDB Atlas

[English](8G-PREPARACION.md) · **Español (México)**

**Ensayo previo del 14 de diciembre de 2026.** El [informe de 8H](8H-VERIFICACION.es.md#resultado-del-corte) documenta el corte posterior.

El responsable aprobó el cierre del [ensayo de reversión de 8F](8F-REVERSION.es.md) y autorizó preparar 8G. Durante el ensayo la aplicación habitual conservó su perfil y sus conexiones. El M10 se consultó en modo de lectura. Todo el ensayo de escritura se realizó en una réplica local desechable.

La [guía operativa de 8G](8G-OPERACION.es.md) documenta el segundo ensayo entre réplicas independientes y los controles previos al corte. La [aceptación de 8H](8H-VERIFICACION.es.md) se completó tras la migración.

El [plan posterior de solo lectura](OLA-8-AVANCE.es.md#plan-de-solo-lectura-del-14-de-diciembre-de-2026) calculó 52 altas. La tabla siguiente corresponde al ensayo inicial.

## Inventario y decisión

| Colección | Origen local | M10 antes y después | Altas en el laboratorio | Resultado en el laboratorio |
|---|---:|---:|---:|---:|
| `faq` | 87 | 87 | 0 | 87 |
| `policy` | 227 | 227 | 0 | 227 |
| `USUARIO` | 12 | 0 | 12 | 12 |
| `session` | 4 | 0 | 4 | 4 |
| `session_event` | 22 | 0 | 22 | 22 |
| `customer_memory` | 1 | 0 | 1 | 1 |
| **Total** | **353** | **314** | **39** | **353** |

El corpus coincidió después de excluir únicamente los vectores manuales de conocimiento del origen local. Los 39 registros operativos son una previsión de esta lectura, sujeta a actividad y caducidad. Al preparar el corte se volverán a calcular las diferencias.

Se mantiene la opción B. Atlas usa `voyage-4` y `autoEmbed` para el contenido de FAQ y políticas. El cálculo de vectores de títulos y memoria, PostgreSQL y la aplicación permanecen en local.

## Trabajo en paralelo y controles

| Responsable | Resultado comprobado |
|---|---|
| Frente 1 · Inventario | [Lecturas en memoria](inventario.py) de las seis colecciones. La comparación detecta cambios por identificador, tipo BSON y contenido entre lecturas. |
| Frente 2 · Configuración | [Pruebas y guía de Spring Boot](8G-CONFIGURACION.es.md). En el primer ensayo pasaron cinco casos nuevos y 28 del conjunto dirigido. La preparación operativa amplió el conjunto a 33. La cuenta de alta solo corresponde al proceso separado de alta. |
| Frente 3 · Aceptación | [Comparación independiente](aceptacion_traslado.py) por identificador y tipo BSON. Mantiene el orden de las listas y admite diferencias de orden de claves. Comprueba integridad, fechas, relaciones y vectores operativos. |
| Coordinación · Ensayo | [Planificación y transacción](preparacion_traslado.py) en `wellmart_prueba` de una réplica aislada. El código de ensayo rechaza `wellmart`, servidores remotos, el puerto habitual y conexiones sin destino directo. |

```mermaid
flowchart LR
    A[Lecturas estables en memoria] --> B[Conciliar seis colecciones]
    B --> C[Plan de altas]
    C --> D{Corte autorizado}
    D -->|No| E[Informar sin escribir]
    D -->|Sí| F[Revalidar e insertar en transacción]
    F --> G[Verificar integridad]
```

## Alcance del ensayo

1. Se comprobó que el origen local estaba detenido. Se montó su directorio en modo de solo lectura y se inició una copia en memoria, sin red externa, con autenticación. Los tamaños y fechas de modificación del origen se conservaron. Se extrajeron seis flujos BSON con `mongodump` y se validó la vigencia en UTC.
2. Se contaron las seis colecciones en Atlas. Dos lecturas ordenadas del conocimiento por el conector coincidieron. La comparación por tipos confirmó su equivalencia con el conocimiento local bajo la opción B.
3. El ensayo original usó dos archivos cifrados temporales, eliminados al terminar. La versión 0.57 retiró este paso y su requisito de custodia.
4. Se reprodujo el estado del piloto en una réplica desechable con almacenamiento en memoria, validadores e índices convencionales. Se insertaron únicamente las altas operativas en una transacción y se verificaron los resultados dentro y después de ella.
5. Al repetir el inventario se calcularon cero altas y no cambió ningún documento. Se retiraron los contenedores, redes y volúmenes de ensayo. El inventario final del M10 se mantuvo en 314 documentos.

La operación local de lectura de los archivos, planificación, transacción y aceptación tardó **303 ms** en una ejecución. Excluye el aprovisionamiento, la captura, la red hacia el M10, las comprobaciones de la aplicación y el regreso al entorno anterior. No permite fijar la duración de la ventana de mantenimiento.

## Reproducción

En la raíz del proyecto, usar Python 3.13 y un entorno virtual independiente. Si ya existe el entorno de 8F, omitir la primera orden y actualizar sus dependencias.

```powershell
uv venv --python 3.13 target/venv8f
uv pip install --python target/venv8f/Scripts/python.exe -r migration/requirements.txt
target/venv8f/Scripts/python.exe -B -m unittest discover -s migration/tests
```

La suite de migración pasó **97/97** pruebas de migración, incluidas las 30 de 8F. En el ensayo original de la [preparación operativa](8G-OPERACION.es.md) pasaron también **1094/1094** pruebas Java en 92 clases, **58/58** pruebas JavaScript y **11/11** de carga en Python. Las 33 pruebas dirigidas de configuración forman parte de la regresión Java.

Para repetir la integración, preparar una réplica local desechable `rs0` con conexión directa a `127.0.0.1`, puerto alternativo y fechas UTC conscientes. En `wellmart_prueba` crear las seis colecciones con los validadores de la opción B y cargar el estado inicial del piloto. Usar un laboratorio aislado sin otros escritores. La función recibe la base de ensayo y dos inventarios en memoria, cada uno con una lista de documentos por colección.

```python
from migration.preparacion_traslado import ensayar_altas

ensayar_altas(laboratorio, local=datos_locales, atlas=datos_piloto)
```

## Controles previos al corte

- [x] Se autorizó una ventana de mantenimiento de 45 minutos y se repitió la comprobación de los datos antes del corte.
- [x] Verificar el M10, las tres identidades y sus permisos efectivos. Se comprobó su restricción al clúster y la separación de funciones.
- [x] Ejecutar la planificación de solo lectura con los índices de búsqueda suministrados por el conector.
- [x] Extender la [lectura del conector](8G-OPERACION.es.md#índices-de-búsqueda-con-el-conector) a `aplicar` y `verificar` sin cambiar permisos. Los dos modos se ensayaron en réplicas aisladas.
- [x] Revisar los valores efectivos de [configuración](8G-CONFIGURACION.es.md) con las cuentas elegidas. No introducir credenciales de administración en Spring Boot. Las pruebas de configuración usan destinos ficticios.
- [x] Se autorizó el presupuesto de RF-41 para [8H](8H-VERIFICACION.es.md#rf-41-después-del-corte). No se usó Claude en 8G.
- [x] Se obtuvo autorización expresa para el corte. El [ensayo local](preparacion_traslado.py) sigue restringido al laboratorio. La [herramienta de operación](traslado.py) se probó en réplicas aisladas y solo calcula altas por omisión.

Solo después de la autorización se suspenden las escrituras en ambos extremos y se repite el plan con los datos actuales. Ante diferencias de contenido, bajas, datos caducados o identidades sin conciliar, detenerse antes de modificar el destino. No borrar ni sustituir registros del M10 automáticamente.

El [procedimiento de corte y reversión](MIGRATION-TO-ATLAS.es.md#5-estrategia-de-reversión-al-entorno-local-sin-pérdida-de-cambios) mantiene el origen local disponible. Para cerrar RF-64 se requiere comprobar las seis colecciones, los siete índices de búsqueda, los accesos, la interfaz y las pruebas de aceptación sobre una copia aislada del estado migrado.
