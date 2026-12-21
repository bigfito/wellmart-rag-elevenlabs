# RF-33 · Eliminar lo que el copiloto guarda de un cliente

[English](rf-33-borrado.md) · **Español (México)**

Derecho de eliminación (POL-PRIV-003) sobre las tres colecciones de memoria de MongoDB: `customer_memory`, `session` y `session_event`. Lo ejecuta un operador con [`scripts/eliminar-datos-cliente.ps1`](../scripts/eliminar-datos-cliente.ps1). El copiloto no tiene ninguna herramienta que lo invoque: una prueba recorre `src/main` y falla si alguna herramienta `@Tool` o código del servidor llega a la eliminación.

| Pieza | Papel |
|---|---|
| [`eliminar-datos-cliente.ps1`](../scripts/eliminar-datos-cliente.ps1) | Valida la petición y el destino, dirige las fases, mantiene el comprobante y traduce el resultado a un código de salida |
| [`10-eliminar-datos-cliente.js`](../data-models/mongodb-model/10-eliminar-datos-cliente.js) | Comprueba destino, identidad y alcance. Modos `conteo`, `bloqueo`, `captura`, `eliminacion`, `verificacion` y `liberacion` |
| [`05-consultas-memoria.js`](../data-models/mongodb-model/05-consultas-memoria.js) | Cerrojo por cliente, valla de los escritores y `eliminarDatosDeCliente`: la transacción, la titularidad y los reintentos |
| [`ExclusionBorradoCliente.java`](../src/main/java/cloud/bigfito/rag/repository/memoria/ExclusionBorradoCliente.java) | La misma valla en los escritores de la aplicación |

## Uso

Sin `-Confirmar` solo cuenta. El conteo incluye lo caducado que el TTL aún no retiró y el estado del cerrojo.

```powershell
.\scripts\eliminar-datos-cliente.ps1 -ClienteId 7
.\scripts\eliminar-datos-cliente.ps1 -ClienteId 7 -Confirmar 7 -Identidad wellmart_app
```

**Transición de la invocación local.** Hasta D0, `-ClienteId 7 -Confirmar 7` borraba como administrador del laboratorio. Ahora borrar exige siempre `-Identidad` con una cuenta restringida, y el lanzador pide su contraseña sin eco o la lee de la entrada estándar. En el laboratorio esa cuenta es `wellmart_app`, que ya tiene los permisos necesarios ([07-usuarios-y-roles.js](../data-models/mongodb-model/07-usuarios-y-roles.js)). El comando anterior termina con código 1 sin tocar nada. El conteo sigue funcionando como antes.

| Destino | Parámetros | Etiqueta para `-ConfirmarDestino` |
|---|---|---|
| Servicio `mongod` del Compose del laboratorio | ninguno | `local-compose/<base>`; no se pide con `wellmart` |
| Contenedor explícito | `-Contenedor <nombre> -Base wellmart_<sufijo>` | `local-contenedor:<nombre>/<base>` |
| Atlas | `-Perfil atlas -HostAtlas <cluster>.mongodb.net -Identidad <usuario> -Base <base>` | `atlas:<host>/<base>` |

- **Confirmación del destino.** Al borrar o liberar fuera del destino predeterminado, `-ConfirmarDestino` debe repetir la etiqueta exacta. Una confirmación explícita que no coincide se rechaza siempre, incluso con el destino predeterminado. El Compose y un contenedor llamado `compose` tienen etiquetas distintas.
- **Atlas.** La URI `mongodb+srv` se pide sin eco o se lee de la entrada estándar.
- **Secretos.** La URI y la contraseña nunca van en argumentos, en la salida ni en el comprobante. Solo viajan como variable de entorno heredada por el proceso de Docker, que las retira al terminar.

### Salidas

| Código | Significado | Qué hacer |
|---:|---|---|
| 0 | Conteo, eliminación verificada con el cerrojo liberado, verificación correcta o liberación correcta | Conservar el comprobante mientras lo exija la solicitud y después borrarlo |
| 1 | Petición, destino, identidad o comprobante rechazados. No se escribió nada | Corregir la petición |
| 2 | No se confirmó: `no_confirmado`, `concurrencia`, `propiedad_ajena`, `propiedad_incierta`, `bloqueado_por_otra` o `colision_coordinacion`. No se borró nada y el cerrojo propio, si se tomó, se liberó | Resolver la causa y repetir con una operación nueva |
| 3 | Borrado confirmado con la verificación o la liberación pendientes. **El cerrojo se mantiene** | **No repetir el borrado.** `-SoloVerificar` y, cuando quede verificado, `-LiberarBloqueo` |
| 4 | Se desconoce si se confirmó la transacción: respuesta ausente, ajena o contradictoria tras empezar a borrar. **El cerrojo se mantiene** | **No repetir el borrado.** `-SoloVerificar` primero |

Un reintento ciego no puede borrar dos veces. El cerrojo retenido pertenece a la operación anterior, así que un nuevo `-Confirmar` termina en `bloqueado_por_otra` (código 2) antes de capturar.

## Barreras antes de escribir

- **Cliente.** Entero positivo de 64 bits, sin espacios. La confirmación repite el mismo número.
- **Perfil y base.** `-Perfil` admite solo `local` o `atlas`. La base, solo `wellmart` o `wellmart_<sufijo>`.
- **Destinos ambiguos.** Se rechazan:
  - un host de Atlas o una URI en el perfil local, y `-Contenedor` en Atlas;
  - una URI que no sea `mongodb+srv`, que apunte a otro host u otra base, o con `directConnection`, `tls=false` o `tlsAllowInvalid*`;
  - nodos que no sean `*.mongodb.net` en Atlas, o que lo sean en local;
  - un destino sin replica set.
- **Contenedor y modelo.** Un contenedor explícito debe estar en ejecución y ser `mongodb/mongodb-community-server`. La base debe contener las tres colecciones del modelo.
- **Identidad restringida.** `bloqueo`, `captura`, `eliminacion` y `liberacion` exigen la identidad en ambos perfiles; en Atlas, siempre. La identidad autenticada debe coincidir exactamente. Su alcance efectivo, tomado de `connectionStatus` con `showPrivileges`, cumple dos condiciones:
  - Solo puede escribir (`insert`, `update`, `remove`) en las tres colecciones de memoria de la base de destino. Puede leer en otras colecciones concretas.
  - Se rechazan los privilegios de clúster o `anyResource`, sobre cualquier base o colección (comodines), la escritura en otra colección u otra base, la escritura o administración de toda una base y la administración de colecciones.

  Debe tener además lo necesario para cada modo. Si los privilegios no se pueden leer, se rechaza. No se requieren privilegios operativos adicionales: `wellmart_app` ya cumple.
- **Salida.** Una sola línea con conteos y estados, sin títulos, contenidos, URI ni credenciales. Solo la captura devuelve identificadores, y solo al lanzador.

## Exclusión de escrituras concurrentes

**Cerrojo por cliente.** Es un documento de `session_event` con `_id` y `session_id` `rf33-cerrojo-<cliente>`, tipo `RF33_CERROJO` y caducidad en el año 9999, así que el TTL nunca lo retira. Cumple el validador actual y ninguna lectura de la aplicación lo devuelve: todas filtran por el `session_id` de una conversación real o por eventos `MESSAGE` con texto. Lo toma el modo `bloqueo` **antes** de capturar y lo retira `liberacion`, solo para la misma operación (UUID).

**Valla de los escritores.** Todo escritor que crea o mueve datos de un cliente inserta y retira esa misma clave dentro de su propia transacción. Con el cerrojo confirmado, la inserción falla por clave duplicada y la escritura se rechaza (`ClienteEnEliminacionException` en Java, `cliente_en_eliminacion` en `05`). Si coincide con la adquisición del cerrojo, MongoDB detecta el conflicto de escritura y ordena ambas transacciones. Así cada escritura queda confirmada antes del cerrojo, y entonces está en la captura, o se rechaza. La valla no deja documentos.

| Escritor | Cubierto en |
|---|---|
| Alta de conversación con cliente (`save`, `saveIfAbsent`) | `MongoSessionRepository` y `crearSesion` |
| Reasignación de una conversación a otro cliente (`save`), que toca al cliente anterior y al nuevo | `MongoSessionRepository` |
| Eventos de una conversación con cliente (`appendEvent`, `appendEvents`) | `MongoSessionRepository` y `agregarEventos` |
| Alta de resumen y alta o reemplazo de dato, con o sin vector | `MongoMemoriaClienteRepository` y `guardarMemoria` |
| Conversación general sin cliente | No pasa por la valla |

`ponerTitulo` y `renovarUso` solo modifican documentos existentes: chocan con el borrado si coinciden y no pueden crear datos nuevos del cliente. Otro cliente sigue operando durante el cerrojo, porque cada cliente tiene su propia clave.

**Coordinación separada de los datos.**

- Los documentos de coordinación se distinguen por su tipo `RF33_CERROJO`. Toda operación sobre datos de conversación lo excluye: borrar eventos en RF-33, `delete` y el barrido de caducadas de `MongoSessionRepository`, conteos y verificación. Toda operación de coordinación lo exige: tomar, consultar, marcar y liberar el cerrojo.
- La valla solo retira el documento que ella misma insertó, de tipo `RF33_CERROJO` y estado `escritura`. La liberación exige además la operación.
- Antes de insertar la valla se mira la clave. Si un documento que no es un cerrojo ocupa `rf33-cerrojo-<cliente>`, por ejemplo un evento heredado con ese `_id`, no se interpreta ni se toca: escribir, bloquear o borrar ese cliente se detiene con `colision_coordinacion` (código 2). El caso requiere revisión manual.
- El prefijo `rf33-cerrojo-` queda reservado: no se admite como identificador de conversación ni de evento nuevo, ni en Java ni en `05`.
- Una conversación heredada cuyo identificador coincida con la clave de otro cliente se puede borrar sin afectar al cerrojo de ese otro cliente.

**Alcance frente a operaciones concurrentes.**

- Escrituras de la aplicación: ordenadas por la valla.
- Liberaciones o adquisiciones simultáneas: chocan con el marcado del cerrojo dentro de la transacción, que se repite y deja de verlo.
- Operaciones sobre un cliente: no tocan el cerrojo ni los eventos de otro, ni siquiera con identificadores coincidentes.
- Fuera del alcance: escrituras directas en la base, que se detectan (siguiente párrafo), y documentos heredados que ocupen el espacio reservado, que se rechazan por colisión.

**Dependencia identificada, no aplicada.** La separación física, con una colección propia para la coordinación, haría innecesaria la reserva de prefijo y la exclusión por tipo. Requiere cambiar el esquema (`04-memoria-colecciones-e-indices.js`), los roles (`07-usuarios-y-roles.js` y los roles de Atlas) y la preparación de Atlas: queda fuera de la reserva de P07 y es decisión de dirección.

**Escrituras directas.** Las que no pasan por la aplicación, como una consola de base de datos, no tocan la valla. La transacción las compara con lo confirmado por otros antes de confirmar y, si aparece algo del cliente, aborta con `concurrencia`. Si algo entra después, la verificación, hecha con el cerrojo aún puesto, lo trata como residuo (`no_capturados`) y deja la verificación pendiente. Nunca se certifica una purga con residuos.

**Recuperación tras una interrupción.** El cerrojo se mantiene activo por seguridad. La aplicación no puede escribir datos del cliente hasta que se resuelva el problema. Para resolverlo, se ejecuta `-SoloVerificar` con el comprobante y, cuando quede verificado, `-LiberarBloqueo` con el mismo comprobante e identidad. El conteo muestra la operación dueña de un cerrojo. Repetir `bloqueo` con la misma operación lo reanuda.

**Altas posteriores.** Tras liberar, una conversación o memoria nueva del cliente es legítima. La verificación la informa aparte (`altas_posteriores`) y no la cuenta como residuo. Los residuos son siempre los documentos capturados: conversaciones, memorias y eventos con un `session_id` capturado.

## Transacción y titularidad

La transacción usa `readConcern: snapshot` y `writeConcern: majority`. Antes de borrar, dentro de ella:

1. Exige y marca el cerrojo de la operación (`sin_bloqueo` si falta). Usada como biblioteca sin operación, toca la valla transitoria.
2. Toma las conversaciones que en esa instantánea son del cliente. Una conversación del cliente que no estaba capturada da `concurrencia`.
3. Comprueba cada referencia capturada:
   - si sigue siendo del cliente, se borra;
   - si existe con otro cliente o sin cliente, da `propiedad_ajena`;
   - si ya no existe pero quedan eventos con su `session_id`, la propiedad no se infiere y da `propiedad_incierta`;
   - si no existe y no tiene eventos, no hay nada que borrar.
4. Comprueba la **pertenencia de cada evento** a la conversación actual (véase el apartado siguiente). Un solo evento sin pertenencia demostrada da `propiedad_incierta`.
5. Borra las memorias del cliente, los eventos de las conversaciones verificadas como suyas y esas conversaciones, con el filtro de cliente repetido. Incluye lo caducado pendiente de TTL. Nunca borra un documento de coordinación.

Cualquiera de esos estados aborta antes de borrar nada. Una reasignación o un evento concurrente modifica la conversación y entra en conflicto con el borrado. La transacción se repite a partir de una nueva instantánea y detecta que la conversación pertenece a otro cliente. Hay hasta tres intentos ante `TransientTransactionError`. Si se desconoce el resultado de la confirmación, se vuelve a intentar y, si sigue sin saberse, el estado es `desconocido`.

### Pertenencia de los eventos

Que un evento tenga el `session_id` de una conversación del cliente no basta. Un identificador de conversación puede reutilizarse después de que la anterior caducara, y el TTL no retira a la vez la conversación y sus eventos. Un evento solo pertenece a la conversación actual si cumple las tres condiciones:

1. su `seq` es un entero de 1 a `last_seq` de la conversación, porque esos números los reserva la propia conversación al agregar eventos;
2. ese `seq` no se repite entre sus eventos;
3. su `timestamp` no es anterior a `created_at` de la conversación.

Si un evento no cumple alguna, la eliminación completa se detiene con `propiedad_incierta` (código 2). Nada se borra, nada se certifica y el cerrojo propio se libera. No se intenta adivinar a quién pertenece el evento. Puede corresponder a una conversación anterior con el mismo identificador, ya sea del mismo cliente o de otro.

**Dónde termina la garantía.**

- La evidencia procede de los propios documentos. Un historial escrito por la aplicación, que siempre reserva `seq` y renueva `last_seq` en la misma transacción, la cumple. Un historial manipulado fuera de la aplicación con números y fechas coherentes no se distinguiría del legítimo.
- La comprobación de fecha se basa en el reloj que puso cada marca. Si un evento legítimo lleva una marca anterior a la creación de su conversación (por ejemplo, por desfase de reloj), la eliminación se detiene: la conservación prevalece sobre el borrado, y el caso exige revisión manual.
- Los eventos huérfanos no capturados y los de conversaciones anónimas siguen sin poderse atribuir.

## Fases del lanzador y comprobante

1. **`bloqueo`.** Toma el cerrojo con un UUID nuevo de operación.
2. **`captura`.** Devuelve `session_id`, `_id` de memorias, conteos y la huella del destino real: SHA-256 del perfil, el nombre del replica set, los nodos y la base. Si es incoherente o ajena, se libera el cerrojo y no se borra nada.
3. **Comprobante.** Se crea en exclusiva (`CreateNew`) y queda abierto sin compartir escritura durante toda la corrida, de modo que nadie lo sustituye. La ruta se resuelve según la ubicación de PowerShell, la misma para validar y para escribir. Una colisión con un archivo creado entre la comprobación y la creación no sobrescribe nada: se libera el cerrojo y se sale con 1.
4. **`eliminando`.** Se anota antes de borrar.
5. **`eliminacion`.** Borra y verifica con el cerrojo puesto.
6. **Resultado.** Se guarda en el comprobante. Si guardarlo falla tras un borrado confirmado o incierto, la salida es 3 o 4 (nunca 2): el comprobante queda en `eliminando` con sus referencias y el cerrojo se mantiene. `-SoloVerificar` lo recupera sin un segundo borrado.
7. **`liberacion`.** Solo si quedó `verificado` o no se borró nada. En otro caso el cerrojo se retiene.

**Validación de respuestas.** Cada respuesta debe corresponder a la petición:

- una sola línea de resultado, con el mismo cliente, perfil, fase y base;
- un estado posible para esa fase;
- el código nativo del proceso, que se comprueba por separado y debe ser 0.

Antes de borrar, una respuesta ajena o contradictoria termina en 2 sin capturar ni borrar. Durante la eliminación, en 4: se conserva la incertidumbre, porque la transacción pudo haberse confirmado.

**Comprobante v2.** Contiene:

- `requisito` y `version`;
- la operación, el cliente, el perfil, la base y el destino;
- el ID real del contenedor y la huella del destino;
- la identidad;
- las referencias de conversaciones y memorias, con los conteos previos;
- el estado y el estado del cerrojo;
- el resultado y el historial de verificaciones;
- la `integridad`: SHA-256 de los campos fijos.

`-SoloVerificar` y `-LiberarBloqueo` rechazan, con código 1 y sin tocar el destino:

- un comprobante incompleto, de otra versión o con la integridad alterada;
- referencias repetidas, o cuyo número no coincide con lo capturado (por ejemplo, cero referencias con tres conversaciones);
- otro cliente, perfil, base o destino;
- otro contenedor real detrás del mismo destino.

La verificación también compara la huella del destino real y no certifica nada si difiere.

## Verificación posterior y cómo repetirla

La verificación se ejecuta por separado después de confirmar la transacción. Un fallo en ella no deshace ni repite el borrado: deja la verificación pendiente, con código 3.

- **Colecciones.** No debe quedar ninguna conversación ni memoria capturadas, ni ningún evento con un `session_id` capturado, aunque la conversación ya no exista. Con el cerrojo de la operación puesto, tampoco ningún dato del cliente sin capturar. Sin él, esos datos son altas posteriores.
- **Índices de búsqueda.** Se verifican, según el perfil:

| Perfil | Índices |
|---|---|
| `local` | `session_text_index`, `session_vector_index`, `memory_vector_index` |
| `atlas` | `session_text_index`, `session_autoembed_index`, `memory_autoembed_index` |

  - Para cada índice se intenta leer su estado (`listo`, `ausente`, `no_consultable`, `sin_permiso`). Hay un **control positivo**: un documento vigente de otro cliente que el índice debe encontrar con su propio texto o vector y su filtro.
  - El objetivo es que el cliente eliminado no devuelva ningún documento capturado ni, con el cerrojo puesto, ningún otro. En texto se usa `exists` sobre el título. En las vectoriales, el filtro por cliente devuelve sus documentos con cualquier consulta.
  - La espera está acotada por `-EsperaBusqueda` (60 s de forma predeterminada, máximo 600) y sondea cada 2 s. Con el control encontrado, el resultado es definitivo.
- **Sin control positivo.** Si no hay ningún otro cliente con datos (`sin_candidato`), el estado es `sin_control` y **la verificación queda pendiente**: que no queden documentos no demuestra que la búsqueda funcione. Lo mismo ocurre si el control no aparece dentro de la espera. En ese caso hay que verificar de nuevo cuando exista otro cliente, o repetir con un índice operativo. Repetir el borrado elimina cero y sigue pendiente por la misma causa: la idempotencia se conserva.
- **Diagnóstico.** Se informa a cuántas conversaciones hacen referencia los eventos huérfanos, sin contar los cerrojos. No se puede atribuir a nadie un evento huérfano que no se capturó.

Para repetir **solo** la verificación hay que usar el mismo cliente y destino con el comprobante. Nunca borra.

```powershell
.\scripts\eliminar-datos-cliente.ps1 -ClienteId 7 -SoloVerificar -Comprobante <ruta> [-Perfil atlas -HostAtlas <host> -Base <base> -Identidad <usuario>] [-EsperaBusqueda 120]
.\scripts\eliminar-datos-cliente.ps1 -ClienteId 7 -LiberarBloqueo -Comprobante <ruta> -Identidad <usuario> [mismo destino]
```

El comprobante es privado: contiene el número de cliente y los identificadores capturados. De forma predeterminada, se guarda en `%LOCALAPPDATA%\WellmartROC\rf33\`. Borrarlo cuando la solicitud quede cerrada.

## Evidencia

[Evidencia de cierre en `docs/evidencia-cierre/rf33/`](historico/evidencia-cierre/rf33/README.es.md).

| Entorno | Pruebas |
|---|---|
| Dobles, sin servidor | [`rf33.test.cjs`](../data-models/mongodb-model/tests/rf33.test.cjs), [`eliminar-datos-cliente.pruebas.ps1`](../scripts/tests/eliminar-datos-cliente.pruebas.ps1), [`rf33-laboratorio.pruebas.ps1`](../scripts/tests/rf33-laboratorio.pruebas.ps1), [`rf33-laboratorio.test.cjs`](../scripts/tests/rf33-laboratorio.test.cjs) (el arnés en Atlas y en local, con `mongosh --nodb` simulado) y las pruebas Java de los repositorios y de `ExclusionBorradoCliente` |
| Community 9.0.8 + mongot 1.79.1 aislado | [`rf33-laboratorio.ps1`](../scripts/tests/rf33-laboratorio.ps1) |
| Atlas desechable | Ensayo de dirección del 16 de diciembre de 2026 en el M10, con la base desechable y clientes sintéticos: apartado siguiente y agregados en el [índice de evidencias](historico/evidencia-cierre/rf33/README.es.md#atlas) |

El laboratorio Community crea una red interna, volúmenes y contenedores con una etiqueta de ejecución de 128 bits. Antes de crear nada comprueba que ningún nombre previsto existe; si alguno existe, se detiene sin crear ni borrar. Registra cada recurso por su ID inmutable cuando la creación se comprueba, y detecta también un `volume create` que reutiliza en silencio un volumen existente. Al terminar retira solo lo suyo, por ID y tras comprobar de nuevo la propiedad. Los volúmenes anónimos salen con su contenedor o, si quedan, solo cuando los montaba un contenedor propio, llevan la marca de anónimo y ya nadie los usa. Nunca retira por coincidencia de nombre ni por diferencia de inventario. No publica puertos, no usa la configuración predeterminada de Compose ni lee credenciales del usuario.

## Ensayo en Atlas desechable

Lo ejecuta el director, o quien tenga la autorización. P07 no opera sobre Atlas. El objetivo es comprobar los mismos criterios en el M10 con la base desechable `wellmart_prueba` y clientes sintéticos.

**Estado.** Dirección ejecutó el ensayo el 16 de diciembre de 2026, entre las 18:05 y las 18:14 (UTC−6), sobre la revisión del ensayo de integración, con las mismas entradas funcionales que la revisión vigente. Con él acreditó P07.3 y P07.4. La integración en la rama de cierre sigue pendiente de dirección. Las primeras entregas son históricas: el ensayo ya no está suspendido ni pendiente. Este apartado distingue lo observado en el M10 de lo comprobado solo con dobles.

### Autorizaciones y permisos que faltan

1. Autorización del responsable para escribir y borrar en `wellmart_prueba` del M10. En `wellmart` solo se permite leer conteos agregados.
2. Una identidad de aprovisionamiento para crear las colecciones e índices de `wellmart_prueba` con `04` en modo `atlas_autoembed`, y para dar de alta y retirar el rol y el usuario temporales.
3. Rol personalizado temporal `wellmart_rf33_ensayo`, sobre las tres colecciones de memoria de `wellmart_prueba`: `find`, `insert`, `update`, `remove` y `listSearchIndexes`. Nada más: el verificador rechaza cualquier escritura fuera de esas colecciones, los comodines y los privilegios de clúster. Usuario temporal del mismo nombre con ese rol.
4. La IP del equipo del ensayo en la lista de acceso. La imagen local `mongodb/mongodb-community-server:9.0.8-ubi9`, que solo aporta `mongosh`.

### Arnés en Atlas

[`rf33-laboratorio.js`](../scripts/tests/rf33-laboratorio.js) se ejecuta con `mongosh --nodb`. En el perfil `atlas` nunca lee `db` ni abre una conexión de respaldo: con `--nodb`, leer `db`, incluso con `typeof`, lanza `SHAPI-10004`.

| Variable | Contenido |
|---|---|
| `RF33_LAB_PERFIL` · `RF33_LAB_BASE` | `atlas` · `wellmart_prueba`, la única base admitida |
| `RF33_LAB_URI` | URI `mongodb+srv` del usuario temporal. Obligatoria. Sale del entorno antes de cualquier comprobación |
| `RF33_LAB_HOST` | DNS SRV del clúster. La URI debe apuntar a él |
| `RF33_LAB_IDENTIDAD` | El usuario temporal, que debe ser la identidad autenticada |
| `RF33_LAB_CORRIDA` | UUID nuevo por ensayo, obligatorio en todos los pasos salvo `huella`. De él salen la marca de procedencia de los documentos, las operaciones de los cerrojos de `casos` y la vinculación de las referencias |
| `RF33_LAB_FASE`, `RF33_LAB_REFERENCIA` y `RF33_LAB_ESPERA` | Para `evidencia` (apartado siguiente) |

Antes de cualquier paso, el arnés comprueba:

- la URI, con las mismas reglas de 10: `mongodb+srv`, el host indicado, ninguna otra base, sin `directConnection` ni TLS desactivado;
- un replica set con todos sus nodos en `*.mongodb.net` y la base efectiva;
- la identidad autenticada y su alcance, con la regla de 10: escritura solo en las tres colecciones de `wellmart_prueba`, sin comodines ni privilegios de clúster;
- los permisos necesarios para el paso.

Si alguna comprobación falla, se detiene sin escribir. Un fallo solo muestra el nombre del error, nunca la URI ni la contraseña.

El perfil local rechaza una URI, un host o una identidad de Atlas, y también una conexión cuyos nodos sean de Atlas. En Atlas no se admiten `buscar`, `usuarios`, `soltar_indice` ni `retraso`.

En `casos`, la verificación con 10 recibe el perfil, el host, la identidad y la misma conexión autenticada del arnés. Así no cae en la ruta local ni abre una segunda conexión. Si 10 rechaza la verificación, por autorización, identidad o alcance, o hay un fallo de conexión, los casos se detienen. La salida da la fase y libera solo los cerrojos de la corrida, nunca otros. Las huellas de los casos ignoran lo caducado, que el TTL puede retirar entre dos lecturas.

**Índices con la identidad restringida.** Son dos observaciones distintas, y no hace falta ampliar ningún permiso:

- Al enumerar los índices, la identidad restringida puede recibir `sin_permiso` y, aun así, consultarlos. La evidencia acepta un índice con listado `sin_permiso` solo si la búsqueda funciona y B aparece como control positivo.
- Que los tres índices estén `READY` y consultables lo comprueba la identidad de aprovisionamiento en el paso 1.

### Protocolo de evidencia

`evidencia` solo lee. Busca por cliente, con el filtro de cliente y de vigencia, en los tres índices del perfil: `session_text_index`, `session_autoembed_index` y `memory_autoembed_index` en Atlas. Cuenta además cada grupo de documentos en las tres colecciones.

| Fase | Búsquedas, en cada índice | Colecciones |
|---|---|---|
| `antes` | A y B encuentran documentos | A y B tienen datos vigentes en las tres colecciones |
| `despues` | A da cero y B encuentra lo mismo que en la referencia | Ningún documento de A, ni vigente ni caducado. B y los datos no vinculados con el mismo conteo y la misma huella |
| `sin_cambios` | A y B encuentran lo mismo que en la referencia | Todos los grupos iguales a la referencia |

- **Control positivo.** B es el control. Si B no aparece en un índice (`sin_control`), un cero de A no demuestra nada y la evidencia queda pendiente, también en la fase `antes`.
- **Espera y retraso.** La espera está acotada por `RF33_LAB_ESPERA` (120 s de forma predeterminada, máximo 600) y sondea cada 2 s, porque mongot indexa y retira de forma asíncrona.
- **Estados por índice.** Se informan los sondeos, los segundos y el estado: `ok`, `indisponible` (ausente, no consultable, en construcción o con error), `sin_control`, `sin_resultados`, `con_resultados`, `cambio` o `control_cambiado`. Un índice indisponible nunca se toma como ausencia.
- **Caducidad.** La huella solo incluye lo vigente y lo caducado se cuenta aparte. Así, que el TTL retire lo vencido de A no parece un cambio. Después del borrado se exige cero también en lo caducado.
- **Procedencia.** Si un grupo de cliente sintético tiene documentos sin la marca de la corrida, la evidencia queda pendiente.
- **Referencia.** `referencia` (versión 2) es la entrada `RF33_LAB_REFERENCIA` de las fases `despues` y `sin_cambios`. Contiene:
  - conteos, huellas truncadas y búsquedas;
  - la huella opaca del destino efectivo: SHA-256 del perfil, el replica set, los nodos y la base;
  - la huella opaca de la corrida;
  - una integridad HMAC-SHA256 calculada con la corrida como clave sobre una serialización de claves ordenadas, así que reordenarlas no la invalida.

  Ninguna de las dos huellas lleva datos de conexión ni identificadores sin procesar.
- **Rechazo de la referencia.** Se rechaza, sin escribir nada, si está ausente, incompleta o es de otra versión; si es de otro destino, aunque sea otro clúster con el mismo perfil y base; si es de otra corrida; o si está manipulada.
- **Resultado.** El estado es `ok` o `pendiente` y lleva sus motivos. La salida incluye el momento UTC y los segundos totales. Sin títulos, contenidos ni identificadores.

`conciliar` también solo lee. Cuenta:

- los documentos del inventario del arnés, buscados por `_id` exacto y con la marca de la corrida (`conocidos`);
- los del inventario con otra procedencia (`otra_corrida`);
- los restos desconocidos: con prefijo `lab-`, con un cliente sintético o con la marca pero fuera del inventario;
- los cerrojos, clasificados en propios de la corrida, inciertos o ajenos.

| Estado | Significado |
|---|---|
| `limpio` | No queda nada del arnés |
| `residuos` | Solo quedan documentos o cerrojos propios de la corrida |
| `propiedad_incierta` | Hay restos desconocidos, documentos del inventario de otra corrida, un cerrojo de un cliente sintético que no es de la corrida o un documento ajeno en su clave |
| `cerrojos_ajenos` | Hay cerrojos de otros clientes |

`sembrar` exige `limpio`. `casos` exige la siembra de C a G intacta, con la marca de la corrida y sin cerrojos. En los dos casos, si no se cumple, se detiene sin escribir.

La prueba de regresión M-01 comprueba el texto literal de la siguiente regla de seguridad.

`limpiar` se detiene sin tocar nada ante `propiedad_incierta` o `cerrojos_ajenos`: no libera, no actualiza y no borra, y termina con estado `detenido` y error. Si puede seguir:

- libera solo los cerrojos de su corrida;
- retira el inventario por `_id` exacto y con la marca de la corrida, sin comodines;
- termina con error si la base no queda `limpio`.

Repetirla retira cero. Nunca libera ni borra un cerrojo ajeno.

### Procedencia y sus límites

| Qué se comprueba | Qué depende de una base vacía con un único escritor |
|---|---|
| Cada documento que crea el arnés lleva la marca de su corrida, que es una huella de `RF33_LAB_CORRIDA`: en `metadata.principal_name` (conversaciones), `metadata.approved_by` (memorias) o `payload.rf33_lab` (eventos). Son campos del esquema actual | La marca y la corrida son datos ordinarios: quien escriba en `wellmart_prueba` y conozca la corrida puede imitarlos. La corrida se trata como un dato privado del ensayo |
| Un `_id` del inventario sin la marca de la corrida no se atribuye a ella (`otra_corrida`) y detiene la limpieza. La retirada filtra por `_id` y por marca | Los `_id` del arnés son fijos. Dos corridas a la vez en la misma base chocan: la siembra exige `limpio`, pero dos siembras simultáneas pueden mezclarse. En ese caso `conciliar` lo muestra como propiedad incierta y nadie retira nada |
| Las referencias solo valen en el mismo destino efectivo y en la misma corrida, con su integridad | La huella del destino incluye los nodos: si Atlas los cambia (mantenimiento o escalado), las referencias anteriores se rechazan y hay que repetir la evidencia previa. En caso de falla, se bloquea la operación |
| Los cerrojos de `casos` llevan una operación derivada de la corrida, y solo esa corrida los libera | En local sin `RF33_LAB_CORRIDA` se usa una corrida fija: el laboratorio Community crea una base nueva y exclusiva con un único escritor |

### Pasos

Preparar una carpeta temporal con `05-consultas-memoria.js`, `10-eliminar-datos-cliente.js` y `scripts/tests/rf33-laboratorio.js`, y una carpeta privada para los comprobantes, fuera del repositorio. Ejecutar todo desde la raíz del repositorio, en una consola interactiva de PowerShell. El modo `atlas` del arnés está probado con dobles, y dirección lo ejecutó con `mongosh` real en el ensayo del 16 de diciembre. Las comprobaciones de la guía (`Confirm-Rf33*`) solo se han probado con dobles.

**Manejo privado de la URI.**

- El arnés la recibe en `RF33_LAB_URI`, que fija `Set-Rf33UriPrivada` pidiéndola sin eco.
- Cada comando del lanzador vuelve a pedir la misma URI sin eco.
- No va nunca en argumentos ni en un archivo, y no se redirige al lanzador.
- Al terminar, o tras una parada, se retiran del entorno `RF33_LAB_URI` y `RF33_LAB_CORRIDA`.

Configuración (no se conecta a nada):

```powershell
$carpeta = "<carpeta temporal>"
$privada = "<carpeta privada de comprobantes>"
$env:RF33_LAB_HOST = '<host>'
$env:RF33_LAB_IDENTIDAD = 'wellmart_rf33_ensayo'
$env:RF33_LAB_CORRIDA = [guid]::NewGuid().ToString()
$atlas = @{ Perfil = 'atlas'; HostAtlas = $env:RF33_LAB_HOST; Base = 'wellmart_prueba'; Identidad = $env:RF33_LAB_IDENTIDAD }
function Set-Rf33UriPrivada {
    $segura = Read-Host 'URI mongodb+srv del usuario temporal' -AsSecureString
    $puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($segura)
    try { $env:RF33_LAB_URI = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero) }
}
function Invoke-Rf33Atlas([string]$Paso, [hashtable]$Extra = @{}) {
    foreach ($k in $Extra.Keys) { Set-Item -Path "env:$k" -Value $Extra[$k] }
    try {
        $salida = @(docker run --rm -i --network bridge --entrypoint mongosh -e RF33_LAB_PASO=$Paso -e RF33_LAB_BASE=wellmart_prueba -e RF33_LAB_PERFIL=atlas -e RF33_LAB_URI -e RF33_LAB_HOST -e RF33_LAB_IDENTIDAD -e RF33_LAB_CORRIDA -e RF33_LAB_FASE -e RF33_LAB_ESPERA -e RF33_LAB_REFERENCIA -v "${carpeta}:/rf33:ro" mongodb/mongodb-community-server:9.0.8-ubi9 --nodb --quiet /rf33/rf33-laboratorio.js 2>&1)
        $codigo = $LASTEXITCODE
    } finally {
        foreach ($k in $Extra.Keys) { Remove-Item -Path "env:$k" -ErrorAction SilentlyContinue }
    }
    $linea = @($salida | ForEach-Object { "$_" } | Where-Object { $_ -like 'LAB_RF33=*' }) | Select-Object -Last 1
    [pscustomobject]@{ Codigo = $codigo; Resultado = $(if ($linea) { $linea.Substring(9) | ConvertFrom-Json }) }
}
function Get-Rf33Referencia($R) { $R.Resultado.referencia | ConvertTo-Json -Compress -Depth 6 }
function Confirm-Rf33Arnes($R, [string]$Estado, [string]$Paso) {
    if ($R.Codigo -ne 0 -or $null -eq $R.Resultado -or ($Estado -and $R.Resultado.estado -ne $Estado)) {
        throw "Paso ${Paso}: el arnés respondió '$($R.Resultado.estado)' con código $($R.Codigo); se esperaba '$Estado'. Parar y conciliar con la misma corrida."
    }
}
function Confirm-Rf33Lanzador([int]$Esperado, [string]$Paso) {
    if ($LASTEXITCODE -ne $Esperado) {
        throw "Paso ${Paso}: el lanzador salió con $LASTEXITCODE; se esperaba $Esperado. Parar, no repetir el borrado y seguir la tabla de paradas."
    }
}
function ConvertTo-Rf33Utc($Valor) {
    if ($Valor -is [datetime]) { return $Valor.ToUniversalTime() }
    [DateTime]::Parse([string]$Valor, [Globalization.CultureInfo]::InvariantCulture, ([Globalization.DateTimeStyles]::AdjustToUniversal -bor [Globalization.DateTimeStyles]::AssumeUniversal))
}
function Get-Rf33Verificaciones([string]$Ruta) {
    if (-not (Test-Path -LiteralPath $Ruta)) { throw 'Paso 12: falta el comprobante del paso 8. Parar.' }
    @(([IO.File]::ReadAllText($Ruta, [Text.Encoding]::UTF8) | ConvertFrom-Json).verificaciones | Where-Object { $null -ne $_ }).Count
}
# Paso 12: cada fuente debe nombrar una sola vez cada índice obligatorio. Se cuentan los registros de cada
# nombre exacto (con mayúsculas y minúsculas), no el total de filas, así que el orden de las filas no cuenta.
$Rf33IndicesSesion = @('session_text_index', 'session_autoembed_index')
function Get-Rf33Registros($Filas, [string]$Campo, [string]$Nombre) { @($Filas | Where-Object { $null -ne $_ -and $_.$Campo -ceq $Nombre }) }
function Test-Rf33UnaVez($Filas, [string]$Campo, [string[]]$Nombres, [ref]$Detalle) {
    $Detalle.Value = ($Nombres | ForEach-Object { "${_}: $(@(Get-Rf33Registros $Filas $Campo $_).Count)" }) -join ', '
    @($Nombres | Where-Object { @(Get-Rf33Registros $Filas $Campo $_).Count -ne 1 }).Count -eq 0
}
# Paso 12, lanzador: salida 3 con una verificación nueva de este intento y una sola causa, el índice de memoria.
function Confirm-Rf33Paso12Lanzador([string]$Ruta, [int]$Previas, [datetime]$Inicio) {
    $codigo = $LASTEXITCODE
    if ($codigo -ne 3) { throw "Paso 12: el lanzador salió con $codigo; se esperaba 3 (verificación pendiente). Parar; no repetir el borrado." }
    $recibo = [IO.File]::ReadAllText($Ruta, [Text.Encoding]::UTF8) | ConvertFrom-Json
    $verificaciones = @($recibo.verificaciones | Where-Object { $null -ne $_ })
    # La verificación nueva se identifica por su momento, no por su posición en la lista.
    $nuevas = @($verificaciones | Where-Object { $_.momento -and (ConvertTo-Rf33Utc $_.momento) -ge $Inicio.ToUniversalTime() })
    if ($verificaciones.Count -ne ($Previas + 1) -or $nuevas.Count -ne 1) {
        throw 'Paso 12: el comprobante no registra una verificación nueva de este intento (rechazo de identidad, respuesta inválida o error). Parar; no repetir el borrado.'
    }
    $nueva = $nuevas[0]
    if ($recibo.estado -ne 'verificacion_pendiente' -or $nueva.estado -ne 'verificacion_pendiente') { throw 'Paso 12: el comprobante no quedó en verificacion_pendiente. Parar; no repetir el borrado.' }
    if ($recibo.bloqueo -ne 'liberado') { throw 'Paso 12: el cerrojo del comprobante no está liberado. Parar y seguir la recuperación del lanzador.' }
    $indices = @($nueva.verificacion.indices)
    $detalle = ''
    if (-not (Test-Rf33UnaVez $indices 'indice' ($Rf33IndicesSesion + 'memory_autoembed_index') ([ref]$detalle))) {
        throw "Paso 12: el comprobante no identifica cada índice una sola vez ($detalle). Parar; no repetir el borrado."
    }
    $motivos = @($nueva.verificacion.motivos | Where-Object { $_ })
    $memoria = (Get-Rf33Registros $indices 'indice' 'memory_autoembed_index')[0]
    $sesionOk = @($Rf33IndicesSesion | Where-Object { (Get-Rf33Registros $indices 'indice' $_)[0].estado -eq 'ok' })
    if ($motivos.Count -ne 1 -or $motivos[0] -ne 'memory_autoembed_index: indisponible' -or $memoria.estado -ne 'indisponible' -or $sesionOk.Count -ne 2) {
        throw "Paso 12: la salida 3 tiene otra causa ($($motivos -join '; ')). Parar; no repetir el borrado."
    }
}
# Paso 12, arnés: siempre pendiente. Memoria indisponible, o sin_control solo si todo lo demás lo corrobora,
# incluida la confirmación independiente del aprovisionador. Devuelve la variante admitida.
function Confirm-Rf33Paso12Arnes($R, [string]$RefDespues, $Confirmacion, $MomentoDespues) {
    $e = $R.Resultado
    if ($R.Codigo -ne 0 -or $null -eq $e -or $e.estado -ne 'pendiente') { throw "Paso 12: la evidencia del arnés debe quedar pendiente; respondió '$($e.estado)' con código $($R.Codigo). Parar y conciliar." }
    if ($e.colecciones.estado -ne 'ok') { throw 'Paso 12: las colecciones no quedaron ok. Parar y conciliar.' }
    $ref = $RefDespues | ConvertFrom-Json
    foreach ($k in 's', 'e', 'm') {
        $actual = $e.colecciones.grupos.b.$k
        $previo = $ref.grupos.b.$k
        if ($null -eq $actual -or $null -eq $previo -or $actual.n -ne $previo.n -or $actual.h -ne $previo.h) { throw 'Paso 12: B no conserva sus datos o huellas. Parar y conciliar.' }
    }
    $indices = @($e.busquedas.indices)
    $detalle = ''
    if (-not (Test-Rf33UnaVez $indices 'indice' $Rf33IndicesSesion ([ref]$detalle))) { throw "Paso 12: los índices de sesión no siguen operativos, cada uno una sola vez ($detalle). Parar y conciliar." }
    $sesion = @($Rf33IndicesSesion | ForEach-Object { (Get-Rf33Registros $indices 'indice' $_)[0] } | Where-Object { $_.estado -eq 'ok' -and $_.b -gt 0 })
    if ($sesion.Count -ne 2) { throw 'Paso 12: los índices de sesión no siguen operativos. Parar y conciliar.' }
    $memoria = @(Get-Rf33Registros $indices 'indice' 'memory_autoembed_index')
    if ($memoria.Count -ne 1) { throw "Paso 12: la evidencia del arnés no tiene exactamente un registro del índice de memoria ($($memoria.Count)). Parar y conciliar." }
    $m = $memoria[0]
    if ($m.estado -eq 'indisponible') { return 'indisponible' }
    if ($m.estado -ne 'sin_control') { throw "Paso 12: estado inesperado del índice de memoria ($($m.estado)). Parar y conciliar." }
    if ($m.listado -ne 'sin_permiso') { throw 'Paso 12: sin_control solo se admite con listado sin_permiso. Parar y conciliar.' }
    if ($m.a -ne 0 -or $m.b -ne 0) { throw 'Paso 12: sin_control exige A=0 y B=0 en memoria. Parar y conciliar.' }
    if (-not ($ref.busquedas.memory_autoembed_index.b -gt 0)) { throw 'Paso 12: B no era positivo en memoria antes de retirar el índice. Parar y conciliar.' }
    if ($null -eq $Confirmacion) { throw 'Paso 12: falta la confirmación independiente del aprovisionador. Parar; un cero no demuestra la ausencia.' }
    if ($Confirmacion.fuente -ne 'aprovisionador') { throw 'Paso 12: la confirmación no procede del aprovisionador. Parar.' }
    if ($Confirmacion.base -ne 'wellmart_prueba' -or $Confirmacion.host -ne $env:RF33_LAB_HOST) { throw 'Paso 12: la confirmación del aprovisionador es de otro destino. Parar.' }
    $momento = ConvertTo-Rf33Utc $Confirmacion.momento
    if ($momento -le (ConvertTo-Rf33Utc $MomentoDespues) -or $momento -gt [DateTime]::UtcNow) { throw 'Paso 12: la confirmación del aprovisionador no es de este recorrido. Parar.' }
    $listados = @($Confirmacion.indices | Where-Object { $null -ne $_ })
    $ausentes = @($Confirmacion.ausentes | Where-Object { $null -ne $_ } | ForEach-Object { "$_" })
    $ausenciasMemoria = @($ausentes | Where-Object { $_ -ceq 'memory_autoembed_index' }).Count
    if ($ausenciasMemoria -eq 0 -or @(Get-Rf33Registros $listados 'nombre' 'memory_autoembed_index').Count -gt 0) { throw 'Paso 12: la confirmación del aprovisionador no acredita la ausencia de memory_autoembed_index. Parar.' }
    if ($ausenciasMemoria -ne 1) { throw "Paso 12: la confirmación del aprovisionador no acredita la ausencia de memory_autoembed_index una sola vez ($ausenciasMemoria registros). Parar." }
    foreach ($n in $Rf33IndicesSesion) { if ($ausentes -ccontains $n) { throw "Paso 12: la confirmación del aprovisionador es contradictoria: declara ausente $n. Parar." } }
    foreach ($n in $ausentes) { if (@(Get-Rf33Registros $listados 'nombre' $n).Count -gt 0) { throw "Paso 12: la confirmación del aprovisionador es contradictoria: $n figura listado y ausente. Parar." } }
    $detalle = ''
    if (-not (Test-Rf33UnaVez $listados 'nombre' $Rf33IndicesSesion ([ref]$detalle))) { throw "Paso 12: la confirmación no muestra operativos los dos índices restantes, cada uno una sola vez ($detalle). Parar." }
    $operativos = @($Rf33IndicesSesion | ForEach-Object { (Get-Rf33Registros $listados 'nombre' $_)[0] } | Where-Object { $_.estado -ceq 'READY' -and $_.consultable -eq $true })
    if ($operativos.Count -ne 2) { throw 'Paso 12: la confirmación no muestra operativos los dos índices restantes. Parar.' }
    'sin_control_corroborado'
}
```

Recorrido. Se ejecuta un comando a la vez: cada `Confirm-Rf33*` detiene el recorrido si la respuesta no es la esperada.

```powershell
# RF-33 · recorrido en Atlas (pasos 3 a 13; 0 a 2 y las barreras del 6, aparte)
Set-Rf33UriPrivada
$comprobanteA = "$privada\comprobante-a.json"
$comprobanteA2 = "$privada\comprobante-a-2.json"
# Paso 3: conciliar
$r = Invoke-Rf33Atlas conciliar; Confirm-Rf33Arnes $r 'limpio' '3'
# Paso 4: sembrar
$r = Invoke-Rf33Atlas sembrar; Confirm-Rf33Arnes $r $null '4'
# Paso 5: evidencia previa y conteos de A y B
$antes = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'antes'; RF33_LAB_ESPERA = '300' }; Confirm-Rf33Arnes $antes 'ok' '5'
$refAntes = Get-Rf33Referencia $antes
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910071; Confirm-Rf33Lanzador 0 '5'
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910072; Confirm-Rf33Lanzador 0 '5'
# Paso 6: tras las barreras de la tabla (todas con código 1), nada cambió
$r = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'sin_cambios'; RF33_LAB_REFERENCIA = $refAntes }; Confirm-Rf33Arnes $r 'ok' '6'
# Paso 7 (opcional): fallos, titularidad y exclusión
$r = Invoke-Rf33Atlas casos; Confirm-Rf33Arnes $r 'completado' '7'
if ($r.Resultado.casos.altas_bloqueadas.perfil_verificacion -ne 'atlas' -or $r.Resultado.casos.posterior.perfil_verificacion -ne 'atlas') { throw 'Paso 7: la verificación con 10 no usó el perfil atlas. Parar y conciliar.' }
# Paso 8: borrar A
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910071 -Confirmar 910071 -ConfirmarDestino "atlas:$($atlas.HostAtlas)/$($atlas.Base)" -Comprobante $comprobanteA -EsperaBusqueda 120; Confirm-Rf33Lanzador 0 '8'
# Paso 9: evidencia posterior
$despues = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'despues'; RF33_LAB_REFERENCIA = $refAntes; RF33_LAB_ESPERA = '300' }; Confirm-Rf33Arnes $despues 'ok' '9'
$refDespues = Get-Rf33Referencia $despues
# Paso 10: repetir con otro comprobante: cero eliminados
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910071 -Confirmar 910071 -ConfirmarDestino "atlas:$($atlas.HostAtlas)/$($atlas.Base)" -Comprobante $comprobanteA2 -EsperaBusqueda 120; Confirm-Rf33Lanzador 0 '10'
$r = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'sin_cambios'; RF33_LAB_REFERENCIA = $refDespues }; Confirm-Rf33Arnes $r 'ok' '10'
# Paso 11: solo verificar, con el comprobante original y el mismo destino e identidad
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910071 -SoloVerificar -Comprobante $comprobanteA -EsperaBusqueda 120; Confirm-Rf33Lanzador 0 '11'
$r = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'sin_cambios'; RF33_LAB_REFERENCIA = $refDespues }; Confirm-Rf33Arnes $r 'ok' '11'
# Paso 12 (opcional): antes, el aprovisionador retira memory_autoembed_index y, desde su propia consola,
# deja confirmacion-paso12.json en la carpeta privada (ver «Paso 12: tres fuentes de evidencia»)
$previas12 = Get-Rf33Verificaciones $comprobanteA; $inicio12 = [DateTime]::UtcNow
.\scripts\eliminar-datos-cliente.ps1 @atlas -ClienteId 910071 -SoloVerificar -Comprobante $comprobanteA -EsperaBusqueda 10; Confirm-Rf33Paso12Lanzador $comprobanteA $previas12 $inicio12
$r = Invoke-Rf33Atlas evidencia @{ RF33_LAB_FASE = 'sin_cambios'; RF33_LAB_REFERENCIA = $refDespues; RF33_LAB_ESPERA = '10' }
$rutaConfirmacion12 = "$privada\confirmacion-paso12.json"
$confirmacion12 = if (Test-Path -LiteralPath $rutaConfirmacion12) { [IO.File]::ReadAllText($rutaConfirmacion12, [Text.Encoding]::UTF8) | ConvertFrom-Json } else { $null }
$variante12 = Confirm-Rf33Paso12Arnes $r $refDespues $confirmacion12 $despues.Resultado.momento
# Paso 13: limpieza y conciliación final
$r = Invoke-Rf33Atlas limpiar; Confirm-Rf33Arnes $r 'limpio' '13'
$r = Invoke-Rf33Atlas conciliar; Confirm-Rf33Arnes $r 'limpio' '13'
Remove-Item -Path env:RF33_LAB_URI, env:RF33_LAB_CORRIDA -ErrorAction SilentlyContinue
```

| # | Paso | Comando o acción | Control que debe cumplirse |
|---:|---|---|---|
| 0 | Inventario previo | Conteos de las tres colecciones en `wellmart` y en `wellmart_prueba`. Índices de búsqueda | Anotar los conteos de `wellmart` |
| 1 | Aprovisionar | `WELLMART_VECTOR_MODE=atlas_autoembed`, `WELLMART_DB=wellmart_prueba`, `04` con la identidad de aprovisionamiento | Los tres índices `READY` y consultables, comprobados con esa identidad |
| 2 | Identidad temporal | Crear el rol y el usuario anteriores | — |
| 3 | Conciliar | Recorrido | `limpio`. En otro caso no se siembra |
| 4 | Sembrar | Recorrido | Código 0. Clientes sintéticos A=910071 a G=910077, conversación anónima y evento huérfano, con la marca de la corrida |
| 5 | Evidencia previa | Recorrido: `evidencia antes` y conteo de A y de B con `@atlas` | `ok`: A y B encontrados en los tres índices y con datos vigentes en las tres colecciones, sin cerrojos ni documentos de otra procedencia. Conteos con código 0 |
| 6 | Barreras | Lanzador con `@atlas -ClienteId 910071 -Confirmar 910071` y, cada vez, un fallo distinto: `-ConfirmarDestino` de otra base o contradictorio, otro `-HostAtlas`, `-Identidad wellmart_app` y una URI con `directConnection=true`. Después, la evidencia `sin_cambios` del recorrido | Código 1 en todos. Evidencia `ok` |
| 7 | Fallos, titularidad y exclusión (opcional) | Recorrido: `casos` | `completado` y `perfil_verificacion` igual a `atlas` en E y en G. Fallos: `no_confirmado` con huella idéntica. Reasignada: `propiedad_ajena`. Huérfana: `propiedad_incierta`. Escritor bloqueado: `rechazado`. Carrera directa: `concurrencia`. Sin cerrojo: `sin_bloqueo`. Altas posteriores mayor o igual que 1. Cero cerrojos |
| 8 | Borrar A | Recorrido: lanzador con `@atlas`, `-ClienteId 910071 -Confirmar 910071`, `-ConfirmarDestino atlas:<host>/wellmart_prueba`, el comprobante A y `-EsperaBusqueda 120` | Código 0, `verificado` y cerrojo `liberado`. Los tres índices `ok`, con control encontrado y 0 capturados. Anotar los segundos |
| 9 | Evidencia posterior | Recorrido: `evidencia despues` con la referencia del paso 5 | `ok`: A en cero en los tres índices y en las tres colecciones, también lo caducado. B encontrado como antes, con el mismo conteo y huella. Datos no vinculados iguales. Sin cerrojos |
| 10 | Repetir | Recorrido: el paso 8 con el comprobante A2 y la evidencia `sin_cambios` con la referencia del paso 9 | Código 0 y cero eliminados. Evidencia `ok` |
| 11 | Solo verificar | Recorrido: lanzador con `@atlas -ClienteId 910071 -SoloVerificar`, el comprobante A original y `-EsperaBusqueda 120`. Después, la evidencia `sin_cambios` | Código 0. Evidencia `ok` |
| 12 | Índice no disponible (opcional) | El aprovisionador retira `memory_autoembed_index` y deja su confirmación. Después, recorrido: el paso 11 con `-EsperaBusqueda 10` y la evidencia `sin_cambios` con `RF33_LAB_ESPERA = '10'` | En cada fuente, exactamente un registro por índice obligatorio. Lanzador: código 3 con una verificación nueva de este intento, `verificacion_pendiente`, cerrojo liberado y como único motivo `memory_autoembed_index: indisponible`. Arnés: `pendiente`, colecciones `ok`, B igual a la referencia del paso 9, índices de sesión `ok`, y memoria `indisponible` o `sin_control` corroborado por el aprovisionador. Ver el apartado siguiente |
| 13 | Limpieza | Recorrido: `limpiar` y `conciliar` con la misma corrida. Retirar el usuario y el rol temporales, y los índices o colecciones de ensayo | `limpio` en las dos. Conteos de `wellmart` iguales al paso 0. Comprobantes y carpeta privada borrados |

**Paso 12: tres fuentes de evidencia.** El paso 12 se juzga con tres evidencias distintas, que no se sustituyen entre sí:

| Fuente | Qué aporta | Qué se exige |
|---|---|---|
| Lanzador con `-SoloVerificar` | La salida y el comprobante del paso 8 | Código 3 y, en el comprobante, una verificación nueva de este intento: una más que antes del comando y una sola con momento posterior a su inicio, sea cual sea su posición en la lista. En ella, un único registro de cada uno de los tres índices. Estado `verificacion_pendiente`, cerrojo `liberado`, un único motivo, `memory_autoembed_index: indisponible`, y los dos índices de sesión `ok`. Nunca se repite el borrado |
| Arnés con `evidencia sin_cambios` | Búsquedas y colecciones con la identidad de ensayo | Estado `pendiente` siempre. Colecciones `ok`. B con los mismos conteos y huellas que la referencia del paso 9. Un único registro de cada índice de sesión, `ok` y con B mayor que cero. Un único registro de memoria: `indisponible`, o `sin_control` con las condiciones de abajo |
| Aprovisionador | El inventario de índices con su propia identidad, en otra consola | Solo para `sin_control`: el archivo `confirmacion-paso12.json` en la carpeta privada |

**Identidad de los índices.** Cada fuente se juzga por nombre exacto, distinguiendo mayúsculas y minúsculas. El total de filas no cuenta. Para cada nombre obligatorio debe haber exactamente un registro, y ese registro debe cumplir su condición. Un duplicado, una omisión o dos registros contradictorios detienen el recorrido aunque el total parezca correcto, por ejemplo dos copias de un índice de sesión sin el otro. El orden de las filas y de las verificaciones del comprobante no altera la decisión. Los índices ajenos a los tres obligatorios no se juzgan.

La identidad de ensayo no puede enumerar los índices (`sin_permiso`). Si el índice no existe, Atlas devuelve cero resultados sin error, y el arnés lo clasifica `sin_control`, lo que es correcto y seguro. Un cero no demuestra la ausencia, así que esa variante solo se admite si se cumplen todas estas condiciones a la vez:

- el listado de memoria es `sin_permiso`, con A=0 y B=0;
- en la referencia del paso 9, B era positivo en memoria;
- B y las colecciones se conservan, y los índices de sesión siguen operativos, cada uno con un único registro;
- la confirmación del aprovisionador:
  - es de `wellmart_prueba` y del mismo host;
  - es posterior a la evidencia del paso 9 y no está en el futuro;
  - pone `memory_autoembed_index` una sola vez en `ausentes` y no lo lista;
  - no declara ausente ningún índice de sesión, ni lista y declara ausente a la vez ningún nombre;
  - lista una sola vez cada índice de sesión, `READY` y consultable.

Ante cualquier omisión o contradicción, el recorrido se detiene. La variante corroborada no convierte el resultado en éxito: el paso 12 termina `pendiente` por diseño, y la variante solo acredita que la causa es la ausencia del índice. La comprobación sale de los archivos y salidas de la secuencia: ni el arnés ni el lanzador reciben credenciales de aprovisionamiento.

La confirmación es un JSON sin credenciales ni URI:

```json
{
  "fuente": "aprovisionador",
  "base": "wellmart_prueba",
  "host": "<host>",
  "momento": "<fecha y hora ISO 8601 en UTC>",
  "ausentes": ["memory_autoembed_index"],
  "indices": [
    { "nombre": "session_text_index", "estado": "READY", "consultable": true },
    { "nombre": "session_autoembed_index", "estado": "READY", "consultable": true }
  ]
}
```

**Espera.** La espera documentada del paso 12 es de 10 s, y las pruebas con dobles comprueban que el comando la incluye. Con el índice ausente, el control positivo del lanzador no aparece dentro de la espera y el índice queda `indisponible`; una espera mayor solo prolonga la ejecución del comando.

**Observado en el M10 y comprobado con dobles.**

| Fuente | Observado por dirección el 16 de diciembre de 2026 | Comprobado solo con dobles |
|---|---|---|
| Lanzador | `-SoloVerificar` con `-EsperaBusqueda 120`: código 3, comprobante en `verificacion_pendiente`, cerrojo liberado, índice de memoria `indisponible` tras 58 sondeos y 120,5 s, y los dos de sesión `ok` | La espera documentada de 10 s y todas las comprobaciones de `Confirm-Rf33Paso12Lanzador`, incluidas la identidad y la unicidad de los índices |
| Arnés | `evidencia sin_cambios` con espera de 10 s: `pendiente`, colecciones `ok`, memoria `sin_control` con listado `sin_permiso`, A=0 y B=0 tras 6 sondeos, y los dos índices de sesión `ok` con B=2 | Las comprobaciones de `Confirm-Rf33Paso12Arnes` y los rechazos ante filas duplicadas, omitidas o contradictorias |
| Aprovisionador | Inventario con su propia identidad: `memory_autoembed_index` retirado y los dos índices de sesión `READY` y consultables | El formato de `confirmacion-paso12.json` y sus rechazos, porque el ensayo es anterior a ese formato |

Las comprobaciones de la guía son posteriores al ensayo. Reproducidas con los agregados saneados de dirección, dan `sin_control_corroborado`.

**Respuestas que detienen el recorrido.**

| Respuesta | Qué hacer |
|---|---|
| Lanzador con código 1 en los pasos 5, 8, 10 u 11 | Petición, destino, identidad o comprobante rechazados: nada se escribió. Corregir el comando y repetir ese paso |
| Lanzador con código 2 | No se confirmó y no se borró nada. Resolver la causa (`propiedad_ajena`, `propiedad_incierta`, `bloqueado_por_otra`, `concurrencia` o `colision_coordinacion`) y conciliar antes de seguir |
| Lanzador con código 3, salvo en el paso 12 | Borrado confirmado y verificación pendiente, con el cerrojo retenido. No repetir el borrado: `-SoloVerificar` con el mismo comprobante y, cuando quede verificado, `-LiberarBloqueo` con `@atlas` |
| Paso 12: código distinto de 3, o código 3 sin verificación nueva de este intento, con otra causa además del índice de memoria o con el cerrojo no liberado | Parar sin repetir el borrado. Un código 3 sin verificación nueva puede ser un rechazo de identidad, una respuesta inválida o un error: corregir la causa y repetir solo la verificación |
| Paso 12: evidencia que no queda `pendiente`, colecciones o B cambiados, índices de sesión no operativos, o `sin_control` sin todas sus condiciones | Parar y conciliar. No dar por demostrada la ausencia con un cero |
| Paso 12: en cualquiera de las tres fuentes, un índice obligatorio duplicado, omitido o contradictorio, o un índice de sesión declarado ausente | Parar sin repetir el borrado ni dar por buena la variante, aunque el total de filas parezca correcto. Repetir la fuente afectada y conciliar |
| Lanzador con código 4 | Se desconoce si se confirmó la transacción. No repetir el borrado: `-SoloVerificar` con el mismo comprobante primero |
| Arnés con código distinto de 0 o estado `detenido` | Conciliar con la misma corrida |
| Evidencia `pendiente`, salvo en el paso 12, donde es el resultado esperado | No seguir con pasos de escritura. Si el motivo es de un índice (`indisponible`, `sin_control` o `con_resultados`), repetir esa evidencia con más espera. Si es de colecciones o de procedencia, conciliar |

**Cuándo conciliar.** Siempre con la misma `RF33_LAB_CORRIDA`: al empezar (paso 3), tras cualquier parada o interrupción y al final (paso 13).

- `residuos`: `limpiar` retira lo propio y libera solo los cerrojos de la corrida.
- `propiedad_incierta` o `cerrojos_ajenos`: `limpiar` se detiene sin tocar nada. Se revisa a mano y el arnés no borra por patrón ni libera cerrojos ajenos.
- Un cerrojo de A que quedó de una ejecución del lanzador interrumpida no es de la corrida y aparece como incierto. Se resuelve con el comprobante del lanzador, con `-SoloVerificar` y `-LiberarBloqueo`, nunca con el arnés.

Registrar solo agregados: códigos de salida, estados, conteos, huellas truncadas, sondeos y segundos. Con la evidencia del M10 del 16 de diciembre, dirección acreditó P07.3 y P07.4. La integración sigue pendiente de dirección.

## Límites declarados

| Ámbito | Qué no cubre RF-33 |
|---|---|
| Conversaciones anónimas | Una conversación sin `customer_id` no se asocia al cliente aunque hable de él. Caduca por TTL a los 30 días |
| Eventos huérfanos | Un evento cuya conversación no se capturó no se puede atribuir. Caduca por su propio TTL |
| Pertenencia de eventos | Un evento sin pertenencia demostrada detiene la eliminación completa (`propiedad_incierta`) hasta revisarlo. La evidencia no distingue un historial manipulado con números y fechas coherentes |
| Espacio de coordinación | Un documento heredado que ocupe `rf33-cerrojo-<cliente>` sin ser un cerrojo bloquea la eliminación de ese cliente (`colision_coordinacion`) hasta revisarlo |
| Escrituras fuera de la aplicación | No pasan por la valla. Se detectan antes de confirmar o en la verificación, y nunca se certifican, pero no se impiden |
| Disponibilidad | Mientras dura el cerrojo, las escrituras de la aplicación para ese cliente fallan. Si el cerrojo queda retenido, fallan hasta que se verifique y se libere |
| Datos excluidos | RF-33 no elimina las cuentas de operadores de la colección `usuario` de MongoDB ni modifica clientes, pedidos u otros datos comerciales de PostgreSQL. El copiloto solo tiene acceso de lectura a los datos comerciales mediante 6 vistas SQL |
| Registros de la aplicación | Pueden conservar identificadores de conversación o de cliente según su retención. No se depuran |
| Copias | Los respaldos y las instantáneas del M10, los volúmenes del laboratorio y las réplicas de ensayo conservan los datos hasta que caducan o se retiran |
| Proveedores | Los textos enviados a Anthropic siguen su política de retención. En Atlas, los vectores `autoEmbed` (Voyage AI vía Atlas) desaparecen del índice cuando mongot sincroniza el borrado. El servicio local `voyage-4-nano` no guarda nada |
| Índices de búsqueda | mongot retira las entradas de forma asíncrona. El tiempo de espera es limitado y, si resulta insuficiente o falta el control positivo, la verificación queda pendiente |
| Comprobante | Contiene identificadores y el número de cliente. Es responsabilidad del operador guardarlo en privado y borrarlo al cerrar la solicitud |

## Documentos que deben reflejar este cambio

Quedan fuera del alcance de P07. El equipo responsable de cada paquete actualizará los siguientes documentos:

- La fila RF-33 de la [matriz de trazabilidad](matriz-trazabilidad.es.md) (P02).
- El aviso de RF-33 en el README, que hoy dice que no alcanza Atlas.
- La sección «Caducidad y eliminación» de [MODELO-MEMORIA-MONGODB.md](../data-models/mongodb-model/MODELO-MEMORIA-MONGODB.es.md), que debe añadir el cerrojo y la valla.
- La guía de Atlas (P03) y el documento base (P04).
