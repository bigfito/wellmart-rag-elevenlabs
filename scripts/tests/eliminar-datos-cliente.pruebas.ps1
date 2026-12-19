# Pruebas de contrato de scripts/eliminar-datos-cliente.ps1 con un doble de Docker.
# No necesita Docker, MongoDB ni red. Termina con código 0 si todo pasa.
# Las secciones «R1 · P07-x» reproducen los hallazgos de la revisión R1.
#
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts/tests/eliminar-datos-cliente.pruebas.ps1

$ErrorActionPreference = 'Stop'
$script:FallosPrueba = 0
$script:TotalPrueba = 0
. (Join-Path $PSScriptRoot '..\eliminar-datos-cliente.ps1')

$script:Temporal = Join-Path ([IO.Path]::GetTempPath()) ('rf33-pruebas-' + [guid]::NewGuid().ToString('N'))
[void](New-Item -ItemType Directory -Path $script:Temporal)
$script:UriPrueba = 'mongodb+srv://ensayo:secreto-de-prueba@cluster-ensayo.abcde.mongodb.net/'
$script:ClavePrueba = 'clave-de-prueba'
$script:IdCompose = ('c' * 64)
$script:IdContenedor = ('d' * 64)
$script:Huella = ('e' * 32)
$script:EscrituraOriginal = ${function:Write-ComprobanteRf33}

function Read-SecretoRf33([string]$Mensaje) {
    $texto = if ($Mensaje -like 'URI*') { $script:UriPrueba } else { $script:ClavePrueba }
    $s = New-Object System.Security.SecureString
    foreach ($c in $texto.ToCharArray()) { $s.AppendChar($c) }
    return $s
}

function Get-VariablesDobleRf33([string[]]$Argumentos) {
    $v = @{}
    for ($i = 0; $i -lt $Argumentos.Count - 1; $i++) {
        if ($Argumentos[$i] -eq '-e' -and $Argumentos[$i + 1] -match '^([A-Z0-9_]+)=(.*)$') { $v[$Matches[1]] = $Matches[2] }
    }
    return $v
}

function Reset-DobleRf33 {
    $script:Llamadas = New-Object System.Collections.ArrayList
    $script:Secretos = @()
    $script:Codigos = @{}
    $script:Alteraciones = @{}
    $script:Extra = @{}
    $script:AlLlamar = $null
    $script:ImagenInspect = 'mongodb/mongodb-community-server:9.0.8-ubi9'
    $script:IdInspect = $script:IdContenedor
    $script:HuellaDestino = $script:Huella
    $script:Respuestas = @{
        conteo = @{ estado = 'conteo'; memorias = 2; conversaciones = 3; eventos = 4; identidad = 'administrador del laboratorio'; bloqueo = $null; caducados = @{ memorias = 1; conversaciones = 1; eventos = 1 } }
        bloqueo = @{ estado = 'bloqueado'; reanudado = $false }
        captura = @{ estado = 'captura'; memorias = 2; conversaciones = 3; eventos = 4; sesiones = @('sa1', 'sa2', 'sa-caducada'); memorias_ids = @('ma1', 'ma-caducada') }
        eliminacion = @{ estado = 'verificado'; memorias = 2; conversaciones = 3; eventos = 4; confirmado = @{ memorias = 2; conversaciones = 3; eventos = 4; intentos = 1 }
            verificacion = @{ verificado = $true; exclusion_activa = $true; restantes = @{ memorias = 0; conversaciones = 0; eventos = 0 }; altas_posteriores = 0; indices = @(@{ indice = 'session_text_index'; estado = 'ok'; listado = 'listo'; control = 'encontrado'; objetivo = 0; segundos = 0.1 }); motivos = @() } }
        verificacion = @{ estado = 'verificado'; verificacion = @{ verificado = $true; exclusion_activa = $false; restantes = @{ memorias = 0; conversaciones = 0; eventos = 0 }; altas_posteriores = 0; indices = @(); motivos = @() } }
        liberacion = @{ estado = 'liberado' }
    }
}

function Invoke-DockerRf33([string[]]$Argumentos) {
    [void]$script:Llamadas.Add(@($Argumentos))
    if ($script:AlLlamar) { & $script:AlLlamar $Argumentos }
    if ($Argumentos[0] -eq 'inspect' -and $Argumentos[2] -like '*Running*') { return [pscustomobject]@{ Codigo = 0; Salida = "true|$($script:ImagenInspect)" } }
    if ($Argumentos[0] -eq 'inspect') { return [pscustomobject]@{ Codigo = 0; Salida = $script:IdInspect } }
    if ($Argumentos[0] -eq 'compose' -and $Argumentos[1] -eq 'ps') { return [pscustomobject]@{ Codigo = 0; Salida = $script:IdCompose } }
    $ejecuta = ($Argumentos -contains 'sh') -or ($Argumentos -contains '--nodb')
    if (-not $ejecuta) { return [pscustomobject]@{ Codigo = 0; Salida = '' } }
    $v = Get-VariablesDobleRf33 $Argumentos
    $script:Secretos += , @{ Uri = [Environment]::GetEnvironmentVariable('WELLMART_RF33_URI', 'Process'); Clave = [Environment]::GetEnvironmentVariable('WELLMART_RF33_CLAVE', 'Process'); Modo = $v['WELLMART_RF33_MODO'] }
    $modo = $v['WELLMART_RF33_MODO']
    $r = $script:Respuestas[$modo]
    if ($null -eq $r) { return [pscustomobject]@{ Codigo = 1; Salida = 'MongoServerError: sin respuesta simulada' } }
    if ($r -is [string]) { return [pscustomobject]@{ Codigo = 0; Salida = $r } }
    $obj = @{ requisito = 'RF-33'; cliente = $v['WELLMART_CLIENTE_ID']; modo = $modo; perfil = $v['WELLMART_RF33_PERFIL']; base = $v['WELLMART_RF33_BASE']; huella_destino = $script:HuellaDestino } + $r
    if ($script:Alteraciones[$modo]) { foreach ($k in $script:Alteraciones[$modo].Keys) { $obj[$k] = $script:Alteraciones[$modo][$k] } }
    $codigo = if ($script:Codigos.ContainsKey($modo)) { $script:Codigos[$modo] } else { 0 }
    $texto = 'ruido de mongosh' + [Environment]::NewLine + 'RESULTADO_RF33=' + ($obj | ConvertTo-Json -Depth 8 -Compress)
    if ($script:Extra[$modo]) { $texto += [Environment]::NewLine + $script:Extra[$modo] }
    return [pscustomobject]@{ Codigo = $codigo; Salida = $texto }
}

function Invoke-CasoRf33([hashtable]$Parametros) {
    $salida = & {
        $codigo = Invoke-EliminacionRf33 @Parametros
        "CODIGO=$codigo"
    } 6>&1 | ForEach-Object { $_.ToString() }
    $texto = ($salida -join "`n")
    return [pscustomobject]@{ Codigo = [int]([regex]::Match($texto, 'CODIGO=(\d+)').Groups[1].Value); Texto = $texto }
}

function Assert-Rf33([string]$Nombre, [bool]$Condicion, [string]$Detalle = '') {
    $script:TotalPrueba++
    if ($Condicion) { Write-Host "  ok     $Nombre" } else { $script:FallosPrueba++; Write-Host "  FALLA  $Nombre -> $Detalle" }
}

function Get-ModosRf33 { (@($script:Llamadas | Where-Object { ($_ -contains 'sh') -or ($_ -contains '--nodb') } | ForEach-Object { (Get-VariablesDobleRf33 $_)['WELLMART_RF33_MODO'] })) -join ',' }
function Get-TodoRf33 { ($script:Llamadas | ForEach-Object { $_ -join ' ' }) -join "`n" }
function New-RutaRf33 { Join-Path $script:Temporal ('c-' + [guid]::NewGuid().ToString('N') + '.json') }
function Read-ReciboRf33([string]$Ruta) { Get-Content -LiteralPath $Ruta -Raw -Encoding UTF8 | ConvertFrom-Json }

$local = @{ ClienteId = '7'; Confirmar = '7'; Identidad = 'wellmart_app' }

function New-ReciboValidoRf33 {
    Reset-DobleRf33
    $ruta = New-RutaRf33
    $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = $ruta })
    if ($r.Codigo -ne 0) { throw "El flujo base falló: $($r.Texto)" }
    return $ruta
}

function Set-CampoReciboRf33([string]$Ruta, [scriptblock]$Cambio, [switch]$Resellar) {
    $recibo = Read-ReciboRf33 $Ruta
    & $Cambio $recibo
    if ($Resellar) { $recibo.integridad = Get-IntegridadRf33 $recibo }
    [IO.File]::WriteAllText($Ruta, ($recibo | ConvertTo-Json -Depth 8), (New-Object System.Text.UTF8Encoding($false)))
}

try {
    Write-Host 'P07.1 · entradas inválidas sin tocar Docker'
    $existente = New-RutaRf33
    Set-Content -LiteralPath $existente -Value '{}' -Encoding UTF8
    $invalidos = @(
        @{ ClienteId = '0' }, @{ ClienteId = '7 ' }, @{ ClienteId = 'abc' }, @{ ClienteId = '9223372036854775808' },
        @{ ClienteId = '7'; Confirmar = '8'; Identidad = 'wellmart_app' }, @{ ClienteId = '7'; Confirmar = ''; Identidad = 'wellmart_app' },
        @{ ClienteId = '7'; Perfil = 'produccion' }, @{ ClienteId = '7'; Perfil = 'LOCAL' },
        @{ ClienteId = '7'; Base = 'admin' }, @{ ClienteId = '7'; Base = 'Wellmart' }, @{ ClienteId = '7'; EsperaBusqueda = 601 },
        @{ ClienteId = '7'; Perfil = 'atlas' }, @{ ClienteId = '7'; Perfil = 'atlas'; HostAtlas = 'Cluster.abcde.mongodb.net' },
        @{ ClienteId = '7'; HostAtlas = 'cluster-ensayo.abcde.mongodb.net' },
        @{ ClienteId = '7'; Perfil = 'atlas'; HostAtlas = 'cluster-ensayo.abcde.mongodb.net'; Contenedor = 'x' },
        @{ ClienteId = '7'; Contenedor = 'x;rm' }, @{ ClienteId = '7'; Identidad = 'u$er' },
        @{ ClienteId = '7'; Confirmar = '7'; Identidad = 'wellmart_app'; SoloVerificar = $true },
        @{ ClienteId = '7'; SoloVerificar = $true; LiberarBloqueo = $true; Comprobante = $existente },
        @{ ClienteId = '7'; SoloVerificar = $true }, @{ ClienteId = '7'; LiberarBloqueo = $true; Identidad = 'wellmart_app' },
        @{ ClienteId = '7'; LiberarBloqueo = $true; Comprobante = $existente },
        @{ ClienteId = '7'; Confirmar = '7'; Identidad = 'wellmart_app'; Base = 'wellmart_prueba' },
        @{ ClienteId = '7'; Confirmar = '7'; Identidad = 'wellmart_app'; Contenedor = 'lab' },
        @{ ClienteId = '7'; Confirmar = '7'; Identidad = 'wellmart_app'; Contenedor = 'lab'; ConfirmarDestino = 'local-contenedor:lab/wellmart_prueba' },
        @{ ClienteId = '7'; ConfirmarDestino = 'local-compose/wellmart' },
        @{ ClienteId = '7'; Comprobante = $existente }
    )
    foreach ($p in $invalidos) {
        Reset-DobleRf33
        $r = Invoke-CasoRf33 $p
        $desc = ($p.GetEnumerator() | Sort-Object Name | ForEach-Object { "$($_.Name)=$($_.Value)" }) -join ' '
        Assert-Rf33 "rechaza $desc" ($r.Codigo -eq 1 -and $script:Llamadas.Count -eq 0) "código $($r.Codigo), llamadas $($script:Llamadas.Count): $($r.Texto)"
    }

    Write-Host 'R1 · P07-B · una confirmación de destino contradictoria se rechaza aunque el destino sea el predeterminado'
    foreach ($otro in @('local-compose/wellmart_prueba', 'local-contenedor:compose/wellmart', 'atlas:cluster-ensayo.abcde.mongodb.net/wellmart', 'local:compose/wellmart')) {
        Reset-DobleRf33
        $r = Invoke-CasoRf33 (@{} + $local + @{ ConfirmarDestino = $otro })
        Assert-Rf33 "destino ${otro}: código 1 sin capturar ni borrar" ($r.Codigo -eq 1 -and $script:Llamadas.Count -eq 0 -and $r.Texto -match 'contradictoria') "$($r.Codigo) $($script:Llamadas.Count)"
    }
    Reset-DobleRf33
    $r = Invoke-CasoRf33 (@{} + $local + @{ ConfirmarDestino = 'local-compose/wellmart'; Comprobante = (New-RutaRf33) })
    Assert-Rf33 'el destino predeterminado repetido exactamente se acepta' ($r.Codigo -eq 0) $r.Texto

    Write-Host 'R1 · P07-C · borrar exige identidad restringida también en local'
    Reset-DobleRf33
    $r = Invoke-CasoRf33 @{ ClienteId = '7'; Confirmar = '7' }
    Assert-Rf33 'la invocación anterior -Confirmar sin identidad se rechaza sin tocar Docker' ($r.Codigo -eq 1 -and $script:Llamadas.Count -eq 0 -and $r.Texto -match 'Identidad') $r.Texto
    Reset-DobleRf33
    $script:Respuestas['bloqueo'] = @{ estado = 'rechazado'; motivo = 'Permisos indebidos para RF-33: privilegios de cluster.' }
    $ruta = New-RutaRf33
    $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = $ruta })
    Assert-Rf33 'una identidad con privilegios de más se rechaza antes de capturar' ($r.Codigo -eq 1 -and (Get-ModosRf33) -eq 'bloqueo' -and -not (Test-Path -LiteralPath $ruta)) "$($r.Codigo) $(Get-ModosRf33)"

    Write-Host 'Compatibilidad · conteo local por omisión'
    Reset-DobleRf33
    $r = Invoke-CasoRf33 @{ ClienteId = '7' }
    Assert-Rf33 'cuenta con código 0 y la línea anterior' ($r.Codigo -eq 0 -and $r.Texto -match 'Cliente 7 \| modo: conteo \| memorias: 2 \| conversaciones: 3 \| eventos: 4') $r.Texto
    Assert-Rf33 'solo conteo, como administrador del laboratorio y sin secreto' ((Get-ModosRf33) -eq 'conteo' -and (Get-TodoRf33) -match 'MONGO_ROOT_USERNAME' -and $null -eq $script:Secretos[0].Clave) (Get-TodoRf33)

    Write-Host 'P07.2 · flujo de eliminación local con identidad restringida'
    Reset-DobleRf33
    $ruta = New-RutaRf33
    $script:ReciboAlEliminar = $null
    $script:RutaVigilada = $ruta
    $script:AlLlamar = { param($a) if ((Get-VariablesDobleRf33 $a)['WELLMART_RF33_MODO'] -eq 'eliminacion') { $script:ReciboAlEliminar = Get-Content -LiteralPath $script:RutaVigilada -Raw | ConvertFrom-Json } }
    $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = $ruta })
    $recibo = Read-ReciboRf33 $ruta
    Assert-Rf33 'elimina con código 0' ($r.Codigo -eq 0) $r.Texto
    Assert-Rf33 'orden: bloqueo, captura, eliminación, liberación' ((Get-ModosRf33) -eq 'bloqueo,captura,eliminacion,liberacion') (Get-ModosRf33)
    Assert-Rf33 'el comprobante estaba en eliminando, con referencias e integridad, antes de borrar' ($script:ReciboAlEliminar.estado -eq 'eliminando' -and @($script:ReciboAlEliminar.sesiones).Count -eq 3 -and @($script:ReciboAlEliminar.memorias).Count -eq 2 -and $script:ReciboAlEliminar.integridad -match '^[0-9a-f]{64}$') ''
    Assert-Rf33 'termina verificado, cerrojo liberado y contenedor real anotado' ($recibo.estado -eq 'verificado' -and $recibo.bloqueo -eq 'liberado' -and $recibo.contenedor_id -eq $script:IdCompose -and $recibo.destino -eq 'local-compose/wellmart' -and $null -eq (Test-ComprobanteRf33 $recibo '7' 'local' 'wellmart' 'local-compose/wellmart')) ($recibo | ConvertTo-Json -Depth 3)
    Assert-Rf33 'todas las fases usan la misma operación' (@($script:Llamadas | Where-Object { ($_ -contains 'sh') } | ForEach-Object { (Get-VariablesDobleRf33 $_)['WELLMART_RF33_OPERACION'] } | Select-Object -Unique).Count -eq 1) ''
    Assert-Rf33 'la contraseña viaja solo en el entorno del proceso y se retira' (@($script:Secretos | Where-Object { $_.Clave -eq $script:ClavePrueba }).Count -eq 4 -and -not (Get-TodoRf33).Contains($script:ClavePrueba) -and (Get-TodoRf33) -match '-e WELLMART_RF33_CLAVE ' -and $null -eq [Environment]::GetEnvironmentVariable('WELLMART_RF33_CLAVE', 'Process')) ''
    Assert-Rf33 'ni salida ni comprobante llevan la contraseña; la salida no lista session_id' (-not $r.Texto.Contains($script:ClavePrueba) -and -not (Get-Content -LiteralPath $ruta -Raw).Contains($script:ClavePrueba) -and -not ($r.Texto -match 'sa1|sa-caducada')) ''

    Write-Host 'P07.2 y P07.3 · estados de salida distintos y cerrojo'
    $casos = @(
        @{ estado = 'no_confirmado'; codigo = 2; libera = $true }, @{ estado = 'concurrencia'; codigo = 2; libera = $true },
        @{ estado = 'propiedad_ajena'; codigo = 2; libera = $true }, @{ estado = 'propiedad_incierta'; codigo = 2; libera = $true },
        @{ estado = 'verificacion_pendiente'; codigo = 3; libera = $false }, @{ estado = 'desconocido'; codigo = 4; libera = $false }
    )
    foreach ($caso in $casos) {
        Reset-DobleRf33
        $script:Respuestas['eliminacion'] = @{ estado = $caso.estado; motivo = 'motivo simulado.'; reversion_integra = $true; memorias = 2; conversaciones = 3; eventos = 4; verificacion = @{ verificado = $false; motivos = @('memory_vector_index: indisponible'); indices = @() } }
        $ruta = New-RutaRf33
        $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = $ruta })
        $recibo = Read-ReciboRf33 $ruta
        $liberado = (Get-ModosRf33) -like '*liberacion'
        $esperado = if ($caso.libera) { 'liberado' } else { 'retenido' }
        Assert-Rf33 "$($caso.estado): salida $($caso.codigo), cerrojo $esperado" ($r.Codigo -eq $caso.codigo -and $recibo.estado -eq $caso.estado -and $liberado -eq $caso.libera -and $recibo.bloqueo -eq $esperado) "código $($r.Codigo) $(Get-ModosRf33) $($recibo.bloqueo)"
    }
    Reset-DobleRf33
    $script:Respuestas['bloqueo'] = @{ estado = 'bloqueado_por_otra'; motivo = 'Otra operación de eliminación tiene el cerrojo de este cliente.' }
    $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = (New-RutaRf33) })
    Assert-Rf33 'otra operación con el cerrojo: no se captura ni se borra' ($r.Codigo -eq 2 -and (Get-ModosRf33) -eq 'bloqueo') "$($r.Codigo) $(Get-ModosRf33)"

    Write-Host 'R2 · P07-D · una colisión en la clave de coordinación detiene sin capturar ni borrar'
    Reset-DobleRf33
    $script:Respuestas['bloqueo'] = @{ estado = 'colision_coordinacion'; motivo = 'Un documento ajeno ocupa la clave de coordinación del cliente: no se toma el cerrojo ni se toca.' }
    $ruta = New-RutaRf33
    $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = $ruta })
    Assert-Rf33 'colisión de coordinación: salida 2, sin captura, sin comprobante y con su motivo' ($r.Codigo -eq 2 -and (Get-ModosRf33) -eq 'bloqueo' -and -not (Test-Path -LiteralPath $ruta) -and $r.Texto -match 'clave de coordinación') "$($r.Codigo) $(Get-ModosRf33)"
    Reset-DobleRf33
    $script:Respuestas['eliminacion'] = @{ estado = 'propiedad_incierta'; motivo = 'Hay eventos cuya pertenencia a la conversación actual no se puede demostrar.'; reversion_integra = $true }
    $ruta = New-RutaRf33
    $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = $ruta })
    Assert-Rf33 'R2 · P07-A · pertenencia sin demostrar: salida 2, nada certificado y cerrojo liberado' ($r.Codigo -eq 2 -and (Read-ReciboRf33 $ruta).estado -eq 'propiedad_incierta' -and (Get-ModosRf33) -eq 'bloqueo,captura,eliminacion,liberacion') "$($r.Codigo) $(Get-ModosRf33)"

    Write-Host 'R1 · P07-E · fallo al guardar el resultado tras un borrado confirmado'
    foreach ($estadoE in @('verificado', 'verificacion_pendiente', 'desconocido')) {
        Reset-DobleRf33
        if ($estadoE -eq 'desconocido') { $script:Respuestas['eliminacion'] = 'mongosh terminó sin resultado' }
        if ($estadoE -eq 'verificacion_pendiente') { $script:Respuestas['eliminacion']['estado'] = 'verificacion_pendiente' }
        $ruta = New-RutaRf33
        $script:EscriturasComprobante = 0
        Set-Item function:Write-ComprobanteRf33 -Value {
            param([IO.FileStream]$Flujo, $Recibo)
            $script:EscriturasComprobante++
            if ($script:EscriturasComprobante -eq 3) { throw 'disco lleno simulado' }
            & $script:EscrituraOriginal $Flujo $Recibo
        }
        try { $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = $ruta }) } finally { Set-Item function:Write-ComprobanteRf33 -Value $script:EscrituraOriginal }
        $recibo = Read-ReciboRf33 $ruta
        $esperado = if ($estadoE -eq 'desconocido') { 4 } else { 3 }
        Assert-Rf33 "${estadoE} sin poder guardar el resultado: salida $esperado, nunca 2" ($r.Codigo -eq $esperado -and $r.Texto -match 'No repitas el borrado') "$($r.Codigo): $($r.Texto)"
        Assert-Rf33 "${estadoE}: comprobante en eliminando con sus referencias y cerrojo sin liberar" ($recibo.estado -eq 'eliminando' -and @($recibo.sesiones).Count -eq 3 -and (Get-ModosRf33) -notlike '*liberacion*') "$($recibo.estado) $(Get-ModosRf33)"
        Reset-DobleRf33
        $v = Invoke-CasoRf33 @{ ClienteId = '7'; SoloVerificar = $true; Comprobante = $ruta }
        Assert-Rf33 "${estadoE}: se recupera con solo verificar, sin un segundo borrado" ($v.Codigo -eq 0 -and (Get-ModosRf33) -eq 'verificacion' -and (Read-ReciboRf33 $ruta).estado -eq 'verificado') "$($v.Codigo) $(Get-ModosRf33)"
    }
    # Un segundo -Confirmar mientras el cerrojo de la operación anterior sigue puesto no borra.
    Reset-DobleRf33
    $script:Respuestas['bloqueo'] = @{ estado = 'bloqueado_por_otra'; motivo = 'Otra operación de eliminación tiene el cerrojo de este cliente.' }
    $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = (New-RutaRf33) })
    Assert-Rf33 'el reintento ciego queda bloqueado por el cerrojo retenido' ($r.Codigo -eq 2 -and (Get-ModosRf33) -eq 'bloqueo') (Get-ModosRf33)

    Write-Host 'R1 · P07-F · validación íntegra del comprobante'
    $base = New-ReciboValidoRf33
    $manipulaciones = @(
        @{ n = 'sin integridad'; c = { param($x) $x.PSObject.Properties.Remove('integridad') } },
        @{ n = 'versión 1'; c = { param($x) $x.version = 1 }; s = $true },
        @{ n = 'cero referencias con tres conversaciones capturadas'; c = { param($x) $x.sesiones = @() }; s = $true },
        @{ n = 'referencias repetidas'; c = { param($x) $x.sesiones = @('sa1', 'sa1', 'sa2') }; s = $true },
        @{ n = 'otra operación inválida'; c = { param($x) $x.operacion = 'x' }; s = $true },
        @{ n = 'referencia alterada sin resellar'; c = { param($x) $x.sesiones = @('sa1', 'sa2', 'otra') } },
        @{ n = 'otro cliente'; c = { param($x) $x.cliente = '8' }; s = $true },
        @{ n = 'otra base'; c = { param($x) $x.base = 'wellmart_prueba' }; s = $true },
        @{ n = 'contenedor llamado compose en lugar del Compose'; c = { param($x) $x.destino = 'local-contenedor:compose/wellmart' }; s = $true },
        @{ n = 'huella de destino inválida'; c = { param($x) $x.huella_destino = 'zz' }; s = $true }
    )
    foreach ($m in $manipulaciones) {
        $copia = New-RutaRf33
        Copy-Item -LiteralPath $base -Destination $copia
        Set-CampoReciboRf33 $copia $m.c -Resellar:([bool]$m.s)
        $antes = Get-Content -LiteralPath $copia -Raw
        Reset-DobleRf33
        $r = Invoke-CasoRf33 @{ ClienteId = '7'; SoloVerificar = $true; Comprobante = $copia }
        Assert-Rf33 "comprobante con $($m.n): rechazado sin consultar ni modificar" ($r.Codigo -eq 1 -and (Get-ModosRf33) -eq '' -and (Get-Content -LiteralPath $copia -Raw) -eq $antes) "$($r.Codigo) $(Get-ModosRf33): $($r.Texto)"
    }
    Reset-DobleRf33
    $r = Invoke-CasoRf33 @{ ClienteId = '7'; SoloVerificar = $true; Comprobante = $base; Contenedor = 'compose' }
    Assert-Rf33 'el Compose no se confunde con un contenedor explícito llamado compose' ($r.Codigo -eq 1 -and (Get-ModosRf33) -eq '') $r.Texto
    Reset-DobleRf33
    $script:IdCompose = ('f' * 64)
    $r = Invoke-CasoRf33 @{ ClienteId = '7'; SoloVerificar = $true; Comprobante = $base }
    $script:IdCompose = ('c' * 64)
    Assert-Rf33 'otro contenedor real detrás del mismo destino: no se certifica' ($r.Codigo -eq 1 -and (Get-ModosRf33) -eq '' -and $r.Texto -match 'contenedor') $r.Texto
    Reset-DobleRf33
    $script:HuellaDestino = ('a' * 32)
    $antes = Get-Content -LiteralPath $base -Raw
    $r = Invoke-CasoRf33 @{ ClienteId = '7'; SoloVerificar = $true; Comprobante = $base }
    Assert-Rf33 'otra huella del destino real: no se certifica ni se anota' ($r.Codigo -eq 1 -and $r.Texto -match 'destino real' -and (Get-Content -LiteralPath $base -Raw) -eq $antes) $r.Texto
    Reset-DobleRf33
    $r = Invoke-CasoRf33 @{ ClienteId = '7'; SoloVerificar = $true; Comprobante = $base }
    $varsV = Get-VariablesDobleRf33 ($script:Llamadas | Where-Object { $_ -contains 'sh' } | Select-Object -First 1)
    Assert-Rf33 'solo verificar envía la operación y las referencias capturadas (eventos tardíos incluidos)' ($r.Codigo -eq 0 -and $varsV['WELLMART_RF33_REFERENCIAS'] -match 'referencias\.json$' -and $varsV['WELLMART_RF33_OPERACION'] -eq (Read-ReciboRf33 $base).operacion) ''
    Reset-DobleRf33
    $script:Respuestas['verificacion'] = @{ estado = 'verificacion_pendiente'; verificacion = @{ verificado = $false; motivos = @('quedan documentos capturados del cliente'); restantes = @{ memorias = 0; conversaciones = 0; eventos = 1 }; indices = @() } }
    $r = Invoke-CasoRf33 @{ ClienteId = '7'; SoloVerificar = $true; Comprobante = $base }
    Assert-Rf33 'un evento tardío de una referencia capturada deja la verificación pendiente (3)' ($r.Codigo -eq 3 -and $r.Texto -match 'eventos: 1') $r.Texto
    Reset-DobleRf33
    $r = Invoke-CasoRf33 @{ ClienteId = '8'; SoloVerificar = $true; Comprobante = $base }
    Assert-Rf33 'el comprobante no certifica a otro cliente' ($r.Codigo -eq 1 -and (Get-ModosRf33) -eq '') $r.Texto

    Write-Host 'R1 · P07-H · respuestas de proceso ajenas o contradictorias'
    $cases = @(
        @{ n = 'conteo de otro cliente'; modo = 'conteo'; alt = @{ cliente = '8' }; p = @{ ClienteId = '7' }; c = 2 },
        @{ n = 'conteo de otro perfil'; modo = 'conteo'; alt = @{ perfil = 'atlas' }; p = @{ ClienteId = '7' }; c = 2 },
        @{ n = 'conteo con JSON de éxito y salida 23'; modo = 'conteo'; cod = 23; p = @{ ClienteId = '7' }; c = 2 },
        @{ n = 'conteo con dos resultados'; modo = 'conteo'; extra = 'RESULTADO_RF33={"requisito":"RF-33"}'; p = @{ ClienteId = '7' }; c = 2 },
        @{ n = 'bloqueo con fase contradictoria'; modo = 'bloqueo'; alt = @{ modo = 'conteo' }; p = $local; c = 2; sin = 'captura' },
        @{ n = 'captura ajena'; modo = 'captura'; alt = @{ cliente = '8' }; p = $local; c = 2; sin = 'eliminacion' },
        @{ n = 'captura con estado imposible'; modo = 'captura'; alt = @{ estado = 'verificado' }; p = $local; c = 2; sin = 'eliminacion' },
        @{ n = 'captura incoherente (cero referencias con tres conversaciones)'; modo = 'captura'; alt = @{ sesiones = @() }; p = $local; c = 2; sin = 'eliminacion' },
        @{ n = 'captura con salida 23'; modo = 'captura'; cod = 23; p = $local; c = 2; sin = 'eliminacion' },
        @{ n = 'eliminación de otra base'; modo = 'eliminacion'; alt = @{ base = 'wellmart_prueba' }; p = $local; c = 4 },
        @{ n = 'eliminación con JSON de éxito y salida 23'; modo = 'eliminacion'; cod = 23; p = $local; c = 4 },
        @{ n = 'eliminación con fase contradictoria'; modo = 'eliminacion'; alt = @{ modo = 'verificacion' }; p = $local; c = 4 }
    )
    foreach ($k in $cases) {
        Reset-DobleRf33
        if ($k.alt) { $script:Alteraciones[$k.modo] = $k.alt }
        if ($k.cod) { $script:Codigos[$k.modo] = $k.cod }
        if ($k.extra) { $script:Extra[$k.modo] = $k.extra }
        $ruta = New-RutaRf33
        $p = @{} + $k.p
        if ($p.ContainsKey('Confirmar')) { $p['Comprobante'] = $ruta }
        $r = Invoke-CasoRf33 $p
        $modos = Get-ModosRf33
        $ok = ($r.Codigo -eq $k.c)
        if ($k.sin) { $ok = $ok -and ($modos -notmatch $k.sin) }
        if ($k.c -eq 4) { $ok = $ok -and ($modos -notlike '*liberacion') -and ((Read-ReciboRf33 $ruta).estado -eq 'desconocido') }
        Assert-Rf33 "$($k.n): salida $($k.c) sin éxito ni paso inseguro" $ok "$($r.Codigo) $modos"
    }

    Write-Host 'R1 · P07-I · ruta del comprobante coherente y creación exclusiva'
    $dirPs = Join-Path $script:Temporal 'ps'
    $dirProceso = Join-Path $script:Temporal 'proceso'
    [void](New-Item -ItemType Directory -Path $dirPs); [void](New-Item -ItemType Directory -Path $dirProceso)
    Set-Content -LiteralPath (Join-Path $dirProceso 'c.json') -Value 'AJENO-PROCESO' -Encoding UTF8
    $ubicacion = Get-Location; $cwd = [Environment]::CurrentDirectory
    try {
        Set-Location -LiteralPath $dirPs
        [Environment]::CurrentDirectory = $dirProceso
        Reset-DobleRf33
        $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = 'c.json' })
    } finally { Set-Location -LiteralPath $ubicacion; [Environment]::CurrentDirectory = $cwd }
    Assert-Rf33 'una ruta relativa se resuelve en la ubicación de PowerShell' ($r.Codigo -eq 0 -and (Test-Path -LiteralPath (Join-Path $dirPs 'c.json')) -and (Read-ReciboRf33 (Join-Path $dirPs 'c.json')).estado -eq 'verificado') $r.Texto
    Assert-Rf33 'el archivo homónimo del directorio del proceso queda intacto' ((Get-Content -LiteralPath (Join-Path $dirProceso 'c.json') -Raw).Trim() -eq 'AJENO-PROCESO') ''
    $carrera = New-RutaRf33
    Reset-DobleRf33
    $script:RutaCarrera = $carrera
    $script:AlLlamar = { param($a) if ((Get-VariablesDobleRf33 $a)['WELLMART_RF33_MODO'] -eq 'captura' -and -not (Test-Path -LiteralPath $script:RutaCarrera)) { Set-Content -LiteralPath $script:RutaCarrera -Value 'AJENO-CARRERA' -Encoding UTF8 } }
    $r = Invoke-CasoRf33 (@{} + $local + @{ Comprobante = $carrera })
    Assert-Rf33 'una colisión posterior a la comprobación no sobrescribe y no se borra nada' ($r.Codigo -eq 1 -and (Get-Content -LiteralPath $carrera -Raw).Trim() -eq 'AJENO-CARRERA' -and (Get-ModosRf33) -eq 'bloqueo,captura,liberacion') "$($r.Codigo) $(Get-ModosRf33)"
    Reset-DobleRf33
    $abierto = New-ReciboValidoRf33
    $bloqueo = [IO.File]::Open($abierto, [IO.FileMode]::Open, [IO.FileAccess]::Read, [IO.FileShare]::Read)
    try {
        Reset-DobleRf33
        $script:RutaAbierta = $abierto
        $script:Intento = $null
        $script:AlLlamar = { param($a) if ((Get-VariablesDobleRf33 $a)['WELLMART_RF33_MODO'] -eq 'verificacion') { try { [IO.File]::WriteAllText($script:RutaAbierta, 'SUSTITUIDO'); $script:Intento = 'escrito' } catch { $script:Intento = 'bloqueado' } } }
    } finally { $bloqueo.Dispose() }
    $r = Invoke-CasoRf33 @{ ClienteId = '7'; SoloVerificar = $true; Comprobante = $abierto }
    Assert-Rf33 'durante la corrida nadie puede sustituir el comprobante abierto' ($script:Intento -eq 'bloqueado' -and (Read-ReciboRf33 $abierto).estado -eq 'verificado') "$script:Intento"

    Write-Host 'P07.1 · contenedor explícito y Atlas'
    Reset-DobleRf33
    $r = Invoke-CasoRf33 @{ ClienteId = '7'; Contenedor = 'rf33-lab-mongod'; Base = 'wellmart_prueba' }
    Assert-Rf33 'comprueba el contenedor y usa docker exec' ($r.Codigo -eq 0 -and $script:Llamadas[0][0] -eq 'inspect' -and @($script:Llamadas | Where-Object { $_[0] -eq 'exec' -and $_ -contains 'rf33-lab-mongod' }).Count -ge 3) $r.Texto
    Reset-DobleRf33
    $script:ImagenInspect = 'postgres:18.7'
    $r = Invoke-CasoRf33 @{ ClienteId = '7'; Contenedor = 'otro' }
    Assert-Rf33 'rechaza un contenedor que no es MongoDB' ($r.Codigo -eq 1 -and $script:Llamadas.Count -eq 1) $r.Texto
    Reset-DobleRf33
    $ruta = New-RutaRf33
    $r = Invoke-CasoRf33 @{ ClienteId = '7'; Confirmar = '7'; Perfil = 'atlas'; HostAtlas = 'cluster-ensayo.abcde.mongodb.net'; Base = 'wellmart_prueba'; Identidad = 'wellmart_rf33_ensayo'; ConfirmarDestino = 'atlas:cluster-ensayo.abcde.mongodb.net/wellmart_prueba'; Comprobante = $ruta }
    $todo = Get-TodoRf33
    Assert-Rf33 'Atlas: elimina con código 0 por docker run y mongosh --nodb' ($r.Codigo -eq 0 -and $todo -match 'run --rm -i --network bridge --entrypoint mongosh' -and $todo -match '--nodb') $r.Texto
    Assert-Rf33 'Atlas: la URI viaja solo por el entorno y se retira' (@($script:Secretos | Where-Object { $_.Uri -eq $script:UriPrueba }).Count -eq 4 -and -not $todo.Contains('secreto-de-prueba') -and $null -eq [Environment]::GetEnvironmentVariable('WELLMART_RF33_URI', 'Process')) ''
    Assert-Rf33 'Atlas: ni salida ni comprobante contienen la URI' (-not $r.Texto.Contains('secreto-de-prueba') -and -not (Get-Content -LiteralPath $ruta -Raw).Contains('secreto-de-prueba')) ''
    Reset-DobleRf33
    $l = Invoke-CasoRf33 @{ ClienteId = '7'; LiberarBloqueo = $true; Comprobante = (New-ReciboValidoRf33); Identidad = 'wellmart_app' }
    Assert-Rf33 'liberar con el comprobante usa su operación y sale con 0' ($l.Codigo -eq 0) $l.Texto
} finally {
    Remove-Item -LiteralPath $script:Temporal -Recurse -Force -ErrorAction SilentlyContinue
}

Write-Host ''
if ($script:FallosPrueba -eq 0) { Write-Host "Todas las comprobaciones pasaron ($($script:TotalPrueba))."; exit 0 }
Write-Host "$($script:FallosPrueba) de $($script:TotalPrueba) comprobaciones fallaron."
exit 1
