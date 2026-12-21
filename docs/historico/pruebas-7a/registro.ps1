# Solo crea y valida registros locales. No inicia la aplicacion ni invoca servicios.
[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][ValidateSet('Preparar','Resumen')][string]$Accion,
    [Parameter(Mandatory=$true)][ValidatePattern('^[A-Za-z0-9][A-Za-z0-9_-]{0,64}$')][string]$Corrida
)
$ErrorActionPreference='Stop'
$raiz = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../..')).Path
$salida = Join-Path $raiz "target/pruebas-7a/$Corrida"
$casos = @(foreach ($linea in Get-Content -LiteralPath (Join-Path $PSScriptRoot 'CASOS.md') -Encoding UTF8) {
    if ($linea -match '^\| ([PABCS][0-9]{2}) \|') {
        $c = $linea.Split('|')
        if ($c.Count -ne 6) { throw "Fila incorrecta $linea" }
        [pscustomobject][ordered]@{
            Caso=$c[1].Trim(); Referencia=$c[2].Trim(); Pasos=$c[3].Trim(); Esperado=$c[4].Trim()
            Estado='PENDIENTE'; Ejecutor=''; Medio=''; Observado=''; Evidencia=''; Incidencia=''; Gravedad=''
        }
    }
})
$grupos = [ordered]@{ P=4; A=10; B=10; C=7; S=6 }
$ids = @(foreach ($g in $grupos.Keys) { foreach ($n in 1..$grupos[$g]) { '{0}{1:00}' -f $g,$n } })
if (($casos.Caso -join ',') -cne ($ids -join ',')) {throw 'Matriz incompleta o fuera de orden'}
if ($Accion -eq 'Preparar') {
    if (Test-Path -LiteralPath $salida) {throw 'La corrida ya existe. Reanudar con Resumen o usar otro identificador.'}
    $sha = git -C $raiz rev-parse HEAD
    if ($LASTEXITCODE -ne 0) {throw 'No se pudo identificar la version local'}
    New-Item -ItemType Directory -Path $salida | Out-Null
    foreach ($g in $grupos.Keys) {
        $dir = Join-Path $salida $g
        New-Item -ItemType Directory -Path $dir | Out-Null
        $casos | Where-Object {$_.Caso.StartsWith($g)} | Export-Csv -LiteralPath (Join-Path $dir 'casos.csv') -Delimiter ';' -Encoding UTF8 -NoTypeInformation
    }
    $fecha = Get-Date -Format 'yyyy-MM-ddTHH:mm:ssK'
    @("# $Corrida","Creada $fecha","HEAD del repositorio $sha","SHA de la instancia por verificar","URL y zona horaria por completar","Navegadores, perfiles, corpus y modelo por completar","Coste y limite de uso por completar","Responsable y decision por completar") | Set-Content -LiteralPath (Join-Path $salida 'informe.md') -Encoding UTF8
    Write-Output "Preparados $($casos.Count) casos en $salida"
    return
}
$estados = @('PENDIENTE','PASA','FALLA','BLOQUEADA')
$filas = @(foreach ($g in $grupos.Keys) {
    $ruta = Join-Path $salida "$g/casos.csv"
    $lista = @(Import-Csv -LiteralPath $ruta -Delimiter ';' -Encoding UTF8)
    $esperados = @($ids | Where-Object {$_.StartsWith($g)})
    # Conservar intactos los CSV de la matriz anterior al resumir el alcance vigente.
    if ($g -eq 'C' -and ($lista.Caso -join ',') -ceq (($esperados + 'C08') -join ',')) {
        $lista = @($lista | Where-Object { $_.Caso -cne 'C08' })
    }
    if (($lista.Caso -join ',') -cne ($esperados -join ',')) {throw "IDs ausentes, repetidos o fuera de orden en $ruta"}
    foreach ($fila in $lista) {
        $id = $fila.Caso
        $original = $casos | Where-Object {$_.Caso -ceq $id}
        foreach ($campo in $original.PSObject.Properties.Name) {
            if ($campo -notin $fila.PSObject.Properties.Name) {throw "$id columna ausente $campo"}
        }
        foreach ($campo in 'Referencia','Pasos','Esperado') {
            if ($original.$campo -cne $fila.$campo) {throw "$id se modifico la matriz en $campo"}
        }
        if ($fila.Estado -cnotin $estados) {throw "$id estado invalido"}
        if ($fila.Estado -ne 'PENDIENTE') {
            foreach ($campo in 'Ejecutor','Medio','Observado','Evidencia') {
                if ([string]::IsNullOrWhiteSpace($fila.$campo)) {throw "$id falta $campo"}
            }
            if ($fila.Medio -cnotin @('REAL','AUTOMATICA','AISLADA','MIXTA','SIN_ACCESO')) {throw "$id medio invalido"}
            if ($fila.Medio -eq 'SIN_ACCESO' -and $fila.Estado -ne 'BLOQUEADA') {throw "$id falta ejecucion"}
            if ($fila.Estado -eq 'PASA' -and $id -match '^[ABC]' -and $fila.Medio -notin @('REAL','MIXTA')) {throw "$id requiere recorrido real"}
            if ($fila.Estado -eq 'FALLA' -and ([string]::IsNullOrWhiteSpace($fila.Incidencia) -or $fila.Gravedad -cnotin @('CRITICA','ALTA','MEDIA','BAJA'))) {throw "$id falta incidencia o gravedad"}
            $directorio = Split-Path -Parent $ruta
            if ($fila.Evidencia -notmatch '^[a-zA-Z0-9_-][a-zA-Z0-9_.-]*$' -or $fila.Evidencia -ieq 'casos.csv') {throw "$id use un nombre de archivo local de evidencia"}
            $evidencia = Get-Item -LiteralPath (Join-Path $directorio $fila.Evidencia) -Force -ErrorAction SilentlyContinue
            if (!$evidencia -or $evidencia.PSIsContainer -or $evidencia.Length -eq 0 -or ($evidencia.Attributes -band [IO.FileAttributes]::ReparsePoint)) {throw "$id evidencia ausente o vacia"}
        }
        $fila
    }
})
foreach ($g in $grupos.Keys) {
    $l = @($filas | Where-Object {$_.Caso.StartsWith($g)})
    $partes = foreach ($e in $estados) { "$e $(@($l | Where-Object Estado -eq $e).Count)" }
    Write-Output "$g  $($partes -join ' / ')"
}
$ok = @($filas | Where-Object Estado -eq 'PASA').Count
Write-Output "Pasan $ok de $($filas.Count)"
if ($ok -eq $filas.Count) { Write-Output 'Listo para revision de evidencia por coordinacion. Sin cierre automatico.' }
else { Write-Output 'Pendientes de resolver'; $filas | Where-Object Estado -ne 'PASA' | Select-Object Caso,Estado,Incidencia,Gravedad | Format-Table -AutoSize }
