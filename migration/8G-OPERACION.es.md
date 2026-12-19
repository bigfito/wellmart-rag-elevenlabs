# RF-64 · Operación preparada para el traslado

[English](8G-OPERACION.md) · **Español (México)**

**Procedimiento ensayado el 14 de diciembre de 2026.** Tras el ensayo entre réplicas se autorizó y ejecutó el [corte a Atlas](8H-VERIFICACION.es.md#resultado-del-corte). El procedimiento se conserva como referencia para una futura ventana autorizada.

El alcance de RF-64 en la versión 0.57 excluye las copias de seguridad. La herramienta compara las dos bases en memoria durante cada ejecución. No se necesita elegir carpeta, generar archivos ni custodiar claves de respaldo.

## Qué se preparó

| Frente | Entrega | Comprobación |
|---|---|---|
| Sincronización | [Herramienta de traslado](traslado.py) y [transacción de altas](sincronizacion_atlas.py) | El modo por omisión planifica. Solo permite altas operativas al aplicar. Comprueba ambas capturas y rechaza conflictos. |
| Configuración | [Control de Spring Boot](8G-CONFIGURACION.es.md) | El host explícito activa la comprobación del destino, las identidades, TLS, la base y el modo vectorial. Se conserva la configuración del piloto cuando falta ese valor. |
| Aceptación | [Guía de 8H](8H-VERIFICACION.es.md) y [verificador](verificacion_posterior.py) | Comprueba inventarios, índices de búsqueda, caducidades y evidencia de RF-41. La evaluación posterior aprobó los 30 casos. |

## Ensayo de la operación

Se utilizaron dos conjuntos de réplica de un nodo, vinculados a puertos locales distintos y con datos en memoria. Se obtuvo el origen a partir de una copia en memoria del directorio local montado en modo de solo lectura. Los tamaños y fechas de modificación del origen permanecieron iguales. El destino de prueba se construyó con el conocimiento de esa copia sin sus vectores manuales y las colecciones operativas vacías. El [ensayo anterior](8G-PREPARACION.es.md) ya había comprobado ese contenido frente al M10.

Se usaron los validadores y los índices convencionales del proyecto. Se simuló la conexión SRV y la inspección de los índices de Atlas, cubiertas por pruebas sin conexión. Se comprobó primero que la protección de host rechazara una réplica local. Para ejercitar la transacción entre ambas réplicas se sustituyó esa comprobación solo en el proceso de pruebas. Las operaciones de MongoDB, la autenticación, la separación de permisos y el cifrado de archivos (función retirada desde la versión 0.57) se ejecutaron realmente en el laboratorio.

| Prueba | Resultado |
|---|---|
| Cuenta administrativa en lugar de las identidades previstas | Rechazada antes de transferir datos. |
| Plan sobre 314 documentos de conocimiento | 39 altas previstas, con 12 operadores, 4 sesiones, 22 eventos y 1 memoria. |
| Error de validación de eventos después de insertar operadores y sesiones | La transacción abortó. Se cotejó el destino íntegro con la captura anterior y no quedaron escrituras parciales. |
| Reintento con el validador normal | Se conciliaron 353 documentos en seis colecciones. Se conservaron identificadores, tipos, versiones y vencimientos. |
| Nueva planificación tras el traslado de prueba | El nuevo plan calculó cero altas. |

En el ensayo original pasaron 90/90 pruebas de migración en Python, 1094/1094 pruebas Java, 58/58 de JavaScript y 11/11 de carga en Python. Los archivos de ensayo se eliminaron. Tampoco quedan contenedores, redes o volúmenes de ese laboratorio. Las cifras corresponden a esta lectura. No fijan el número de documentos que se trasladarán en la ventana real.

Tras el cambio de alcance pasaron **82/82 pruebas de migración** en un entorno aislado con PyMongo. La suite comprueba el uso de datos en memoria y rechaza las opciones retiradas antes de conectar. Esta última comprobación se realizó sin servicios externos.

En una comprobación aparte, el conector de Atlas devolvió en modo de lectura los siete índices de búsqueda del M10 en estado `READY` y consultables. Se confirmaron `autoEmbed` con `voyage-4` en `content` para FAQ y políticas, y los vectores operativos de 1024 dimensiones con similitud coseno. Los tres índices de caducidad coincidieron por nombre y campo. El conector no expuso `expireAfterSeconds` ni los filtros parciales de esos índices. La comprobación posterior con la identidad temporal confirmó las tres caducidades, con cero segundos y sin filtros parciales.

La [planificación de solo lectura con el conector](OLA-8-AVANCE.es.md#plan-de-solo-lectura-del-14-de-diciembre-de-2026) confirmó 52 altas previstas. La suite de migración pasó **97/97** tras el [ensayo de los tres modos](OLA-8-AVANCE.es.md#ensayo-aislado-de-los-tres-modos).

## Identidades y límites

**Estado tras el [cierre de 8H](8H-VERIFICACION.es.md#configuración-y-cierre).** El usuario y el rol personalizado `wellmart_migracion` se eliminaron de Atlas. La tabla conserva los permisos verificados para reconstruirlos únicamente si se autoriza otro traslado. La operación habitual utiliza `wellmart_app`.

El responsable debe confirmar el host del M10 por una fuente independiente y restringir las cuentas al clúster previsto. Comprobar en el plano de administración de Atlas qué acciones admite el [rol personalizado](https://www.mongodb.com/docs/atlas/security-add-mongodb-roles/). La herramienta verifica la identidad autenticada y los privilegios efectivos mediante [connectionStatus](https://www.mongodb.com/docs/manual/reference/command/connectionstatus/). Si faltan permisos, se detectan asignaciones adicionales o la respuesta del proveedor difiere de lo previsto, detenerse y revisar el rol antes de escribir.

| Identidad | Vigencia y ámbito |
|---|---|
| `wellmart_app` local | Lectura del origen por conexión directa a la réplica local `rs0`. La herramienta no modifica el origen. |
| `wellmart_migracion` en Atlas | Temporal, solo en el M10. Se requieren exactamente `find`, `listIndexes` y `listSearchIndexes` sobre cada una de las seis colecciones de `wellmart`, más `insert` en `USUARIO`, `session`, `session_event` y `customer_memory`. Sin actualización, borrado ni administración. Al terminar la verificación o cancelar la ventana, retirar el usuario y comprobar que el rol no tiene asignaciones antes de eliminarlo. |
| `wellmart_app` en Atlas | Aplicación habitual con el [rol de RF-09](MIGRATION-TO-ATLAS.es.md#34-seguridad-roles-de-privilegios-mínimos-y-usuarios-en-atlas-07-usuarios-y-rolesjs). No recibe la credencial de migración. |
| `wellmart_alta` en Atlas | Alta separada de nuevos operadores con `atlas,seed`. Para trasladar los operadores existentes no se necesita ejecutar el alta. |

### Índices de búsqueda con el conector

El [manual de MongoDB](https://www.mongodb.com/docs/manual/reference/operator/aggregation/listsearchindexes/#access-control) describe el permiso por colección o base. En este M10, [MongoDB 8.0.40 comprueba el permiso sobre la base](https://github.com/mongodb/mongo/blob/r8.0.40/src/mongo/db/pipeline/search/document_source_list_search_indexes.h#L62-L65). Aunque `connectionStatus` muestra `listSearchIndexes` en las seis colecciones, la consulta directa con la identidad de migración devolvió el error 13. Se mantienen los permisos por colección.

Los tres modos admiten `--indices-atlas-stdin`. El operador debe obtener una lectura nueva del conector autorizado de Atlas para cada ejecución. En particular, después de aplicar hay que consultar otra vez el M10 antes de verificar. La herramienta verifica el contenido y la vigencia de la lectura. El JSON por sí solo no acredita quién lo obtuvo.

1. Confirmar el M10 en el proyecto, comprobar que el identificador del clúster de la conexión coincide con el seleccionado y extraer el nombre DNS del SRV. Registrar el inicio UTC antes de consultar los índices.
2. Con la misma conexión, consultar `collection_indexes` para cada colección de `wellmart`. Conservar los campos `searchIndexesCount` y `searchIndexes` completos, incluidas las listas vacías de `USUARIO` y `session_event`.
3. Enviar un único objeto JSON por la entrada estándar de la [operación elegida](#interfaz-de-operación). Usar `host` (DNS sin esquema), `database` (`wellmart`), `inicioUtc` (ISO 8601 con zona UTC) y `colecciones` (objeto por nombre de colección con los dos campos anteriores). Pasar los datos en memoria, sin credenciales ni archivos intermedios.
4. La herramienta exige el mismo host, las seis colecciones, recuentos exactos y una antigüedad máxima de cinco minutos al validar. Comprueba nombres, disponibilidad, tipos, modelo y vectores con las mismas reglas de la consulta directa. La cuenta de migración sigue acreditando identidad, privilegios, índices TTL y contenido. El resultado identifica la fuente mediante `"indicesBusqueda": "conector-atlas"`.

```mermaid
flowchart TD
    A[Lectura actual del conector] --> B{Índices y destino correctos}
    C[Cuenta de migración: permisos y TTL] --> B
    B -->|No| D[Detener]
    B -->|Sí| E{Modo}
    E -->|plan| F[Calcular altas sin escribir]
    E -->|verificar| G[Comparar seis colecciones sin escribir]
    E -->|aplicar con autorización y confirmación| H[Recalcular altas y validar vigencia]
    H --> I[Insertar faltantes en transacción]
    I --> J{Datos correctos y lectura vigente}
    J -->|Sí| K[Confirmar y conciliar]
    J -->|No| L[Abortar]
```

Sin la opción explícita se mantiene la consulta directa. Si MongoDB deniega `$listSearchIndexes`, la operación termina con error. La herramienta nunca omite la comprobación de índices ni cambia automáticamente de fuente.

## Interfaz de operación

Ejecutar desde la raíz con el entorno de [Python de migración](8G-PREPARACION.es.md#reproducción). La ayuda se puede consultar sin conectar a ninguna base.

```powershell
target/venv8f/Scripts/python.exe -B -m migration.traslado --help
```

El destino y las credenciales se leen del entorno del proceso. No carga archivo de entorno. Inyectar las credenciales mediante un canal privado. No incluirlas en argumentos, capturas, archivos del proyecto, actas ni mensajes.

| Parámetro del proceso | Uso |
|---|---|
| `WELLMART_ATLAS_HOST` | Nombre DNS SRV confirmado del M10, sin credenciales, puerto, ruta o parámetros. El cliente remoto usa TLS y la base `wellmart`. |
| `MONGO_PORT` | Puerto del origen en `127.0.0.1`. Valor por omisión 27017. |
| `WELLMART_LOCAL_PASSWORD`, `WELLMART_MIGRACION_PASSWORD` | Credenciales distintas para el origen local y la cuenta temporal de Atlas. |

| Modo | Efecto |
|---|---|
| `plan --indices-atlas-stdin` | Calcula altas por colección sin escribir. El modo por omisión sigue siendo `plan`. |
| `aplicar --indices-atlas-stdin --confirmar-corte` | Exclusivamente tras autorización expresa y con las escrituras suspendidas. Recalcula las altas y comprueba la vigencia antes de abrir la transacción, antes de insertar y antes de confirmar. Si la lectura caduca durante el lote, aborta la transacción. |
| `verificar --indices-atlas-stdin` | Solo lectura. Obtiene los seis totales conciliados. Revisa los índices con una lectura nueva posterior al traslado y vuelve a comprobar su vigencia al finalizar el cotejo. |

Ante una lectura vencida, obtener una nueva del conector. Si hay incertidumbre sobre la confirmación de la transacción, mantener las escrituras suspendidas y conciliar ambas bases antes de reintentar.

Cada modo vuelve a leer ambas bases. El resultado de `plan` es orientativo y no se pasa a `aplicar`. El [ensayo local](preparacion_traslado.py) sigue limitado a una réplica desechable.

## Orden de decisión

1. **Antes de la ventana.** Confirmar identidad y permisos del M10, validar la configuración efectiva de Spring y acordar la duración máxima de la interrupción y el presupuesto posterior. Ejecutar `plan` contra los extremos reales solo con acceso autorizado.
2. **Tras la autorización del corte.** Suspender las escrituras en ambos extremos y repetir el plan. Detenerse si hay cambios, bajas, caducidades o discrepancias sin conciliar. Mantener disponible el origen local.
3. **Durante el traslado.** Ejecutar `aplicar` con confirmación. La transacción en Atlas usa lectura de instantánea y confirmación por mayoría. Mantener las escrituras suspendidas porque no existe una transacción común entre ambos servidores. Ante una confirmación incierta, conciliar ambas bases antes de decidir si procede otro intento.
4. **Antes de reanudar.** Verificar los datos, el estado de los índices y la recuperación de documentos recientes. Comprobar configuración y permisos de la aplicación. Si falla un criterio, detener la apertura y seguir el [procedimiento de reversión](MIGRATION-TO-ATLAS.es.md#5-estrategia-de-reversión-al-entorno-local-sin-pérdida-de-cambios).
5. **Aceptación.** Completar [8H](8H-VERIFICACION.es.md) con los recorridos y la corrida real autorizada. Retirar la cuenta y el rol temporales según la [guía de permisos](#identidades-y-límites). El cierre de RF-64 requiere la evidencia posterior al traslado.
