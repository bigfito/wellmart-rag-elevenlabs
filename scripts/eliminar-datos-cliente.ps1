[CmdletBinding()]
param(
    [string]$ClienteId,
    [string]$Confirmar,
    [string]$Perfil = 'local',
    [string]$Base = 'wellmart',
    [string]$HostAtlas,
    [string]$Identidad,
    [string]$Contenedor,
    [string]$ConfirmarDestino,
    [switch]$SoloVerificar,
    [switch]$LiberarBloqueo,
    [string]$Comprobante,
    [int]$EsperaBusqueda = 60
)

# RF-33. Sin -Confirmar solo cuenta. Con -Confirmar, y siempre con una identidad restringida:
#   1. toma el cerrojo del cliente (las escrituras de la aplicación para ese cliente se rechazan),
#   2. captura las referencias y crea el comprobante en exclusiva,
#   3. lo marca "eliminando" antes de borrar,
#   4. borra en una transacción y verifica por separado con el cerrojo puesto,
#   5. guarda el resultado y libera el cerrojo si quedó verificado o no se borró nada; si la
#      verificación quedó pendiente o el resultado es desconocido, lo retiene (falla cerrado).
# -SoloVerificar repite la verificación con el comprobante, sin borrar. -LiberarBloqueo libera el
# cerrojo de la operación del comprobante.
#
#   Conteo:            .\scripts\eliminar-datos-cliente.ps1 -ClienteId 7
#   Laboratorio:       -ClienteId 7 -Confirmar 7 -Identidad wellmart_app            (pide la contraseña)
#   Otro contenedor:   -Contenedor <nombre> -Base wellmart_x -ConfirmarDestino local-contenedor:<nombre>/wellmart_x ...
#   Atlas:             -Perfil atlas -HostAtlas <cluster>.mongodb.net -Identidad <usuario> -Base <base>
#                      -Confirmar 7 -ConfirmarDestino atlas:<cluster>.mongodb.net/<base>  (pide la URI)
#   Solo verificar:    -SoloVerificar -Comprobante <ruta> (mismo perfil y destino)
#   Liberar:           -LiberarBloqueo -Comprobante <ruta> -Identidad <usuario> (mismo perfil y destino)
#
# Salidas: 0 hecho y verificado (o conteo, verificación o liberación correctas); 1 rechazado sin
# escribir; 2 no se confirmó y no se borró nada; 3 borrado confirmado con verificación o liberación
# pendiente; 4 no se sabe si se confirmó. Con 3 o 4 nunca se repite el borrado: se usa -SoloVerificar.
# Contraseña y URI se piden sin eco o se leen de la entrada estándar. Nunca van en argumentos, salida
# ni comprobante.

$script:RaizRf33 = Split-Path -Parent $PSScriptRoot
$script:ModeloRf33 = Join-Path $script:RaizRf33 'data-models\mongodb-model'
$script:ImagenMongoshRf33 = 'mongodb/mongodb-community-server:9.0.8-ubi9'
$script:HostAtlasRf33 = '^([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+mongodb\.net$'
$script:BaseRf33 = '^wellmart(_[a-z0-9]{1,30})?$'
$script:OperacionRf33 = '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
$script:IdRf33 = '^[0-9a-f]{12,64}$'

# Estados que cada fase puede devolver. Cualquier otro, o una respuesta de otra petición, no se acepta.
$script:EstadosRf33 = @{
    conteo = @('conteo', 'rechazado', 'error')
    bloqueo = @('bloqueado', 'rechazado', 'bloqueado_por_otra', 'colision_coordinacion', 'error')
    captura = @('captura', 'rechazado', 'sin_bloqueo', 'error')
    eliminacion = @('verificado', 'verificacion_pendiente', 'rechazado', 'sin_bloqueo', 'propiedad_ajena', 'propiedad_incierta', 'concurrencia', 'no_confirmado', 'bloqueado_por_otra', 'colision_coordinacion', 'desconocido', 'error')
    verificacion = @('verificado', 'verificacion_pendiente', 'rechazado', 'error')
    liberacion = @('liberado', 'sin_bloqueo', 'rechazado', 'bloqueado_por_otra', 'error')
}

function ConvertTo-CodigoRf33([string]$Estado) {
    switch ($Estado) {
        'conteo' { return 0 }
        'verificado' { return 0 }
        'rechazado' { return 1 }
        'verificacion_pendiente' { return 3 }
        'desconocido' { return 4 }
        default { return 2 }
    }
}

function Get-DockerRf33 {
    $docker = Join-Path $env:LOCALAPPDATA 'Programs\DockerDesktop\resources\bin\docker.exe'
    if (-not (Test-Path -LiteralPath $docker)) { throw 'No se encontró Docker Desktop.' }
    return $docker
}

# Única puerta hacia Docker. Las pruebas la sustituyen por un doble.
function Invoke-DockerRf33([string[]]$Argumentos) {
    $docker = Get-DockerRf33
    $preferenciaAnterior = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try {
        $salida = @(& $docker @Argumentos 2>&1)
        $codigo = $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $preferenciaAnterior
    }
    $texto = ($salida | ForEach-Object { $_.ToString() }) -join [Environment]::NewLine
    return [pscustomobject]@{ Codigo = $codigo; Salida = $texto.Trim() }
}

# Secreto sin eco, o de la entrada estándar si está redirigida. Las pruebas la sustituyen.
function Read-SecretoRf33([string]$Mensaje) {
    if ([Console]::IsInputRedirected) {
        $linea = [Console]::In.ReadLine()
        $segura = New-Object System.Security.SecureString
        if ($linea) { foreach ($c in $linea.Trim().ToCharArray()) { $segura.AppendChar($c) } }
        $linea = $null
        $segura.MakeReadOnly()
        return $segura
    }
    return Read-Host $Mensaje -AsSecureString
}

function Get-EtiquetaDestinoRf33([string]$Perfil, [string]$Base, [string]$HostAtlas, [string]$Contenedor) {
    if ($Perfil -eq 'atlas') { return "atlas:$HostAtlas/$Base" }
    if ($Contenedor) { return "local-contenedor:$Contenedor/$Base" }
    return "local-compose/$Base"
}

function Get-ResultadoRf33([string]$Salida) {
    $coincidencias = [regex]::Matches($Salida, 'RESULTADO_RF33=(\{[^\r\n]*\})')
    if ($coincidencias.Count -ne 1) { return $null }
    try { return $coincidencias[0].Groups[1].Value | ConvertFrom-Json } catch { return $null }
}

# Comprueba que la respuesta corresponde a esta petición y fase, y el código nativo por separado.
function Test-RespuestaRf33($Respuesta, [string]$Modo, [string]$ClienteId, [string]$Perfil, [string]$Base) {
    if ($null -eq $Respuesta) { return 'sin respuesta' }
    $r = $Respuesta.Resultado
    if ($null -eq $r) { return 'sin resultado' }
    if ($Respuesta.Codigo -ne 0) { return "código nativo $($Respuesta.Codigo)" }
    if ([string]$r.requisito -cne 'RF-33') { return 'respuesta ajena' }
    if ([string]$r.cliente -cne $ClienteId) { return 'respuesta de otro cliente' }
    if ([string]$r.perfil -cne $Perfil) { return 'respuesta de otro perfil' }
    if ([string]$r.modo -cne $Modo) { return 'respuesta de otra fase' }
    if ([string]$r.estado -notin $script:EstadosRf33[$Modo]) { return 'estado imposible para la fase' }
    if ($r.PSObject.Properties.Name -contains 'base' -and [string]$r.base -cne $Base) { return 'respuesta de otra base' }
    return $null
}

# Ruta tal como la entiende PowerShell (ubicación actual del proveedor), no el directorio del proceso.
function Resolve-RutaRf33([string]$Ruta) {
    return $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Ruta)
}

function Get-IntegridadRf33($Recibo) {
    $fijos = [ordered]@{
        requisito = $Recibo.requisito; version = $Recibo.version; operacion = $Recibo.operacion; cliente = $Recibo.cliente
        perfil = $Recibo.perfil; base = $Recibo.base; destino = $Recibo.destino; contenedor_id = $Recibo.contenedor_id
        huella_destino = $Recibo.huella_destino; identidad = $Recibo.identidad; creado = $Recibo.creado
        sesiones = @($Recibo.sesiones); memorias = @($Recibo.memorias); previo = $Recibo.previo
    }
    $bytes = [Text.Encoding]::UTF8.GetBytes(($fijos | ConvertTo-Json -Depth 5 -Compress))
    $sha = [Security.Cryptography.SHA256]::Create()
    try { return (($sha.ComputeHash($bytes) | ForEach-Object { $_.ToString('x2') }) -join '') } finally { $sha.Dispose() }
}

function Test-ListaIdsRf33($Lista) {
    $valores = @($Lista)
    foreach ($v in $valores) { if ($v -isnot [string] -or $v.Length -eq 0 -or $v.Length -gt 200) { return $false } }
    return (@($valores | Select-Object -Unique).Count -eq $valores.Count)
}

# Validación íntegra del comprobante. Devuelve $null si es válido o el motivo.
function Test-ComprobanteRf33($Recibo, [string]$ClienteId, [string]$Perfil, [string]$Base, [string]$Etiqueta) {
    if ($null -eq $Recibo) { return 'no es JSON' }
    foreach ($campo in 'requisito', 'version', 'operacion', 'cliente', 'perfil', 'base', 'destino', 'huella_destino', 'creado', 'estado', 'bloqueo', 'sesiones', 'memorias', 'previo', 'integridad') {
        if ($Recibo.PSObject.Properties.Name -notcontains $campo) { return "falta $campo" }
    }
    if ($Recibo.requisito -cne 'RF-33' -or [string]$Recibo.version -cne '2') { return 'versión no admitida' }
    if ([string]$Recibo.operacion -cnotmatch $script:OperacionRf33) { return 'operación inválida' }
    if ([string]$Recibo.huella_destino -cnotmatch '^[0-9a-f]{32}$') { return 'huella de destino inválida' }
    if ([string]$Recibo.cliente -cne $ClienteId) { return 'otro cliente' }
    if ([string]$Recibo.perfil -cne $Perfil -or [string]$Recibo.base -cne $Base -or [string]$Recibo.destino -cne $Etiqueta) { return 'otro destino' }
    if (-not (Test-ListaIdsRf33 $Recibo.sesiones) -or -not (Test-ListaIdsRf33 $Recibo.memorias)) { return 'referencias inválidas o repetidas' }
    if (@($Recibo.sesiones).Count -ne [int]$Recibo.previo.conversaciones) { return 'el número de conversaciones capturadas no coincide' }
    if (@($Recibo.memorias).Count -ne [int]$Recibo.previo.memorias) { return 'el número de memorias capturadas no coincide' }
    if ([string]$Recibo.integridad -cne (Get-IntegridadRf33 $Recibo)) { return 'integridad alterada' }
    return $null
}

# Comprobante con creación exclusiva y el archivo abierto (sin compartir escritura) durante la corrida.
function New-ComprobanteRf33([string]$Ruta) {
    $padre = Split-Path -Parent $Ruta
    if ($padre -and -not (Test-Path -LiteralPath $padre)) { [void](New-Item -ItemType Directory -Path $padre -Force) }
    return [IO.File]::Open($Ruta, [IO.FileMode]::CreateNew, [IO.FileAccess]::ReadWrite, [IO.FileShare]::Read)
}

function Open-ComprobanteRf33([string]$Ruta) {
    return [IO.File]::Open($Ruta, [IO.FileMode]::Open, [IO.FileAccess]::ReadWrite, [IO.FileShare]::Read)
}

function Read-ComprobanteRf33([IO.FileStream]$Flujo) {
    [void]$Flujo.Seek(0, [IO.SeekOrigin]::Begin)
    $bytes = New-Object byte[] $Flujo.Length
    [void]$Flujo.Read($bytes, 0, $bytes.Length)
    try { return ([Text.Encoding]::UTF8.GetString($bytes) | ConvertFrom-Json) } catch { return $null }
}

function Write-ComprobanteRf33([IO.FileStream]$Flujo, $Recibo) {
    $bytes = (New-Object System.Text.UTF8Encoding($false)).GetBytes(($Recibo | ConvertTo-Json -Depth 8))
    [void]$Flujo.Seek(0, [IO.SeekOrigin]::Begin)
    $Flujo.SetLength(0)
    $Flujo.Write($bytes, 0, $bytes.Length)
    $Flujo.Flush($true)
}

function Write-JsonTemporalRf33([string]$Ruta, $Objeto) {
    [IO.File]::WriteAllText($Ruta, ($Objeto | ConvertTo-Json -Depth 6), (New-Object System.Text.UTF8Encoding($false)))
}

function Set-VariableSecretaRf33([string]$Nombre, [System.Security.SecureString]$Valor) {
    if ($null -eq $Valor) { [Environment]::SetEnvironmentVariable($Nombre, $null, 'Process'); return }
    $puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Valor)
    try { [Environment]::SetEnvironmentVariable($Nombre, [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero), 'Process') }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero) }
}

# Identificador real del contenedor de destino, para el comprobante.
function Get-ContenedorIdRf33($Destino) {
    if ($Destino.Perfil -eq 'atlas') { return $null }
    if ($Destino.Contenedor) { $r = Invoke-DockerRf33 @('inspect', '-f', '{{.Id}}', $Destino.Contenedor) }
    else { $r = Invoke-DockerRf33 @('compose', 'ps', '-q', '--no-trunc', 'mongod') }
    $id = ($r.Salida -split "`n" | Where-Object { $_ })
    if ($r.Codigo -ne 0 -or @($id).Count -ne 1 -or [string]$id -cnotmatch $script:IdRf33) { throw 'No se pudo identificar el contenedor de destino.' }
    return [string]$id
}

# Ejecuta 10-eliminar-datos-cliente.js en el destino. $Variables no lleva secretos; el secreto viaja
# solo en el entorno del proceso de Docker (URI en Atlas, contraseña en local con identidad).
function Invoke-MongoshRf33($Destino, [hashtable]$Variables, $Referencias, [System.Security.SecureString]$Secreto) {
    $temporal = Join-Path ([IO.Path]::GetTempPath()) ('wellmart-rf33-' + [guid]::NewGuid().ToString('N'))
    [void](New-Item -ItemType Directory -Path $temporal)
    $remoto = '/tmp/wellmart-rf33-' + [guid]::NewGuid().ToString('N')
    $copiado = $false
    $exec = $null; $objetivo = $null
    try {
        Copy-Item -LiteralPath (Join-Path $script:ModeloRf33 '05-consultas-memoria.js') -Destination $temporal
        Copy-Item -LiteralPath (Join-Path $script:ModeloRf33 '10-eliminar-datos-cliente.js') -Destination $temporal
        $vars = @{} + $Variables
        if ($null -ne $Referencias) { Write-JsonTemporalRf33 (Join-Path $temporal 'referencias.json') ([ordered]@{ sesiones = @($Referencias.sesiones); memorias = @($Referencias.memorias) }) }
        $env_ = @()
        if ($Destino.Perfil -eq 'atlas') {
            if ($null -ne $Referencias) { $vars['WELLMART_RF33_REFERENCIAS'] = '/rf33/referencias.json' }
            foreach ($k in ($vars.Keys | Sort-Object)) { $env_ += @('-e', "$k=$($vars[$k])") }
            $argumentos = @('run', '--rm', '-i', '--network', 'bridge', '--entrypoint', 'mongosh') + $env_ +
                @('-e', 'WELLMART_RF33_URI', '-v', "${temporal}:/rf33:ro", $script:ImagenMongoshRf33, '--nodb', '--quiet', '/rf33/10-eliminar-datos-cliente.js')
            try {
                Set-VariableSecretaRf33 'WELLMART_RF33_URI' $Secreto
                $r = Invoke-DockerRf33 $argumentos
            } finally { Set-VariableSecretaRf33 'WELLMART_RF33_URI' $null }
            return [pscustomobject]@{ Codigo = $r.Codigo; Resultado = (Get-ResultadoRf33 $r.Salida) }
        }

        if ($null -ne $Referencias) { $vars['WELLMART_RF33_REFERENCIAS'] = "$remoto/referencias.json" }
        foreach ($k in ($vars.Keys | Sort-Object)) { $env_ += @('-e', "$k=$($vars[$k])") }
        if ($Destino.Contenedor) { $exec = @('exec', '-i'); $cp = @('cp'); $objetivo = $Destino.Contenedor }
        else { $exec = @('compose', 'exec', '-T'); $cp = @('compose', 'cp'); $objetivo = 'mongod' }
        $r = Invoke-DockerRf33 ($exec + @('-u', 'root', $objetivo, 'mkdir', '-p', $remoto))
        if ($r.Codigo -ne 0) { throw "No se pudo preparar el destino (código $($r.Codigo))." }
        $copiado = $true
        foreach ($archivo in (Get-ChildItem -LiteralPath $temporal -File)) {
            $r = Invoke-DockerRf33 ($cp + @($archivo.FullName, "${objetivo}:$remoto/$($archivo.Name)"))
            if ($r.Codigo -ne 0) { throw "No se pudo copiar $($archivo.Name) al destino (código $($r.Codigo))." }
        }
        [void](Invoke-DockerRf33 ($exec + @('-u', 'root', $objetivo, 'chmod', '-R', 'a+rX', $remoto)))
        if ($null -ne $Secreto) {
            # Identidad restringida: mongosh sin conexión previa y la contraseña solo en el entorno.
            $comando = 'cd ' + $remoto + ' && mongosh --nodb --quiet 10-eliminar-datos-cliente.js'
            try {
                Set-VariableSecretaRf33 'WELLMART_RF33_CLAVE' $Secreto
                $r = Invoke-DockerRf33 ($exec + $env_ + @('-e', 'WELLMART_RF33_CLAVE', $objetivo, 'sh', '-c', $comando))
            } finally { Set-VariableSecretaRf33 'WELLMART_RF33_CLAVE' $null }
        } else {
            $comando = 'cd ' + $remoto + ' && mongosh --quiet -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin 10-eliminar-datos-cliente.js'
            $r = Invoke-DockerRf33 ($exec + $env_ + @($objetivo, 'sh', '-c', $comando))
        }
        return [pscustomobject]@{ Codigo = $r.Codigo; Resultado = (Get-ResultadoRf33 $r.Salida) }
    } finally {
        if ($copiado) { [void](Invoke-DockerRf33 ($exec + @('-u', 'root', $objetivo, 'rm', '-rf', $remoto))) }
        Remove-Item -LiteralPath $temporal -Recurse -Force -ErrorAction SilentlyContinue
    }
}

function Write-VerificacionRf33($Verificacion) {
    if ($null -eq $Verificacion) { return }
    if ($Verificacion.restantes) {
        $r = $Verificacion.restantes
        Write-Host "Capturados restantes | memorias: $($r.memorias) | conversaciones: $($r.conversaciones) | eventos: $($r.eventos)"
    }
    if ($Verificacion.PSObject.Properties.Name -contains 'altas_posteriores' -and [int]$Verificacion.altas_posteriores -gt 0) {
        Write-Host "Altas posteriores a la exclusión (legítimas, no son residuos): $($Verificacion.altas_posteriores)"
    }
    foreach ($i in @($Verificacion.indices)) {
        if ($null -eq $i) { continue }
        Write-Host "Índice $($i.indice) | $($i.estado) | listado: $($i.listado) | control: $($i.control) | capturados: $($i.objetivo) | $($i.segundos) s"
    }
    foreach ($m in @($Verificacion.motivos)) { if ($m) { Write-Host "Pendiente: $m" } }
}

function Invoke-EliminacionRf33 {
    [CmdletBinding()]
    param(
        [string]$ClienteId, [string]$Confirmar, [string]$Perfil = 'local', [string]$Base = 'wellmart',
        [string]$HostAtlas, [string]$Identidad, [string]$Contenedor, [string]$ConfirmarDestino,
        [switch]$SoloVerificar, [switch]$LiberarBloqueo, [string]$Comprobante, [int]$EsperaBusqueda = 60
    )
    $confirma = $PSBoundParameters.ContainsKey('Confirmar')
    $confirmaDestino = $PSBoundParameters.ContainsKey('ConfirmarDestino')

    # --- Entrada: nada se ejecuta en un destino hasta pasar todas las comprobaciones.
    if ($ClienteId -notmatch '^[1-9][0-9]*$') { Write-Host 'Cliente inválido: se requiere un entero positivo.'; return 1 }
    if ([System.Numerics.BigInteger]::Parse($ClienteId) -gt [System.Numerics.BigInteger]::Parse('9223372036854775807')) {
        Write-Host 'Cliente inválido: excede el máximo de un entero de 64 bits.'; return 1
    }
    if ($confirma -and $Confirmar -cne $ClienteId) { Write-Host 'Confirmación inválida: debe repetir el mismo número de cliente.'; return 1 }
    if ($Perfil -cne 'local' -and $Perfil -cne 'atlas') { Write-Host 'Perfil inválido: se admite local o atlas.'; return 1 }
    if ($Base -cnotmatch $script:BaseRf33) { Write-Host 'Base inválida: se espera wellmart o wellmart_<sufijo>.'; return 1 }
    if ($EsperaBusqueda -lt 0 -or $EsperaBusqueda -gt 600) { Write-Host 'Espera inválida: de 0 a 600 segundos.'; return 1 }
    $acciones = @($confirma, [bool]$SoloVerificar, [bool]$LiberarBloqueo) | Where-Object { $_ }
    if (@($acciones).Count -gt 1) { Write-Host 'Petición ambigua: -Confirmar, -SoloVerificar y -LiberarBloqueo se excluyen.'; return 1 }
    if ($Perfil -eq 'atlas') {
        if ($Contenedor) { Write-Host 'Destino ambiguo: el perfil atlas no admite -Contenedor.'; return 1 }
        if (-not $HostAtlas -or $HostAtlas.Length -gt 253 -or $HostAtlas -cnotmatch $script:HostAtlasRf33) {
            Write-Host 'Atlas requiere -HostAtlas con el DNS SRV del cluster (*.mongodb.net), en minúsculas.'; return 1
        }
        if (-not $Identidad) { $Identidad = 'wellmart_app' }
    } else {
        if ($HostAtlas) { Write-Host 'Destino ambiguo: el perfil local no admite -HostAtlas.'; return 1 }
        if ($Contenedor -and $Contenedor -cnotmatch '^[A-Za-z0-9][A-Za-z0-9_.-]{0,127}$') { Write-Host 'Contenedor inválido.'; return 1 }
    }
    if ($Identidad -and $Identidad -cnotmatch '^[A-Za-z0-9_.-]{1,64}$') { Write-Host 'Identidad inválida.'; return 1 }
    if (($confirma -or $LiberarBloqueo) -and -not $Identidad) {
        Write-Host 'Eliminar o liberar exige -Identidad con una cuenta restringida (por ejemplo wellmart_app). La cuenta administradora del laboratorio ya no se admite para borrar.'
        return 1
    }
    $etiqueta = Get-EtiquetaDestinoRf33 $Perfil $Base $HostAtlas $Contenedor
    $predeterminado = ($Perfil -eq 'local' -and -not $Contenedor -and $Base -ceq 'wellmart')
    if ($confirmaDestino -and -not ($confirma -or $LiberarBloqueo)) { Write-Host 'Petición ambigua: -ConfirmarDestino solo acompaña a -Confirmar o -LiberarBloqueo.'; return 1 }
    if ($confirmaDestino -and $ConfirmarDestino -cne $etiqueta) { Write-Host "Confirmación de destino contradictoria: el destino es $etiqueta. No se hace nada."; return 1 }
    if (($confirma -or $LiberarBloqueo) -and -not $predeterminado -and -not $confirmaDestino) {
        Write-Host "Confirmación incompleta: repite el destino exacto con -ConfirmarDestino $etiqueta"; return 1
    }
    if ($Comprobante -and -not ($confirma -or $SoloVerificar -or $LiberarBloqueo)) { Write-Host 'Petición ambigua: -Comprobante solo acompaña a -Confirmar, -SoloVerificar o -LiberarBloqueo.'; return 1 }
    if (($SoloVerificar -or $LiberarBloqueo) -and -not $Comprobante) { Write-Host 'Se requiere -Comprobante con el archivo que dejó la eliminación.'; return 1 }

    $ruta = $null
    if ($Comprobante) { $ruta = Resolve-RutaRf33 $Comprobante }
    elseif ($confirma) {
        $ruta = Join-Path (Join-Path $env:LOCALAPPDATA 'WellmartROC\rf33') ('rf33-' + [DateTime]::UtcNow.ToString('yyyyMMddTHHmmssZ') + '-' + [guid]::NewGuid().ToString('N').Substring(0, 8) + '.json')
    }

    $destino = [pscustomobject]@{ Perfil = $Perfil; Contenedor = $Contenedor }
    $secreto = $null
    $flujo = $null
    $recibo = $null
    $fase = 'inicio'
    $operacion = $null
    $ubicacionAnterior = Get-Location
    try {
        # Comprobante existente (verificar o liberar): validación íntegra antes de tocar el destino.
        if ($SoloVerificar -or $LiberarBloqueo) {
            if (-not (Test-Path -LiteralPath $ruta -PathType Leaf)) { Write-Host 'El comprobante no existe.'; return 1 }
            $flujo = Open-ComprobanteRf33 $ruta
            $recibo = Read-ComprobanteRf33 $flujo
            $motivo = Test-ComprobanteRf33 $recibo $ClienteId $Perfil $Base $etiqueta
            if ($motivo) { Write-Host "Comprobante rechazado: $motivo."; return 1 }
            $operacion = [string]$recibo.operacion
        }

        if ($Perfil -eq 'local') {
            if ($Contenedor) {
                $r = Invoke-DockerRf33 @('inspect', '-f', '{{.State.Running}}|{{.Config.Image}}', $Contenedor)
                if ($r.Codigo -ne 0 -or $r.Salida -notmatch '^true\|mongodb/mongodb-community-server:') {
                    Write-Host 'El contenedor indicado no existe, no está en ejecución o no es MongoDB Community Server.'; return 1
                }
            } else {
                Set-Location -LiteralPath $script:RaizRf33
            }
            if ($Identidad) {
                $secreto = Read-SecretoRf33 "Contraseña de $Identidad"
                if ($null -eq $secreto -or $secreto.Length -eq 0) { Write-Host 'La contraseña no puede estar vacía.'; return 1 }
            }
        } else {
            $secreto = Read-SecretoRf33 'URI mongodb+srv de Atlas'
            if ($null -eq $secreto -or $secreto.Length -eq 0) { Write-Host 'La URI de Atlas no puede estar vacía.'; return 1 }
        }
        $contenedorId = Get-ContenedorIdRf33 $destino
        if (($SoloVerificar -or $LiberarBloqueo) -and $Perfil -eq 'local' -and [string]$recibo.contenedor_id -cne [string]$contenedorId) {
            Write-Host 'Comprobante rechazado: el contenedor de destino no es el mismo que se eliminó.'; return 1
        }

        $comunes = @{ WELLMART_CLIENTE_ID = $ClienteId; WELLMART_RF33_PERFIL = $Perfil; WELLMART_RF33_BASE = $Base; WELLMART_RF33_ESPERA = [string]$EsperaBusqueda }
        if ($Perfil -eq 'atlas') { $comunes['WELLMART_RF33_HOST'] = $HostAtlas }
        if ($Identidad) { $comunes['WELLMART_RF33_IDENTIDAD'] = $Identidad }
        $fasePlena = {
            param([string]$Modo, $Referencias, [hashtable]$Extra)
            $vars = @{} + $comunes
            $vars['WELLMART_RF33_MODO'] = $Modo
            if ($operacion) { $vars['WELLMART_RF33_OPERACION'] = $operacion }
            if ($Extra) { foreach ($k in $Extra.Keys) { $vars[$k] = $Extra[$k] } }
            $s = if ($Modo -eq 'conteo' -and $Perfil -eq 'local' -and -not $Identidad) { $null } else { $secreto }
            $r = Invoke-MongoshRf33 $destino $vars $Referencias $s
            $invalida = Test-RespuestaRf33 $r $Modo $ClienteId $Perfil $Base
            return [pscustomobject]@{ Resultado = $r.Resultado; Invalida = $invalida }
        }

        # --- Liberar.
        if ($LiberarBloqueo) {
            $l = & $fasePlena 'liberacion' $null $null
            if ($l.Invalida) { Write-Host "Respuesta no válida al liberar ($($l.Invalida)); el cerrojo puede seguir puesto."; return 3 }
            if ($l.Resultado.estado -notin @('liberado', 'sin_bloqueo')) { Write-Host "No se liberó: $($l.Resultado.motivo)"; return (ConvertTo-CodigoRf33 $l.Resultado.estado) }
            $recibo.bloqueo = 'liberado'
            Write-ComprobanteRf33 $flujo $recibo
            Write-Host "Cliente $ClienteId | cerrojo: $($l.Resultado.estado) | destino: $etiqueta"
            return 0
        }

        # --- Solo verificar.
        if ($SoloVerificar) {
            $v = & $fasePlena 'verificacion' ([pscustomobject]@{ sesiones = @($recibo.sesiones); memorias = @($recibo.memorias) }) $null
            if ($v.Invalida) { Write-Host "La verificación no devolvió una respuesta válida ($($v.Invalida)). Sigue pendiente."; return 3 }
            $res = $v.Resultado
            if ($res.estado -in @('rechazado', 'error')) { Write-Host "No se pudo verificar: $($res.motivo)"; return 3 }
            if ([string]$res.huella_destino -cne [string]$recibo.huella_destino) { Write-Host 'Comprobante rechazado: el destino real no es el que se eliminó. No se certifica nada.'; return 1 }
            Write-Host "Cliente $ClienteId | modo: verificacion | estado: $($res.estado) | destino: $etiqueta"
            Write-VerificacionRf33 $res.verificacion
            $recibo.estado = $res.estado
            $recibo.verificaciones = @(@($recibo.verificaciones) | Where-Object { $null -ne $_ }) + @([ordered]@{ momento = [DateTime]::UtcNow.ToString('o'); estado = $res.estado; verificacion = $res.verificacion })
            Write-ComprobanteRf33 $flujo $recibo
            if ($res.estado -eq 'verificado' -and $recibo.bloqueo -ne 'liberado') { Write-Host "El cerrojo sigue puesto: libéralo con -LiberarBloqueo -Comprobante `"$ruta`" -Identidad <usuario>." }
            return (ConvertTo-CodigoRf33 $res.estado)
        }

        # --- Conteo.
        if (-not $confirma) {
            $c = & $fasePlena 'conteo' $null $null
            if ($c.Invalida) { Write-Host "No se pudo completar la operación para el cliente $ClienteId ($($c.Invalida))."; return 2 }
            $res = $c.Resultado
            if ($res.estado -ne 'conteo') { Write-Host "No se pudo completar la operación para el cliente $ClienteId. $($res.motivo)"; return (ConvertTo-CodigoRf33 $res.estado) }
            Write-Host "Cliente $($res.cliente) | modo: conteo | memorias: $($res.memorias) | conversaciones: $($res.conversaciones) | eventos: $($res.eventos)"
            $cerrojo = if ($res.bloqueo) { "puesto por la operación $($res.bloqueo.operacion)" } else { 'libre' }
            Write-Host "Destino: $etiqueta | identidad: $($res.identidad) | cerrojo: $cerrojo | caducados pendientes de TTL: $($res.caducados.memorias)/$($res.caducados.conversaciones)/$($res.caducados.eventos)"
            return 0
        }

        # --- Eliminación.
        $operacion = [guid]::NewGuid().ToString()
        $fase = 'bloqueo'
        $b = & $fasePlena 'bloqueo' $null $null
        if ($b.Invalida -or $b.Resultado.estado -ne 'bloqueado') {
            if ($b.Invalida) { [void](& $fasePlena 'liberacion' $null $null); Write-Host "Respuesta no válida al tomar el cerrojo ($($b.Invalida)). No se borró nada."; return 2 }
            Write-Host "No se borró nada. $($b.Resultado.motivo)"; return (ConvertTo-CodigoRf33 $b.Resultado.estado)
        }
        $fase = 'captura'
        $c = & $fasePlena 'captura' $null $null
        $sesiones = @(); $memorias = @()
        if (-not $c.Invalida -and $c.Resultado.estado -eq 'captura') {
            $sesiones = @($c.Resultado.sesiones | Where-Object { $null -ne $_ })
            $memorias = @($c.Resultado.memorias_ids | Where-Object { $null -ne $_ })
            if (-not (Test-ListaIdsRf33 $sesiones) -or -not (Test-ListaIdsRf33 $memorias) -or $sesiones.Count -ne [int]$c.Resultado.conversaciones -or $memorias.Count -ne [int]$c.Resultado.memorias -or [string]$c.Resultado.huella_destino -cnotmatch '^[0-9a-f]{32}$') {
                $c.Invalida = 'captura incoherente'
            }
        }
        if ($c.Invalida -or $c.Resultado.estado -ne 'captura') {
            [void](& $fasePlena 'liberacion' $null $null)
            $motivo = if ($c.Invalida) { $c.Invalida } else { $c.Resultado.motivo }
            Write-Host "No se borró nada: la captura no es válida ($motivo). Cerrojo liberado."
            return $(if ($c.Invalida) { 2 } else { ConvertTo-CodigoRf33 $c.Resultado.estado })
        }
        $recibo = [ordered]@{
            requisito = 'RF-33'; version = 2; operacion = $operacion; cliente = $ClienteId; perfil = $Perfil; base = $Base; destino = $etiqueta
            contenedor_id = $contenedorId; huella_destino = [string]$c.Resultado.huella_destino; identidad = $Identidad
            creado = [DateTime]::UtcNow.ToString('o'); estado = 'preparado'; bloqueo = 'tomado'; sesiones = $sesiones; memorias = $memorias
            previo = [ordered]@{ memorias = [int]$c.Resultado.memorias; conversaciones = [int]$c.Resultado.conversaciones; eventos = [int]$c.Resultado.eventos }
            resultado = $null; verificaciones = @(); integridad = $null
        }
        $recibo.integridad = Get-IntegridadRf33 ([pscustomobject]$recibo)
        try {
            $flujo = New-ComprobanteRf33 $ruta
            Write-ComprobanteRf33 $flujo $recibo
            $recibo.estado = 'eliminando'
            Write-ComprobanteRf33 $flujo $recibo
        } catch {
            [void](& $fasePlena 'liberacion' $null $null)
            Write-Host "No se borró nada: no se pudo crear el comprobante en exclusiva ($($_.Exception.Message -replace '\s+', ' ')). Cerrojo liberado."
            return 1
        }

        $fase = 'eliminacion'
        $e = & $fasePlena 'eliminacion' ([pscustomobject]@{ sesiones = $sesiones; memorias = $memorias }) @{ WELLMART_CONFIRMAR = '1' }
        if ($e.Invalida) {
            $estado = 'desconocido'
            $motivoE = "respuesta no válida de la eliminación ($($e.Invalida))"
        } else {
            $estado = [string]$e.Resultado.estado
            $motivoE = $e.Resultado.motivo
        }
        $fase = 'resultado'
        $codigo = ConvertTo-CodigoRf33 $estado
        $sinBorrado = ($codigo -in 1, 2)
        try {
            $recibo.estado = $estado
            $recibo.resultado = [ordered]@{ estado = $estado; motivo = $motivoE; confirmado = $(if ($e.Invalida) { $null } else { $e.Resultado.confirmado }); reversion_integra = $(if ($e.Invalida) { $null } else { $e.Resultado.reversion_integra }); duracion_ms = $(if ($e.Invalida) { $null } else { $e.Resultado.duracion_ms }) }
            if (-not $e.Invalida -and $e.Resultado.verificacion) { $recibo.verificaciones = @([ordered]@{ momento = [DateTime]::UtcNow.ToString('o'); estado = $estado; verificacion = $e.Resultado.verificacion }) }
            Write-ComprobanteRf33 $flujo $recibo
        } catch {
            # El comprobante sigue en "eliminando" con las referencias: se recupera con -SoloVerificar.
            Write-Host "Resultado de la eliminación: $estado. No se pudo guardar en el comprobante, que queda en 'eliminando' con sus referencias."
            if ($sinBorrado) { [void](& $fasePlena 'liberacion' $null $null); Write-Host 'No se borró nada; cerrojo liberado.'; return 2 }
            Write-Host "No repitas el borrado. El cerrojo se mantiene. Verifica con -SoloVerificar -Comprobante `"$ruta`"."
            return $(if ($estado -eq 'desconocido') { 4 } else { 3 })
        }

        # Liberar solo si quedó verificado o si no se borró nada; si no, se retiene.
        $fase = 'liberacion'
        if ($estado -eq 'verificado' -or $sinBorrado) {
            $l = & $fasePlena 'liberacion' $null $null
            if (-not $l.Invalida -and $l.Resultado.estado -in @('liberado', 'sin_bloqueo')) { $recibo.bloqueo = 'liberado' }
            else { $recibo.bloqueo = 'retenido'; Write-Host 'No se pudo confirmar la liberación del cerrojo: libéralo con -LiberarBloqueo.' ; if ($codigo -eq 0) { $codigo = 3 } }
        } else {
            $recibo.bloqueo = 'retenido'
        }
        try { Write-ComprobanteRf33 $flujo $recibo } catch { Write-Host 'No se pudo anotar el estado del cerrojo en el comprobante.' }

        switch ($codigo) {
            0 {
                Write-Host "Cliente $ClienteId | modo: eliminacion | estado: verificado | memorias: $($e.Resultado.memorias) | conversaciones: $($e.Resultado.conversaciones) | eventos: $($e.Resultado.eventos)"
                Write-VerificacionRf33 $e.Resultado.verificacion
            }
            1 { Write-Host "No se borró nada. $motivoE" }
            2 {
                $integra = if (-not $e.Invalida -and $e.Resultado.reversion_integra) { 'sí' } else { 'no comprobada' }
                Write-Host "Cliente $ClienteId | modo: eliminacion | estado: $estado | No se confirmó: $motivoE Reversión íntegra: $integra."
            }
            3 {
                Write-Host "Cliente $ClienteId | modo: eliminacion | estado: $estado | memorias: $($e.Resultado.memorias) | conversaciones: $($e.Resultado.conversaciones) | eventos: $($e.Resultado.eventos)"
                Write-Host 'La eliminación quedó confirmada, pero la verificación o la liberación siguen pendientes. No repitas el borrado; el cerrojo se mantiene.'
                if (-not $e.Invalida) { Write-VerificacionRf33 $e.Resultado.verificacion }
                Write-Host "Repite solo la verificación con -SoloVerificar -Comprobante `"$ruta`" y el mismo destino."
            }
            4 { Write-Host "No se sabe si la eliminación se confirmó ($motivoE). No repitas el borrado; el cerrojo se mantiene. Verifica con -SoloVerificar -Comprobante `"$ruta`"." }
        }
        Write-Host "Comprobante: $ruta"
        return $codigo
    } catch {
        $mensaje = $_.Exception.Message -replace '\s+', ' '
        Write-Host "No se pudo completar la operación para el cliente $ClienteId. $mensaje"
        if ($fase -in @('eliminacion', 'resultado')) {
            Write-Host "No repitas el borrado; el cerrojo se mantiene. Verifica con -SoloVerificar -Comprobante `"$ruta`"."
            return 4
        }
        if ($fase -eq 'liberacion') { Write-Host 'El cerrojo puede seguir puesto: libéralo con -LiberarBloqueo.'; return 3 }
        if ($fase -in @('bloqueo', 'captura')) {
            try { [void](& $fasePlena 'liberacion' $null $null) } catch { Write-Host 'No se pudo liberar el cerrojo: libéralo con -LiberarBloqueo.' }
        }
        return 2
    } finally {
        Set-Location -LiteralPath $ubicacionAnterior
        if ($null -ne $flujo) { $flujo.Dispose() }
        if ($null -ne $secreto) { $secreto.Dispose() }
    }
}

if ($MyInvocation.InvocationName -ne '.') {
    exit (Invoke-EliminacionRf33 @PSBoundParameters)
}
