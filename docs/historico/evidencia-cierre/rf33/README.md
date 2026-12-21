# Evidencia de cierre · RF-33

**Español (México)** · [English (US)](README.en.md)

Consulta el [docs/rf-33-borrado.md](../../../rf-33-borrado.md). Todos los datos son sintéticos. Los archivos solo contienen datos agregados, como conteos, huellas truncadas, estados, códigos de salida y tiempos. No contienen identificadores de documentos ni texto. Los clientes figuran como A y B.

La revisión de trabajo se calcula con el manifiesto de cambios frente a la base `4d1aea6`, sin esta carpeta ni los archivos internos de coordinación.

## Estado

- **Atlas.** La dirección ejecutó el ensayo en el M10 el 16 de diciembre de 2026 y con él acreditó P07.3 y P07.4. Los agregados están en el [apartado Atlas](#atlas).
- **Integración.** La dirección aún tiene pendiente integrar los cambios en la rama de cierre.
- **Antecedentes.** Las entregas originales (D0, R1 y R2) y su evidencia en Community son históricas. Los rescates posteriores conservaron intactas las entradas funcionales que se ensayaron en Atlas.
- **Comprobaciones del paso 12.** Las de la guía, con su exigencia de un único registro por índice obligatorio en cada fuente, son posteriores al ensayo. Solo se han probado con dobles.

## R2 · Pruebas unitarias con dobles en memoria (histórico)

Revisión `4d1aea6+8088c3ee69e9ce4b`. R2 corrige P07-A (pertenencia de los eventos) y P07-D (coordinación separada de los datos) y solo admite pruebas unitarias con datos ficticios y dobles locales en memoria. No se ejecutaron Docker, Community, Atlas ni PostgreSQL.

| Suite | Resultado |
|---|---|
| `node --test data-models/mongodb-model/tests/rf33.test.cjs` | 40/40, con 7 pruebas R2. Con el código de R1 fallan 5 de ellas |
| `powershell -File scripts/tests/eliminar-datos-cliente.pruebas.ps1` | 100/100 |
| `powershell -File scripts/tests/rf33-laboratorio.pruebas.ps1` (doble de Docker, sin Docker) | 33/33 |
| Pruebas unitarias de Java con `ExclusionBorradoClienteTests`, `MongoSessionRepositoryTests` y `MongoMemoriaCliente*Tests` | 9 + 15 + 6 + 6 = 36, 0 fallos |
| `node --test` de los modelos y la carga, y del frontend | 25/25 y 42/42 |

El registro detallado de la prueba se conserva como evidencia interna.

La prueba de integración con servidor **no se ejecutó** en esta revisión. Se reservó para una etapa independiente con autorización. La siguiente evidencia de Community corresponde al código de R1 y es histórica.

## R1 · Community 9.0.8 + mongot 1.79.1, aislado (histórico desde R2)

[`community-r1-20261216T132458.json`](community-r1-20261216T132458.json)

| Dato | Valor |
|---|---|
| Resultado | 58 de 58 comprobaciones |
| Horario | De 13:24:58 a 13:28:08 (UTC−6), 189,7 s |
| SHA-256 | `1b6511e58d0c3ceb48432c0eee768aab28d14f4f8ad9a9e17e42d2ddce7866d3` |
| Revisión | Ejecutado sobre `4d1aea6+ab53385f848c3910` |

El resultado también es válido para la revisión final `4d1aea6+e39a16833df61c07`: después solo cambió `data-models/mongodb-model/tests/rf33.test.cjs`, que el laboratorio no usa.

Se utilizó el comando `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/tests/rf33-laboratorio.ps1 -Evidencia <ruta>`

| Aspecto | Resultado |
|---|---|
| Propiedad y aislamiento (P07-J) | Sin colisiones previas. Red `--internal`, 3 volúmenes y 3 contenedores con etiqueta de corrida de 128 bits, más 3 volúmenes anónimos registrados por montaje; ningún puerto publicado. Al final se retiraron 10 recursos propios por ID, con 0 incidencias y 0 restos. Inventario del equipo igual antes y después: 8 contenedores, 140 volúmenes y 6 redes |
| Barreras (P07.1, P07-B, P07-C) | Código 1 en estos casos: cliente inválido, confirmación de otro cliente, destino sin confirmar o confirmado con otra base, eliminación sin identidad restringida, eliminación como administrador del laboratorio y base sin modelo. Conteos de A y B: código 0. Con identidades reales: sin `remove` no se puede bloquear; con `dropDatabase` o con escritura en otra colección, permisos indebidos; una identidad distinta de la esperada se rechaza; la identidad con los permisos mínimos requeridos puede contar documentos. La huella no cambia |
| Fallos (P07.2) | Fallo antes de confirmar y fallo a mitad: `no_confirmado` con huella idéntica |
| Titularidad (P07-A) | Conversación capturada reasignada a otro cliente con un evento suyo: `propiedad_ajena`, nada borrado. Conversación capturada inexistente con eventos: `propiedad_incierta`, nada borrado |
| Exclusión (P07-D) | Con el cerrojo puesto se rechazan el escritor de la aplicación (`agregarEventos`), una conversación sin título y una memoria sin vector. El borrado confirma en un intento y verifica con la exclusión activa. Otro cliente sigue escribiendo y no deja vallas. Una escritura directa sin valla da `concurrencia` sin borrar. Sin cerrojo propio: `sin_bloqueo`. Tras liberar, una alta legítima figura como alta posterior y la verificación queda `verificado`. Al final, 0 cerrojos |
| Borrado de A (P07.3, P07.4) | Código 0, `verificado` y cerrojo liberado. Antes había 3 memorias, 4 conversaciones y 10 eventos; se confirmaron los mismos en 1 intento. Transacción de 182 ms, lanzador de 7,2 s. Los tres índices quedaron `ok`, con control encontrado y 0 capturados |
| Después | A en cero en las tres colecciones y en las búsquedas de texto, semántica y memoria. B conserva los conteos, huellas y búsquedas. La conversación anónima y el registro huérfano siguen intactos. Sin cerrojos. Salida y comprobante sin títulos ni contenidos |
| Repetición, solo verificar e índice ausente | Repetir: código 0 y cero eliminados. Solo verificar: código 0 sin escrituras. Sin `memory_vector_index`: código 3, sin repetir el borrado |
| Retraso real | `session_text_index` necesitó 2 sondeos (2,1 s) y terminó `verificado` |
| Regresión | `06-prueba-memoria.js`: 66 de 66 sobre la versión modificada de `05` |

### Pruebas sin servidor sobre la revisión final

| Suite | Resultado |
|---|---|
| `node --test data-models/mongodb-model/tests/rf33.test.cjs` | 33/33 |
| `powershell -File scripts/tests/eliminar-datos-cliente.pruebas.ps1` | 98/98 |
| `powershell -File scripts/tests/rf33-laboratorio.pruebas.ps1` | 33/33 |
| `mvnw -q -B verify` | 1165 pruebas en 97 clases, 0 fallos y 0 omitidas |
| `node --test` de los modelos y la carga | 25/25 |
| `node --test` del frontend | 42/42 |

`mvnw` se ejecutó en `ab53385f`. El código Java no cambió después.

## D0 · histórico

[`community-20261216T122946.json`](community-20261216T122946.json)

| Dato | Valor |
|---|---|
| Resultado | 53 de 53 |
| SHA-256 | `3bbf23446c689a9d349424a85e5b98383a74e9ac7f6a9f37377729d8eae4b259` |
| Revisión | `4d1aea6+8453063c57368ba4` |

Esta evidencia no acredita la revisión R1. La revisión independiente detectó los defectos P07-A a P07-J en la versión evaluada.

## Atlas

El [ensayo en Atlas desechable](../../../rf-33-borrado.md#ensayo-en-atlas-desechable) lo ejecutó la dirección el 16 de diciembre de 2026, de 18:05 a 18:14 (UTC−6). Se hizo en el M10, con la base desechable de ensayo, la identidad temporal restringida y clientes sintéticos, sobre la revisión R1-F2 del rescate. Esa revisión tiene las mismas entradas funcionales que la vigente. El diagnóstico completo es de uso interno de la dirección. Aquí solo se presentan datos agregados depurados.

### Observado en el M10

| Paso | Resultado |
|---|---|
| Conciliación inicial | `limpio`, sin cerrojos, restos desconocidos ni documentos de otra corrida |
| Siembra | Código 0. Tras la siembra, la base de ensayo tiene 12 conversaciones, 33 eventos y 15 memorias, todos sintéticos |
| Evidencia previa | `ok`: A y B encontrados en los tres índices, con listado `sin_permiso`. Conteos de A y B con código 0 |
| Barreras | Código 1 con otra base, otro host, sin identidad, con otra identidad y con conexión directa. La evidencia posterior sigue `ok` |
| Fallos, titularidad y exclusión | `completado`, con la verificación en el perfil `atlas`. Fallos `no_confirmado` con huella idéntica, `propiedad_ajena`, `propiedad_incierta`, escritor `rechazado`, `concurrencia`, `sin_bloqueo` y 0 cerrojos al final |
| Borrado de A | Código 0. Se eliminaron 2 memorias, 3 conversaciones y 9 eventos, y quedaron 0 |
| Evidencia posterior | `ok`. A en cero en los tres índices y las tres colecciones. B conserva 2 conversaciones, 6 eventos y 2 memorias, con sus huellas y 2 resultados en cada índice. Datos no vinculados intactos |
| Repetición y solo verificación | Código 0 sin eliminar nada. Evidencia estable (`ok`) en los dos casos |
| Paso 12 · lanzador | `-SoloVerificar` con `-EsperaBusqueda 120`: código 3, comprobante en `verificacion_pendiente` y cerrojo liberado. `memory_autoembed_index` quedó `indisponible` tras 58 sondeos y 120,5 s, y los dos índices de sesión `ok` |
| Paso 12 · arnés | Espera de 10 s, en dos tomas: `pendiente`, colecciones `ok`, memoria `sin_control` (listado `sin_permiso`, A=0 y B=0 tras 6 sondeos) y los dos índices de sesión `ok` con B=2 |
| Paso 12 · aprovisionador | `memory_autoembed_index` retirado y los dos índices de sesión `READY` y consultables, cada uno una vez |
| Limpieza | 27 documentos retirados: 7 conversaciones, 14 eventos y 6 memorias. Conciliación final `limpio`, sin cerrojos |

### Comprobado solo con dobles

- La variante del lanzador con la espera documentada de 10 s.
- Las comprobaciones `Confirm-Rf33Paso12*` de la guía y el formato `confirmacion-paso12.json`, que son posteriores al ensayo. Con los agregados anteriores, reconstruidos en memoria, dan `sin_control_corroborado`.
- Los rechazos ante índices duplicados, omitidos o contradictorios en el inventario, el arnés y el comprobante, y la independencia del orden de las filas: `node --test scripts/tests/rf33-laboratorio.test.cjs`.
