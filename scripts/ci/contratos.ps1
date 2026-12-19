# Descubre contratos PowerShell sin servicios. Cero archivos no es una ejecución de P07.
# Selección positiva: el analizador de PowerShell tiene que demostrar que cada orden del archivo
# tiene nombre fijo, no es un servicio, no es otro script y no lanza código dinámico.
# Ejecución: un hijo con salida distinta de cero, un error no capturado o un exit distinto de cero
# hacen fallar el contrato aunque después termine bien otra orden.
# Contratos declarados: scripts/ci/contratos-declarados.json, rastreado en el inventario, nombra
# contratos con una dependencia local conocida. Solo se ejecutan si el AST prueba que la
# dependencia cargada por dot-source solo define funciones y constantes y que el contrato redefine
# su única puerta hacia el servicio. Corren con una barrera que bloquea toda aplicación nativa y
# todo script no declarado. Si el paquete está en el inventario, cada contrato es obligatorio y
# debe dar su recuento. El canon de P07 está fijado aquí: una declaración ausente, inválida o que
# no lo contenga completo hace fallar la selección y no desactiva la obligación de P07.
param(
    [string]$Raiz,
    [string]$Clasificar
)

$ErrorActionPreference = 'Stop'
# Los nombres de archivo pueden llevar tildes o eñe: la salida redirigida va en UTF-8.
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false
if (-not $Raiz) {
    $Raiz = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
}
$RutaDeclaracion = 'scripts/ci/contratos-declarados.json'

# Canon de P07: rutas nuevas reales del paquete, la puerta que solo existe en su versión de
# eliminar-datos-cliente.ps1 y sus dos contratos con dependencia y puerta.
$CanonP07 = [pscustomobject]@{
    paquete = 'P07'
    marcas = @(
        'data-models/mongodb-model/tests/rf33.test.cjs',
        'docs/rf-33-borrado.md',
        'scripts/tests/eliminar-datos-cliente.pruebas.ps1',
        'scripts/tests/rf33-laboratorio.js',
        'scripts/tests/rf33-laboratorio.pruebas.ps1',
        'scripts/tests/rf33-laboratorio.ps1',
        'scripts/tests/rf33-laboratorio.test.cjs',
        'src/main/java/cloud/bigfito/rag/repository/memoria/ClienteEnEliminacionException.java',
        'src/main/java/cloud/bigfito/rag/repository/memoria/ExclusionBorradoCliente.java',
        'src/test/java/cloud/bigfito/rag/repository/memoria/ExclusionBorradoClienteTests.java'
    )
    marcasFuncion = @([pscustomobject]@{ archivo = 'scripts/eliminar-datos-cliente.ps1'; funcion = 'Invoke-DockerRf33' })
    contratos = @(
        [pscustomobject]@{ contrato = 'scripts/tests/eliminar-datos-cliente.pruebas.ps1'; dependencia = 'scripts/eliminar-datos-cliente.ps1'; puerta = 'Invoke-DockerRf33' },
        [pscustomobject]@{ contrato = 'scripts/tests/rf33-laboratorio.pruebas.ps1'; dependencia = 'scripts/tests/rf33-laboratorio.ps1'; puerta = 'Invoke-Docker' }
    )
}

$Servicios = @(
    'docker', 'docker-compose', 'podman', 'nerdctl', 'kubectl', 'minikube', 'atlas',
    'mongosh', 'mongo', 'mongod', 'mongos', 'mongodump', 'mongorestore', 'mongoimport', 'mongoexport',
    'psql', 'pg_ctl', 'postgres', 'pg_dump', 'pg_restore', 'ollama'
)
$Dinamicas = @(
    'invoke-expression', 'iex', 'invoke-command', 'icm', 'start-process', 'saps', 'start',
    'start-job', 'start-threadjob', 'invoke-item', 'ii', 'new-pssession', 'enter-pssession'
)
$Lanzadores = @('powershell', 'pwsh', 'cmd', 'bash', 'sh', 'wsl', 'wscript', 'cscript')
$Guiones = @('.ps1', '.psm1', '.cmd', '.bat', '.sh', '.py', '.js', '.mjs', '.cjs')

function Obtener-Seguidos([string]$Directorio) {
    $inicio = New-Object System.Diagnostics.ProcessStartInfo
    $inicio.FileName = 'git'
    $inicio.Arguments = '-c core.quotepath=false ls-files -z'
    $inicio.WorkingDirectory = $Directorio
    $inicio.RedirectStandardOutput = $true
    $inicio.UseShellExecute = $false
    $inicio.StandardOutputEncoding = New-Object System.Text.UTF8Encoding $false
    $proceso = [System.Diagnostics.Process]::Start($inicio)
    $texto = $proceso.StandardOutput.ReadToEnd()
    $proceso.WaitForExit()
    if ($proceso.ExitCode -ne 0) { throw 'git ls-files no pudo leer el inventario.' }
    return @($texto -split "`0" | Where-Object { $_ })
}

function Es-Servicio([string]$Palabra) {
    $nombre = [System.IO.Path]::GetFileNameWithoutExtension($Palabra.Trim('"', "'")).ToLowerInvariant()
    return $Servicios -contains $nombre
}

function Es-Guion([string]$Palabra) {
    $limpia = $Palabra.Trim('"', "'")
    if ($limpia -match '[\\/]') { return $true }
    return $Guiones -contains [System.IO.Path]::GetExtension($limpia).ToLowerInvariant()
}

function Arnes([string]$Motivo) { return @{ Estado = 'arnes'; Motivo = $Motivo } }

# Valor estático de un argumento, o $null si no se puede conocer sin ejecutar nada.
function Valor-Estatico($Elemento) {
    if ($Elemento -is [System.Management.Automation.Language.StringConstantExpressionAst]) { return $Elemento.Value }
    if ($Elemento -is [System.Management.Automation.Language.ExpandableStringExpressionAst] -and $Elemento.NestedExpressions.Count -eq 0) {
        return $Elemento.Value
    }
    return $null
}

# Palabras de una orden de cmd o de un shell POSIX: ninguna puede ser un servicio, un script,
# otro intérprete ni una forma de construir la orden en tiempo de ejecución.
function Revisar-Palabras([string]$Base, [string]$Codigo, [string]$Expansion) {
    if ([string]::IsNullOrWhiteSpace($Codigo)) { return Arnes "$Base sin una orden verificable" }
    if ($Codigo -match $Expansion) { return Arnes "$Base con una orden que se expande al ejecutarse" }
    foreach ($palabra in [regex]::Matches($Codigo, '[^\s&|<>();"'']+')) {
        $valor = $palabra.Value
        if ($valor -match '^/[a-z](:\S*)?$' -or $valor -match '^--?[\w-]+$' -or $valor -match '^\d+$') { continue }
        $nombre = [System.IO.Path]::GetFileNameWithoutExtension($valor).ToLowerInvariant()
        if (Es-Servicio $valor) { return Arnes "$Base lanza $valor" }
        if (Es-Guion $valor) { return Arnes "$Base lanza otro script o ruta: $valor" }
        if ($Lanzadores -contains $nombre -or @('eval', 'source', 'exec', 'xargs', 'env', 'call', 'start') -contains $nombre) {
            return Arnes "$Base anida otro interprete o una ejecucion indirecta: $valor"
        }
    }
    return $null
}

# Una invocación a otro intérprete solo es inocua si todos sus argumentos son estáticos y la
# orden interna se puede comprobar. Si no, es indeterminada y no se ejecuta como contrato.
function Analizar-Lanzador($Orden, [string]$Base, [int]$Profundidad) {
    if (@('wscript', 'cscript') -contains $Base) { return Arnes "$Base siempre ejecuta otro script" }
    $argumentos = New-Object System.Collections.Generic.List[object]
    foreach ($elemento in $Orden.CommandElements | Select-Object -Skip 1) {
        if ($elemento -is [System.Management.Automation.Language.CommandParameterAst]) {
            $argumentos.Add(@{ Parametro = $elemento.ParameterName.ToLowerInvariant() })
            if ($null -ne $elemento.Argument) {
                $valor = Valor-Estatico $elemento.Argument
                if ($null -eq $valor) { return Arnes "$Base con un argumento que no se puede resolver" }
                $argumentos.Add(@{ Valor = $valor })
            }
            continue
        }
        if ($elemento -is [System.Management.Automation.Language.ScriptBlockExpressionAst] -and @('powershell', 'pwsh') -contains $Base) {
            $argumentos.Add(@{ Bloque = $elemento.ScriptBlock.EndBlock.Extent.Text })
            continue
        }
        $valor = Valor-Estatico $elemento
        if ($null -eq $valor) { return Arnes "$Base con un argumento que no se puede resolver" }
        $argumentos.Add(@{ Valor = $valor })
    }
    if (@('powershell', 'pwsh') -contains $Base) {
        $conValor = @('executionpolicy', 'ex', 'ep', 'windowstyle', 'w', 'outputformat', 'o', 'of', 'inputformat', 'if', 'version', 'v', 'workingdirectory', 'wd')
        $interruptores = @('noprofile', 'nop', 'nologo', 'nol', 'noninteractive', 'noni', 'sta', 'mta')
        $codigo = New-Object System.Collections.Generic.List[string]
        $enOrden = $false
        for ($i = 0; $i -lt $argumentos.Count; $i++) {
            $actual = $argumentos[$i]
            if ($actual.ContainsKey('Bloque')) { $codigo.Add($actual.Bloque); $enOrden = $true; continue }
            if ($actual.ContainsKey('Valor')) { $codigo.Add($actual.Valor); $enOrden = $true; continue }
            $nombre = $actual.Parametro
            if ($enOrden) { $codigo.Add("-$nombre"); continue }
            if ($nombre -in @('command', 'c')) { $enOrden = $true; continue }
            if ($nombre -in @('file', 'f')) { return Arnes "$Base -File ejecuta otro script" }
            if ($nombre -in @('e', 'ec') -or $nombre.StartsWith('en')) { return Arnes "$Base con una orden codificada que no se puede leer" }
            if ($interruptores -contains $nombre) { continue }
            if ($conValor -contains $nombre) {
                if ($i + 1 -ge $argumentos.Count -or -not $argumentos[$i + 1].ContainsKey('Valor')) { return Arnes "$Base -$nombre sin valor estatico" }
                $i++
                continue
            }
            return Arnes "$Base con el parametro -$nombre, que no se puede verificar"
        }
        $texto = ($codigo -join ' ').Trim()
        if (-not $texto -or $texto -eq '-') { return Arnes "$Base sin una orden verificable" }
        $interno = Analizar-Contrato $texto ($Profundidad + 1)
        if ($interno.Estado -ne 'contrato') { return Arnes "$Base con una orden interna no verificable: $($interno.Motivo)" }
        return $null
    }
    $valores = @($argumentos | ForEach-Object { if ($_.ContainsKey('Valor')) { $_.Valor } else { '-' + $_.Parametro } })
    if ($Base -eq 'cmd') {
        $indice = [Array]::FindIndex([string[]]$valores, [Predicate[string]]{ param($v) $v -match '^/[ck]$' })
        if ($indice -lt 0 -or $valores[$indice] -eq '/k') { return Arnes 'cmd sin /c o con una consola que queda abierta' }
        return Revisar-Palabras 'cmd' (($valores | Select-Object -Skip ($indice + 1)) -join ' ') '[%!^]'
    }
    if ($Base -eq 'wsl') {
        $resto = @($valores | Where-Object { $_ -notin @('-e', '--exec', '--') })
        return Revisar-Palabras 'wsl' ($resto -join ' ') '[$`\\]'
    }
    $indice = [Array]::IndexOf([string[]]$valores, '-c')
    if ($indice -lt 0) { return Arnes "$Base sin -c y sin una orden verificable" }
    return Revisar-Palabras $Base (($valores | Select-Object -Skip ($indice + 1)) -join ' ') '[$`\\]'
}

# Devuelve estado (contrato, arnes, vacio o invalido) y motivo. Nunca ejecuta el texto.
function Analizar-Contrato([string]$Texto, [int]$Profundidad = 0) {
    if ($Profundidad -gt 3) { return Arnes 'interpretes anidados en exceso' }
    $tokens = $null
    $errores = $null
    $ast = [System.Management.Automation.Language.Parser]::ParseInput($Texto, [ref]$tokens, [ref]$errores)
    if ($errores.Count -gt 0) {
        return @{ Estado = 'invalido'; Motivo = ('error de sintaxis: ' + $errores[0].Message) }
    }
    $ignorados = @('Comment', 'NewLine', 'EndOfInput', 'LineContinuation')
    $utiles = @($tokens | Where-Object { $ignorados -notcontains $_.Kind.ToString() })
    if ($utiles.Count -eq 0) { return @{ Estado = 'vacio'; Motivo = 'solo comentarios o espacios' } }
    foreach ($token in $utiles) {
        if ($token.Text -match '(?i)diagnostics\.process') {
            return @{ Estado = 'arnes'; Motivo = 'usa System.Diagnostics.Process' }
        }
    }
    $ordenes = $ast.FindAll({ param($nodo) $nodo -is [System.Management.Automation.Language.CommandAst] }, $true)
    foreach ($orden in $ordenes) {
        $nombre = $orden.GetCommandName()
        if (-not $nombre) { return @{ Estado = 'arnes'; Motivo = 'orden con nombre dinamico' } }
        $base = [System.IO.Path]::GetFileNameWithoutExtension($nombre).ToLowerInvariant()
        if (Es-Servicio $nombre) { return @{ Estado = 'arnes'; Motivo = "ejecuta $base" } }
        if (Es-Guion $nombre) { return @{ Estado = 'arnes'; Motivo = "invoca otro script o ruta: $nombre" } }
        if ($Dinamicas -contains $nombre.ToLowerInvariant()) { return @{ Estado = 'arnes'; Motivo = "ejecucion dinamica: $nombre" } }
        if ($Lanzadores -contains $base) {
            $lanzador = Analizar-Lanzador $orden $base $Profundidad
            if ($null -ne $lanzador) { return $lanzador }
        }
    }
    return @{ Estado = 'contrato'; Motivo = 'todas las ordenes son fijas y sin servicios' }
}

function Leer([string]$Ruta) {
    return [System.IO.File]::ReadAllText($Ruta, (New-Object System.Text.UTF8Encoding $false))
}

function Analizar-Texto([string]$Texto) {
    $tokens = $null
    $errores = $null
    $ast = [System.Management.Automation.Language.Parser]::ParseInput($Texto, [ref]$tokens, [ref]$errores)
    return @{ Ast = $ast; Tokens = $tokens; Errores = $errores }
}

$CreacionProcesos = @($Dinamicas + @('add-type', 'invoke-wmimethod', 'invoke-cimmethod', 'register-scheduledtask', 'new-service'))

# Motivo por el que un archivo puede crear procesos fuera de la barrera, o $null.
function Motivo-Procesos($Analisis, [string]$Nombre) {
    foreach ($token in $Analisis.Tokens) {
        if ($token.Kind.ToString() -ne 'Comment' -and $token.Text -match '(?i)diagnostics\.process|processstartinfo') { return "$Nombre usa System.Diagnostics.Process" }
    }
    foreach ($orden in $Analisis.Ast.FindAll({ param($n) $n -is [System.Management.Automation.Language.CommandAst] }, $true)) {
        $orden_nombre = $orden.GetCommandName()
        if ($orden_nombre -and $CreacionProcesos -contains $orden_nombre.ToLowerInvariant()) { return "$Nombre usa $orden_nombre" }
    }
    return $null
}

function Es-Ruta-Desde-Script($Expresion, [string]$Directorio) {
    # Acepta solo (Join-Path $PSScriptRoot '<literal>') y devuelve la ruta absoluta normalizada.
    if ($Expresion -isnot [System.Management.Automation.Language.ParenExpressionAst]) { return $null }
    $tuberia = $Expresion.Pipeline
    if ($tuberia -isnot [System.Management.Automation.Language.PipelineAst] -or $tuberia.PipelineElements.Count -ne 1) { return $null }
    $orden = $tuberia.PipelineElements[0]
    if ($orden -isnot [System.Management.Automation.Language.CommandAst] -or $orden.GetCommandName() -ne 'Join-Path' -or $orden.CommandElements.Count -ne 3) { return $null }
    $base = $orden.CommandElements[1]
    $literal = $orden.CommandElements[2]
    if ($base -isnot [System.Management.Automation.Language.VariableExpressionAst] -or $base.VariablePath.UserPath -ne 'PSScriptRoot') { return $null }
    if ($literal -isnot [System.Management.Automation.Language.StringConstantExpressionAst]) { return $null }
    return [System.IO.Path]::GetFullPath((Join-Path $Directorio $literal.Value))
}

# Prueba estática de un contrato declarado. Devuelve $null si se puede ejecutar o el motivo.
function Probar-Declarado([string]$Raiz, $Declarado, $Seguidos) {
    foreach ($ruta in @($Declarado.contrato, $Declarado.dependencia)) {
        if ($Seguidos -notcontains $ruta) { return "$ruta no esta en el inventario de Git" }
        if (-not (Test-Path -LiteralPath (Join-Path $Raiz ($ruta -replace '/', '\')) -PathType Leaf)) { return "$ruta falta en el disco" }
    }
    $rutaContrato = Join-Path $Raiz ($Declarado.contrato -replace '/', '\')
    $rutaDependencia = [System.IO.Path]::GetFullPath((Join-Path $Raiz ($Declarado.dependencia -replace '/', '\')))
    $contrato = Analizar-Texto (Leer $rutaContrato)
    $dependencia = Analizar-Texto (Leer $rutaDependencia)
    if ($contrato.Errores.Count -gt 0) { return "error de sintaxis en el contrato" }
    if ($dependencia.Errores.Count -gt 0) { return "error de sintaxis en la dependencia" }
    $utiles = @($contrato.Tokens | Where-Object { @('Comment', 'NewLine', 'EndOfInput', 'LineContinuation') -notcontains $_.Kind.ToString() })
    if ($utiles.Count -eq 0) { return 'contrato vacio' }
    foreach ($motivo in @((Motivo-Procesos $contrato 'el contrato'), (Motivo-Procesos $dependencia 'la dependencia'))) {
        if ($motivo) { return $motivo }
    }
    # El contrato: una sola carga por dot-source, hacia la dependencia declarada, y ninguna
    # orden fija hacia servicios, intérpretes u otros scripts.
    $cargas = @($contrato.Ast.FindAll({ param($n) $n -is [System.Management.Automation.Language.CommandAst] -and $n.InvocationOperator -eq 'Dot' }, $true))
    if ($cargas.Count -ne 1) { return "el contrato tiene $($cargas.Count) cargas por dot-source; se espera una" }
    $cargada = Es-Ruta-Desde-Script $cargas[0].CommandElements[0] (Split-Path -Parent $rutaContrato)
    if ($cargada -ne $rutaDependencia) { return 'el contrato no carga la dependencia declarada con Join-Path $PSScriptRoot' }
    foreach ($orden in $contrato.Ast.FindAll({ param($n) $n -is [System.Management.Automation.Language.CommandAst] }, $true)) {
        $nombre = $orden.GetCommandName()
        if (-not $nombre) { continue }
        $base = [System.IO.Path]::GetFileNameWithoutExtension($nombre).ToLowerInvariant()
        if ((Es-Servicio $nombre) -or (Es-Guion $nombre) -or ($Lanzadores -contains $base)) { return "el contrato invoca $nombre" }
    }
    $puertaContrato = @($contrato.Ast.EndBlock.Statements | Where-Object {
        $_ -is [System.Management.Automation.Language.FunctionDefinitionAst] -and $_.Name -eq $Declarado.puerta -and $_.Extent.StartOffset -gt $cargas[0].Extent.StartOffset
    })
    if ($puertaContrato.Count -eq 0) { return "el contrato no redefine $($Declarado.puerta) despues de cargar la dependencia" }
    # La dependencia: al cargarla solo define funciones y constantes; su main queda protegido.
    $ast = $dependencia.Ast
    if (($ast.BeginBlock -and $ast.BeginBlock.Statements.Count) -or ($ast.ProcessBlock -and $ast.ProcessBlock.Statements.Count)) { return 'la dependencia tiene bloques begin o process' }
    if ($ast.ParamBlock) {
        foreach ($parametro in $ast.ParamBlock.Parameters) {
            if ($parametro.Extent.Text -match '(?i)Mandatory') { return 'la dependencia tiene parametros obligatorios' }
        }
    }
    $puertaDependencia = $false
    foreach ($sentencia in $ast.EndBlock.Statements) {
        if ($sentencia -is [System.Management.Automation.Language.FunctionDefinitionAst]) {
            if ($sentencia.Name -eq $Declarado.puerta) { $puertaDependencia = $true }
            continue
        }
        if ($sentencia -is [System.Management.Automation.Language.AssignmentStatementAst]) {
            foreach ($orden in $sentencia.Right.FindAll({ param($n) $n -is [System.Management.Automation.Language.CommandAst] }, $true)) {
                if (@('Join-Path', 'Split-Path') -notcontains $orden.GetCommandName()) { return "la dependencia ejecuta $($orden.Extent.Text) al cargarse" }
            }
            continue
        }
        if ($sentencia -is [System.Management.Automation.Language.IfStatementAst] -and $sentencia.Clauses.Count -eq 1 -and -not $sentencia.ElseClause) {
            $condicion = ($sentencia.Clauses[0].Item1.Extent.Text -replace '\s+', ' ').Trim()
            if ($condicion -eq "`$MyInvocation.InvocationName -ne '.'") { continue }
        }
        return "la dependencia ejecuta codigo al cargarse (linea $($sentencia.Extent.StartLineNumber))"
    }
    if (-not $puertaDependencia) { return "la dependencia no define $($Declarado.puerta)" }
    return $null
}

function Es-Texto($Valor) { return ($Valor -is [string]) -and -not [string]::IsNullOrWhiteSpace($Valor) }

function Lista($Valor) { if ($null -eq $Valor) { return $null }; return @($Valor | ForEach-Object { $_ }) }

function Clave-Contrato($C) { return '{0}|{1}|{2}' -f $C.contrato, $C.dependencia, $C.puerta }

# Problemas de la declaración rastreada. Una lista vacía significa declaración válida y completa.
function Validar-Declaracion([string]$Raiz, $Seguidos) {
    $problemas = New-Object System.Collections.Generic.List[string]
    if ($Seguidos -notcontains $RutaDeclaracion) { $problemas.Add("$RutaDeclaracion no esta en el inventario de Git"); return @{ Problemas = $problemas } }
    $ruta = Join-Path $Raiz ($RutaDeclaracion -replace '/', '\')
    if (-not (Test-Path -LiteralPath $ruta -PathType Leaf)) { $problemas.Add("$RutaDeclaracion falta en el disco"); return @{ Problemas = $problemas } }
    try { $configuracion = (Leer $ruta) | ConvertFrom-Json } catch { $problemas.Add("$RutaDeclaracion no es JSON valido"); return @{ Problemas = $problemas } }
    $paquetes = Lista $configuracion.paquetes
    if ($null -eq $paquetes -or $paquetes.Count -eq 0) { $problemas.Add('la declaracion no tiene paquetes'); return @{ Problemas = $problemas } }
    $nombres = @{}
    $rutasContrato = @{}
    foreach ($paquete in $paquetes) {
        if (-not (Es-Texto $paquete.paquete)) { $problemas.Add('un paquete no tiene nombre'); continue }
        $nombre = $paquete.paquete
        if ($nombres.ContainsKey($nombre)) { $problemas.Add("paquete repetido: $nombre") }
        $nombres[$nombre] = $paquete
        $marcas = Lista $paquete.marcas
        if ($null -eq $marcas -or $marcas.Count -eq 0) { $problemas.Add("$nombre no tiene marcas") }
        else {
            if (@($marcas | Where-Object { -not (Es-Texto $_) }).Count) { $problemas.Add("$nombre tiene una marca vacia") }
            if (@($marcas | Group-Object | Where-Object { $_.Count -gt 1 }).Count) { $problemas.Add("$nombre repite una marca") }
        }
        foreach ($marca in @(Lista $paquete.marcasFuncion)) {
            if ($null -eq $marca) { continue }
            if (-not (Es-Texto $marca.archivo) -or -not (Es-Texto $marca.funcion)) { $problemas.Add("$nombre tiene una marca de funcion incompleta") }
        }
        $contratos = Lista $paquete.contratos
        if ($null -eq $contratos -or $contratos.Count -eq 0) { $problemas.Add("$nombre no tiene contratos"); continue }
        foreach ($contrato in $contratos) {
            if (-not (Es-Texto $contrato.contrato) -or -not (Es-Texto $contrato.dependencia) -or -not (Es-Texto $contrato.puerta)) { $problemas.Add("$nombre tiene un contrato incompleto"); continue }
            if ($rutasContrato.ContainsKey($contrato.contrato)) { $problemas.Add("contrato repetido: $($contrato.contrato)") }
            $rutasContrato[$contrato.contrato] = $true
        }
    }
    if (-not $nombres.ContainsKey('P07')) { $problemas.Add('la declaracion no contiene el paquete P07') }
    else {
        $p07 = $nombres['P07']
        $declaradas = @(Lista $p07.contratos | Where-Object { $_ } | ForEach-Object { Clave-Contrato $_ })
        $canonicas = @($CanonP07.contratos | ForEach-Object { Clave-Contrato $_ })
        foreach ($clave in $canonicas) { if (@($declaradas | Where-Object { $_ -ceq $clave }).Count -ne 1) { $problemas.Add("P07 debe declarar una vez el contrato $clave") } }
        foreach ($clave in $declaradas) { if ($canonicas -cnotcontains $clave) { $problemas.Add("P07 declara un contrato fuera del canon: $clave") } }
        $marcasP07 = @(Lista $p07.marcas)
        foreach ($marca in $CanonP07.marcas) { if ($marcasP07 -cnotcontains $marca) { $problemas.Add("P07 no declara la marca $marca") } }
        $funciones = @(Lista $p07.marcasFuncion | Where-Object { $_ } | ForEach-Object { '{0}|{1}' -f $_.archivo, $_.funcion })
        foreach ($marca in $CanonP07.marcasFuncion) { if ($funciones -cnotcontains ('{0}|{1}' -f $marca.archivo, $marca.funcion)) { $problemas.Add("P07 no declara la marca de funcion $($marca.funcion)") } }
    }
    return @{ Problemas = $problemas; Paquetes = $paquetes }
}

function Paquete-Activo($Paquete, [string]$Raiz, $Seguidos) {
    if (@(Lista $Paquete.marcas | Where-Object { $Seguidos -ccontains $_ }).Count -gt 0) { return $true }
    foreach ($marca in @(Lista $Paquete.marcasFuncion)) {
        if ($null -eq $marca) { continue }
        if ($Seguidos -ccontains $marca.archivo -and (Define-Funcion (Join-Path $Raiz ($marca.archivo -replace '/', '\')) $marca.funcion)) { return $true }
    }
    return $false
}

function Define-Funcion([string]$Ruta, [string]$Funcion) {
    if (-not (Test-Path -LiteralPath $Ruta -PathType Leaf)) { return $false }
    $analisis = Analizar-Texto (Leer $Ruta)
    return @($analisis.Ast.EndBlock.Statements | Where-Object { $_ -is [System.Management.Automation.Language.FunctionDefinitionAst] -and $_.Name -eq $Funcion }).Count -gt 0
}

# -Clasificar <archivo o carpeta>: solo analiza texto inerte y nunca lo ejecuta.
if ($Clasificar) {
    $rutas = @($Clasificar)
    if (Test-Path -LiteralPath $Clasificar -PathType Container) {
        $rutas = @(Get-ChildItem -LiteralPath $Clasificar -File | Sort-Object Name | ForEach-Object { $_.FullName })
    }
    foreach ($ruta in $rutas) {
        $analisis = Analizar-Contrato (Leer $ruta)
        Write-Output ("{0}`t{1}`t{2}" -f [System.IO.Path]::GetFileName($ruta), $analisis.Estado, $analisis.Motivo)
    }
    exit 0
}

# Envoltorio del hijo. Las órdenes nativas se sustituyen por un bloque que anota su código de
# salida, así un fallo intermedio no queda tapado por una orden posterior que termina bien.
$Envoltorio = @'
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$global:CiFallosNativos = New-Object System.Collections.Generic.List[string]
$global:CiPermitidos = @(($env:CI_PERMITIDOS -split ';') | Where-Object { $_ } | ForEach-Object { $_.ToLowerInvariant() })
$global:CiEstricta = $env:CI_BARRERA -eq 'estricta'
$ExecutionContext.InvokeCommand.PostCommandLookupAction = {
    param([string]$Nombre, [System.Management.Automation.CommandLookupEventArgs]$Evento)
    $tipo = $Evento.Command.CommandType
    $ajeno = $tipo -eq 'ExternalScript' -and $global:CiPermitidos -notcontains $Evento.Command.Path.ToLowerInvariant()
    if ($global:CiEstricta -and ($tipo -eq 'Application' -or $ajeno)) {
        # Barrera de los contratos declarados: ninguna aplicación ni script no declarado arranca.
        $bloqueada = $Evento.Command.Name
        $Evento.CommandScriptBlock = {
            $global:CiFallosNativos.Add("bloqueada por la barrera: $bloqueada")
            throw "Orden bloqueada por la barrera de contratos: $bloqueada"
        }.GetNewClosure()
        return
    }
    if ($tipo -eq 'Application') {
        $aplicacion = $Evento.Command
        $Evento.CommandScriptBlock = {
            $ErrorActionPreference = 'Continue'
            $input | & $aplicacion @args 2>&1 | ForEach-Object {
                if ($_ -is [System.Management.Automation.ErrorRecord]) { [Console]::Error.WriteLine($_.ToString()) } else { $_ }
            }
            if ($LASTEXITCODE -ne 0) { $global:CiFallosNativos.Add(('{0} salio con {1}' -f $aplicacion.Name, $LASTEXITCODE)) }
        }.GetNewClosure()
    }
}
$errores = 0
$final = $null
try {
    # Write-Host (flujo 6) se escribe como texto: sin esto, al capturar la salida del hijo,
    # Windows PowerShell lo serializa en CLIXML con usuario y equipo.
    & $env:CI_CONTRATO 2>&1 6>&1 | ForEach-Object {
        if ($_ -is [System.Management.Automation.ErrorRecord]) { $errores++; [Console]::Error.WriteLine('error: ' + $_.ToString()) }
        elseif ($_ -is [System.Management.Automation.InformationRecord]) { [Console]::Out.WriteLine($_.ToString()) }
        else { $_ }
    }
    $final = $global:LASTEXITCODE
} catch {
    [Console]::Error.WriteLine('error terminante: ' + $_.ToString())
    exit 1
}
$ExecutionContext.InvokeCommand.PostCommandLookupAction = $null
foreach ($fallo in $global:CiFallosNativos) { [Console]::Error.WriteLine('orden fallida: ' + $fallo) }
if ($global:CiFallosNativos.Count -gt 0) { exit 1 }
if ($errores -gt 0) { exit 1 }
if ($null -ne $final -and $final -ne 0) { exit $final }
exit 0
'@
$Codificado = [Convert]::ToBase64String([System.Text.Encoding]::Unicode.GetBytes($Envoltorio))

$seguidos = Obtener-Seguidos $Raiz

# Declaración: tiene que estar rastreada, ser válida y contener el canon de P07 completo. Si no,
# la selección falla y P07 se sigue evaluando con el canon, de modo que nunca queda desactivado.
$fallos = 0
$validacion = Validar-Declaracion $Raiz $seguidos
foreach ($problema in $validacion.Problemas) { Write-Output "Declaracion invalida: $problema"; $fallos += 1 }
$paquetes = @($CanonP07)
if ($validacion.Problemas.Count -eq 0) { $paquetes += @($validacion.Paquetes | Where-Object { $_.paquete -ne 'P07' }) }

# Si alguna marca de un paquete está rastreada, todos sus contratos son obligatorios.
$declarados = @()
$obligatorios = @()
foreach ($paquete in $paquetes) {
    $activo = Paquete-Activo $paquete $Raiz $seguidos
    foreach ($declarado in @(Lista $paquete.contratos)) {
        $declarados += $declarado.contrato
        if ($activo) { $obligatorios += [pscustomobject]@{ Paquete = $paquete.paquete; Declarado = $declarado } }
    }
}

$presentes = @($seguidos | Where-Object {
    ($_ -like '*.Tests.ps1' -or $_ -like '*.pruebas.ps1') -and $_ -notlike '*.IT.ps1' -and $_ -notlike 'closing-plan/*' -and $declarados -notcontains $_
})
if ($presentes.Count -eq 0 -and $obligatorios.Count -eq 0) {
    if ($fallos -gt 0) { exit 1 }
    Write-Output 'Ausencia legitima: esta base no tiene contratos PowerShell. No es una ejecucion de P07.'
    exit 0
}

$arneses = @()
$contratos = @()
foreach ($relativo in $presentes) {
    $ruta = Join-Path $Raiz ($relativo -replace '/', '\')
    $analisis = Analizar-Contrato (Leer $ruta)
    switch ($analisis.Estado) {
        'contrato' { $contratos += $relativo }
        'arnes' { $arneses += $relativo; Write-Output "Arnes excluido: $relativo ($($analisis.Motivo))" }
        'vacio' { Write-Output "Contrato vacio: $relativo"; $fallos += 1 }
        default { Write-Output "Contrato invalido: $relativo ($($analisis.Motivo))"; $fallos += 1 }
    }
}

$ejecutables = @()
foreach ($obligatorio in $obligatorios) {
    $motivo = Probar-Declarado $Raiz $obligatorio.Declarado $seguidos
    if ($motivo) {
        Write-Output "Contrato obligatorio de $($obligatorio.Paquete) no ejecutable: $($obligatorio.Declarado.contrato) ($motivo)"
        $fallos += 1
        continue
    }
    $ejecutables += $obligatorio
}
Write-Output ("Contratos sin servicios: {0}; arneses excluidos: {1}; obligatorios declarados: {2}" -f $contratos.Count, $arneses.Count, $obligatorios.Count)
if ($contratos.Count -eq 0 -and $obligatorios.Count -eq 0 -and $fallos -eq 0) {
    Write-Output 'No hay contratos sin servicios que ejecutar. No es una ejecucion de P07.'
    exit 0
}

function Ejecutar-Contrato([string]$Ruta, [string[]]$Permitidos, [bool]$Estricta) {
    $env:CI_CONTRATO = $Ruta
    $env:CI_PERMITIDOS = ($Permitidos -join ';')
    $env:CI_BARRERA = if ($Estricta) { 'estricta' } else { '' }
    $lineas = @(& powershell -NoProfile -NonInteractive -ExecutionPolicy Bypass -OutputFormat Text -EncodedCommand $Codificado)
    return @{ Codigo = $LASTEXITCODE; Lineas = $lineas }
}

foreach ($relativo in $contratos) {
    Write-Output "- $relativo"
    $ruta = [System.IO.Path]::GetFullPath((Join-Path $Raiz ($relativo -replace '/', '\')))
    $resultado = Ejecutar-Contrato $ruta @($ruta) $false
    foreach ($linea in $resultado.Lineas) { Write-Output "  $linea" }
    if ($resultado.Codigo -ne 0) {
        Write-Output "Contrato fallido: $relativo codigo $($resultado.Codigo)"
        $fallos += 1
    }
}

$comprobaciones = 0
$acreditados = 0
foreach ($obligatorio in $ejecutables) {
    $relativo = $obligatorio.Declarado.contrato
    Write-Output "- $relativo (obligatorio de $($obligatorio.Paquete), barrera estricta)"
    $ruta = [System.IO.Path]::GetFullPath((Join-Path $Raiz ($relativo -replace '/', '\')))
    $dependencia = [System.IO.Path]::GetFullPath((Join-Path $Raiz ($obligatorio.Declarado.dependencia -replace '/', '\')))
    $resultado = Ejecutar-Contrato $ruta @($ruta, $dependencia) $true
    foreach ($linea in $resultado.Lineas) { Write-Output "  $linea" }
    $recuento = @($resultado.Lineas | ForEach-Object { if ("$_" -match 'Todas las comprobaciones pasaron \((\d+)\)') { [int]$Matches[1] } })
    if ($resultado.Codigo -ne 0) {
        Write-Output "Contrato fallido: $relativo codigo $($resultado.Codigo)"
        $fallos += 1
        continue
    }
    if ($recuento.Count -ne 1 -or $recuento[0] -le 0) {
        Write-Output "Contrato sin recuento efectivo: $relativo"
        $fallos += 1
        continue
    }
    Write-Output "Contrato obligatorio acreditado: $relativo comprobaciones=$($recuento[0])"
    $comprobaciones += $recuento[0]
    $acreditados += 1
}
Remove-Item Env:CI_CONTRATO, Env:CI_PERMITIDOS, Env:CI_BARRERA -ErrorAction SilentlyContinue
if ($obligatorios.Count -gt 0) {
    Write-Output ("Contratos obligatorios: declarados={0} acreditados={1} comprobaciones={2}" -f $obligatorios.Count, $acreditados, $comprobaciones)
}
if ($fallos -gt 0) { exit 1 }
exit 0
