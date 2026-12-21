# Procedencia histórica y regresión consolidada del candidato C

[English](regresion.md) · **Español (México)**

Este documento separa la procedencia de las cifras históricas, la reproducción controlada del contraste 133/132 y las ejecuciones de la instantánea C. La consolidación no ejecutó suites, Maven, Docker, aplicaciones, bases de datos ni servicios externos. Las ejecuciones descritas fueron realizadas previamente en copias desechables; aquí se verifican sus agregados, huellas, unidades y límites.

## Resultado ejecutivo

- **C no es un commit.** Es el inventario SHA-256 `04b4d27f153547a9565e7a8b2407fb92a4b6af7a3b66e41280815f9cb9d56166`, de 977 entradas sobre la base `4d1aea6a6d31706a6ebd6b1ef7e8d6f221d529c1`. No se atribuyen sus resultados al HEAD base, a una rama de validación ni a otro commit.
- En C-completa se acreditan **98 clases y 1 177 pruebas Surefire**, y **18 clases y 133 pruebas Failsafe**, todas con 0 fallos, 0 errores y 0 omitidas. El primer intento de C conserva un fallo de integración por ausencia de cuatro operadores sintéticos de muestra; no se oculta ni se mezcla con la repetición satisfactoria.
- El contraste actual reproduce **133 con el perfil completo y 132 con la exclusión documentada de un método**. Las identidades ejecutadas confirman el mecanismo de selección, pero no prueban qué SHA ni qué argumentos produjeron las cifras históricas originales.
- El intento histórico `d06d5a7-intento1-B` conserva un **falso positivo por la subcadena 401**. La repetición íntegra, sin cambiar la prueba ni las guardas, pasó. La corrección posterior denominada IT-401 es un encargo aislado, ajeno a estos totales y sujeto a revalidación si cambia la prueba.
- La suma contrastada por motores de prueba es **1 177 + 133 + 149 + 170 + 11 + 107 = 1 747**. No incluye controles duplicados, repeticiones, comprobaciones PowerShell, objetos documentales, arranque ni Actions.
- La sección de v1.2.0 del README declara una ejecución en `9015e5f7c7e62ed6658eff4b593d66505c0a482b`; la etiqueta `v1.2.0` apunta a `59b392f7424ec10163607f5b6fafeb5b3a0955ba`. Son referencias distintas y no deben intercambiarse.

Evidencia tabular: [procedencia normalizada](regresion/fuentes.csv), [inventario histórico de integración](regresion/integracion-por-clase.csv), [manifiesto C de 24 claves](regresion/manifiesto-c.csv), [Failsafe por clase y corrida](regresion/failsafe-por-clase.csv), [Surefire base de C por clase](regresion/surefire-c-base-por-clase.csv) y [Surefire de C-completa por clase](regresion/surefire-c-completa-por-clase.csv).

## 1. Reglas de atribución

| Campo | Qué significa | Qué no demuestra por sí solo |
|---|---|---|
| Revisión que se reportó como probada | SHA que una fuente atribuye explícitamente a la copia ejecutada | Que exista un reporte original que lo confirme |
| Commit que registra | Cambio de Git que introdujo o publicó la cifra | Que la suite se ejecutara sobre ese commit |
| Etiqueta | Referencia de publicación y el commit al que apunta | Que el contenido etiquetado sea el que se ensayó |
| Inventario estático | Clases, métodos o casos derivables de fuentes y configuración | Que esos casos se descubrieran, ejecutaran o aprobaran |
| Inventario de C | Huella y entradas de una instantánea verificada antes y después de medir | Que exista un commit propio o que otra instantánea tenga los mismos resultados |

«Alta certeza» sobre una atribución documental significa que la fuente y el commit son identificables; no equivale a verificación independiente de la ejecución. Cuando falta el reporte original se indica expresamente.

## 2. Procedencia de las cifras históricas

### 2.1 B5: regresión parcial e integración local

El [registro de B5](../../../migration/SUBFASE-B-PLAN.es.md#registro) y su historial de cambios permiten distinguir cuatro hitos.

1. `1a2a937ba42cfc18b902ddf565a116b3363f65b5` registró el cierre de B4 a las 00:29:52 -06:00 del 15 de diciembre de 2026. B4 ya declaraba 1 128 pruebas con `mvnw test`.
2. `d06d5a71d07a32a97a9d75a41014e2ee936aadf8` publicó a las 00:34:39 la regresión parcial de B5: 1 128 Java, 66 Node y 118 Python. El texto original declaraba la rama `atlas-embeddings` y la referencia `63c11e8d3f300d3319b71e1f51efb1dc7bebe1f7` (`63c11e8`).
3. `ca98adf31381bf855baa60cbee771ba36acef3ed` publicó a las 00:48:00 la integración local: `mvnw verify -Pintegracion`, 1 128 unitarias y 133/133 de integración en 18 clases.
4. `91b61cf40fff9d8c4c834d39b82794313c7bbb66`, a la 01:19:12, sustituyó editorialmente esa referencia por `1a2a937`. Esta corrección documental cambia el contexto publicado, no demuestra qué revisión se ejecutó.

La secuencia conservada es, por tanto, **referencia original `63c11e8` → referencia corregida `1a2a937` mediante `91b61cf`**. Ni la referencia original ni la posterior están acreditadas como SHA de la corrida de 133; `ca98adf` tampoco debe ocupar ese campo. Para B5-integración se registra `DESCONOCIDA` como revisión ensayada. El cambio de integración solo añadió documentación al plan.

Las omisiones, cancelaciones, exclusiones efectivas, versiones y códigos de salida de aquellas ejecuciones no constan de forma suficiente en el registro original; un total «sin fallos» no prueba que cada dimensión fuera cero.

### 2.2 v1.2.0: ejecución declarada, publicación y etiqueta

La [tabla de v1.2.0](../../guia-tecnica.es.md#versión-estable-v120) declara que el 15 de diciembre de 2026 se repitió la regresión en una copia aislada de `9015e5f7c7e62ed6658eff4b593d66505c0a482b`, con laboratorio local de MongoDB Community, PostgreSQL y vectores locales:

| Suite | Resultado declarado | Alcance declarado |
|---|---:|---|
| Surefire | 1 128/1 128 | 94 clases |
| Failsafe | 132/132 | 18 clases |
| Node | 67/67 | 29 actividad + 13 chat + 8 conocimiento + 9 memoria + 8 carga |
| Python | 118/118 | 107 migración + 11 carga |

`9015e5f` es un commit de la 01:39:05 -06:00 que modificó únicamente `PerfilesMongoTests.java`, una prueba unitaria/web. `59b392f` es el commit de las 02:05:57 que publicó la tabla y el commit al que apunta `v1.2.0`. Entre ambos no cambiaron `pom.xml` ni `src/test`; el commit de publicación modificó documentación, un DOCX y `scripts/iniciar-atlas.ps1`.

Esta identidad de fuentes reduce las diferencias de contenido candidatas, pero no convierte `59b392f` en la revisión ejecutada ni acredita los totales sin los reportes originales. La atribución conservada es: **ejecución declarada en `9015e5f`; publicación y etiqueta en `59b392f`**.

La auditoría H-106 ya había señalado que 132, 67 y 118 solo aparecen en el README, que B5 registró 133 y que la integración no pudo confirmarse. Véase [DOCUMENTATION_FINDINGS.md](../auditoria-documental/v1.2.0/DOCUMENTATION_FINDINGS.md#h-106--regresión-de-la-versión-estable-sin-evidencia-versionada). La exactitud de 132 siguió pendiente en la [evaluación global](../auditoria-documental/v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#6-evaluación-global).

### 2.3 Java: de 1 128 en 94 clases a 1 153 en 96

El control V6 de la [auditoría v1.2.0](../auditoria-documental/v1.2.0/DOCUMENTATION_AUDIT_REPORT.md#16-resultados-de-validación) atribuye 1 153/1 153 en 96 clases a una copia aislada **con contenido de `b725325`**, no a la etiqueta v1.2.0. La misma sección advierte que no se repitió tras las correcciones documentales.

| Commit | Cambio de pruebas | Casos añadidos | Clases añadidas |
|---|---|---:|---:|
| `534e1cbdf7cb467403dca116f89e19f8f95a7b24` | `EvaluacionSpringConfigTests`: de 1 a 11 casos; nueva `MemoriasEvaluacionTests`: 4 casos | 14 | 1 |
| `b725325911313528e0a9e7d35a4a1d432b96a13f` | Nueva `ChatModelMedidorTests`: 6; `EvaluadorRespuestaTests`: +2; `InformeEvaluacionTests`: +1; `RejuzgarEvaluacionTests`: +2 | 11 | 1 |
| **Total** | **1 128 + 14 + 11 = 1 153; 94 + 1 + 1 = 96** | **25** | **2** |

En `EvaluacionSpringConfigTests`, uno de los nuevos métodos se parametriza con cinco valores. En `MemoriasEvaluacionTests`, otro método se parametriza con dos. Por eso el número de métodos no equivale a la cantidad de casos ejecutados. Las **1 177 pruebas y 98 clases de C** son una medición posterior sobre otra instantánea, no una prolongación automática de 1 153.

### 2.4 Node: de 66 a 67

`8dc825cdbbb0ee18be2bcc4a5286c77e76ed421b` añadió a `data-models/mongodb-model/tests/memoria.test.cjs` el caso `Un valor por omisión que Atlas agrega a la definición no reenvía el índice`. Esto explica la diferencia de un caso entre B5 y B6/v1.2.0: **66 + 1 = 67**.

El desglose de 67 que publica el README es 29 de actividad, 13 de chat, 8 de conocimiento, 9 de memoria y 8 de carga. El README reporta los resultados de una ejecución previa. El conteo no se repitió durante esta consolidación. Un conteo literal de llamadas `test(` no sustituye esos resultados: la generación de pruebas y las subpruebas impiden equiparar llamadas sintácticas con casos del ejecutor de pruebas.

### 2.5 Python: 107 de migración y 11 de carga

El análisis del AST de Python contó métodos de prueba sin ejecutar ni importar los módulos:

| Familia | Alcance | Métodos `test*` |
|---|---|---:|
| Migración | 11 archivos bajo `migration/tests` | 107 |
| Carga | `knowledge-base/carga/tests/test_carga.py` | 11 |
| **Total** | **12 archivos** | **118** |

El inventario fue idéntico en `1a2a937`, `9015e5f`, `59b392f` y `b725325`. Coincide con el 107 + 11 documentado en B5 y v1.2.0. La coincidencia respalda el desglose estático; no confirma por sí sola los 118 éxitos históricos. En C se midieron de nuevo **107 pruebas de migración y 11 de carga**, con salida 0 en ambas familias.

## 3. Diferencia de integración 133 → 132

### 3.1 Inventario histórico comparado

Se compararon `1a2a937`, `9015e5f`, `59b392f`, `b725325` y `4d1aea6` mediante lectura de objetos Git, sin cambiar de rama ni materializar otra revisión.

- Existen las mismas 18 clases `*IT.java` en las cinco revisiones.
- Contienen 77 anotaciones `@Test`; los nombres y el reparto por clase son idénticos.
- Entre `1a2a937` y `9015e5f`, el único cambio bajo `src/test` fue `PerfilesMongoTests.java`, que no es una clase de integración.
- `pom.xml` y las clases de integración permanecieron idénticos entre esas dos referencias. La diferencia conocida está en la selección documentada mediante el comando.
- No se encontraron `@ParameterizedTest`, `@RepeatedTest`, `@TestFactory`, condiciones ni supuestos de prueba en las 18 clases. Los datos sintéticos definidos dentro de esas fuentes tampoco presentan diferencias; esto no descarta diferencias externas no conservadas.
- `MongoSessionRepositoryContractIT` extiende `org.springframework.ai.test.session.AbstractSessionRepositoryContractTests`, procedente de `spring-ai-test` 2.1.0. Los casos heredados no están en las fuentes locales y no se incluyen en los 77 métodos.

El detalle histórico está en [integracion-por-clase.csv](regresion/integracion-por-clase.csv). Los 77 métodos son un inventario de fuentes, **no** un total esperado de ejecución. En las corridas actuales, esa clase registra 57 casos: uno local y 56 heredados descubiertos; esta cifra actual no se retrotrae a los reportes originales ausentes.

### 3.2 Selecciones documentadas y reproducidas

| Selección | Comando de reproducción | Efecto |
|---|---|---|
| A · perfil completo | `mvnw.cmd -o -B verify -Pintegracion -Dlogging.level.org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration=OFF` | Incluye las 18 clases y el método de alta |
| B · selección restringida | El comando A más `-Dit.test=*IT,!AccesoIntegracionIT#altaSeedDosVecesLoginRealYEquivalenciaDeTiemposSinTocarOperadoresDeDemostracion` | Excluye exactamente un método |

Las fuentes públicas distinguen el perfil completo de B5 de la selección de 132 enlazada por v1.2.0. El [protocolo v1.0.2](../estabilizacion-v1.0.2/README.es.md#repetición-en-una-copia-desechable) y el [plan 7A](../pruebas-7a/PLAN.es.md#comandos-de-coordinación) documentan el filtro. El método excluido pertenece a Failsafe mediante `it.test`; no es una exclusión de Surefire.

El único método diferente en las comparaciones es:

`cloud.bigfito.rag.AccesoIntegracionIT#altaSeedDosVecesLoginRealYEquivalenciaDeTiemposSinTocarOperadoresDeDemostracion`

Las identidades completas tienen SHA-256 `61b8e6fdce538c09a2f2cc5267c260f450a4a029836c3cef681f3ae4a7a470bb`; las restringidas, `53579b068d3ce9937295d28b5797c3d7a5f21263377466784cf1a69192a77894`. Los dos perfiles A comparten las mismas 133 identidades; los dos resultados B satisfactorios comparten las mismas 132.

### 3.3 Cinco corridas conservadas

Los tiempos siguientes corresponden al proceso Maven, no a toda la preparación y limpieza del laboratorio. Todas las corridas usaron recursos exclusivos y fueron retiradas.

| Corrida | Inicio y fin Maven | Surefire: clases / pruebas / F-E-O | Failsafe: clases / pruebas / F-E-O | Duración / salida | SHA-256 de salida | SHA-256 de acta |
|---|---|---|---|---:|---|---|
| `d06d5a7-A` | 20:58:08.866 → 21:01:34.458 | 94 / 1 128 / 0-0-0 | 18 / 133 / 0-0-0 | 205 591 ms / 0 | `68d6fb6aee3c88155fbdd897fdf25ea8e790e88a0f652d9b645dc02ea42c5a69` | `eceb4a153d7fcd4357533d853ca061511ad65e45c8ed3609e660d7206163ccfa` |
| `9015e5f-B` | 21:04:25.811 → 21:07:34.505 | 94 / 1 128 / 0-0-0 | 18 / 132 / 0-0-0 | 188 694 ms / 0 | `1270d89926a1994efe5f0924a140575072790e5d5adadd5ab6cecdde3979d2bb` | `0c4ceaa698beaecac1300286a29ea7dda94a652617075493628a58d52f52c5ba` |
| `d06d5a7-intento1-B` | 21:10:23.591 → 21:13:32.746 | 94 / 1 128 / 0-0-0 | 18 / 132 / **1-0-0** | 189 154 ms / **1** | `3ef42df278c608b8f90ed799e8abaf8172afee44e3ac7589cbd691909898ba6b` | `1774d8080a48f562843169ba389b669ba71e2e8554738e431d6464522d6ede28` |
| `9015e5f-A` | 21:17:04.065 → 21:20:34.692 | 94 / 1 128 / 0-0-0 | 18 / 133 / 0-0-0 | 210 627 ms / 0 | `168f54f403d56c37df72617364313bf7993bad60fcef9f40f5e389dab4ce0228` | `3dad20a79728185a41d2b3f049c452dc437a14a5e2ef683825f51a653e5f33fd` |
| `d06d5a7-B` · repetición | 21:23:35.717 → 21:26:45.168 | 94 / 1 128 / 0-0-0 | 18 / 132 / 0-0-0 | 189 451 ms / 0 | `6c7513d3603f2d8eb576acc80fbb9d8ad78b62eedfa76fc35abb0ef40fd73a03` | `39019af57514eacc986607de9b0142e31b59d6ceb315274edb2953c72f34d13f` |

Los manifiestos de contenido fueron `c7b8aa279b5f3c17f2958429e9b4caac9107aef1cc90fcb653f493dcd5377ba8` con 936 entradas para `d06d5a7`, y `99741d264c2d7ed43753114081a80a775e21d248fca22b57a1a5ab75d7f22593` con 938 para `9015e5f`. La repetición de `d06d5a7-B` conservó contenido, selección y guardas.

### 3.4 Resultados por clase

Cada celda usa **pruebas / fallos / errores / omitidas**. Las huellas de los reportes agregados por clase y corrida están en [failsafe-por-clase.csv](regresion/failsafe-por-clase.csv).

| Clase | d06d5a7-A | 9015e5f-A | d06d5a7-B repetición | 9015e5f-B | d06d5a7-intento1-B | C-inicial | C-completa |
|---|---:|---:|---:|---:|---:|---:|---:|
| `AccesoIntegracionIT` | 2/0/0/0 | 2/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | **2/1/0/0** | 2/0/0/0 |
| `CatalogoFaqIT` | 4/0/0/0 | 4/0/0/0 | 4/0/0/0 | 4/0/0/0 | 4/0/0/0 | 4/0/0/0 | 4/0/0/0 |
| `CatalogoRf35IT` | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 |
| `ClientesPedidosIntegracionIT` | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 |
| `DestinosEscalamientoIT` | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 |
| `EvaluacionCorpusIT` | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 |
| `Fase1IntegracionIT` | 9/0/0/0 | 9/0/0/0 | 9/0/0/0 | 9/0/0/0 | **9/1/0/0** | 9/0/0/0 | 9/0/0/0 |
| `FiltroPrivacidadCorpusIT` | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 |
| `FuentesIntegracionIT` | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 |
| `HistorialIntegracionIT` | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 | 10/0/0/0 |
| `MemoriaClienteIntegracionIT` | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 | 3/0/0/0 |
| `MemoriaClienteMedicionIT` | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 |
| `MemoriaIntegracionIT` | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 | 5/0/0/0 |
| `RecuperacionCatalogoIT` | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 | 1/0/0/0 |
| `ReglasPedidosRf45IT` | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 | 2/0/0/0 |
| `MongoSessionRepositoryContractIT` | 57/0/0/0 | 57/0/0/0 | 57/0/0/0 | 57/0/0/0 | 57/0/0/0 | 57/0/0/0 | 57/0/0/0 |
| `MemoriaClienteRepositoryIT` | 8/0/0/0 | 8/0/0/0 | 8/0/0/0 | 8/0/0/0 | 8/0/0/0 | 8/0/0/0 | 8/0/0/0 |
| `SeguridadRf09IT` | 7/0/0/0 | 7/0/0/0 | 7/0/0/0 | 7/0/0/0 | 7/0/0/0 | 7/0/0/0 | 7/0/0/0 |
| **Total** | **133/0/0/0** | **133/0/0/0** | **132/0/0/0** | **132/0/0/0** | **132/1/0/0** | **133/1/0/0** | **133/0/0/0** |

### 3.5 Falso positivo 401 y corrección posterior

El fallo de `d06d5a7-intento1-B` ocurrió en `Fase1IntegracionIT#busquedaYPantallaSiguenFuncionandoCuandoClaudeFallaONoResponde`. El agregado depurado registra cuatro apariciones de «401», todas dentro de un mismo UUID de conversación; cero apariciones fuera del UUID, mensaje amigable presente y ausencia de la cabecera simulada. La huella del reporte agregado es `2a29734995100d41b5b4559413b14ac845a13821c1298b02fdca1ae2cb246896`.

El fallo se conserva como tal. La selección íntegra se repitió después sin modificar la prueba ni las guardas y terminó con 132/132. **IT-401** identifica una corrección posterior realizada como encargo aislado: no formó parte de estas cinco corridas, no explica el fallo inicial de C y no modifica los totales aquí consolidados. Si cambia esa prueba, su corrección deberá revalidarse por separado.

### 3.6 Conclusión y límite histórico

La reproducción demuestra el mecanismo actual: A ejecuta 133 identidades, B ejecuta 132 y la única diferencia es el método de alta. También demuestra que el resultado se reproduce en las dos revisiones ensayadas.

No demuestra la causalidad histórica original. El SHA real de la integración B5 y sus argumentos efectivos siguen sin comprobarse; tampoco se recuperaron los reportes originales que vinculen las cifras publicadas con una invocación concreta. Deben mantenerse separados `d06d5a7` como registro/contexto, `ca98adf` como publicador del relato B5, `9015e5f` como ejecución declarada de v1.2.0 y `59b392f` como publicación/etiqueta real. La reproducción no reescribe esa historia ni elimina otras causas posibles en las corridas originales.

## 4. Identidad, entorno y aislamiento de C

### 4.1 Instantánea medida

C se identifica por el inventario `04b4d27f153547a9565e7a8b2407fb92a4b6af7a3b66e41280815f9cb9d56166`, de 977 entradas sobre la base `4d1aea6a6d31706a6ebd6b1ef7e8d6f221d529c1`. Las copias fueron verificadas antes y después de las mediciones. La limpieza de los directorios de datos retiró cuatro marcadores vacíos en las copias de integración, dejando 973/977 entradas; este cambio de limpieza no convierte la base en la revisión ejecutada.

### 4.2 Versiones observadas

| Componente | Versión |
|---|---|
| Sistema | Windows 10.0.26300 |
| Java | 25.0.5.1, 2026-11-17 LTS |
| Maven | 3.10.3 |
| Node | v24.23.0 |
| Python, incluida migración aislada | 3.13.14 |
| PowerShell | 5.1.26100.10248 |
| Paquetes Python | `dnspython==2.9.2`; `pymongo==4.20.3` |

«Node-Linux» y «Node-Windows» denominan selecciones de archivos. Ambas se ejecutaron localmente en Windows. Python de migración usó el intérprete aislado indicado por `PYTHON_MIGRACION`.

### 4.3 Recursos y retirada

Se conciliaron nueve entornos exclusivos, sin solapamiento temporal: una preparación inicial descartada antes de cargar, dos intentos de C, cinco corridas históricas y una verificación local de arranque. El inventario final registra cero contenedores, volúmenes y redes restantes en cada entorno. No se publican nombres, puertos, ubicaciones ni identificadores operativos.

## 5. Ejecuciones de C

### 5.1 Suites sin servicios externos de la aplicación

| Ejecución | Comando | Resultado | Duración | Salida | SHA-256 de salida |
|---|---|---|---:|---:|---|
| Surefire base | `node scripts/ci/exigir-surefire.mjs -- mvnw.cmd -o -B verify` | 98 clases; 1 177 pruebas; 0 fallos; 0 errores; 0 omitidas | 92 301 ms | 0 | `bbc2102e1042ee815b3efc20ce040fc9809d6d1efe0139d8fde3fd025fd6256d` |
| Node selección Linux, host Windows | `node scripts/ci/ejecutar-node.mjs --plataforma linux` | 11 archivos; 149 casos | 18 417 ms | 0 | `0ca0695a64321df40801ccf66a16ea2d276696819502320549f5b23f04cca41c` |
| Node selección Windows | `node scripts/ci/ejecutar-node.mjs --plataforma windows` | 2 archivos; 170 casos | 187 876 ms | 0 | `ce3e78f7771f23638facfa40cd859e2c357f09e08e24f051dba07c638a6c5e56` |
| Contratos PowerShell por selector | `powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -File scripts/ci/contratos.ps1` | 2 contratos acreditados; 100 + 33 = 133 comprobaciones | 8 547 ms de grupo | 0 | `373e692a61fbccf5874072a1fce1a2f4029376c5c563e6be6364c2b90439ddf3` |
| Enlaces | `node scripts/ci/verificar-enlaces.mjs` | 80 documentos; 1 810 enlaces; 7 imágenes; 224 anclas | 1 171 ms | 0 | `35d814ef5c2dafe557fc41f8869abba5ccba818d091578f7cacb2f44fc9a6920` |
| Python carga | `node scripts/ci/ejecutar-python.mjs corpus` | 11 pruebas | 634 ms | 0 | `292e619afb99afc3e66bc51548c81785099d7f9541f4486dedc943995485b31d` |
| Python migración | `node scripts/ci/ejecutar-python.mjs migracion PYTHON_MIGRACION` | 107 pruebas | 10 028 ms | 0 | `a3b94fc1ed73142573e5f9b9081354166d3309307a8a9d73e896701dee58b36b` |

Los tiempos de las siete ejecuciones no se suman como si fueran una ejecución secuencial: varias comenzaron en paralelo. Las 133 comprobaciones PowerShell y los objetos documentales no son pruebas Failsafe ni casos Node.

Los dos contratos PowerShell fueron ejecuciones locales con dobles, sin servicios de aplicación. El selector comprobó su ejecución y sus recuentos —100 comprobaciones de eliminación y 33 de RF-33—, no un destino de laboratorio. Los 8 547 ms pertenecen al grupo completo y no se asignan por separado a cada archivo.

### 5.2 Recálculo Node individual complementario

Cada archivo se midió con `node scripts/ci/ejecutar-node.mjs --un-archivo <ruta>` en una comprobación complementaria en Windows. Todos registraron salida 0, 0 fallos y 0 omitidas. Los errores y las cancelaciones no se reportaron por separado y conservan el estado `NO_INFORMADO`; no se convierten en cero. Estas ejecuciones desglosan las selecciones, pero **no se vuelven a sumar** al total de C.

| Clave | Archivo | Casos | Duración | SHA-256 de archivo | SHA-256 de salida individual |
|---|---|---:|---:|---|---|
| `NODE-ACTIVIDAD` | `src/test/js/actividad-agente.test.js` | 29 | 203 ms | `2007e6a9b5f65dd8d2ef5ef2dc1c6f40ab6a488f050bbf4db5b0a4a3071ab727` | `542803231796db9ba5a7d21489267a6e37b70dbef44240f0bf9c8c5a97b16feb` |
| `NODE-CHAT` | `src/test/js/chat.test.js` | 13 | 149 ms | `d5111a8a2078bc540db18740bce73ddab886db6d97d84627c450c959807f2793` | `52c897232a282dc6624917fe2281f3c02c399e91e1f80d8d9788b4b93ae20146` |
| `NODE-CONOCIMIENTO` | `data-models/mongodb-model/tests/conocimiento.test.cjs` | 8 | 161 ms | `77162c65459716eaa6e9636b09edb6d186b8e7e1d93a0f71f2031a7ec72fcdb5` | `38c1fe71e0f49eb93bd99e85dd2d5955ffc69f8bd929e10c7bb4cf0de9ef21ad` |
| `NODE-MEMORIA` | `data-models/mongodb-model/tests/memoria.test.cjs` | 9 | 151 ms | `a99733fc1d9a990244ba32524ed52f38d249e7724fafb33c74d9bb58cee6b6e0` | `8d637d7a35c8e1805318c5ec588c58bddcac6a3b189d84557d283ced0ede6109` |
| `NODE-CARGA` | `knowledge-base/carga/tests/carga.test.js` | 8 | 129 ms | `882fec60685cb10cd1aea7dd8ae585d1b446c9edd9b519c1a15268a873f1f324` | `43ed68aa72feebf24b641679c6bebb4de607b864555741a06e174f9ddb5d901a` |
| `NODE-RF33` | `data-models/mongodb-model/tests/rf33.test.cjs` | 40 | 345 ms | `c3acd41b87d9b7c5fdf74acf85c6ba5844e00d7d1055dc8243221e14f71cfd69` | `82d9429fe6708749197b6fe1c4e0f9941b0e9fcdb69bc645541237a68df2d66d` |
| `NODE-CI-EJECUTAR-NODE` | `scripts/ci/ejecutar-node.test.mjs` | 13 | 4 755 ms | `236a9fe69fd750d600c217a69235e86ecbfd805de677d9e87570f2d47409ea6c` | `91d0e326aa904f4926316ffe661aa953953714ae5048eba66c4092a2b13332e3` |
| `NODE-CI-EJECUTAR-PYTHON` | `scripts/ci/ejecutar-python.test.mjs` | 4 | 120 ms | `186f3b0a8619bb9c86f84b7e9c30fc15b28df800e81d6ba7e627555ae82e7856` | `81f179c368201f4be75d7813e312304d113c7dbd0bf120fdb4abd3aae27dbdb9` |
| `NODE-CI-EXIGIR-SUREFIRE` | `scripts/ci/exigir-surefire.test.mjs` | 9 | 1 858 ms | `5ccfd2979fe810586c01a8d8a10bb36dacf6faa358925cceb7a6dcc95e758cd3` | `03c8f6b4bac5cac8f89071f1c8d24e84a9b378af1c2df4f7e0e10168049bd9d9` |
| `NODE-CI-RESUMEN` | `scripts/ci/resumen.test.mjs` | 4 | 841 ms | `393a3dd92754e76041ba7578a687cffbf96efac90e6cb86572d5f339cbac763b` | `dafcebee4acd473f50bfe74663f9a1a3fb035aa174624083f3711c2cb76ee27f` |
| `NODE-CI-VERIFICAR-ENLACES` | `scripts/ci/verificar-enlaces.test.mjs` | 12 | 3 391 ms | `b7b0424e93cbaa2dce2115314a698018e150c71245df51518f08cb1ee3fee361` | `812e9cd5446f61d460d1cc0bf2ac413df27bca1d08b7535be3ef1ba28342ae62` |
| `NODE-CI-CONTRATOS` | `scripts/ci/contratos.test.mjs` | 20 | 119 247 ms | `7220c168ba1916f2b46a09e5571a9a78ea766a90ef1bf0f522faaf4e44b2d625` | `e7ca0da2f67a659d2712db6c3bf8cc13926d7480ab3239ab64c328950e3118a3` |
| `NODE-RF33-LABORATORIO` | `scripts/tests/rf33-laboratorio.test.cjs` | 150 | 102 686 ms | `9fd8182fe092688889e5cc847023daec862cf39a1fc3a4f78a23cb34681961aa` | `03de2375b1e12a08fd222378d1eb5d72475cca46800816977ff8850058e58571` |
| **Selección Linux** | **11 archivos** | **149** | **18 417 ms de selección** | — | `0ca0695a64321df40801ccf66a16ea2d276696819502320549f5b23f04cca41c` |
| **Selección Windows** | **2 archivos** | **170** | **187 876 ms de selección** | — | `ce3e78f7771f23638facfa40cd859e2c357f09e08e24f051dba07c638a6c5e56` |

Las duraciones individuales no sustituyen las duraciones de las selecciones agrupadas. Los 20 casos de `contratos.test.mjs` no equivalen a las 133 comprobaciones PowerShell que ese archivo ayuda a orquestar.

### 5.3 Dos intentos Maven sobre C

Ambos intentos usaron el perfil completo, copias desechables, datos sintéticos y el comando `mvnw.cmd -o -B verify -Pintegracion`. Los tiempos corresponden a Maven; la preparación y limpieza tuvieron ventanas propias.

| Intento | Inicio y fin Maven | Duración / salida | Surefire | Failsafe | Causa y recuperación | Huellas |
|---|---|---:|---|---|---|---|
| **C-inicial** | 20:44:20.665 → 20:47:46.588 | 205 923 ms / **1** | 98 clases; 1 177 pruebas; 0/0/0 | 18 clases; 133 pruebas; **1 fallo**, 0 errores, 0 omitidas | Faltaban cuatro operadores sintéticos de muestra. `AccesoIntegracionIT` registró 2 pruebas y 1 fallo; 23/24 pasos correctos. El entorno fue retirado. | Salida `d8c5b0313ee57902508351a2e731fb1b2a79a46ab968942b6573dc2144982bf8`; acta `12f7117d04094e42943ca690f4c7f4b9b87eb177e84b0e177a48485dce2bde15` |
| **C-completa** | 20:51:09.762 → 20:54:51.010 | 221 248 ms / 0 | 98 clases; 1 177 pruebas; 0/0/0 | 18 clases; 133 pruebas; 0/0/0 | En un entorno nuevo se precargaron cuatro identidades sintéticas inertes. La prueba de alta usa sus propias identidades. 25/25 pasos correctos; entorno retirado. | Salida `e2c5f09bc8a87fc084754ad439f397933b6e138cfb98a3726b99f25fb8b00033`; acta `3203e0738ff184641c20e2da8f57e59eb0121d50bdf1eddce2efec126ddbc470` |

Una preparación de infraestructura anterior no publicó sus puertos y fue descartada antes de cargar datos. No se contabiliza como un tercer intento Maven ni se confunde con el fallo de C-inicial. La recuperación de C no modificó pruebas ni guardas y no tiene relación con el falso positivo 401 del contraste histórico.

### 5.4 Cambio de la selección Node Windows

Frente al ensayo preparatorio anterior, solo cambió `scripts/ci/contratos.test.mjs`: de `fbd077e3314b1b1050f96236dae4374dc66a21a2db4e979008a9a28af95d829f` a `7220c168ba1916f2b46a09e5571a9a78ea766a90ef1bf0f522faaf4e44b2d625`. Las otras 14 rutas inventariadas conservaron su huella.

La selección Windows pasó de 119 casos en el primer ensayo a 165 en el segundo y **170 en C**. En C se conocen 20 casos de `contratos.test.mjs` y 150 de `rf33-laboratorio.test.cjs`. El ensayo anterior no aportó desglose individual suficiente para distribuir las diferencias de forma retrospectiva; por ello no se atribuye una parte del incremento a un archivo sin evidencia.

### 5.5 RF-45, perfiles, entorno y arranque

- **RF-45:** `ReglasPedidosRf45IT` registró 2/2 pruebas sin fallos dentro de C-completa, con control de 50 reglas. Esas dos pruebas ya pertenecen a las 133 de Failsafe y no se agregan de nuevo.
- **Controles dentro de Surefire:** `WellmartRagApplicationTests` 1/1, `PerfilesMongoTests` 11/11 y `ValidacionAtlasTests` 17/17 pertenecen a las 1 177 pruebas. Sus nombres no acreditan por sí solos un arranque Atlas ni una conexión externa.
- **Verificación de entorno:** 15 etapas satisfactorias, incluida la preparación; 97 363 ms; salida 0; huella `b421e05c1909e355e9ee88410d082add0711b102fe263fbc4235ae8a61cbe416`. Son etapas, no 15 pruebas.
- **Arranque local:** JAR con SHA-256 `d1db855cb63f259823efd3d8af6aa23eeba415259ab208c441d8e44eaf0933ec`, perfil `local` y escucha en la interfaz de bucle local. Se comprobaron el inicio de Spring, el formulario de operadores, `/login` con HTTP 200 y `/` → `/login` con HTTP 302. No se enviaron credenciales, no se usó el chat y no hubo conexión a Atlas.

  El comando utilizado se reproduce con marcadores en lugar de puertos operativos:

  ```text
  java -jar wellmart-rag-0.0.1-SNAPSHOT.jar --spring.profiles.active=local --server.address=127.0.0.1 --server.port=<puerto-local> --spring.ai.anthropic.base-url=http://127.0.0.1:<puerto-aislamiento-proveedor> --logging.level.org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration=OFF
  ```

- La ventana Java de 166 475 ms incluye observación y retirada, no es latencia de arranque. El proceso fue detenido y los recursos restantes fueron cero; huella de salida `1b1ea28fc12244a3e3444e9527bddf8129e1f368bc1b8fa9fcb8e7531fdcc265`.

Estas mediciones no acreditan un arranque positivo en Atlas, un ensayo Atlas, mediciones de recuperación ni una instalación desde cero.

### 5.6 Validación remota separada

La ejecución pública de [Integración continua](https://github.com/bigfito/wellmart-roc/actions/runs/49963038213) terminó con **6/6 trabajos satisfactorios** en la revisión `b5b01e749a7517a574f7767229fe81c640d0d164`, rama `codex/validacion-c`. Es otra revisión con adaptación acotada de CI, no el inventario C local.

La ejecución remota no incluyó la integración de datos. Sus resultados de Java, Node, Python, contratos y documentación sirven como validación remota separada y no se suman a los totales locales ni se atribuyen al HEAD base.

## 6. Manifiesto y cómputo sin duplicados

[manifiesto-c.csv](regresion/manifiesto-c.csv) contiene **24 claves compuestas únicas** (`corrida_id`, `suite_id`). Conserva los cinco identificadores Node iniciales, sustituye la fila genérica de contratos PowerShell por sus dos especializaciones y registra las 15 rutas de prueba inventariadas para C.

### 6.1 Total representativo por motores

| Motor o selección | Cantidad que se cuenta una vez |
|---|---:|
| Surefire base | 1 177 pruebas |
| Failsafe, C-completa | 133 pruebas |
| Node, selección Linux en host Windows | 149 casos |
| Node, selección Windows | 170 casos |
| Python carga | 11 pruebas |
| Python migración | 107 pruebas |
| **Total contrastado por motores** | **1 747** |

El total solo agrupa unidades compatibles. Fuera de esa suma quedan 133 comprobaciones PowerShell, 80 documentos, 1 810 enlaces, siete imágenes, 224 anclas, 15 etapas de entorno, seis trabajos remotos y los criterios de arranque.

### 6.2 Controles que no se suman

| Control | Relación con el total |
|---|---|
| Surefire dentro de C-completa | Repite las mismas 1 177 pruebas del Surefire base; control cruzado, no suma |
| Recálculo Node por archivo | Desglosa 149 + 170 casos ya contados; no suma |
| RF-45 | Dos pruebas incluidas en las 133 de Failsafe; control funcional, no suma |
| Perfiles y contexto Spring | 1 + 11 + 17 pruebas incluidas en Surefire; no suman |
| Contraste histórico 133/132 | Cinco corridas sobre otras revisiones; no son resultados adicionales de C |
| C-inicial | Intento fallido conservado; se sustituye por C-completa para el resultado final sin borrar su historia |
| Arranque y verificación de entorno | Criterios y etapas, no nuevas pruebas del motor |
| Actions | Seis trabajos remotos en otra revisión; no suman a C local |

## 7. Resultados reutilizables por área funcional

Esta es la única tabla de referencia para reutilizar resultados. Su uso exige que la instantánea destinataria siga siendo C o que los resultados afectados se revaliden expresamente.

| Área funcional | Resultado reutilizable | Limitación y revalidación |
|---|---|---|
| Reglas de pedidos RF-45 | 2/2 pruebas en `ReglasPedidosRf45IT` y control de 50 reglas, dentro de C-completa | No duplicar las dos pruebas fuera de Failsafe. Revalidar reglas, datos sintéticos y clase si cambia el alcance funcional |
| Arranque y perfiles | Arranque local acreditado; `/login` 200; `/` → `/login` 302; perfil `local`; recursos retirados. Controles Surefire: contexto 1/1, perfiles Mongo 11/11 y validación Atlas 17/17 | No afirmar Atlas real, chat, instalación ni recuperación. Repetir arranque y comprobar perfil/destino si cambian configuración, empaquetado o dependencias |
| Seguridad e integración | Integración C-completa: 18 clases, 133 pruebas, 0/0/0; incluye `SeguridadRf09IT` 7/7 | No convierte el agregado en una auditoría de seguridad independiente. Revalidar reglas, datos y clases afectadas por cualquier cambio |
| Documentación y validación remota | 80 documentos, 1 810 enlaces, siete imágenes y 224 anclas; salida 0. CI remoto 6/6 como control separado | Los objetos documentales no son pruebas. Regenerar enlaces si cambia cualquier documento o activo; no atribuir el remoto a C local |
| Consolidación y cierre | Total local por motores: 1 747; manifiesto de 24 claves; validación remota 6/6 en `b5b01e749a7517a574f7767229fe81c640d0d164` | Mantener separadas revisión local y remota. No sumar Actions ni C-inicial. Volver a conciliar todas las cifras si cambia C o la definición CI |

Si cambia la instantánea, se debe registrar una nueva identidad de inventario, comparar entradas funcionales y huellas de suites, invalidar las mediciones afectadas y sus dependientes, y repetir la regresión pertinente antes de reutilizar nuevos totales. Una huella estable en un archivo no basta para prometer que el agregado completo sigue vigente.

## 8. Límites y pendientes

| Elemento | Estado y límite |
|---|---|
| Causalidad histórica 133/132 | Mecanismo reproducido; causa original no probada por ausencia del SHA real, argumentos efectivos y reportes originales de B5 |
| C-inicial | Fallo conservado por ausencia de cuatro operadores sintéticos; no se presenta como éxito ni como parte del total final |
| IT-401 | Corrección posterior aislada; requiere revalidación si cambia la prueba y no altera estas cifras |
| Atlas, instalación y recuperación | No ejecutados como tales en esta regresión; los nombres de pruebas no sustituyen esos ensayos |
| Validación remota | Satisfactoria en otra revisión; sin integración de datos y sin agregación a C local |
| Vigencia y revalidación | Los resultados describen la instantánea C identificada en este documento; cualquier cambio funcional exige invalidar y repetir las mediciones afectadas antes de reutilizarlas |

## 9. Método de esta consolidación

La revisión usó lectura estática de los documentos públicos y de agregados depurados, verificación SHA-256 de insumos y conservación, reconciliación aritmética y comparación de identidades de clase/método. Se copiaron sin transformación los agregados públicos Surefire por clase y se conservaron las huellas Failsafe en el agregado tabular.

No se crearon scripts ni se modificaron pruebas, código, datos o configuración. No se ejecutaron suites, aplicaciones, servicios, Docker, Actions ni accesos de red. Las huellas de contenido y los controles editoriales permiten comprobar la integridad y conservación de las evidencias.
