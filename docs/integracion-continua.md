# Integración continua

**Español (México)** · [English (US)](integracion-continua.en.md)

Esta guía describe el workflow [`.github/workflows/ci.yml`](../.github/workflows/ci.yml). No usa secretos, archivos privados, Docker, Atlas ni el modelo real. Los perfiles Maven `integracion` y `evaluacion` quedan fuera: el primero necesita el laboratorio y el segundo, una corrida autorizada.

El flujo se ejecuta automáticamente en `main` (6/6 trabajos en verde), tras la [validación histórica de la rama de prueba](https://github.com/bigfito/wellmart-roc/actions/runs/49963038213). Las insignias de la portada y la guía técnica siguen a `main`:

```markdown
[![CI](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/bigfito/wellmart-rag-elevenlabs/actions/workflows/ci.yml)
```

El control de protección de `main` debe exigir el job `Resumen`. Ese job no vuelve a descargar el repositorio: recibe el resultado y los totales de cada job por sus salidas. Imprime la URL de la ejecución, `github.sha`, clases y pruebas Java, archivos y casos Node de Linux y de Windows, pruebas de cada grupo Python y documentos revisados. Falla si un job no termina en `success` o si cualquiera de esos nueve totales llega vacío, en cero o con un valor que no es un entero positivo. Los contratos PowerShell no aportan un total al resumen, porque su ausencia es legítima antes de P07. Cuando P07 está en el inventario, sus contratos son obligatorios y su fallo, ausencia o falta de recuento hace fallar el job Windows.

## Inventario

Todos los ejecutores parten de `git ls-files`. Un archivo sin seguimiento no entra en ninguna corrida, aunque esté en `scripts/ci/` o tenga el nombre de una prueba. Por eso las pruebas de `scripts/ci/*.test.mjs` solo corren cuando están en el índice o en un commit, y ningún ejecutor fija cuántos archivos o casos debe haber. Una suite nueva entra por su nombre al quedar rastreada.

## Qué ejecuta cada job

| Job | Plataforma | Garantía | Comando |
|---|---|---|---|
| Java 25.0.5 | `ubuntu-24.04`, Temurin 25.0.5, Node 24.23.0 | El script borra `target/surefire-reports`, lanza `./mvnw -B verify -Dlogging.level.org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration=OFF` con `-Dci.invocacion=<uuid>` nuevo y exige que el XML de cada clase lleve ese identificador. Un informe de otra corrida falla aunque su fecha sea posterior a la fuente. Clases según la convención Surefire (`Test*.java`, `*Test.java`, `*Tests.java`, `*TestCase.java`) con anotaciones de prueba; `*IT` queda fuera. Fallan la clase ausente, cero pruebas, `Skipped` mayor que cero, fallos, errores y la orden Maven con código distinto de cero. | `node scripts/ci/exigir-surefire.mjs -- ./mvnw -B verify -Dlogging.level.org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration=OFF` |
| Node 24.23.0 | `ubuntu-24.04` | Archivos `*.test.js`, `*.test.cjs`, `*.test.mjs` y `*.spec.js` rastreados que no invocan `powershell` ni `pwsh`. Cada archivo corre aparte y sus casos salen del `test:summary` que `node:test` emite para ese archivo. No hay filtro de texto: cuenta lo que el archivo registra y ejecuta, sea cual sea el nombre local de la función (`import prueba from "node:test"` vale). Un archivo que no registra casos falla aunque `node:test` lo muestre como una prueba aprobada. `skip`, `todo`, cancelación o fallo hacen fallar el archivo. | `node scripts/ci/ejecutar-node.mjs --plataforma linux` |
| Python 3.13.14 y uv 0.13.13 | `ubuntu-24.04` | Cada `test_*.py` rastreado se ejecuta solo. El nombre del módulo tiene que coincidir completo: `test_uno` no cubre `test_uno_dos`. `skipped=` o un archivo sin seguimiento no cuentan. | `node scripts/ci/ejecutar-python.mjs corpus` y `migracion` |
| Documentación pública | `ubuntu-24.04`, historial completo | Markdown rastreado fuera de la coordinación privada: enlaces relativos, rutas que empiezan por `/`, destinos entre ángulos, anclas HTML, numeración de GitHub, imágenes rastreadas y presentes, y `blob/<commit>` con ancla o rango válido. Los enlaces a `blob/main` se validan contra los archivos rastreados de la rama en revisión. Las referencias fijas fallan por falta de evidencia si el commit no está en el historial local. | `node scripts/ci/verificar-enlaces.mjs` |
| Contratos PowerShell y Node de Windows | `windows-2022`, Node 24.23.0 | Primero los archivos Node rastreados que invocan `powershell` o `pwsh`. Después los `*.Tests.ps1` y `*.pruebas.ps1` rastreados que superan la selección positiva y los contratos obligatorios declarados, como se describe en [Preparar un contrato de P07](#preparar-un-contrato-de-p07). | `node scripts/ci/ejecutar-node.mjs --plataforma windows` y `scripts/ci/contratos.ps1` |

Linux y Windows reparten el mismo inventario Node: cada archivo cae en una sola plataforma y la unión de las dos es el inventario completo. En Windows, `ejecutar-node.mjs` sin `--plataforma` recorre una vez ese inventario completo. Los totales Node del resumen son los de cada plataforma: no separan las suites de producto de las regresiones de `scripts/ci`.

El trabajo Java desactiva el aviso de contraseña efímera de Spring, valida los recuentos de Surefire y solo imprime el resumen comprobado. La salida bruta de Maven se descarta. Si falla la ejecución, reproduce la orden localmente. Tras una ejecución correcta se comprueban los archivos de texto y se publican únicamente los informes de `target/surefire-reports/*.txt` durante 14 días. Si la comprobación detecta el aviso de contraseña o un archivo ilegible, el trabajo falla antes de publicar el artefacto.

## Reproducir en local

Desde la raíz de un checkout donde todos los archivos estén rastreados, con JDK 25, Node 24 y Python 3.13:

```powershell
node scripts/ci/exigir-surefire.mjs -- .\mvnw.cmd -B verify -Dlogging.level.org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration=OFF
node scripts/ci/ejecutar-node.mjs
node scripts/ci/ejecutar-python.mjs corpus
uv venv --python 3.13.14 target/venv-ci
uv pip install --python target/venv-ci/Scripts/python.exe -r migration/requirements.txt
node scripts/ci/ejecutar-python.mjs migracion target/venv-ci/Scripts/python.exe
node scripts/ci/verificar-enlaces.mjs
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/ci/contratos.ps1
```

Antes del commit, los archivos nuevos no forman parte del inventario. Para ensayar el conjunto completo sin tocar el repositorio de trabajo, clona la rama en una carpeta temporal, copia ahí las altas y añádelas con `git add` al índice de esa copia. No hace falta ningún commit.

En Ubuntu el intérprete de Python del venv es `target/venv-ci/bin/python`. El verificador de enlaces compara las rutas con la lista de Git, así que una diferencia de mayúsculas falla también en Windows.

## Diagnóstico

| Síntoma | Qué mirar | Qué no hacer |
|---|---|---|
| `Informe ajeno a la invocación vigente` | Si `target/surefire-reports` trae informes que no generó esta orden Maven | No lanzar Maven por separado y reutilizar sus informes |
| Una clase no aparece o trae `Skipped` | El informe Surefire de esa clase | No sumar clases de otra corrida ni contar `*IT` |
| `Archivo vacío` en Node | Si el archivo registra algún caso al cargarse; un `test()` dentro de un `if` que no se cumple, un comentario o una referencia sin llamada no cuentan | No contar el nombre del archivo como caso ni exigir que la función se llame `test` |
| Node omite un caso o lo deja en `skip` o `todo` | El `test:summary` de ese archivo: los casos ejecutados son los aprobados más los fallidos | No rastrear el archivo a medias ni moverlo a la otra plataforma |
| Python devuelve código distinto de cero o `skipped=` | La salida de ese `test_*.py`, no la de un nombre que solo lo contiene | No descubrir el directorio: un archivo sin seguimiento entraría en la corrida |
| Un enlace existe en el disco y la CI lo rechaza | Tiene que estar en Git y seguir existiendo en el disco, con la misma caja | No resolver archivos privados, ignorados, la coordinación privada ni saltar a la raíz desde un enlace relativo |
| Dos títulos iguales | Se recorre el conjunto ya usado: `X`, `X-1`, `X` producen `x`, `x-1` y `x-2` | No numerar solo las repeticiones del mismo texto |
| `Contrato fallido` | La línea `orden fallida` o `error` de su salida | No añadir `exit 0` al final para tapar un fallo anterior |
| `Declaracion invalida` | El motivo: `scripts/ci/contratos-declarados.json` falta, no está en Git, no es JSON, está vacío o no contiene completo el canon de P07 | No vaciar ni editar la declaración para que el job pase |
| `Contrato obligatorio de P07 no ejecutable` | El motivo: falta en Git o en el disco, está vacío, no carga su dependencia con `Join-Path $PSScriptRoot`, no redefine la puerta, la dependencia ejecuta código al cargarse o algo puede crear procesos | No quitarlo de la declaración para que el job pase |
| `Contrato sin recuento efectivo` o `bloqueada por la barrera` | Si el contrato terminó en cero sin escribir `Todas las comprobaciones pasaron (N).`, o si intentó arrancar una aplicación o un script no declarado | No sustituir la puerta por una llamada real |
| `Arnes excluido` | El motivo impreso: servicio, ruta a otro script, nombre dinámico, ejecución dinámica o invocación indeterminada a otro intérprete | No disfrazar la orden para que el análisis no la vea; escribir la orden interna como cadena fija |
| El job Resumen no cierra | Qué resultado no es `success` o qué total llegó vacío o en cero | No relanzar Actions sin autorización |

El rechazo inicial de las dos secciones `Memoria` del README, líneas 579 y 1154, era un falso positivo: GitHub asigna `#-memoria` a la primera y `#-memoria-1` a la segunda. Los títulos se conservan.

## Preparar un contrato de P07

Un contrato sin servicios es un `*.Tests.ps1` o `*.pruebas.ps1` rastreado que no termina en `.IT.ps1` y que no está declarado como contrato obligatorio. Antes de ejecutarlo, `contratos.ps1` lo analiza con el analizador de PowerShell, sin ejecutarlo. Solo se ejecuta si cada orden tiene un nombre fijo y ninguna es:

- un servicio, como `docker`, `podman`, `kubectl`, `mongosh`, `mongod`, `psql` u `ollama`, también dentro de una asignación, una subexpresión, una cadena expandible o un bloque;
- una ruta a otro script o ejecutable, o un nombre con extensión de script;
- una ejecución dinámica: `& $variable`, `Invoke-Expression`, `Start-Process`, `Invoke-Command`, trabajos o `System.Diagnostics.Process`;
- una invocación a otro intérprete que no se pueda verificar de forma estática.

Para `powershell`, `pwsh`, `cmd`, `bash`, `sh` y `wsl`, cada argumento tiene que ser una cadena fija o, en PowerShell, un bloque `{ … }`. Una variable, una cadena con `$variable` o `$( … )`, un splat, una subexpresión o un parámetro con valor dinámico hacen la invocación indeterminada. En PowerShell, la orden de `-Command` se analiza con estas mismas reglas; `-File`, `-EncodedCommand`, la ausencia de orden y los parámetros no reconocidos son indeterminados. En `cmd` se exige `/c` y una orden sin `%`, `!` ni `^`; en `bash`, `sh` y `wsl`, sin `$`, comilla invertida ni `\`. Ninguna palabra de esas órdenes puede ser un servicio, una ruta, un script u otro intérprete. `wscript` y `cscript` siempre son arneses. Lo indeterminado se lista como arnés y no se ejecuta.

Docker puede aparecer en un comentario o en una cadena que no se ejecuta. Un archivo que no supera el análisis se lista como arnés con su motivo y no se ejecuta. Un archivo vacío o con error de sintaxis falla. `powershell -File scripts/ci/contratos.ps1 -Clasificar <archivo o carpeta>` muestra la clasificación sin ejecutar nada.

Cada contrato corre en un proceso de Windows PowerShell propio con `ErrorActionPreference` en `Stop`. El contrato falla si una orden nativa termina con código distinto de cero en cualquier punto, aunque la siguiente termine bien; si escribe un error no capturado, aunque baje la preferencia a `Continue`; si lanza una excepción; o si termina con `exit` distinto de cero. La salida de error de una orden nativa que termina en cero no es un fallo. Un error capturado con `try`/`catch` tampoco.

### Contratos obligatorios declarados

Los contratos de P07 cargan un script operativo por dot-source y sustituyen su única puerta hacia Docker por un doble. El análisis general los rechaza por nombre dinámico, y con razón. Por eso [`scripts/ci/contratos-declarados.json`](../scripts/ci/contratos-declarados.json) los nombra uno a uno, con su dependencia y su puerta. No es una excepción por nombre o sufijo: cada contrato declarado solo se ejecuta si el analizador de PowerShell prueba, sin ejecutar nada, que:

- el contrato y la dependencia están rastreados y presentes, y el contrato no está vacío;
- el contrato carga una sola vez la dependencia declarada, con `. (Join-Path $PSScriptRoot '<ruta fija>')`, y después redefine la puerta;
- el contrato no invoca servicios, intérpretes ni otros scripts por nombre fijo;
- al cargarse, la dependencia solo define funciones, asigna constantes (sus únicas órdenes son `Join-Path` y `Split-Path`) y protege su `main` con `if ($MyInvocation.InvocationName -ne '.')`; no tiene parámetros obligatorios ni bloques `begin` o `process`;
- ninguno de los dos usa `Start-Process`, `Invoke-Expression`, `Invoke-Command`, trabajos, `Add-Type` ni `System.Diagnostics.Process`.

Después corre con una barrera estricta: en ese proceso, cualquier aplicación nativa y cualquier script que no sea el contrato o su dependencia se sustituye por un error que hace fallar el contrato. La política de fallos es la misma de los demás contratos y, además, el contrato tiene que terminar en cero con una línea `Todas las comprobaciones pasaron (N).` con N mayor que cero. El selector imprime N por contrato y la suma, sin compararlos con un total fijo.

La declaración tiene que estar rastreada en Git, ser JSON válido y contener el canon de P07 que `contratos.ps1` lleva fijado: el paquete `P07` una sola vez, sus dos contratos con su dependencia y su puerta exactas, sus diez marcas y la marca de función. Los paquetes y los contratos no se pueden repetir y ningún campo puede faltar. Una declaración ausente, sin seguimiento, inválida, con la lista vacía o incompleta, o con nombres repetidos o cambiados hace fallar la selección con `Declaracion invalida: <motivo>`. Aun así, los contratos de P07 se evalúan con el canon: una declaración rota nunca desactiva la obligación ni deja de ejecutar lo que se puede probar.

Las marcas de P07 son sus diez rutas nuevas reales: `data-models/mongodb-model/tests/rf33.test.cjs`, `docs/rf-33-borrado.md`, los dos contratos, `scripts/tests/rf33-laboratorio.ps1`, `scripts/tests/rf33-laboratorio.js`, `scripts/tests/rf33-laboratorio.test.cjs` y las tres clases Java de exclusión de borrado (`ClienteEnEliminacionException`, `ExclusionBorradoCliente` y su prueba). También cuenta la función `Invoke-DockerRf33` dentro de `scripts/eliminar-datos-cliente.ps1`, que solo existe en la versión de P07. Basta una sola marca rastreada para que los dos contratos sean obligatorios: faltar uno o ambos hace fallar el job. Sin ninguna marca y con la declaración correcta, el mensaje es de ausencia legítima.

Para repetir la selección, ejecuta en un checkout con P07 rastreado, o en una copia de ensayo con las altas en su índice, `powershell -NoProfile -ExecutionPolicy Bypass -File scripts/ci/contratos.ps1`. La salida enumera los problemas de la declaración, cada decisión, el motivo de cada exclusión y el recuento de cada contrato obligatorio. Las pruebas de `scripts/ci/contratos.test.mjs` repiten cada marca por separado y cada variante de declaración rota con dobles inocuos en las rutas reales de P07.

Si no hay ningún contrato ni marca de P07 y la declaración es correcta, el mensaje es de ausencia: no significa que P07 se haya ejecutado. Si todos los presentes son arneses y no hay obligatorios, el mensaje lo dice y tampoco cuenta como ejecución de P07.

## Corrida remota

El 16 de diciembre de 2026 (CDMX) se ejecutó el flujo por un push autorizado a `codex/validacion-c`. Para ese ensayo se incluyó expresamente la rama en el disparador de push. Se conservan para la entrega los eventos ordinarios de `main`, las propuestas de cambio y el lanzamiento manual. La verificación de la revisión de salida tendrá su propio registro.

La [ejecución 49963038213](https://github.com/bigfito/wellmart-roc/actions/runs/49963038213) corresponde al commit `b5b01e749a7517a574f7767229fe81c640d0d164` de la rama de validación. Java ejecutó 1 177 pruebas de 98 clases. Node ejecutó 149 casos de 11 archivos en Linux y 170 de 2 archivos en Windows. Python ejecutó 11 pruebas de carga y 107 de migración. El verificador revisó 80 documentos. Windows acreditó además los dos contratos de PowerShell con 100 y 33 comprobaciones. El perfil Maven de integración se verifica por separado en un laboratorio local.
