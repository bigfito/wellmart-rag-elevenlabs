# P07.4 · RF-33 en MongoDB Community aislado, con datos sintéticos.
#
# Crea un laboratorio exclusivo y desechable y lo retira al terminar. Reglas de propiedad (R1, P07-J):
#   - Antes de crear nada se comprueba que ningún nombre previsto existe. Si existe, se detiene sin
#     crear ni borrar.
#   - Cada recurso lleva la etiqueta wellmart.rf33.corrida=<uuid de 128 bits> de esta corrida y se
#     registra por su identificador inmutable (ID de contenedor y de red; nombre, fecha de creación y
#     etiqueta de volumen) solo si su creación se comprobó.
#   - La retirada actúa solo sobre lo registrado o lo que lleva la etiqueta única de esta corrida, por
#     ID y tras volver a comprobar la propiedad. Los volúmenes anónimos se retiran con su contenedor
#     (rm -v) o, si quedaron, solo si los montaba un contenedor propio y ya nadie los usa. Nunca por
#     coincidencia de nombre ni por diferencia global de inventario.
#   - Sin puertos publicados, sin el Compose por omisión y sin leer .env ni credenciales del usuario:
#     las claves son aleatorias y solo viven en estos contenedores.
#
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts/tests/rf33-laboratorio.ps1 [-Evidencia <ruta.json>] [-Conservar]
#
# Las pruebas de propiedad con dobles están en scripts/tests/rf33-laboratorio.pruebas.ps1. Este archivo
# se puede cargar con dot-sourcing sin ejecutar el laboratorio.
[CmdletBinding()]
param(
    [string]$Evidencia,
    [switch]$Conservar
)

$script:DockerLab = Join-Path $env:LOCALAPPDATA 'Programs\DockerDesktop\resources\bin\docker.exe'
$script:EtiquetaPaquete = 'wellmart.rf33=p07'
$script:ClaveCorrida = 'wellmart.rf33.corrida'

# Única puerta hacia Docker. Las pruebas la sustituyen por un doble.
function Invoke-Docker([string[]]$Argumentos, [switch]$Permitir) {
    $anterior = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    try { $salida = @(& $script:DockerLab @Argumentos 2>&1); $codigo = $LASTEXITCODE } finally { $ErrorActionPreference = $anterior }
    $texto = (($salida | ForEach-Object { $_.ToString() }) -join "`n").Trim()
    if ($codigo -ne 0 -and -not $Permitir) { throw "docker $($Argumentos[0]) terminó con código $codigo." }
    return [pscustomobject]@{ Codigo = $codigo; Salida = $texto }
}

# ------------------------------------------------------------------------------ propiedad de recursos

function New-RegistroLab([string]$Corrida) {
    if ($Corrida -notmatch '^[0-9a-f]{32}$') { throw 'La corrida necesita un identificador de 128 bits.' }
    return [pscustomobject]@{
        Corrida = $Corrida
        Redes = New-Object System.Collections.ArrayList
        Volumenes = New-Object System.Collections.ArrayList
        Contenedores = New-Object System.Collections.ArrayList
        Anonimos = New-Object System.Collections.ArrayList
        Incidencias = New-Object System.Collections.ArrayList
        Retirados = New-Object System.Collections.ArrayList
    }
}

function Get-EtiquetasCorridaLab($Registro) { @('--label', $script:EtiquetaPaquete, '--label', "$($script:ClaveCorrida)=$($Registro.Corrida)") }

# Devuelve los nombres previstos que ya existen. Con alguno, no se crea ni se borra nada.
function Find-ColisionesLab([string[]]$Redes, [string[]]$Volumenes, [string[]]$Contenedores) {
    $colisiones = @()
    foreach ($n in $Redes) { if ((Invoke-Docker @('network', 'inspect', '-f', '{{.Id}}', $n) -Permitir).Codigo -eq 0) { $colisiones += "red:$n" } }
    foreach ($n in $Volumenes) { if ((Invoke-Docker @('volume', 'inspect', '-f', '{{.Name}}', $n) -Permitir).Codigo -eq 0) { $colisiones += "volumen:$n" } }
    foreach ($n in $Contenedores) { if ((Invoke-Docker @('container', 'inspect', '-f', '{{.Id}}', $n) -Permitir).Codigo -eq 0) { $colisiones += "contenedor:$n" } }
    return , $colisiones
}

# Las plantillas de Docker no llevan comillas: PowerShell 5.1 las quita al pasar argumentos nativos.
# Las etiquetas se leen como JSON. Devuelve $null si el recurso no existe.
function Get-EtiquetasDeLab([string]$Tipo, [string]$Referencia) {
    $formato = if ($Tipo -eq 'container') { '{{json .Config.Labels}}' } else { '{{json .Labels}}' }
    $r = Invoke-Docker @($Tipo, 'inspect', '-f', $formato, $Referencia) -Permitir
    if ($r.Codigo -ne 0) { return $null }
    $etiquetas = @{}
    try { $o = $r.Salida.Trim() | ConvertFrom-Json } catch { return $null }
    if ($null -ne $o) { foreach ($p in $o.PSObject.Properties) { $etiquetas[$p.Name] = [string]$p.Value } }
    return $etiquetas
}

function Get-CorridaDeLab([string]$Tipo, [string]$Referencia) {
    $e = Get-EtiquetasDeLab $Tipo $Referencia
    if ($null -eq $e) { return $null }
    return [string]$e[$script:ClaveCorrida]
}

function Get-CreadoVolumenLab([string]$Nombre) {
    $r = Invoke-Docker @('volume', 'inspect', '-f', '{{.CreatedAt}}', $Nombre) -Permitir
    if ($r.Codigo -ne 0) { return $null }
    return $r.Salida.Trim()
}

function New-RedLab($Registro, [string]$Nombre) {
    $r = Invoke-Docker (@('network', 'create', '--internal') + (Get-EtiquetasCorridaLab $Registro) + @($Nombre)) -Permitir
    if ($r.Codigo -ne 0) { throw "No se pudo crear la red $Nombre." }
    $id = ($r.Salida -split "`n")[-1].Trim()
    if ($id -notmatch '^[0-9a-f]{12,64}$' -or (Get-CorridaDeLab 'network' $id) -ne $Registro.Corrida) {
        throw "La red $Nombre no quedó a nombre de esta corrida."
    }
    [void]$Registro.Redes.Add([pscustomobject]@{ Id = $id; Nombre = $Nombre })
    return $id
}

# docker volume create devuelve éxito aunque el volumen ya existiera: la etiqueta decide.
function New-VolumenLab($Registro, [string]$Nombre) {
    $r = Invoke-Docker (@('volume', 'create') + (Get-EtiquetasCorridaLab $Registro) + @($Nombre)) -Permitir
    if ($r.Codigo -ne 0) { throw "No se pudo crear el volumen $Nombre." }
    $creado = Get-CreadoVolumenLab $Nombre
    if (-not $creado -or (Get-CorridaDeLab 'volume' $Nombre) -ne $Registro.Corrida) {
        throw "El volumen $Nombre ya existía o no es de esta corrida: no se usa ni se retira."
    }
    [void]$Registro.Volumenes.Add([pscustomobject]@{ Nombre = $Nombre; Creado = $creado })
}

function Add-AnonimosLab($Registro, [string]$Id) {
    $r = Invoke-Docker @('container', 'inspect', '-f', '{{json .Mounts}}', $Id) -Permitir
    if ($r.Codigo -ne 0) { return }
    # En PowerShell 5.1 ConvertFrom-Json devuelve el arreglo como un solo objeto: se recorre con foreach.
    try { $montajes = ConvertFrom-Json -InputObject $r.Salida.Trim() } catch { return }
    $volumenes = @()
    foreach ($m in $montajes) { if ($m -and $m.Type -eq 'volume' -and $m.Name) { $volumenes += [string]$m.Name } }
    $nombrados = @($Registro.Volumenes | ForEach-Object { $_.Nombre })
    foreach ($v in $volumenes) {
        # Solo los anónimos (com.docker.volume.anonymous): un volumen con nombre ajeno montado nunca se registra.
        if ($nombrados -notcontains $v -and -not ($Registro.Anonimos | Where-Object { $_.Nombre -eq $v }) -and (Test-AnonimoLab $v)) {
            [void]$Registro.Anonimos.Add([pscustomobject]@{ Nombre = $v; Contenedor = $Id })
        }
    }
}

function Test-AnonimoLab([string]$Nombre) {
    $e = Get-EtiquetasDeLab 'volume' $Nombre
    return ($null -ne $e -and $e.ContainsKey('com.docker.volume.anonymous'))
}

function Start-ContenedorLab($Registro, [string]$Nombre, [string[]]$Argumentos) {
    $r = Invoke-Docker (@('run', '-d', '--name', $Nombre) + (Get-EtiquetasCorridaLab $Registro) + $Argumentos) -Permitir
    $id = if ($r.Codigo -eq 0) { ($r.Salida -split "`n")[-1].Trim() } else { '' }
    if ($id -notmatch '^[0-9a-f]{12,64}$') {
        # Pudo quedar creado sin arrancar: solo se registra si lleva la etiqueta única de la corrida.
        $parcial = (Invoke-Docker @('ps', '-a', '-q', '--no-trunc', '--filter', "label=$($script:ClaveCorrida)=$($Registro.Corrida)", '--filter', "name=^/$Nombre$") -Permitir).Salida.Trim()
        if ($parcial -match '^[0-9a-f]{12,64}$' -and (Get-CorridaDeLab 'container' $parcial) -eq $Registro.Corrida) {
            [void]$Registro.Contenedores.Add([pscustomobject]@{ Id = $parcial; Nombre = $Nombre })
            Add-AnonimosLab $Registro $parcial
        }
        throw "No se pudo arrancar el contenedor $Nombre."
    }
    if ((Get-CorridaDeLab 'container' $id) -ne $Registro.Corrida) { throw "El contenedor $Nombre no quedó a nombre de esta corrida." }
    [void]$Registro.Contenedores.Add([pscustomobject]@{ Id = $id; Nombre = $Nombre })
    Add-AnonimosLab $Registro $id
    return $id
}

# Retira solo lo propio. Devuelve el registro con lo retirado y las incidencias.
function Remove-RecursosPropiosLab($Registro) {
    $etiqueta = "label=$($script:ClaveCorrida)=$($Registro.Corrida)"
    # Contenedores creados a medias: solo por la etiqueta única de esta corrida.
    foreach ($id in ((Invoke-Docker @('ps', '-a', '-q', '--no-trunc', '--filter', $etiqueta) -Permitir).Salida -split "`n" | Where-Object { $_ -match '^[0-9a-f]{12,64}$' })) {
        if (-not ($Registro.Contenedores | Where-Object { $_.Id -eq $id })) { [void]$Registro.Contenedores.Add([pscustomobject]@{ Id = $id; Nombre = '(parcial)' }) }
    }
    foreach ($c in @($Registro.Contenedores)) {
        $corrida = Get-CorridaDeLab 'container' $c.Id
        if ($null -eq $corrida) { [void]$Registro.Incidencias.Add("contenedor $($c.Nombre): ya no existe"); continue }
        if ($corrida -ne $Registro.Corrida) { [void]$Registro.Incidencias.Add("contenedor $($c.Nombre): propiedad no comprobada, no se retira"); continue }
        Add-AnonimosLab $Registro $c.Id
        if ((Invoke-Docker @('rm', '-f', '-v', $c.Id) -Permitir).Codigo -eq 0) { [void]$Registro.Retirados.Add("contenedor:$($c.Nombre)") }
        else { [void]$Registro.Incidencias.Add("contenedor $($c.Nombre): no se pudo retirar") }
    }
    foreach ($a in @($Registro.Anonimos)) {
        $etiquetas = Get-EtiquetasDeLab 'volume' $a.Nombre
        if ($null -eq $etiquetas) { [void]$Registro.Retirados.Add('anonimo-con-su-contenedor'); continue }
        if (-not $etiquetas.ContainsKey('com.docker.volume.anonymous')) { [void]$Registro.Incidencias.Add('volumen sin marca de anónimo: no se retira'); continue }
        $usuarios = (Invoke-Docker @('ps', '-a', '-q', '--filter', "volume=$($a.Nombre)") -Permitir).Salida.Trim()
        if ($usuarios) { [void]$Registro.Incidencias.Add('volumen anónimo en uso por otro contenedor: no se retira'); continue }
        if ((Invoke-Docker @('volume', 'rm', $a.Nombre) -Permitir).Codigo -eq 0) { [void]$Registro.Retirados.Add('anonimo') }
        else { [void]$Registro.Incidencias.Add('volumen anónimo: no se pudo retirar') }
    }
    foreach ($v in @($Registro.Volumenes)) {
        $creado = Get-CreadoVolumenLab $v.Nombre
        if ($null -eq $creado) { [void]$Registro.Incidencias.Add("volumen $($v.Nombre): ya no existe"); continue }
        if ($creado -ne $v.Creado -or (Get-CorridaDeLab 'volume' $v.Nombre) -ne $Registro.Corrida) { [void]$Registro.Incidencias.Add("volumen $($v.Nombre): sustituido, no se retira"); continue }
        if ((Invoke-Docker @('volume', 'rm', $v.Nombre) -Permitir).Codigo -eq 0) { [void]$Registro.Retirados.Add("volumen:$($v.Nombre)") }
        else { [void]$Registro.Incidencias.Add("volumen $($v.Nombre): no se pudo retirar") }
    }
    foreach ($n in @($Registro.Redes)) {
        $corrida = Get-CorridaDeLab 'network' $n.Id
        if ($null -eq $corrida) { [void]$Registro.Incidencias.Add("red $($n.Nombre): ya no existe"); continue }
        if ($corrida -ne $Registro.Corrida) { [void]$Registro.Incidencias.Add("red $($n.Nombre): propiedad no comprobada, no se retira"); continue }
        if ((Invoke-Docker @('network', 'rm', $n.Id) -Permitir).Codigo -eq 0) { [void]$Registro.Retirados.Add("red:$($n.Nombre)") }
        else { [void]$Registro.Incidencias.Add("red $($n.Nombre): no se pudo retirar") }
    }
    return $Registro
}

# Lo que aún lleva la etiqueta de la corrida tras la retirada (debe ser nada).
function Get-RestosCorridaLab($Registro) {
    $etiqueta = "label=$($script:ClaveCorrida)=$($Registro.Corrida)"
    $restos = @()
    foreach ($tipo in @(@('ps', '-a', '-q'), @('volume', 'ls', '-q'), @('network', 'ls', '-q'))) {
        $restos += @((Invoke-Docker ($tipo + @('--filter', $etiqueta)) -Permitir).Salida -split "`n" | Where-Object { $_ })
    }
    foreach ($a in @($Registro.Anonimos)) { if ((Invoke-Docker @('volume', 'inspect', '-f', '{{.Name}}', $a.Nombre) -Permitir).Codigo -eq 0) { $restos += 'anonimo' } }
    return , $restos
}

# ------------------------------------------------------------------------------ laboratorio

function Invoke-LaboratorioRf33([string]$Evidencia, [switch]$Conservar) {
    $ErrorActionPreference = 'Stop'
    $raiz = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
    $lanzador = Join-Path $raiz 'scripts\eliminar-datos-cliente.ps1'
    $imagenMongod = 'mongodb/mongodb-community-server:9.0.8-ubi9'
    $imagenMongot = 'mongodb/mongodb-community-search:1.79.1'
    $corrida = [guid]::NewGuid().ToString('N')
    $prefijo = 'rf33p07-' + $corrida.Substring(0, 12)
    $red = "$prefijo-red"
    $volSecretos = "$prefijo-secretos"; $volMongo = "$prefijo-mongo"; $volMongot = "$prefijo-mongot"
    $cMongod = "$prefijo-mongod"; $cMongot = "$prefijo-mongot"; $cSecretos = "$prefijo-secretos-init"
    $base = 'wellmart_rf33'
    $baseRetraso = 'wellmart_rf33r'
    $temporal = Join-Path ([IO.Path]::GetTempPath()) "$prefijo-archivos"
    $registro = New-RegistroLab $corrida
    $inicioTotal = Get-Date
    $script:Fallos = 0
    $script:Total = 0
    $script:Ev = [ordered]@{
        requisito = 'RF-33'; paquete = 'P07.4'; motor = 'MongoDB Community Server'; imagen_mongod = $imagenMongod; imagen_mongot = $imagenMongot
        inicio = $inicioTotal.ToString('o'); aislamiento = [ordered]@{}; comprobaciones = @(); pasos = [ordered]@{}; limpieza = [ordered]@{}
    }
    $ev = $script:Ev
    $claveRoot = $null; $claveMongot = $null; $claveUsuarios = $null
    $detenido = $false

    function Assert-Lab([string]$Nombre, [bool]$Condicion, $Detalle = $null) {
        $script:Total++
        if (-not $Condicion) { $script:Fallos++ }
        $script:Ev.comprobaciones += , ([ordered]@{ nombre = $Nombre; resultado = $(if ($Condicion) { 'PASS' } else { 'FAIL' }); detalle = $Detalle })
        Write-Host ("  {0}  {1}" -f $(if ($Condicion) { 'ok   ' } else { 'FALLA' }), $Nombre)
    }
    function Invoke-Arnes([string]$Paso, [string]$Base, [hashtable]$Extra = @{}) {
        $argumentos = @('exec', '-e', "RF33_LAB_PASO=$Paso", '-e', "RF33_LAB_BASE=$Base")
        foreach ($k in $Extra.Keys) { $argumentos += @('-e', "$k=$($Extra[$k])") }
        $argumentos += @($cMongod, 'sh', '-c', 'cd /lab && mongosh --quiet -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin rf33-laboratorio.js')
        $r = Invoke-Docker $argumentos -Permitir
        $m = [regex]::Match($r.Salida, 'LAB_RF33=(\{[^\r\n]*\})')
        if (-not $m.Success) { throw "El arnés no devolvió resultado en el paso $Paso (código $($r.Codigo))." }
        return ($m.Groups[1].Value | ConvertFrom-Json)
    }
    function Invoke-EjecutorComo([string]$Usuario, [hashtable]$Variables) {
        $argumentos = @('exec', '-e', "RF33_USUARIO=$Usuario")
        foreach ($k in $Variables.Keys) { $argumentos += @('-e', "$k=$($Variables[$k])") }
        $argumentos += @($cMongod, 'sh', '-c', 'cd /lab && WELLMART_RF33_CLAVE="$RF33_LAB_CLAVE" mongosh --nodb --quiet 10-eliminar-datos-cliente.js')
        $r = Invoke-Docker $argumentos -Permitir
        $m = [regex]::Match($r.Salida, 'RESULTADO_RF33=(\{[^\r\n]*\})')
        if (-not $m.Success) { return $null }
        return ($m.Groups[1].Value | ConvertFrom-Json)
    }
    function Invoke-Lanzador([hashtable]$Parametros, [string]$Clave) {
        $inicio = Get-Date
        $lista = @()
        foreach ($k in $Parametros.Keys) {
            if ($Parametros[$k] -is [switch] -or $Parametros[$k] -is [bool]) { if ($Parametros[$k]) { $lista += "-$k" } }
            else { $lista += @("-$k", [string]$Parametros[$k]) }
        }
        $anterior = $ErrorActionPreference
        $ErrorActionPreference = 'Continue'
        try {
            # La clave de la identidad restringida llega por la entrada estándar, nunca como argumento.
            $entrada = if ($Clave) { $Clave } else { '' }
            $salida = @($entrada | & powershell.exe -NoProfile -ExecutionPolicy Bypass -File $lanzador @lista 2>&1)
            $codigo = $LASTEXITCODE
        } finally { $ErrorActionPreference = $anterior }
        return [pscustomobject]@{ Codigo = $codigo; Texto = (($salida | ForEach-Object { $_.ToString() }) -join "`n"); Segundos = [math]::Round(((Get-Date) - $inicio).TotalSeconds, 1) }
    }
    function Get-Huella([string]$Base) { (Invoke-Arnes 'huella' $Base).huella }
    function Test-MismaHuella($A, $B) { ($A | ConvertTo-Json -Depth 6 -Compress) -eq ($B | ConvertTo-Json -Depth 6 -Compress) }
    function Get-Grupo($Huella, [string]$Letra) {
        [ordered]@{ session = $Huella.session.$Letra; session_event = $Huella.session_event.$Letra; customer_memory = $Huella.customer_memory.$Letra } | ConvertTo-Json -Compress
    }

    try {
        if (-not (Test-Path -LiteralPath $script:DockerLab)) { throw 'No se encontró Docker Desktop.' }
        Write-Host "Laboratorio $prefijo"

        # ---------------------------------------------------------------- aislamiento y propiedad
        $colisiones = Find-ColisionesLab @($red) @($volSecretos, $volMongo, $volMongot) @($cMongod, $cMongot, $cSecretos)
        $ev.aislamiento.colisiones = $colisiones.Count
        if ($colisiones.Count -gt 0) {
            $detenido = $true
            Assert-Lab 'sin colisiones de nombres antes de crear' $false $colisiones.Count
            throw 'Colisión de nombres: el laboratorio se detiene sin crear ni borrar nada.'
        }
        Assert-Lab 'sin colisiones de nombres antes de crear' $true
        foreach ($imagen in @($imagenMongod, $imagenMongot)) {
            $r = Invoke-Docker @('image', 'inspect', '-f', '{{.Id}}', $imagen) -Permitir
            Assert-Lab "imagen local disponible sin descargar: $imagen" ($r.Codigo -eq 0)
            if ($r.Codigo -ne 0) { throw "Falta la imagen local $imagen; el laboratorio no descarga imágenes." }
        }
        $ev.aislamiento.red_interna = $true
        $ev.aislamiento.puertos_publicados = 0
        $ev.aislamiento.compose_por_omision = 'no usado'
        $ev.aislamiento.credenciales_usuario = 'no leídas; claves aleatorias del laboratorio'
        $ev.aislamiento.propiedad = 'etiqueta de corrida de 128 bits y registro por ID'

        $claveRoot = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N').Substring(0, 8)
        $claveMongot = [guid]::NewGuid().ToString('N')
        $claveUsuarios = [guid]::NewGuid().ToString('N')

        [void](New-RedLab $registro $red)
        foreach ($v in @($volSecretos, $volMongo, $volMongot)) { New-VolumenLab $registro $v }

        $idSecretos = Start-ContenedorLab $registro $cSecretos @('--network', 'none', '-u', '0:0', '-e', "MONGOT_PASSWORD=$claveMongot",
            '-v', "${volSecretos}:/secrets", '--entrypoint', '/bin/sh', $imagenMongod, '-c',
            'set -e; openssl rand -base64 756 > /secrets/keyfile; chown 1000:1000 /secrets/keyfile; chmod 400 /secrets/keyfile; printf %s "$MONGOT_PASSWORD" > /secrets/mongot-password; chmod 400 /secrets/mongot-password')
        if ((Invoke-Docker @('wait', $idSecretos)).Salida.Trim() -ne '0') { throw 'No se pudieron preparar los secretos del laboratorio.' }

        $conf = Join-Path $raiz 'config'
        [void](Start-ContenedorLab $registro $cMongod @('--network', $red, '--network-alias', 'mongod', '--hostname', 'mongod',
            '-e', 'MONGO_REPLSET_NAME=rs0', '-e', 'MONGO_REPLSET_HOST=mongod:27017', '-e', 'MONGO_ROOT_USERNAME=rf33root', '-e', "MONGO_ROOT_PASSWORD=$claveRoot",
            '-e', 'MONGOT_USERNAME=mongotUser', '-e', "MONGOT_PASSWORD=$claveMongot", '-e', "RF33_LAB_CLAVE=$claveUsuarios",
            '-v', "${volSecretos}:/secrets:ro", '-v', "${volMongo}:/data/db",
            '-v', "$(Join-Path $conf 'mongod.conf'):/etc/mongod.conf:ro", '-v', "$(Join-Path $raiz 'scripts\mongod-init.js'):/scripts/mongod-init.js:ro",
            '--entrypoint', 'mongod', $imagenMongod, '--config', '/etc/mongod.conf'))
        $listo = $false
        $t0 = Get-Date
        while (-not $listo -and ((Get-Date) - $t0).TotalSeconds -lt 120) {
            $r = Invoke-Docker @('exec', $cMongod, 'mongosh', '--quiet', '--norc', 'mongodb://localhost:27017/?directConnection=true', '/scripts/mongod-init.js') -Permitir
            $listo = ($r.Codigo -eq 0 -and $r.Salida -match '(^|\n)ok$')
            if (-not $listo) { Start-Sleep -Seconds 3 }
        }
        Assert-Lab 'mongod inicia el replica set y los usuarios del laboratorio' $listo
        if (-not $listo) { throw 'mongod no quedó listo.' }

        [void](Start-ContenedorLab $registro $cMongot @('--network', $red, '--network-alias', 'mongot', '--hostname', 'mongot',
            '-v', "${volSecretos}:/secrets:ro", '-v', "${volMongot}:/data/mongot", '-v', "$(Join-Path $conf 'mongot.conf'):/mongot-community/config.default.yml:ro",
            '--entrypoint', '/mongot-community/mongot', $imagenMongot, '--config', '/mongot-community/config.default.yml'))
        $sano = $false
        $t0 = Get-Date
        while (-not $sano -and ((Get-Date) - $t0).TotalSeconds -lt 180) {
            $sano = ((Invoke-Docker @('exec', $cMongot, 'curl', '-fsS', 'http://localhost:8080/health') -Permitir).Codigo -eq 0)
            if (-not $sano) { Start-Sleep -Seconds 3 }
        }
        Assert-Lab 'mongot responde en la red interna' $sano
        if (-not $sano) { throw 'mongot no quedó listo.' }
        $ev.pasos.arranque_segundos = [math]::Round(((Get-Date) - $inicioTotal).TotalSeconds, 1)
        $ev.aislamiento.registrados = [ordered]@{ redes = $registro.Redes.Count; volumenes = $registro.Volumenes.Count; contenedores = $registro.Contenedores.Count; anonimos = $registro.Anonimos.Count }

        $puertos = (Invoke-Docker @('inspect', '-f', '{{json .HostConfig.PortBindings}}', $cMongod)).Salida
        Assert-Lab 'ningún puerto publicado en el host' (([regex]::Matches($puertos, '"HostPort"')).Count -eq 0)
        Assert-Lab 'la red del laboratorio es interna' ((Invoke-Docker @('network', 'inspect', '-f', '{{.Internal}}', $registro.Redes[0].Id)).Salida -eq 'true')
        $redesMongod = (Invoke-Docker @('inspect', '-f', '{{range $k, $v := .NetworkSettings.Networks}}{{$k}} {{end}}', $cMongod)).Salida.Trim()
        Assert-Lab 'mongod solo está en la red del laboratorio' ($redesMongod -eq $red) $redesMongod

        # ---------------------------------------------------------------- archivos y modelo
        [void](New-Item -ItemType Directory -Path $temporal)
        foreach ($a in @('data-models\mongodb-model\04-memoria-colecciones-e-indices.js', 'data-models\mongodb-model\05-consultas-memoria.js',
                'data-models\mongodb-model\10-eliminar-datos-cliente.js', 'data-models\mongodb-model\06-prueba-memoria.js', 'scripts\tests\rf33-laboratorio.js')) {
            Copy-Item -LiteralPath (Join-Path $raiz $a) -Destination $temporal
        }
        [void](Invoke-Docker @('exec', '-u', 'root', $cMongod, 'mkdir', '-p', '/lab'))
        foreach ($f in (Get-ChildItem -LiteralPath $temporal -File)) { [void](Invoke-Docker @('cp', $f.FullName, "${cMongod}:/lab/$($f.Name)")) }
        [void](Invoke-Docker @('exec', '-u', 'root', $cMongod, 'chmod', '-R', 'a+rX', '/lab'))
        foreach ($b in @($base, $baseRetraso)) {
            $r = Invoke-Docker @('exec', '-e', "WELLMART_DB=$b", $cMongod, 'sh', '-c', 'cd /lab && mongosh --quiet -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin 04-memoria-colecciones-e-indices.js') -Permitir
            Assert-Lab "04 crea colecciones e índices locales en $b" ($r.Codigo -eq 0) $r.Codigo
        }

        # ---------------------------------------------------------------- siembra y estado previo
        $ev.pasos.siembra = (Invoke-Arnes 'sembrar' $base).total
        $previo = Invoke-Arnes 'buscar' $base @{ RF33_LAB_ESPERA = '180' }
        $ev.pasos.indexacion_segundos = $previo.segundos
        $ev.pasos.busquedas_previas = $previo.busquedas
        Assert-Lab 'antes de borrar, A y B se recuperan por texto, semántica y memoria' ($previo.listos -and (@('a', 'b', 'c', 'd', 'e') | ForEach-Object { $previo.busquedas.$_ } | Where-Object { $_.texto -lt 1 -or $_.semantica -lt 1 -or $_.memorias -lt 1 }).Count -eq 0) $previo.busquedas
        [void](Invoke-Arnes 'usuarios' $base)
        $huellaInicial = Get-Huella $base

        # ---------------------------------------------------------------- P07.1 y P07-C barreras reales
        Write-Host 'P07.1 · barreras en el servidor real'
        $destino = "local-contenedor:$cMongod/$base"
        $comun = @{ Contenedor = $cMongod; Base = $base; EsperaBusqueda = 30 }
        $intentos = @(
            @{ n = 'cliente inválido'; p = @{ ClienteId = '0' } + $comun; c = 1 },
            @{ n = 'confirmación de otro cliente'; p = @{ ClienteId = '910071'; Confirmar = '910072'; ConfirmarDestino = $destino; Identidad = 'rf33_justo' } + $comun; c = 1; k = $true },
            @{ n = 'destino sin confirmar'; p = @{ ClienteId = '910071'; Confirmar = '910071'; Identidad = 'rf33_justo' } + $comun; c = 1; k = $true },
            @{ n = 'destino confirmado con otra base'; p = @{ ClienteId = '910071'; Confirmar = '910071'; ConfirmarDestino = "local-contenedor:$cMongod/wellmart"; Identidad = 'rf33_justo' } + $comun; c = 1; k = $true },
            @{ n = 'eliminación sin identidad restringida'; p = @{ ClienteId = '910071'; Confirmar = '910071'; ConfirmarDestino = $destino } + $comun; c = 1 },
            @{ n = 'eliminación como administrador del laboratorio'; p = @{ ClienteId = '910071'; Confirmar = '910071'; ConfirmarDestino = $destino; Identidad = 'rf33root' } + $comun; c = 1; raiz = $true },
            @{ n = 'otra base sin el modelo'; p = @{ ClienteId = '910071'; Contenedor = $cMongod; Base = 'wellmart_otra' }; c = 1 },
            @{ n = 'conteo de otro cliente (B)'; p = @{ ClienteId = '910072' } + $comun; c = 0 },
            @{ n = 'conteo en seco de A'; p = @{ ClienteId = '910071' } + $comun; c = 0 }
        )
        $resumenIntentos = @()
        foreach ($i in $intentos) {
            $clave = if ($i.raiz) { $claveRoot } elseif ($i.k) { $claveUsuarios } else { $null }
            $r = Invoke-Lanzador $i.p $clave
            $resumenIntentos += [ordered]@{ caso = $i.n; codigo = $r.Codigo; segundos = $r.Segundos }
            Assert-Lab "lanzador · $($i.n) sale con $($i.c)" ($r.Codigo -eq $i.c) $r.Codigo
        }
        $ev.pasos.intentos_lanzador = $resumenIntentos
        Assert-Lab 'los intentos inválidos y los conteos no escribieron nada' (Test-MismaHuella (Get-Huella $base) $huellaInicial)

        $varsEjecutor = @{ WELLMART_CLIENTE_ID = '910071'; WELLMART_RF33_BASE = $base; WELLMART_RF33_ESPERA = '30' }
        $lector = Invoke-EjecutorComo 'rf33_lector' ($varsEjecutor + @{ WELLMART_RF33_IDENTIDAD = 'rf33_lector'; WELLMART_RF33_MODO = 'bloqueo'; WELLMART_RF33_OPERACION = [guid]::NewGuid().ToString() })
        Assert-Lab 'identidad sin remove: no puede bloquear ni borrar' ($null -ne $lector -and $lector.estado -eq 'rechazado' -and $lector.motivo -match 'Permisos insuficientes') $(if ($lector) { $lector.motivo })
        $excesivo = Invoke-EjecutorComo 'rf33_excesivo' ($varsEjecutor + @{ WELLMART_RF33_IDENTIDAD = 'rf33_excesivo' })
        Assert-Lab 'identidad con dropDatabase: permisos indebidos' ($null -ne $excesivo -and $excesivo.estado -eq 'rechazado' -and $excesivo.motivo -match 'indebidos') $(if ($excesivo) { $excesivo.motivo })
        $otraEscritura = Invoke-EjecutorComo 'rf33_otra' ($varsEjecutor + @{ WELLMART_RF33_IDENTIDAD = 'rf33_otra' })
        Assert-Lab 'identidad que escribe en otra colección: permisos indebidos' ($null -ne $otraEscritura -and $otraEscritura.estado -eq 'rechazado' -and $otraEscritura.motivo -match 'indebidos') $(if ($otraEscritura) { $otraEscritura.motivo })
        $suplantado = Invoke-EjecutorComo 'rf33_justo' ($varsEjecutor + @{ WELLMART_RF33_IDENTIDAD = 'wellmart_app' })
        Assert-Lab 'identidad distinta de la esperada: rechazada' ($null -ne $suplantado -and $suplantado.estado -eq 'rechazado') $(if ($suplantado) { $suplantado.motivo })
        $justo = Invoke-EjecutorComo 'rf33_justo' ($varsEjecutor + @{ WELLMART_RF33_IDENTIDAD = 'rf33_justo' })
        Assert-Lab 'identidad restringida justa: cuenta' ($null -ne $justo -and $justo.estado -eq 'conteo' -and $justo.identidad -eq 'restringida') $(if ($justo) { $justo.motivo })
        Assert-Lab 'las barreras con otras identidades no escribieron nada' (Test-MismaHuella (Get-Huella $base) $huellaInicial)

        # ---------------------------------------------------------------- P07.2, P07-A y P07-D en el servidor real
        Write-Host 'P07.2 · fallos, titularidad y exclusión en el servidor real'
        $casos = (Invoke-Arnes 'casos' $base).casos
        $ev.pasos.casos = $casos
        Assert-Lab 'fallo antes de confirmar: no_confirmado y huella idéntica' ($casos.fallo_antes_de_confirmar.estado -eq 'no_confirmado' -and $casos.fallo_antes_de_confirmar.huella_identica)
        Assert-Lab 'fallo intermedio: no_confirmado y huella idéntica' ($casos.fallo_intermedio.estado -eq 'no_confirmado' -and $casos.fallo_intermedio.huella_identica)
        Assert-Lab 'P07-A: conversación reasignada a B: propiedad_ajena y A y B intactos' ($casos.reasignada.estado -eq 'propiedad_ajena' -and $casos.reasignada.huella_identica) $casos.reasignada
        Assert-Lab 'P07-A: referencia huérfana: propiedad_incierta sin borrar' ($casos.huerfana.estado -eq 'propiedad_incierta' -and $casos.huerfana.huella_identica) $casos.huerfana
        Assert-Lab 'P07-D: con el cerrojo, el escritor de la aplicación es rechazado y la eliminación confirma en un intento' ($casos.escritor_bloqueado.estado -eq 'confirmado' -and $casos.escritor_bloqueado.intentos -eq 1 -and $casos.escritor_bloqueado.escritor -eq 'rechazado' -and $casos.escritor_bloqueado.restantes.conversaciones -eq 0 -and $casos.escritor_bloqueado.restantes.eventos -eq 0 -and $casos.escritor_bloqueado.restantes.memorias -eq 0) $casos.escritor_bloqueado
        Assert-Lab 'P07-D: altas de sesión sin título y memoria sin vector rechazadas durante el cerrojo' ($casos.altas_bloqueadas.sesion -eq 'rechazado' -and $casos.altas_bloqueadas.memoria -eq 'rechazado' -and $casos.altas_bloqueadas.verificado) $casos.altas_bloqueadas
        Assert-Lab 'P07-D: otro cliente sigue operando mientras uno está bloqueado, sin dejar vallas' ($casos.altas_bloqueadas.otro_cliente_opera) $casos.altas_bloqueadas
Assert-Lab 'P07-D: no queda ningún cerrojo tras los casos' ($casos.cerrojos_restantes -eq 0) $casos.cerrojos_restantes
        Assert-Lab 'P07-D: una carrera sin cerrojo (escritura directa) se rechaza sin borrar' ($casos.carrera_directa.estado -eq 'concurrencia' -and $casos.carrera_directa.previos_intactos) $casos.carrera_directa
        Assert-Lab 'P07-D: sin cerrojo propio no se borra' ($casos.sin_cerrojo.estado -eq 'sin_bloqueo' -and $casos.sin_cerrojo.huella_identica) $casos.sin_cerrojo
        Assert-Lab 'P07-D: tras liberar, una alta posterior es legítima y se informa aparte' ($casos.posterior.estado_verificacion -eq 'verificado' -and $casos.posterior.altas_posteriores -ge 1) $casos.posterior
        $huellaTrasCasos = Get-Huella $base
        Assert-Lab 'los casos no tocaron a A, B ni a los datos no vinculados' ((Get-Grupo $huellaTrasCasos 'a') -eq (Get-Grupo $huellaInicial 'a') -and (Get-Grupo $huellaTrasCasos 'b') -eq (Get-Grupo $huellaInicial 'b') -and (Get-Grupo $huellaTrasCasos 'otros') -eq (Get-Grupo $huellaInicial 'otros'))

        # ---------------------------------------------------------------- P07.3 y P07.4 borrado de A con el lanzador
        Write-Host 'P07.3 y P07.4 · borrado de A, verificación y repetición'
        $comprobante = Join-Path $temporal 'comprobante-a.json'
        $buscarAntes = (Invoke-Arnes 'buscar' $base).busquedas
        $borrado = @{ ClienteId = '910071'; Confirmar = '910071'; ConfirmarDestino = $destino; Identidad = 'rf33_justo'; Comprobante = $comprobante } + $comun
        $r = Invoke-Lanzador $borrado $claveUsuarios
        $recibo = Get-Content -LiteralPath $comprobante -Raw -Encoding UTF8 | ConvertFrom-Json
        $verif = @($recibo.verificaciones)[0].verificacion
        $ev.pasos.borrado_a = [ordered]@{
            codigo = $r.Codigo; segundos = $r.Segundos; estado = $recibo.estado; bloqueo = $recibo.bloqueo; previo = $recibo.previo; confirmado = $recibo.resultado.confirmado
            duracion_ms = $recibo.resultado.duracion_ms; indices = @($verif.indices); referencias = @($recibo.sesiones).Count
        }
        Assert-Lab 'borrado de A: código 0, verificado y cerrojo liberado' ($r.Codigo -eq 0 -and $recibo.estado -eq 'verificado' -and $recibo.bloqueo -eq 'liberado') "$($r.Codigo) $($recibo.estado) $($recibo.bloqueo)"
        Assert-Lab 'la verificación usó control positivo en los tres índices locales' (@($verif.indices | Where-Object { $_.estado -eq 'ok' -and $_.control -eq 'encontrado' -and $_.objetivo -eq 0 }).Count -eq 3)
        $huellaTras = Get-Huella $base
        $buscarTras = (Invoke-Arnes 'buscar' $base).busquedas
        Assert-Lab 'A da cero en las tres colecciones' ($null -eq $huellaTras.session.a -and $null -eq $huellaTras.session_event.a -and $null -eq $huellaTras.customer_memory.a)
        Assert-Lab 'A da cero en texto, semántica y memoria' ($buscarTras.a.texto -eq 0 -and $buscarTras.a.semantica -eq 0 -and $buscarTras.a.memorias -eq 0) $buscarTras.a
        Assert-Lab 'B conserva recuentos y huellas' ((Get-Grupo $huellaTras 'b') -eq (Get-Grupo $huellaInicial 'b'))
        Assert-Lab 'B conserva sus búsquedas' (($buscarTras.b | ConvertTo-Json -Compress) -eq ($buscarAntes.b | ConvertTo-Json -Compress)) $buscarTras.b
        Assert-Lab 'datos no vinculados (anónima y huérfano) intactos' ((Get-Grupo $huellaTras 'otros') -eq (Get-Grupo $huellaInicial 'otros'))
        Assert-Lab 'no queda ningún cerrojo' ($null -eq $huellaTras.session_event.cerrojos) $huellaTras.session_event.cerrojos
        Assert-Lab 'la salida y el comprobante no contienen títulos ni contenidos' (-not ($r.Texto -match 'licuadora|domicilio|Resumen sintético|Mensaje') -and -not ((Get-Content -LiteralPath $comprobante -Raw) -match 'licuadora|domicilio|Resumen sintético|Mensaje'))
        $ev.pasos.busquedas_tras_borrado = $buscarTras

        $c2 = Join-Path $temporal 'comprobante-a-2.json'
        $repetido = @{} + $borrado
        $repetido['Comprobante'] = $c2
        $r2 = Invoke-Lanzador $repetido $claveUsuarios
        $recibo2 = Get-Content -LiteralPath $c2 -Raw -Encoding UTF8 | ConvertFrom-Json
        $ev.pasos.repeticion_a = [ordered]@{ codigo = $r2.Codigo; segundos = $r2.Segundos; confirmado = $recibo2.resultado.confirmado }
        Assert-Lab 'repetir sobre A elimina cero y sale con 0' ($r2.Codigo -eq 0 -and $recibo2.resultado.confirmado.memorias -eq 0 -and $recibo2.resultado.confirmado.conversaciones -eq 0 -and $recibo2.resultado.confirmado.eventos -eq 0)
        Assert-Lab 'tras repetir, B sigue igual' ((Get-Grupo (Get-Huella $base) 'b') -eq (Get-Grupo $huellaInicial 'b'))

        $huellaPrevia = Get-Huella $base
        $r3 = Invoke-Lanzador (@{ ClienteId = '910071'; SoloVerificar = $true; Comprobante = $comprobante } + $comun)
        $ev.pasos.solo_verificar = [ordered]@{ codigo = $r3.Codigo; segundos = $r3.Segundos }
        Assert-Lab 'solo verificar con el comprobante: código 0' ($r3.Codigo -eq 0) $r3.Codigo
        Assert-Lab 'solo verificar no escribe' (Test-MismaHuella (Get-Huella $base) $huellaPrevia)

        [void](Invoke-Arnes 'soltar_indice' $base)
        $r4 = Invoke-Lanzador (@{ ClienteId = '910071'; SoloVerificar = $true; Comprobante = $comprobante; Contenedor = $cMongod; Base = $base; EsperaBusqueda = 6 })
        $ev.pasos.indice_ausente = [ordered]@{ codigo = $r4.Codigo; segundos = $r4.Segundos; pendiente = @($r4.Texto -split "`n" | Where-Object { $_ -match '^Pendiente' }) }
        Assert-Lab 'índice ausente: verificación pendiente con código 3' ($r4.Codigo -eq 3 -and $r4.Texto -match 'memory_vector_index: indisponible') $r4.Codigo
        Assert-Lab 'índice ausente: no se repite el borrado' (Test-MismaHuella (Get-Huella $base) $huellaPrevia)

        Write-Host 'P07.3 · retraso real del índice'
        $ret = Invoke-Arnes 'retraso' $baseRetraso
        $ev.pasos.retraso = $ret
        Assert-Lab 'retraso: la espera acotada termina verificada' ($ret.estado -eq 'verificado') $ret.estado
        Assert-Lab 'retraso: algún índice necesitó más de un sondeo' (@($ret.indices | Where-Object { $_.sondeos -gt 1 }).Count -ge 1) (@($ret.indices | ForEach-Object { "$($_.indice)=$($_.sondeos)" }) -join ', ')

        Write-Host 'Regresión · 06-prueba-memoria.js en el servidor real'
        $t06 = Get-Date
        $r06 = Invoke-Docker @('exec', '-e', 'WELLMART_PRUEBA_DB=wellmart_prueba', $cMongod, 'sh', '-c', 'cd /lab && mongosh --quiet -u "$MONGO_ROOT_USERNAME" -p "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin 06-prueba-memoria.js') -Permitir
        $m06 = [regex]::Match($r06.Salida, 'Todas las comprobaciones pasaron \((\d+)\)')
        $fallas06 = @($r06.Salida -split "`n" | Where-Object { $_ -match '^\s*FALLA' }).Count
        $ev.pasos.regresion_06 = [ordered]@{ codigo = $r06.Codigo; comprobaciones = $(if ($m06.Success) { [int]$m06.Groups[1].Value } else { $null }); fallas = $fallas06; segundos = [math]::Round(((Get-Date) - $t06).TotalSeconds, 1) }
        Assert-Lab '06-prueba-memoria.js pasa completa sobre 05 modificado' ($r06.Codigo -eq 0 -and $m06.Success -and $fallas06 -eq 0) $ev.pasos.regresion_06
    } catch {
        $mensaje = $_.Exception.Message -replace '\s+', ' '
        foreach ($s in @($claveRoot, $claveMongot, $claveUsuarios)) { if ($s) { $mensaje = $mensaje.Replace($s, '***') } }
        Assert-Lab 'ejecución sin excepciones' $false $mensaje
    } finally {
        if ($detenido) {
            $ev.limpieza = [ordered]@{ detenido_por_colision = $true; acciones = 0 }
        } elseif (-not $Conservar) {
            [void](Remove-RecursosPropiosLab $registro)
            Remove-Item -LiteralPath $temporal -Recurse -Force -ErrorAction SilentlyContinue
            $restos = Get-RestosCorridaLab $registro
            $ev.limpieza = [ordered]@{
                registrados = [ordered]@{ redes = $registro.Redes.Count; volumenes = $registro.Volumenes.Count; contenedores = $registro.Contenedores.Count; anonimos = $registro.Anonimos.Count }
                retirados = $registro.Retirados.Count; incidencias = @($registro.Incidencias); restos = $restos.Count
            }
            Assert-Lab 'retirada de todo lo propio por ID, sin incidencias' ($restos.Count -eq 0 -and $registro.Incidencias.Count -eq 0) $ev.limpieza
        } else {
            $ev.limpieza = [ordered]@{ conservado = $true; corrida = $corrida }
        }
        $ev.fin = (Get-Date).ToString('o')
        $ev.segundos = [math]::Round(((Get-Date) - $inicioTotal).TotalSeconds, 1)
        $ev.resultado = [ordered]@{ comprobaciones = $script:Total; fallos = $script:Fallos }
        if ($Evidencia) {
            $padre = Split-Path -Parent $Evidencia
            if ($padre -and -not (Test-Path -LiteralPath $padre)) { [void](New-Item -ItemType Directory -Path $padre -Force) }
            $json = ($ev | ConvertTo-Json -Depth 10) -replace '910071', 'A' -replace '910072', 'B' -replace $prefijo, 'rf33p07-<corrida>' -replace $corrida, '<corrida>'
            $flujo = [IO.File]::Open($Evidencia, [IO.FileMode]::CreateNew, [IO.FileAccess]::Write, [IO.FileShare]::None)
            try { $bytes = (New-Object System.Text.UTF8Encoding($false)).GetBytes($json); $flujo.Write($bytes, 0, $bytes.Length) } finally { $flujo.Dispose() }
        }
    }
    Write-Host ''
    if ($script:Fallos -eq 0) { Write-Host "Laboratorio RF-33: todas las comprobaciones pasaron ($($script:Total))."; return 0 }
    Write-Host "Laboratorio RF-33: $($script:Fallos) de $($script:Total) comprobaciones fallaron."
    return 1
}

if ($MyInvocation.InvocationName -ne '.') {
    exit (Invoke-LaboratorioRf33 -Evidencia $Evidencia -Conservar:$Conservar)
}
