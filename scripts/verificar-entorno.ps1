[CmdletBinding()]
param(
    [int]$PuertoVectores = 0,
    [string]$IndiceExtra = "",
    [string]$VariableVacia = "",
    [string]$ServicioInexistente = ""
)

# RF-47 preserva los datos de la aplicación. Las pruebas 03, 06 y 09 crean y borran una base desechable exclusiva. Nunca imprime valores de .env.
$ErrorActionPreference = "Continue"
$docker = (Get-Command docker -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1).Source
$raiz = Split-Path -Parent $PSScriptRoot
$archivoEnv = Join-Path $raiz ".env"
$fallas = 0
$valores = @{}

if (Test-Path $archivoEnv) {
    foreach ($linea in Get-Content $archivoEnv) {
        if ($linea -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)\s*$') {
            $valores[$Matches[1]] = $Matches[2].Trim()
        }
    }
}

function Valor([string]$nombre) {
    if ($VariableVacia -eq $nombre) { return "" }
    return $valores[$nombre]
}

function Nativo([string]$nombre, [string[]]$argumentos) {
    if (-not $docker) { throw "No se encontró docker en el PATH." }
    $salida = @(& $docker @argumentos 2>&1)
    $codigo = $LASTEXITCODE
    $texto = ($salida | ForEach-Object { $_.ToString() }) -join [Environment]::NewLine
    if ($codigo -ne 0) {
        $mensaje = $texto -replace '\s+', ' '
        throw "$nombre terminó con código $codigo. $mensaje"
    }
    return $texto.Trim()
}

function Mongo([string]$codigo) {
    $base64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($codigo))
    $comando = 'cd /tmp && echo ' + $base64 + ' | base64 -d | mongosh --quiet -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin'
    $resultado = Nativo "MongoDB" @("compose", "exec", "-T", "mongod", "sh", "-c", $comando)
    if ($resultado -match "Unauthorized|MongoServerError") { throw $resultado }
    return $resultado
}

function Psql([string]$consulta) {
    $base64 = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($consulta))
    $comando = 'echo ' + $base64 + ' | base64 -d | psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -X -q -A -t'
    return Nativo "PostgreSQL" @("compose", "exec", "-T", "postgres", "sh", "-c", $comando)
}

function Etapa([string]$nombre, [scriptblock]$revision, [string]$correccion) {
    try {
        $detalle = & $revision
        Write-Host "[OK] $nombre — $detalle"
    } catch {
        $script:fallas++
        Write-Host "[FALLA] $nombre — $($_.Exception.Message) Cómo corregir: $correccion"
    }
}

Push-Location $raiz
try {
Write-Host "Verificación del entorno Wellmart ROC (sin mostrar secretos)"

Etapa -nombre "1. Variables obligatorias de .env" {
    if (-not (Test-Path $archivoEnv)) { throw "No existe .env." }
    $obligatorias = @(
        "MONGO_ROOT_USERNAME", "MONGO_ROOT_PASSWORD", "MONGOT_PASSWORD",
        "POSTGRES_DB", "POSTGRES_USER", "POSTGRES_PASSWORD",
        "MONGODB_URI", "MONGODB_ALTA_URI",
        "POSTGRES_COPILOT_USER", "POSTGRES_COPILOT_PASSWORD",
        "MONGO_PORT", "POSTGRES_PORT", "ANTHROPIC_API_KEY"
    )
    $faltantes = @($obligatorias | Where-Object { [string]::IsNullOrWhiteSpace((Valor $_)) })
    if ($faltantes.Count -gt 0) {
        throw "Variables ausentes o vacías: $($faltantes -join ', ')."
    }
    "Todas las variables requeridas existen y no están vacías."
} -correccion "Copia .env.example a .env y completa solo las variables señaladas."

Etapa -nombre "2. Servicios encendidos y sanos" {
    $esperados = @("mongod", "mongot", "postgres", "fechas", "embeddings")
    if ($ServicioInexistente) { $esperados += $ServicioInexistente }
    $estado = Nativo "Docker Compose" @("compose", "ps", "--format", "json")
    $lineas = $estado -split "\r?\n" | Where-Object { $_.Trim().StartsWith("{") }
    $servicios = @($lineas | ForEach-Object { $_ | ConvertFrom-Json })
    foreach ($nombre in $esperados) {
        $servicio = $servicios | Where-Object { $_.Service -eq $nombre } | Select-Object -First 1
        if (-not $servicio) { throw "No aparece el servicio $nombre." }
        if ([string]$servicio.Health -ne "healthy") { throw "El servicio $nombre no está sano." }
    }
    "Los cinco servicios están encendidos y sanos."
} -correccion "Revisa docker compose ps y levanta el servicio que falte cuando lo autorice el responsable."

Etapa -nombre "3A. MongoDB: colecciones y conteos" {
    $resultado = Mongo @'
const base = db.getSiblingDB("wellmart");
const esperados = { faq: 174, policy: 454 };
for (const [coleccion, total] of Object.entries(esperados)) {
  for (const locale of ["es", "en"]) {
    const parcial = base.getCollection(coleccion).countDocuments({ "metadata.locale": locale });
    if (parcial !== total / 2) throw new Error(coleccion + " tiene " + parcial + " documentos en " + locale + ".");
  }
  const real = base.getCollection(coleccion).countDocuments({});
  if (real !== total) throw new Error(coleccion + " tiene " + real + " documentos; se esperaban " + total + ".");
}
print("FAQ=174 y policy=454.");
'@
    if ($resultado -notmatch "FAQ=174") { throw $resultado }
    "Conteos exactos de la base de conocimiento."
} -correccion "Revisa la carga del corpus y repite únicamente el procedimiento autorizado."

Etapa -nombre "3B. MongoDB: validadores" {
    $resultado = Mongo @'
const base = db.getSiblingDB("wellmart");
for (const nombre of ["faq", "policy", "session", "session_event", "customer_memory", "usuario"]) {
  const info = base.getCollectionInfos({ name: nombre })[0];
  if (!info || !info.options || !info.options.validator) throw new Error("Falta validador en " + nombre + ".");
}
print("Validadores presentes en seis colecciones.");
'@
    if ($resultado -notmatch "Validadores presentes") { throw $resultado }
    "Validadores presentes en las seis colecciones."
} -correccion "Revisa 01, 04 y 08 del modelo MongoDB y su ejecución según el README."

Etapa -nombre "3C. MongoDB: índices normales y de búsqueda READY" {
    $extra = if ($IndiceExtra) { ",['faq','$IndiceExtra']" } else { "" }
    $resultado = Mongo @"
const base = db.getSiblingDB("wellmart");
const normales = {
  faq: ["faq_id_idioma", "faq_estado_categoria", "faq_fuentes"],
  policy: ["policy_seccion_idioma", "policy_estado_categoria"],
  session: ["session_caducidad", "session_cliente", "session_operador"],
  session_event: ["evento_orden", "evento_caducidad", "evento_compactacion"],
  customer_memory: ["memoria_caducidad", "memoria_dato_unico", "memoria_cliente"],
  usuario: ["usuario_username"]
};
const faltantesNormales = [];
Object.keys(normales).forEach(function(coleccion) {
  const indices = base.getCollection(coleccion).getIndexes();
  normales[coleccion].forEach(function(nombre) {
    if (!indices.some(i => i.name === nombre)) faltantesNormales.push(nombre);
  });
});
const busqueda = [
  ["faq", "faq_vector_index"], ["faq", "faq_search_index"],
  ["policy", "policy_vector_index"], ["policy", "policy_search_index"],
  ["session", "session_text_index"], ["session", "session_vector_index"],
  ["customer_memory", "memory_vector_index"]$extra
];
const estados = busqueda.map(function(par) {
  const indice = base.getCollection(par[0]).getSearchIndexes().filter(i => i.name === par[1])[0];
  return { nombre: par[1], status: indice ? indice.status : "AUSENTE", queryable: indice ? indice.queryable : false };
});
print("RESULTADO_INDICES=" + JSON.stringify({ faltantesNormales: faltantesNormales, busqueda: estados }));
"@
    $lineaJson = $resultado -split "\r?\n" | Where-Object { $_ -match "RESULTADO_INDICES=" } | Select-Object -Last 1
    if (-not $lineaJson) { throw "No se pudo leer el estado de los índices. $resultado" }
    $estado = ($lineaJson -replace "^.*RESULTADO_INDICES=", "") | ConvertFrom-Json
    if ($estado.faltantesNormales.Count -gt 0) { throw "Índices normales ausentes: $($estado.faltantesNormales -join ', ')." }
    $ausentes = @($estado.busqueda | Where-Object { $_.status -eq "AUSENTE" })
    if ($ausentes.Count -gt 0) { throw "Índices ausentes: $($ausentes.nombre -join ', ')." }
    $noListos = @($estado.busqueda | Where-Object { $_.status -ne "READY" -or $_.queryable -ne $true })
    if ($noListos.Count -gt 0) { throw "Índices no READY: $($noListos.nombre -join ', ')." }
    "Todos los índices esperados existen y los de búsqueda están READY."
} -correccion "Revisa 01 y 04 del modelo MongoDB y espera a que los índices queden consultables."

Etapa -nombre "3D. MongoDB: usuarios y roles" {
    $resultado = Mongo @'
const admin = db.getSiblingDB("admin");
for (const nombre of ["wellmart_app", "wellmart_alta", "wellmart_pruebas"]) {
  const usuario = admin.getUser(nombre);
  if (!usuario || !usuario.roles.some(r => r.role === nombre)) {
    throw new Error("Usuario o rol incorrecto: " + nombre + ".");
  }
}
print("Usuarios y roles mínimos presentes.");
'@
    if ($resultado -notmatch "Usuarios y roles") { throw $resultado }
    "wellmart_app, wellmart_alta y wellmart_pruebas tienen sus roles."
} -correccion "Revisa 07-usuarios-y-roles.js y las URIs correspondientes de .env."

$tempId = [guid]::NewGuid().ToString("N")
$tempMongo = "/tmp/wellmart-verif-$tempId/modelo-mongo"
$tempPostgres = "/tmp/wellmart-verif-$tempId/modelo"
try {
Etapa -nombre "Preparación. Copia temporal de los scripts del repositorio" {
    Nativo "Preparar copia MongoDB" @("compose", "exec", "-u", "root", "mongod", "sh", "-c", "mkdir -p $tempMongo") | Out-Null
    Nativo "Preparar copia PostgreSQL" @("compose", "exec", "-u", "root", "postgres", "sh", "-c", "mkdir -p $tempPostgres") | Out-Null
    Nativo "Copiar scripts actuales MongoDB" @("compose", "cp", "data-models/mongodb-model/.", "mongod:$tempMongo") | Out-Null
    Nativo "Copiar scripts actuales PostgreSQL" @("compose", "cp", "data-models/postgresql-model/.", "postgres:$tempPostgres") | Out-Null
    "Las pruebas de humo y las reglas usan los archivos actuales."
} -correccion "Revisa que mongod y postgres estén encendidos (etapa 2)."

Etapa -nombre "3E. MongoDB: prueba de humo 03" {
    $comando = 'cd ' + $tempMongo + ' && mongosh --quiet -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin 03-prueba-indices.js'
    $resultado = Nativo "Prueba 03" @("compose", "exec", "-T", "mongod", "sh", "-c", $comando)
    if ($resultado -notmatch "Todas las comprobaciones pasaron") { throw "La prueba 03 no pasó." }
    "03-prueba-indices pasó en wellmart_prueba."
} -correccion "Revisa validadores e índices de la base desechable; no cambies la base wellmart."

Etapa -nombre "3F. MongoDB: prueba de humo 06" {
    $comando = 'cd ' + $tempMongo + ' && mongosh --quiet -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin 06-prueba-memoria.js'
    $resultado = Nativo "Prueba 06" @("compose", "exec", "-T", "mongod", "sh", "-c", $comando)
    if ($resultado -notmatch "Todas las comprobaciones pasaron") { throw "La prueba 06 no pasó." }
    "06-prueba-memoria pasó en wellmart_prueba."
} -correccion "Revisa memoria e índices de la base desechable; no cambies la base wellmart."

Etapa -nombre "3G. MongoDB: prueba de humo 09" {
    $comando = 'cd ' + $tempMongo + ' && mongosh --quiet -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin 09-prueba-operadores.js'
    $resultado = Nativo "Prueba 09" @("compose", "exec", "-T", "mongod", "sh", "-c", $comando)
    if ($resultado -notmatch "Todas las comprobaciones pasaron") { throw "La prueba 09 no pasó." }
    "09-prueba-operadores pasó en wellmart_prueba."
} -correccion "Revisa el validador de usuario en la base desechable; no cambies la base wellmart."

Etapa -nombre "4A. PostgreSQL: esquema retail y vistas" {
    $resultado = Psql "SELECT count(*) FROM pg_views WHERE schemaname = 'retail' AND viewname IN ('v_cliente','v_orden_resumen','v_detalle_orden','v_pago','v_devolucion','v_precio_producto');"
    if ($resultado.Trim() -ne "6") { throw "Hay $resultado vistas; se esperaban 6." }
    "Esquema y seis vistas presentes."
} -correccion "Revisa 01-esquema.sql sin ejecutarlo sobre datos existentes."

Etapa -nombre "4B. PostgreSQL: wellmart_copilot solo lee vistas" {
    $resultado = Psql @'
DO $revision$
DECLARE
  objeto text;
  tipo "char";
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'wellmart_copilot') THEN
    RAISE EXCEPTION 'No existe wellmart_copilot.';
  END IF;
  IF NOT EXISTS (
    SELECT 1 FROM pg_roles WHERE rolname = 'wellmart_copilot'
      AND 'default_transaction_read_only=on' = ANY (rolconfig)
  ) THEN
    RAISE EXCEPTION 'wellmart_copilot no tiene lectura obligatoria.';
  END IF;
  IF (SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
      WHERE n.nspname = 'retail' AND c.relkind IN ('r','v')) <> 18 THEN
    RAISE EXCEPTION 'El catálogo no tiene 12 tablas y 6 vistas.';
  END IF;
  FOR objeto, tipo IN SELECT c.relname, c.relkind
      FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
      WHERE n.nspname = 'retail' AND c.relkind IN ('r','v') LOOP
    IF has_table_privilege('wellmart_copilot', 'retail.' || objeto, 'INSERT')
       OR has_table_privilege('wellmart_copilot', 'retail.' || objeto, 'UPDATE')
       OR has_table_privilege('wellmart_copilot', 'retail.' || objeto, 'DELETE')
       OR has_table_privilege('wellmart_copilot', 'retail.' || objeto, 'TRUNCATE') THEN
      RAISE EXCEPTION 'wellmart_copilot puede escribir en %.', objeto;
    END IF;
    IF tipo = 'r' AND has_table_privilege('wellmart_copilot', 'retail.' || objeto, 'SELECT') THEN
      RAISE EXCEPTION 'wellmart_copilot puede leer la tabla %.', objeto;
    END IF;
    IF tipo = 'v' AND NOT has_table_privilege('wellmart_copilot', 'retail.' || objeto, 'SELECT') THEN
      RAISE EXCEPTION 'Falta SELECT sobre la vista %.', objeto;
    END IF;
  END LOOP;
END
$revision$;
SELECT 'PERMISOS_REVISADOS';
'@
    if ($resultado -notmatch "PERMISOS_REVISADOS") { throw "La revisión de permisos no terminó. $resultado" }
    "Solo SELECT sobre vistas y transacciones de solo lectura."
} -correccion "Revisa 03-rol-solo-lectura.sql; no concedas privilegios sobre tablas."

Etapa -nombre "4C. PostgreSQL: 56 reglas de pedidos" {
    $comando = 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB" -X -q -A -t -f ' + $tempPostgres + '/05-verificar-datos.sql'
    $resultado = Nativo "56 reglas" @("compose", "exec", "-T", "postgres", "sh", "-c", $comando)
    $reglas = @($resultado -split "\r?\n" | Where-Object { $_ -match '\|\s*\d+\s*$' })
    if ($reglas.Count -ne 56) { throw "Se leyeron $($reglas.Count) reglas; se esperaban 56." }
    $malas = @($reglas | Where-Object { [int](($_ -split '\|')[-1].Trim()) -ne 0 })
    if ($malas.Count -gt 0) { throw "Reglas con violaciones: $($malas -join '; ')." }
    "Las 56 reglas devuelven 0 violaciones."
} -correccion "Revisa el detalle de cada regla en 05-verificar-datos.sql con el dueño de la base."
} finally {
    try {
        Nativo "Eliminar copia temporal MongoDB" @("compose", "exec", "-u", "root", "mongod", "sh", "-c", "rm -rf /tmp/wellmart-verif-$tempId") | Out-Null
        Nativo "Eliminar copia temporal PostgreSQL" @("compose", "exec", "-u", "root", "postgres", "sh", "-c", "rm -rf /tmp/wellmart-verif-$tempId") | Out-Null
        Nativo "Comprobar limpieza MongoDB" @("compose", "exec", "-u", "root", "mongod", "sh", "-c", "test ! -e /tmp/wellmart-verif-$tempId") | Out-Null
        Nativo "Comprobar limpieza PostgreSQL" @("compose", "exec", "-u", "root", "postgres", "sh", "-c", "test ! -e /tmp/wellmart-verif-$tempId") | Out-Null
    } catch {
        $script:fallas++
        Write-Host "[FALLA] Limpieza de copias temporales — no se pudo eliminar o confirmar la carpeta temporal."
    }
}

Etapa -nombre "4D. PostgreSQL: fechas de pedidos al día" {
    $resultado = Psql "SET TIME ZONE 'America/Mexico_City'; SELECT (SELECT fecha_referencia FROM retail.control_fechas WHERE id) = current_date AND NOT EXISTS (SELECT 1 FROM retail.orden WHERE fecha_orden::date > current_date);"
    if ($resultado.Trim() -ne "t") { throw "control_fechas no está al día o hay fechas futuras." }
    "Referencia al día y sin fechas futuras; los históricos se conservan."
} -correccion "Revisa el servicio fechas y 06-actualizar-fechas.sql sin cambiar datos manualmente."

Etapa -nombre "5. Servicio de vectores con 2048 dimensiones" {
    $puerto = if ($PuertoVectores -gt 0) { $PuertoVectores } elseif (Valor "EMBEDDINGS_PORT") { [int](Valor "EMBEDDINGS_PORT") } else { 8082 }
    $cuerpo = [Text.Encoding]::UTF8.GetBytes('{"model":"voyage-4-nano","input":["environment check"]}')
    $respuesta = Invoke-RestMethod -Method Post -Uri "http://127.0.0.1:$puerto/v1/embeddings" -ContentType "application/json" -Body $cuerpo -TimeoutSec 60
    $dimensiones = $respuesta.data[0].embedding.Count
    if ($dimensiones -ne 2048) { throw "El servicio devolvió $dimensiones dimensiones; se esperaban 2048." }
    "El servicio respondió con un vector de 2048 dimensiones."
} -correccion "Revisa embeddings y EMBEDDINGS_PORT; comprueba que el modelo voyage-4-nano esté cargado."

} finally {
    Pop-Location
}

Write-Host ""
if ($fallas -eq 0) {
    Write-Host "RESULTADO: OK — el entorno completo está listo."
    exit 0
}
Write-Host "RESULTADO: FALLA — $fallas etapa(s) requieren corrección."
exit 1
