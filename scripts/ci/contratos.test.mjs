import assert from "node:assert/strict";
import { execFileSync, spawnSync } from "node:child_process";
import { mkdtempSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";
import test from "node:test";
import { fileURLToPath } from "node:url";

const script = fileURLToPath(new URL("./contratos.ps1", import.meta.url));
const RUTA_DECLARACION = "scripts/ci/contratos-declarados.json";
const DECLARACION_REAL = readFileSync(new URL("./contratos-declarados.json", import.meta.url), "utf8");

function escribir(raiz, nombre, contenido) {
  const destino = path.join(raiz, nombre);
  mkdirSync(path.dirname(destino), { recursive: true });
  writeFileSync(destino, contenido);
}

// Inventario temporal: `git init` y `git add` en una carpeta propia, sin commits. Lleva la
// declaración real rastreada salvo que el caso la cambie o la quite con null.
function repositorio(archivos) {
  const raiz = mkdtempSync(path.join(tmpdir(), "p06-contratos-"));
  execFileSync("git", ["init", "-q"], { cwd: raiz });
  const todo = { [RUTA_DECLARACION]: DECLARACION_REAL, ...archivos };
  for (const [nombre, contenido] of Object.entries(todo)) {
    if (contenido === null || contenido === undefined) continue;
    escribir(raiz, nombre, contenido);
    execFileSync("git", ["add", "--", nombre], { cwd: raiz });
  }
  return raiz;
}

function texto(buffer) {
  if (!buffer || buffer.length === 0) return "";
  return buffer[1] === 0 ? buffer.toString("utf16le") : buffer.toString("utf8");
}

function correr(raiz, extra = []) {
  const resultado = spawnSync("powershell", ["-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script, "-Raiz", raiz, ...extra], {
    encoding: "buffer",
  });
  return { status: resultado.status, stdout: texto(resultado.stdout), stderr: texto(resultado.stderr) };
}

// Clasifica texto inerte guardado como .txt: el script lo analiza y nunca lo ejecuta.
function clasificar(textos) {
  const carpeta = mkdtempSync(path.join(tmpdir(), "p06-clasificar-"));
  const nombres = Object.keys(textos);
  nombres.forEach((nombre, indice) => escribir(carpeta, `${String(indice).padStart(2, "0")}-${nombre}.txt`, textos[nombre]));
  const salida = correr(carpeta, ["-Clasificar", carpeta]);
  assert.equal(salida.status, 0, salida.stderr);
  const estados = {};
  for (const linea of salida.stdout.split(/\r?\n/).filter(Boolean)) {
    const [archivo, estado] = linea.split("\t");
    estados[archivo.replace(/^\d\d-/, "").replace(/\.txt$/, "")] = estado;
  }
  return estados;
}

test("la ausencia de contratos no se presenta como ejecución de P07", () => {
  const raiz = repositorio({ "README.md": "# Base\n" });
  const resultado = correr(raiz);
  assert.equal(resultado.status, 0, resultado.stderr);
  assert.match(resultado.stdout, /Ausencia legitima/);
  assert.match(resultado.stdout, /No es una ejecucion de P07/);
});

test("descubre niño.Tests.ps1 con espacio y no toma un comentario docker como arnés", () => {
  const raiz = repositorio({});
  const nombre = path.join("carpeta con espacio", "niño.Tests.ps1");
  escribir(raiz, nombre, "# menciona docker pero no lo ejecuta\nexit 0\n");
  execFileSync("git", ["add", "--", nombre], { cwd: raiz });
  const resultado = correr(raiz);
  assert.equal(resultado.status, 0, `${resultado.stdout}\n${resultado.stderr}`);
  assert.match(resultado.stdout, /niño\.Tests\.ps1/);
  assert.match(resultado.stdout, /Contratos sin servicios: 1; arneses excluidos: 0/);
});

test("un contrato vacío y un hijo fallido hacen fallar el proceso", () => {
  const vacio = repositorio({ "vacio.Tests.ps1": "   \n" });
  const corridaVacia = correr(vacio);
  assert.notEqual(corridaVacia.status, 0, `${corridaVacia.stdout}\n${corridaVacia.stderr}`);
  const hijo = repositorio({ "hijo.Tests.ps1": "powershell -NoProfile -Command \"exit 3\"\n" });
  const resultado = correr(hijo);
  assert.notEqual(resultado.status, 0);
  assert.match(resultado.stdout, /fallido/);
});

test("exit 3 junto a un comentario o a la palabra docker no es un arnés exitoso", () => {
  for (const contenido of ["exit 3 # docker\n", "Write-Output \"sin docker\"\nexit 3\n", "# solo un comentario\n"]) {
    const raiz = repositorio({ "caso.Tests.ps1": contenido });
    assert.notEqual(correr(raiz).status, 0, contenido);
  }
});

test("un fallo intermedio o un error escrito no quedan tapados por un éxito posterior", () => {
  const fallan = {
    "hijo 3 y luego 0": "powershell -NoProfile -Command \"exit 3\"\npowershell -NoProfile -Command \"exit 0\"\n",
    "Write-Error": "Write-Error \"error sintetico\"\n",
    "Write-Error con Continue y exit 0": "$ErrorActionPreference = 'Continue'\nWrite-Error 'x'\nexit 0\n",
    "asignación con hijo fallido": "$v = powershell -NoProfile -Command \"exit 4\"\nWrite-Output 'sigue'\n",
    "excepción": "throw 'sintetica'\n",
  };
  for (const [caso, contenido] of Object.entries(fallan)) {
    const resultado = correr(repositorio({ "caso.Tests.ps1": contenido }));
    assert.notEqual(resultado.status, 0, `${caso}\n${resultado.stdout}\n${resultado.stderr}`);
    assert.match(resultado.stdout, /Contrato fallido/, caso);
  }
  const pasan = {
    "salida de error sin código": "cmd /c \"echo aviso 1>&2\"\nWrite-Output 'ok'\n",
    "error capturado": "try { Get-Item 'C:\\no-existe-p06' } catch { Write-Output 'capturado' }\n",
    "tubería hacia un nativo": "'hola' | findstr hola\n",
  };
  for (const [caso, contenido] of Object.entries(pasan)) {
    const resultado = correr(repositorio({ "caso.Tests.ps1": contenido }));
    assert.equal(resultado.status, 0, `${caso}\n${resultado.stdout}\n${resultado.stderr}`);
  }
});

test("un arnés inocuo que no se puede verificar queda fuera y no cuenta como éxito de P07", () => {
  const raiz = repositorio({ "dinamico.Tests.ps1": "& $herramienta\n", "ruta.Tests.ps1": "./otro-guion.ps1\n" });
  const resultado = correr(raiz);
  assert.equal(resultado.status, 0, resultado.stderr);
  assert.match(resultado.stdout, /arneses excluidos: 2/);
  assert.match(resultado.stdout, /No es una ejecucion de P07/);
});

test("la selección positiva reconoce servicios en asignaciones, subexpresiones y lanzadores", () => {
  const estados = clasificar({
    asignacion: "$id = docker ps -q\n",
    argumento: "Write-Output (docker version)\n",
    llamada: "$v = & mongosh --version\n",
    lanzador: "cmd /c \"docker info\"\n",
    cadena: "Write-Output \"$(mongosh --version)\"\n",
    bloque: "powershell -Command { docker ps }\n",
    tabla: "$x = @{ a = (docker ps) }\n",
    dinamica: "Invoke-Expression 'Get-Date'\n",
    proceso: "[Diagnostics.Process]::Start('x')\n",
    inocua: "Write-Output \"sin docker\"\nexit 3\n",
    comentario: "exit 0 # docker\n",
    hijo: "powershell -NoProfile -Command \"exit 3\"\n",
    vacia: "# docker\n",
    sintaxis: "if ( {\n",
  });
  for (const caso of ["asignacion", "argumento", "llamada", "lanzador", "cadena", "bloque", "tabla", "dinamica", "proceso"]) {
    assert.equal(estados[caso], "arnes", caso);
  }
  for (const caso of ["inocua", "comentario", "hijo"]) assert.equal(estados[caso], "contrato", caso);
  assert.equal(estados.vacia, "vacio");
  assert.equal(estados.sintaxis, "invalido");
});

test("una invocación a otro intérprete que no se puede resolver de forma estática no es contrato", () => {
  const estados = clasificar({
    variable: "powershell -NoProfile -Command $orden\n",
    expandible: "powershell -NoProfile -Command \"$orden\"\n",
    adjunto: "powershell -NoProfile -Command:$orden\n",
    splat: "powershell -NoProfile -Command @partes\n",
    subexpresion: "powershell -NoProfile -Command (Get-Content orden.txt)\n",
    codificada: "pwsh -NoProfile -EncodedCommand ZQB4AGkAdAAgADAA\n",
    "iex interno": "powershell -NoProfile -Command 'Invoke-Expression $env:ORDEN'\n",
    "dinamica interna": "powershell -NoProfile -Command '& $x'\n",
    archivo: "powershell -NoProfile -File otro.ps1\n",
    "sin orden": "powershell -NoProfile\n",
    "parametro desconocido": "pwsh -CustomPipeName tubo -Command 'exit 0'\n",
    "cmd variable": "cmd /c \"%ORDEN%\"\n",
    "cmd abierto": "cmd /k \"echo x\"\n",
    "cmd anida": "cmd /c \"powershell -Command exit\"\n",
    "bash variable": "bash -c '$ORDEN'\n",
    "bash sin c": "bash\n",
    "wsl anida": "wsl -e sh -c \"echo x\"\n",
    cscript: "cscript //nologo\n",
  });
  for (const [caso, estado] of Object.entries(estados)) assert.equal(estado, "arnes", caso);
  assert.equal(Object.keys(estados).length, 18);
});

test("los argumentos inocuos verificables de otro intérprete siguen siendo contrato", () => {
  const estados = clasificar({
    "powershell exit": "powershell -NoProfile -Command \"exit 3\"\n",
    "powershell politica": "powershell -NoProfile -ExecutionPolicy Bypass -Command \"Write-Output listo; exit 0\"\n",
    "powershell bloque": "powershell -NoProfile -Command { Write-Output listo }\n",
    "cmd eco": "cmd /c \"echo aviso 1>&2\"\n",
    "bash eco": "bash -c 'echo listo'\n",
  });
  for (const [caso, estado] of Object.entries(estados)) assert.equal(estado, "contrato", caso);
  assert.equal(Object.keys(estados).length, 5);
});

// Paquete declarado sintético e inocuo: la dependencia tiene una puerta hacia cmd.exe (que la
// barrera bloquea si se alcanza) y un main protegido; el contrato la redefine con un doble.
const DEPENDENCIA = [
  "param([string]$Modo)",
  "$script:Ruta = Join-Path $env:SystemRoot 'System32\\cmd.exe'",
  "function Invoke-Puerta([string[]]$A) { & $script:Ruta @A }",
  "function Get-Valor { return (Invoke-Puerta @('/c', 'exit', '0')) }",
  "if ($MyInvocation.InvocationName -ne '.') { exit 0 }",
  "",
].join("\n");
const CARGA = ". (Join-Path $PSScriptRoot 'dep.ps1')\n";
const DOBLE = "function Invoke-Puerta([string[]]$A) { return 'doble' }\n";
const CIERRE = [
  "$t = 0; $f = 0",
  "$t++; if ((Get-Valor) -ne 'doble') { $f++ }",
  "$t++; if (-not (Get-Command Invoke-Puerta)) { $f++ }",
  "if ($f -eq 0) { Write-Host \"Todas las comprobaciones pasaron ($t).\"; exit 0 }",
  "Write-Host \"$f de $t comprobaciones fallaron.\"; exit 1",
  "",
].join("\n");
const CONTRATO = `$ErrorActionPreference = 'Stop'\n${CARGA}${DOBLE}${CIERRE}`;
const DECLARACIONES = JSON.stringify({
  paquetes: [...JSON.parse(DECLARACION_REAL).paquetes, {
    paquete: "PX",
    marcas: ["pk/marca.txt"],
    marcasFuncion: [],
    contratos: [
      { contrato: "pk/uno.pruebas.ps1", dependencia: "pk/dep.ps1", puerta: "Invoke-Puerta" },
      { contrato: "pk/dos.pruebas.ps1", dependencia: "pk/dep.ps1", puerta: "Invoke-Puerta" },
    ],
  }],
});

function paquete(cambios = {}, sinSeguir = {}) {
  const base = {
    [RUTA_DECLARACION]: DECLARACIONES,
    "pk/marca.txt": "marca\n",
    "pk/dep.ps1": DEPENDENCIA,
    "pk/uno.pruebas.ps1": CONTRATO,
    "pk/dos.pruebas.ps1": CONTRATO,
  };
  for (const [nombre, contenido] of Object.entries(cambios)) {
    if (contenido === null) delete base[nombre];
    else base[nombre] = contenido;
  }
  const raiz = repositorio(base);
  for (const [nombre, contenido] of Object.entries(sinSeguir)) escribir(raiz, nombre, contenido);
  return { raiz, corrida: correr(raiz) };
}

test("los contratos declarados de un paquete presente se ejecutan con su recuento efectivo", () => {
  const { corrida } = paquete();
  assert.equal(corrida.status, 0, `${corrida.stdout}\n${corrida.stderr}`);
  assert.match(corrida.stdout, /obligatorios declarados: 2/);
  assert.match(corrida.stdout, /acreditado: pk\/uno\.pruebas\.ps1 comprobaciones=2/);
  assert.match(corrida.stdout, /declarados=2 acreditados=2 comprobaciones=4/);
  assert.doesNotMatch(`${corrida.stdout}${corrida.stderr}`, /CLIXML/);
});

test("con el paquete presente, faltar uno o ambos contratos, o no rastrearlo, hace fallar", () => {
  const casos = {
    "falta uno": paquete({ "pk/dos.pruebas.ps1": null }),
    "faltan ambos": paquete({ "pk/uno.pruebas.ps1": null, "pk/dos.pruebas.ps1": null }),
    "sin seguimiento": paquete({ "pk/dos.pruebas.ps1": null }, { "pk/dos.pruebas.ps1": CONTRATO }),
  };
  for (const [caso, { corrida }] of Object.entries(casos)) {
    assert.equal(corrida.status, 1, `${caso}\n${corrida.stdout}`);
    assert.match(corrida.stdout, /no ejecutable: pk\/(uno|dos)\.pruebas\.ps1 \(.*no esta en el inventario/, caso);
  }
});

test("vacío, error no capturado, salida distinta de cero o sin recuento hacen fallar un contrato declarado", () => {
  const casos = {
    vacio: [" \n", /no ejecutable: pk\/uno\.pruebas\.ps1 \(contrato vacio\)/],
    "error no capturado": [`${CARGA}${DOBLE}Write-Error 'sintetico'\n${CIERRE}`, /Contrato fallido: pk\/uno/],
    "salida 3": [`${CARGA}${DOBLE}exit 3\n`, /Contrato fallido: pk\/uno\.pruebas\.ps1 codigo 3/],
    "una comprobacion falla": [`${CARGA}${DOBLE}function Get-Valor { 'otro' }\n${CIERRE}`, /Contrato fallido: pk\/uno/],
    "sin recuento": [`${CARGA}${DOBLE}exit 0\n`, /sin recuento efectivo: pk\/uno/],
  };
  for (const [caso, [contenido, esperado]] of Object.entries(casos)) {
    const { corrida } = paquete({ "pk/uno.pruebas.ps1": contenido });
    assert.equal(corrida.status, 1, `${caso}\n${corrida.stdout}\n${corrida.stderr}`);
    assert.match(corrida.stdout, esperado, caso);
  }
});

test("la prueba estática rechaza sin ejecutar lo que la dependencia conocida no justifica", () => {
  const casos = {
    "sin doble": [{ "pk/uno.pruebas.ps1": `${CARGA}${CIERRE}` }, /no redefine Invoke-Puerta/],
    "doble antes de cargar": [{ "pk/uno.pruebas.ps1": `${DOBLE}${CARGA}${CIERRE}` }, /no redefine Invoke-Puerta/],
    "otra carga": [{ "pk/uno.pruebas.ps1": `. (Join-Path $PSScriptRoot 'otra.ps1')\n${DOBLE}${CIERRE}` }, /no carga la dependencia declarada/],
    "dependencia que ejecuta al cargarse": [{ "pk/dep.ps1": `${DEPENDENCIA}Invoke-Puerta @('/c', 'exit', '0')\n` }, /ejecuta codigo al cargarse/],
    "dependencia con proceso": [{ "pk/dep.ps1": `${DEPENDENCIA}function Get-Otro { Start-Process notepad }\n` }, /la dependencia usa Start-Process/],
    "contrato con servicio": [{ "pk/uno.pruebas.ps1": `${CARGA}${DOBLE}function Get-Id { docker ps -q }\n${CIERRE}` }, /el contrato invoca docker/],
    "parametro obligatorio": [{ "pk/dep.ps1": DEPENDENCIA.replace("param([string]$Modo)", "param([Parameter(Mandatory)][string]$Modo)") }, /parametros obligatorios/],
  };
  for (const [caso, [cambios, esperado]] of Object.entries(casos)) {
    const { corrida } = paquete(cambios);
    assert.equal(corrida.status, 1, `${caso}\n${corrida.stdout}\n${corrida.stderr}`);
    assert.match(corrida.stdout, esperado, caso);
    assert.doesNotMatch(corrida.stdout, /acreditado: pk\/uno/, caso);
  }
});

test("la barrera bloquea una aplicación o un script no declarado alcanzados en tiempo de ejecución", () => {
  const casos = {
    aplicacion: `${CARGA}${DOBLE}$r = Join-Path $env:SystemRoot 'System32\\cmd.exe'\n& $r /c exit 0\n${CIERRE}`,
    "puerta original": `${CARGA}$original = \${function:Invoke-Puerta}\n${DOBLE}& $original '/c' 'exit' '0'\n${CIERRE}`,
    script: `${CARGA}${DOBLE}& (Join-Path $PSScriptRoot 'otro.ps1')\n${CIERRE}`,
  };
  for (const [caso, contenido] of Object.entries(casos)) {
    const { corrida } = paquete({ "pk/uno.pruebas.ps1": contenido, "pk/otro.ps1": "exit 0\n" });
    assert.equal(corrida.status, 1, `${caso}\n${corrida.stdout}\n${corrida.stderr}`);
    assert.match(`${corrida.stdout}\n${corrida.stderr}`, /bloqueada por la barrera/, caso);
  }
});

test("sin marcas del paquete la ausencia sigue siendo legítima y un .pruebas.ps1 suelto sigue la regla general", () => {
  const ausente = paquete({ "pk/marca.txt": null, "pk/uno.pruebas.ps1": null, "pk/dos.pruebas.ps1": null });
  assert.equal(ausente.corrida.status, 0, ausente.corrida.stdout);
  assert.match(ausente.corrida.stdout, /Ausencia legitima/);
  const suelto = paquete({ "otra/limpio.pruebas.ps1": "exit 0\n", "otra/dinamico.pruebas.ps1": "& $x\n" });
  assert.equal(suelto.corrida.status, 0, suelto.corrida.stdout);
  assert.match(suelto.corrida.stdout, /Arnes excluido: otra\/dinamico\.pruebas\.ps1/);
  assert.match(suelto.corrida.stdout, /- otra\/limpio\.pruebas\.ps1/);
});

// Dobles inocuos en las rutas reales de P07: misma forma que sus contratos (dot-source de la
// dependencia y puerta redefinida) y una puerta original hacia cmd.exe que la barrera bloquea.
const DEP_ELIMINAR = DEPENDENCIA.replaceAll("Invoke-Puerta", "Invoke-DockerRf33");
const DEP_LABORATORIO = DEPENDENCIA.replaceAll("Invoke-Puerta", "Invoke-Docker");
const CONTRATO_ELIMINAR = `. (Join-Path $PSScriptRoot '..\\eliminar-datos-cliente.ps1')\n${DOBLE.replace("Invoke-Puerta", "Invoke-DockerRf33")}${CIERRE}`.replaceAll("Invoke-Puerta", "Invoke-DockerRf33");
const CONTRATO_LABORATORIO = `. (Join-Path $PSScriptRoot 'rf33-laboratorio.ps1')\n${DOBLE.replace("Invoke-Puerta", "Invoke-Docker")}${CIERRE}`.replaceAll("Invoke-Puerta", "Invoke-Docker");
const P07_DOBLE = {
  "scripts/eliminar-datos-cliente.ps1": DEP_ELIMINAR,
  "scripts/tests/eliminar-datos-cliente.pruebas.ps1": CONTRATO_ELIMINAR,
  "scripts/tests/rf33-laboratorio.ps1": DEP_LABORATORIO,
  "scripts/tests/rf33-laboratorio.pruebas.ps1": CONTRATO_LABORATORIO,
};
// Lista propia de las rutas nuevas reales de P07 (antecedentes/rutas-P07-INT-F2.txt), escrita
// aquí a propósito: no se lee de la declaración que se está comprobando.
const MARCAS_REALES_P07 = [
  "data-models/mongodb-model/tests/rf33.test.cjs",
  "docs/rf-33-borrado.md",
  "scripts/tests/eliminar-datos-cliente.pruebas.ps1",
  "scripts/tests/rf33-laboratorio.js",
  "scripts/tests/rf33-laboratorio.pruebas.ps1",
  "scripts/tests/rf33-laboratorio.ps1",
  "scripts/tests/rf33-laboratorio.test.cjs",
  "src/main/java/cloud/bigfito/rag/repository/memoria/ClienteEnEliminacionException.java",
  "src/main/java/cloud/bigfito/rag/repository/memoria/ExclusionBorradoCliente.java",
  "src/test/java/cloud/bigfito/rag/repository/memoria/ExclusionBorradoClienteTests.java",
];

function conDeclaracion(cambio) {
  const declaracion = JSON.parse(DECLARACION_REAL);
  cambio(declaracion, declaracion.paquetes.find((p) => p.paquete === "P07"));
  return JSON.stringify(declaracion);
}

test("los dobles de P07 en sus rutas reales se acreditan con la declaración real", () => {
  const corrida = correr(repositorio(P07_DOBLE));
  assert.equal(corrida.status, 0, `${corrida.stdout}\n${corrida.stderr}`);
  assert.match(corrida.stdout, /declarados=2 acreditados=2 comprobaciones=4/);
});

test("cada marca real de P07, sola y sin contratos, activa la obligación y hace fallar", () => {
  for (const marca of MARCAS_REALES_P07) {
    const corrida = correr(repositorio({ [marca]: P07_DOBLE[marca] ?? "marca sintetica\n" }));
    assert.equal(corrida.status, 1, `${marca}\n${corrida.stdout}`);
    assert.match(corrida.stdout, /obligatorios declarados: 2/, marca);
    assert.doesNotMatch(corrida.stdout, /Ausencia legitima/, marca);
  }
  const funcion = correr(repositorio({ "scripts/eliminar-datos-cliente.ps1": DEP_ELIMINAR }));
  assert.equal(funcion.status, 1, funcion.stdout);
  assert.match(funcion.stdout, /obligatorios declarados: 2/);
  const sinFuncion = correr(repositorio({ "scripts/eliminar-datos-cliente.ps1": "function Otra { 1 }\n" }));
  assert.equal(sinFuncion.status, 0, sinFuncion.stdout);
  assert.match(sinFuncion.stdout, /Ausencia legitima/);
});

test("con P07 presente, faltar uno o ambos contratos hace fallar", () => {
  const sinUno = { ...P07_DOBLE };
  delete sinUno["scripts/tests/rf33-laboratorio.pruebas.ps1"];
  const sinAmbos = { ...sinUno };
  delete sinAmbos["scripts/tests/eliminar-datos-cliente.pruebas.ps1"];
  for (const archivos of [sinUno, sinAmbos]) {
    const corrida = correr(repositorio(archivos));
    assert.equal(corrida.status, 1, corrida.stdout);
    assert.match(corrida.stdout, /no ejecutable: scripts\/tests\/.*no esta en el inventario/);
  }
});

test("una declaración ausente, inválida o incompleta falla y no desactiva P07", () => {
  const casos = {
    ausente: null,
    "sin paquetes": '{"paquetes":[]}',
    "JSON invalido": "{ no es json",
    "sin P07": conDeclaracion((d) => { d.paquetes = d.paquetes.filter((p) => p.paquete !== "P07").concat([{ paquete: "OTRO", marcas: ["x/y.txt"], marcasFuncion: [], contratos: [{ contrato: "x/a.pruebas.ps1", dependencia: "x/d.ps1", puerta: "Invoke-X" }] }]); }),
    "P07 repetido": conDeclaracion((d, p) => { d.paquetes.push(JSON.parse(JSON.stringify(p))); }),
    "contrato repetido": conDeclaracion((d, p) => { p.contratos.push(p.contratos[0]); }),
    "contrato renombrado": conDeclaracion((d, p) => { p.contratos[1].contrato = "scripts/tests/otro.pruebas.ps1"; }),
    "contrato omitido": conDeclaracion((d, p) => { p.contratos.pop(); }),
    "puerta cambiada": conDeclaracion((d, p) => { p.contratos[0].puerta = "Invoke-Otra"; }),
    "marca omitida": conDeclaracion((d, p) => { p.marcas = p.marcas.slice(1); }),
    "marca repetida": conDeclaracion((d, p) => { p.marcas.push(p.marcas[0]); }),
    "marcas vacias": conDeclaracion((d, p) => { p.marcas = []; p.marcasFuncion = []; }),
    "sin marca de funcion": conDeclaracion((d, p) => { p.marcasFuncion = []; }),
  };
  for (const [caso, declaracion] of Object.entries(casos)) {
    const corrida = correr(repositorio({ ...P07_DOBLE, [RUTA_DECLARACION]: declaracion }));
    assert.equal(corrida.status, 1, `${caso}\n${corrida.stdout}`);
    assert.match(corrida.stdout, /Declaracion invalida/, caso);
    assert.match(corrida.stdout, /obligatorios declarados: 2/, caso);
  }
  const sinSeguir = repositorio({ ...P07_DOBLE, [RUTA_DECLARACION]: null });
  escribir(sinSeguir, RUTA_DECLARACION, DECLARACION_REAL);
  const corrida = correr(sinSeguir);
  assert.equal(corrida.status, 1, corrida.stdout);
  assert.match(corrida.stdout, /Declaracion invalida: .*no esta en el inventario/);
});

test("antes de P07 solo la declaración correcta deja la ausencia legítima", () => {
  const correcta = correr(repositorio({ "README.md": "# Base\n" }));
  assert.equal(correcta.status, 0, correcta.stdout);
  assert.match(correcta.stdout, /Ausencia legitima/);
  for (const declaracion of [null, '{"paquetes":[]}', conDeclaracion((d, p) => { p.contratos.pop(); })]) {
    const corrida = correr(repositorio({ "README.md": "# Base\n", [RUTA_DECLARACION]: declaracion }));
    assert.equal(corrida.status, 1, corrida.stdout);
    assert.match(corrida.stdout, /Declaracion invalida/);
  }
});
