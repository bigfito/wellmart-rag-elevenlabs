# Pruebas de propiedad de recursos del laboratorio RF-33 (R1, P07-J) con un doble de Docker.
# No necesita Docker: el doble simula contenedores, redes, volúmenes con etiquetas y montajes, y anota
# cada operación que crea o retira algo. Termina con código 0 si todo pasa.
#
#   powershell -NoProfile -ExecutionPolicy Bypass -File scripts/tests/rf33-laboratorio.pruebas.ps1

$ErrorActionPreference = 'Stop'
$script:FallosPrueba = 0
$script:TotalPrueba = 0
. (Join-Path $PSScriptRoot 'rf33-laboratorio.ps1')

function Reset-Docker {
    $script:D = [pscustomobject]@{
        Contenedores = @{}   # id -> @{ Nombre; Etiquetas; Montajes }
        Redes = @{}          # id -> @{ Nombre; Etiquetas }
        Volumenes = @{}      # nombre -> @{ Etiquetas; Creado; Anonimo }
        Mutaciones = New-Object System.Collections.ArrayList
        Secuencia = 0
        ColisionSufijo = $null
        FalloRun = @{}       # nombre -> 'tras_crear'
        FalloVolumen = @{}   # nombre -> 'existe_ajeno'
        ImagenFalta = $false
    }
}

function New-IdDoble { $script:D.Secuencia++; return ('{0:x12}' -f $script:D.Secuencia) + ('a' * 52) }

function Get-EtiquetasDoble([string[]]$Argumentos) {
    $e = @{}
    for ($i = 0; $i -lt $Argumentos.Count - 1; $i++) { if ($Argumentos[$i] -eq '--label' -and $Argumentos[$i + 1] -match '^([^=]+)=(.*)$') { $e[$Matches[1]] = $Matches[2] } }
    return $e
}

function Find-ContenedorDoble([string]$Ref) {
    foreach ($id in $script:D.Contenedores.Keys) { if ($id -eq $Ref -or $script:D.Contenedores[$id].Nombre -eq $Ref) { return $id } }
    return $null
}
function Find-RedDoble([string]$Ref) {
    foreach ($id in $script:D.Redes.Keys) { if ($id -eq $Ref -or $script:D.Redes[$id].Nombre -eq $Ref) { return $id } }
    return $null
}
function Get-EtiquetaFormato([string]$Formato, [hashtable]$Etiquetas) {
    $m = [regex]::Match($Formato, 'index \.(?:Config\.)?Labels "([^"]+)"')
    if ($m.Success) { if ($Etiquetas.ContainsKey($m.Groups[1].Value)) { return $Etiquetas[$m.Groups[1].Value] } else { return '<no value>' } }
    return $null
}

function New-AnonimoDoble { $n = ('{0:x64}' -f (Get-Random)) ; $n = ('anon' + [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')).Substring(0, 64); $script:D.Volumenes[$n] = @{ Etiquetas = @{ 'com.docker.volume.anonymous' = '' }; Creado = 'T' + $script:D.Secuencia; Anonimo = $true }; return $n }

function New-RespuestaDoble([int]$Codigo, [string]$Salida = '') { [pscustomobject]@{ Codigo = $Codigo; Salida = $Salida } }

function ConvertTo-JsonEtiquetasDoble([hashtable]$E) { if ($E.Count -eq 0) { return '{}' }; return ($E | ConvertTo-Json -Compress) }

function Invoke-Docker([string[]]$Argumentos, [switch]$Permitir) {
    $a = @($Argumentos)
    $resultado = $null
    # PowerShell 5.1 quita las comillas internas de los argumentos nativos: una plantilla con comillas
    # llega rota a Docker. El doble la rechaza igual que lo haría Docker.
    $iF = [array]::IndexOf($a, '-f')
    if ($iF -ge 0 -and $iF -lt $a.Count - 1 -and $a[$iF + 1] -match '"') {
        $resultado = New-RespuestaDoble 1 'template: function "wellmart" not defined'
        if (-not $Permitir) { throw "docker $($a[0]) terminó con código 1." }
        return $resultado
    }
    switch ($a[0]) {
        'image' { $resultado = if ($script:D.ImagenFalta) { New-RespuestaDoble 1 'no such image' } else { New-RespuestaDoble 0 'sha256:abc' } }
        'network' {
            switch ($a[1]) {
                'inspect' {
                    $ref = $a[-1]; $fmt = $a[3]
                    if ($script:D.ColisionSufijo -eq 'red' -and $ref -like '*-red') { $resultado = New-RespuestaDoble 0 'ffff'; break }
                    $id = Find-RedDoble $ref
                    if (-not $id) { $resultado = New-RespuestaDoble 1 'not found'; break }
                    $resultado = if ($fmt -eq '{{json .Labels}}') { New-RespuestaDoble 0 (ConvertTo-JsonEtiquetasDoble $script:D.Redes[$id].Etiquetas) } elseif ($fmt -eq '{{.Internal}}') { New-RespuestaDoble 0 'true' } else { New-RespuestaDoble 0 $id }
                }
                'create' {
                    $nombre = $a[-1]
                    if (Find-RedDoble $nombre) { $resultado = New-RespuestaDoble 1 'network already exists'; break }
                    $id = New-IdDoble
                    $script:D.Redes[$id] = @{ Nombre = $nombre; Etiquetas = (Get-EtiquetasDoble $a) }
                    [void]$script:D.Mutaciones.Add("crear-red:$nombre")
                    $resultado = New-RespuestaDoble 0 $id
                }
                'rm' {
                    $id = Find-RedDoble $a[2]
                    [void]$script:D.Mutaciones.Add("borrar-red:$($script:D.Redes[$id].Nombre)")
                    $script:D.Redes.Remove($id); $resultado = New-RespuestaDoble 0 $a[2]
                }
                'ls' {
                    $filtro = $a[-1] -replace '^label=', ''; $k, $v = $filtro -split '=', 2
                    $resultado = New-RespuestaDoble 0 ((@($script:D.Redes.Keys | Where-Object { $script:D.Redes[$_].Etiquetas[$k] -eq $v })) -join "`n")
                }
            }
        }
        'volume' {
            switch ($a[1]) {
                'inspect' {
                    $nombre = $a[-1]; $fmt = $a[3]
                    if ($script:D.ColisionSufijo -eq 'volumen' -and $nombre -like '*-mongo') { $resultado = New-RespuestaDoble 0 $nombre; break }
                    if (-not $script:D.Volumenes.ContainsKey($nombre)) { $resultado = New-RespuestaDoble 1 'no such volume'; break }
                    $vol = $script:D.Volumenes[$nombre]
                    if ($fmt -eq '{{.Name}}') { $resultado = New-RespuestaDoble 0 $nombre; break }
                    if ($fmt -eq '{{.CreatedAt}}') { $resultado = New-RespuestaDoble 0 $vol.Creado; break }
                    if ($fmt -eq '{{json .Labels}}') { $resultado = New-RespuestaDoble 0 (ConvertTo-JsonEtiquetasDoble $vol.Etiquetas); break }
                    $resultado = New-RespuestaDoble 1 'formato no simulado'
                }
                'create' {
                    $nombre = $a[-1]
                    if ($script:D.FalloVolumen[$nombre] -eq 'existe_ajeno' -and -not $script:D.Volumenes.ContainsKey($nombre)) {
                        # Otro proceso lo creó entre la comprobación y la creación.
                        $script:D.Volumenes[$nombre] = @{ Etiquetas = @{ 'otro' = 'dueño' }; Creado = 'AJENO'; Anonimo = $false }
                    }
                    if (-not $script:D.Volumenes.ContainsKey($nombre)) {
                        $script:D.Volumenes[$nombre] = @{ Etiquetas = (Get-EtiquetasDoble $a); Creado = 'T' + (New-IdDoble).Substring(0, 12); Anonimo = $false }
                        [void]$script:D.Mutaciones.Add("crear-volumen:$nombre")
                    }
                    $resultado = New-RespuestaDoble 0 $nombre   # Como Docker: éxito aunque ya existiera.
                }
                'rm' { [void]$script:D.Mutaciones.Add("borrar-volumen:$($a[-1])"); $script:D.Volumenes.Remove($a[-1]); $resultado = New-RespuestaDoble 0 $a[-1] }
                'ls' {
                    $filtro = $a[-1] -replace '^label=', ''; $k, $v = $filtro -split '=', 2
                    $resultado = New-RespuestaDoble 0 ((@($script:D.Volumenes.Keys | Where-Object { $script:D.Volumenes[$_].Etiquetas[$k] -eq $v })) -join "`n")
                }
            }
        }
        'container' {
            $ref = $a[-1]; $fmt = $a[3]
            if ($script:D.ColisionSufijo -eq 'contenedor' -and $ref -like '*-mongod') { $resultado = New-RespuestaDoble 0 'eeee'; break }
            $id = Find-ContenedorDoble $ref
            if (-not $id) { $resultado = New-RespuestaDoble 1 'no such container'; break }
            $c = $script:D.Contenedores[$id]
            if ($fmt -eq '{{json .Mounts}}') {
                $m = @($c.Montajes | ForEach-Object { if ($script:D.Volumenes.ContainsKey($_)) { @{ Type = 'volume'; Name = $_ } } else { @{ Type = 'bind'; Source = $_ } } })
                $resultado = New-RespuestaDoble 0 $(if ($m.Count) { ConvertTo-Json -InputObject $m -Compress } else { '[]' }); break
            }
            $resultado = if ($fmt -eq '{{json .Config.Labels}}') { New-RespuestaDoble 0 (ConvertTo-JsonEtiquetasDoble $c.Etiquetas) } else { New-RespuestaDoble 0 $id }
        }
        'run' {
            $nombre = $a[[array]::IndexOf($a, '--name') + 1]
            if (Find-ContenedorDoble $nombre) { $resultado = New-RespuestaDoble 125 'Conflict. The container name is already in use'; break }
            $id = New-IdDoble
            $montajes = @(New-AnonimoDoble)
            for ($i = 0; $i -lt $a.Count - 1; $i++) { if ($a[$i] -eq '-v' -and $a[$i + 1] -match '^([^:]+):/') { $montajes += $Matches[1] } }
            $script:D.Contenedores[$id] = @{ Nombre = $nombre; Etiquetas = (Get-EtiquetasDoble $a); Montajes = $montajes }
            [void]$script:D.Mutaciones.Add("crear-contenedor:$nombre")
            $resultado = if ($script:D.FalloRun[$nombre] -eq 'tras_crear') { New-RespuestaDoble 125 'OCI runtime create failed' } else { New-RespuestaDoble 0 $id }
        }
        'ps' {
            $filtros = @(); for ($i = 0; $i -lt $a.Count - 1; $i++) { if ($a[$i] -eq '--filter') { $filtros += $a[$i + 1] } }
            $ids = @($script:D.Contenedores.Keys | Where-Object {
                    $c = $script:D.Contenedores[$_]; $ok = $true
                    foreach ($f in $filtros) {
                        if ($f -match '^label=([^=]+)=(.*)$') { if ($c.Etiquetas[$Matches[1]] -ne $Matches[2]) { $ok = $false } }
                        elseif ($f -match '^name=\^/(.+)\$$') { if ($c.Nombre -ne $Matches[1]) { $ok = $false } }
                        elseif ($f -match '^volume=(.+)$') { if (@($c.Montajes) -notcontains $Matches[1]) { $ok = $false } }
                    }
                    $ok })
            $resultado = New-RespuestaDoble 0 ($ids -join "`n")
        }
        'rm' {
            $id = $a[-1]
            if (-not $script:D.Contenedores.ContainsKey($id)) { $resultado = New-RespuestaDoble 1 'no such container'; break }
            $c = $script:D.Contenedores[$id]
            [void]$script:D.Mutaciones.Add("borrar-contenedor:$($c.Nombre)")
            $script:D.Contenedores.Remove($id)
            if ($a -contains '-v') {
                foreach ($m in @($c.Montajes)) {
                    $usado = @($script:D.Contenedores.Values | Where-Object { @($_.Montajes) -contains $m }).Count -gt 0
                    if ($script:D.Volumenes.ContainsKey($m) -and $script:D.Volumenes[$m].Anonimo -and -not $usado) {
                        [void]$script:D.Mutaciones.Add('borrar-anonimo-con-contenedor'); $script:D.Volumenes.Remove($m)
                    }
                }
            }
            $resultado = New-RespuestaDoble 0 $id
        }
        default { $resultado = New-RespuestaDoble 0 '' }
    }
    if ($null -eq $resultado) { $resultado = New-RespuestaDoble 1 'comando no simulado' }
    if ($resultado.Codigo -ne 0 -and -not $Permitir) { throw "docker $($a[0]) terminó con código $($resultado.Codigo)." }
    return $resultado
}

function Assert-Rf33([string]$Nombre, [bool]$Condicion, [string]$Detalle = '') {
    $script:TotalPrueba++
    if ($Condicion) { Write-Host "  ok     $Nombre" } else { $script:FallosPrueba++; Write-Host "  FALLA  $Nombre -> $Detalle" }
}

function Add-AjenosDoble {
    # Recursos de otros: una red, un volumen, un contenedor con su anónimo y un volumen huérfano.
    $idRed = New-IdDoble; $script:D.Redes[$idRed] = @{ Nombre = 'ajena-red'; Etiquetas = @{} }
    $script:D.Volumenes['ajeno-datos'] = @{ Etiquetas = @{}; Creado = 'AJ1'; Anonimo = $false }
    $anon = New-AnonimoDoble
    $idC = New-IdDoble; $script:D.Contenedores[$idC] = @{ Nombre = 'ajeno-mongod'; Etiquetas = @{ 'wellmart.rf33' = 'p07' }; Montajes = @($anon, 'ajeno-datos') }
    $huerfano = New-AnonimoDoble
    return [pscustomobject]@{ Red = $idRed; Contenedor = $idC; Anonimo = $anon; Huerfano = $huerfano }
}

function Test-AjenosIntactos($Ajenos) {
    $script:D.Redes.ContainsKey($Ajenos.Red) -and $script:D.Contenedores.ContainsKey($Ajenos.Contenedor) -and
    $script:D.Volumenes.ContainsKey('ajeno-datos') -and $script:D.Volumenes.ContainsKey($Ajenos.Anonimo) -and $script:D.Volumenes.ContainsKey($Ajenos.Huerfano)
}

$corrida = [guid]::NewGuid().ToString('N')

Write-Host 'P07-J · colisión: se detiene sin crear ni borrar'
foreach ($tipo in @('red', 'volumen', 'contenedor')) {
    Reset-Docker
    $ajenos = Add-AjenosDoble
    $script:D.ColisionSufijo = $tipo
    $script:DockerLab = (Get-Command powershell.exe).Source
    $codigo = Invoke-LaboratorioRf33 6>$null
    Assert-Rf33 "colisión de ${tipo}: código 1, sin mutaciones" ($codigo -eq 1 -and $script:D.Mutaciones.Count -eq 0) (($script:D.Mutaciones) -join ', ')
    Assert-Rf33 "colisión de ${tipo}: recursos ajenos intactos" (Test-AjenosIntactos $ajenos)
    Assert-Rf33 "colisión de ${tipo}: la evidencia anota la detención" ($script:Ev.limpieza.detenido_por_colision -eq $true)
}

Write-Host 'P07-J · ejecución sin imágenes: no crea ni borra'
Reset-Docker
$ajenos = Add-AjenosDoble
$script:D.ImagenFalta = $true
$codigo = Invoke-LaboratorioRf33 6>$null
Assert-Rf33 'sin imagen local: código 1 y cero mutaciones' ($codigo -eq 1 -and $script:D.Mutaciones.Count -eq 0) (($script:D.Mutaciones) -join ', ')
Assert-Rf33 'sin imagen local: ajenos intactos' (Test-AjenosIntactos $ajenos)

Write-Host 'P07-J · volumen creado por otro entre la comprobación y la creación'
Reset-Docker
$ajenos = Add-AjenosDoble
$reg = New-RegistroLab $corrida
[void](New-RedLab $reg 'rf33p07-x-red')
New-VolumenLab $reg 'rf33p07-x-secretos'
$script:D.FalloVolumen['rf33p07-x-mongo'] = 'existe_ajeno'
$lanzo = $false
try { New-VolumenLab $reg 'rf33p07-x-mongo' } catch { $lanzo = $true }
Assert-Rf33 'docker volume create con éxito sobre un volumen ajeno se detecta y se detiene' $lanzo
[void](Remove-RecursosPropiosLab $reg)
Assert-Rf33 'fallo parcial: retira la red y el volumen propios' (-not (Find-RedDoble 'rf33p07-x-red') -and -not $script:D.Volumenes.ContainsKey('rf33p07-x-secretos'))
Assert-Rf33 'fallo parcial: el volumen ajeno con el nombre previsto sigue' ($script:D.Volumenes.ContainsKey('rf33p07-x-mongo') -and $script:D.Mutaciones -notcontains 'borrar-volumen:rf33p07-x-mongo')
Assert-Rf33 'fallo parcial: ajenos intactos y sin restos' ((Test-AjenosIntactos $ajenos) -and (Get-RestosCorridaLab $reg).Count -eq 0)

Write-Host 'P07-J · run que crea el contenedor y falla al arrancar'
Reset-Docker
$ajenos = Add-AjenosDoble
$reg = New-RegistroLab $corrida
$script:D.FalloRun['rf33p07-x-mongod'] = 'tras_crear'
$lanzo = $false
try { [void](Start-ContenedorLab $reg 'rf33p07-x-mongod' @('-v', 'ajeno-datos:/datos', 'imagen')) } catch { $lanzo = $true }
Assert-Rf33 'el fallo se propaga' $lanzo
Assert-Rf33 'el contenedor parcial queda registrado por la etiqueta única' ($reg.Contenedores.Count -eq 1 -and $reg.Anonimos.Count -eq 1) "$($reg.Contenedores.Count) $($reg.Anonimos.Count)"
[void](Remove-RecursosPropiosLab $reg)
Assert-Rf33 'se retira el contenedor parcial y su anónimo, no el volumen ajeno que montaba' ($script:D.Contenedores.Count -eq 1 -and $script:D.Volumenes.ContainsKey('ajeno-datos') -and (Get-RestosCorridaLab $reg).Count -eq 0)
Assert-Rf33 'el volumen con nombre ajeno montado no se registró como anónimo' (@($reg.Anonimos | Where-Object { $_.Nombre -eq 'ajeno-datos' }).Count -eq 0)
# El ajeno queda sin usuarios y aun así no se toca.
$script:D.Contenedores.Remove($ajenos.Contenedor)
[void](Remove-RecursosPropiosLab $reg)
Assert-Rf33 'un volumen con nombre ajeno sin usuarios tampoco se retira' ($script:D.Volumenes.ContainsKey('ajeno-datos'))
Assert-Rf33 'ajenos intactos (salvo el contenedor retirado por la prueba)' ($script:D.Redes.ContainsKey($ajenos.Red) -and $script:D.Volumenes.ContainsKey($ajenos.Anonimo) -and $script:D.Volumenes.ContainsKey($ajenos.Huerfano))

Write-Host 'P07-J · sustitución entre creación y retirada'
Reset-Docker
$ajenos = Add-AjenosDoble
$reg = New-RegistroLab $corrida
[void](New-RedLab $reg 'rf33p07-x-red')
New-VolumenLab $reg 'rf33p07-x-mongo'
$idPropio = Start-ContenedorLab $reg 'rf33p07-x-mongod' @('-v', 'rf33p07-x-mongo:/data/db', 'imagen')
$anonPropio = $reg.Anonimos[0].Nombre
# Otro proceso retira el contenedor (y su anónimo) y crea uno ajeno con el mismo nombre y su propio anónimo.
$script:D.Contenedores.Remove($idPropio); $script:D.Volumenes.Remove($anonPropio)
$anonSustituto = New-AnonimoDoble
$idSustituto = New-IdDoble; $script:D.Contenedores[$idSustituto] = @{ Nombre = 'rf33p07-x-mongod'; Etiquetas = @{}; Montajes = @($anonSustituto) }
# El volumen con nombre se reemplaza por uno ajeno con el mismo nombre.
$script:D.Volumenes['rf33p07-x-mongo'] = @{ Etiquetas = @{ 'wellmart.rf33.corrida' = $corrida }; Creado = 'OTRA-FECHA'; Anonimo = $false }
$antes = $script:D.Mutaciones.Count
[void](Remove-RecursosPropiosLab $reg)
$borrados = @($script:D.Mutaciones | Select-Object -Skip $antes)
Assert-Rf33 'no retira el contenedor sustituto con el mismo nombre' ($script:D.Contenedores.ContainsKey($idSustituto) -and $script:D.Volumenes.ContainsKey($anonSustituto)) ($borrados -join ', ')
Assert-Rf33 'no retira el volumen sustituido (otra fecha de creación)' ($script:D.Volumenes.ContainsKey('rf33p07-x-mongo')) ($borrados -join ', ')
Assert-Rf33 'retira la red propia por ID' (-not (Find-RedDoble 'rf33p07-x-red'))
Assert-Rf33 'anota las incidencias de propiedad' (@($reg.Incidencias | Where-Object { $_ -match 'ya no existe|sustituido' }).Count -ge 2) (($reg.Incidencias) -join ' | ')
Assert-Rf33 'ajenos intactos' (Test-AjenosIntactos $ajenos)

Write-Host 'P07-J · retirada normal: solo lo propio, anónimos incluidos, nunca por inventario'
Reset-Docker
$ajenos = Add-AjenosDoble
$reg = New-RegistroLab $corrida
[void](New-RedLab $reg 'rf33p07-x-red')
foreach ($v in @('rf33p07-x-secretos', 'rf33p07-x-mongo', 'rf33p07-x-mongot')) { New-VolumenLab $reg $v }
[void](Start-ContenedorLab $reg 'rf33p07-x-mongod' @('-v', 'rf33p07-x-mongo:/data/db', 'imagen'))
[void](Start-ContenedorLab $reg 'rf33p07-x-mongot' @('-v', 'rf33p07-x-mongot:/data/mongot', 'imagen'))
# Durante la corrida aparecen recursos ajenos nuevos: un volumen huérfano y otro contenedor.
$huerfanoNuevo = New-AnonimoDoble
$idOtro = New-IdDoble; $script:D.Contenedores[$idOtro] = @{ Nombre = 'otro-proceso'; Etiquetas = @{ 'wellmart.rf33' = 'p07' }; Montajes = @() }
[void](Remove-RecursosPropiosLab $reg)
Assert-Rf33 'no quedan recursos con la etiqueta de la corrida ni anónimos propios' ((Get-RestosCorridaLab $reg).Count -eq 0 -and $reg.Incidencias.Count -eq 0) (($reg.Incidencias) -join ' | ')
Assert-Rf33 'el huérfano y el contenedor ajenos aparecidos durante la corrida siguen' ($script:D.Volumenes.ContainsKey($huerfanoNuevo) -and $script:D.Contenedores.ContainsKey($idOtro))
Assert-Rf33 'ajenos previos intactos' (Test-AjenosIntactos $ajenos)
$borrados = @($script:D.Mutaciones | Where-Object { $_ -like 'borrar-*' })
Assert-Rf33 'solo se borró lo creado por la corrida' (@($borrados | Where-Object { $_ -notmatch 'rf33p07-x-|anonimo' }).Count -eq 0) ($borrados -join ', ')
Assert-Rf33 'una corrida con identificador inválido no se acepta' ($(try { [void](New-RegistroLab 'abc'); $false } catch { $true }))

Write-Host 'P07-J · plantillas de Docker sin comillas (PowerShell 5.1)'
$fuente = Get-Content -LiteralPath (Join-Path $PSScriptRoot 'rf33-laboratorio.ps1') -Raw
$conComillas = [regex]::Matches($fuente, "'-f',\s*""[^""]*\{\{|'-f',\s*'[^']*""[^']*'")
Assert-Rf33 'ninguna plantilla -f del orquestador lleva comillas internas' ($conComillas.Count -eq 0) "$($conComillas.Count)"
Reset-Docker
$lanzo = $false
try { [void](Invoke-Docker @('network', 'inspect', '-f', '{{index .Labels "x"}}', 'n')) } catch { $lanzo = $true }
Assert-Rf33 'el doble rechaza una plantilla con comillas como lo haría Docker' $lanzo

Write-Host ''
if ($script:FallosPrueba -eq 0) { Write-Host "Todas las comprobaciones pasaron ($($script:TotalPrueba))."; exit 0 }
Write-Host "$($script:FallosPrueba) de $($script:TotalPrueba) comprobaciones fallaron."
exit 1
