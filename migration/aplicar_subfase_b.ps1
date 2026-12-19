[CmdletBinding()]
param(
    [ValidateSet('wellmart_prueba', 'wellmart')]
    [string]$Base = 'wellmart_prueba'
)

# RF-64 · Subfase B. Aplica en Atlas el script 04 en modo atlas_autoembed:
# crea session_autoembed_index y memory_autoembed_index y deja de exigir memory_embedding.
# No modifica session_vector_index ni memory_vector_index, y no borra documentos.
# La URI se pide sin mostrarla, o se toma de CARGA_MONGODB_URI si ya esta definida.
# Solo se pasa al contenedor por el entorno: no queda en los argumentos ni en el historial.
$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
$modelo = Join-Path $raiz 'data-models\mongodb-model'
$script = '04-memoria-colecciones-e-indices.js'
if (-not (Test-Path -LiteralPath (Join-Path $modelo $script))) { throw "No existe $script en $modelo." }
if (-not (Select-String -LiteralPath (Join-Path $modelo $script) -Pattern 'session_autoembed_index' -Quiet)) {
    throw 'Este script 04 no tiene el modo atlas_autoembed. Usa el script 04 de esta copia, que debe definir session_autoembed_index.'
}

$definidaAntes = [bool]$env:CARGA_MONGODB_URI
$uri = $env:CARGA_MONGODB_URI
if (-not $uri) {
    $segura = Read-Host -AsSecureString 'URI de Atlas con una cuenta de aprovisionamiento (mongodb+srv://...)'
    $puntero = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($segura)
    try { $uri = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($puntero) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($puntero) }
}
$uri = "$uri".Trim()
if ($uri -notmatch '^mongodb\+srv://[^@/\s]+@([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+mongodb\.net(/[^?\s]*)?(\?\S*)?$') {
    throw 'La URI debe ser mongodb+srv://usuario:clave@<cluster>.mongodb.net/... sin espacios.'
}
if ($uri -match '(?i)directConnection=true|tls=false|ssl=false|tlsInsecure=true|tlsAllowInvalid') {
    throw 'La URI no puede desactivar TLS ni usar conexion directa.'
}
if ($uri -match '^mongodb\+srv://wellmart_(app|alta|pruebas):') {
    throw 'Usa una cuenta de aprovisionamiento, no wellmart_app, wellmart_alta ni wellmart_pruebas.'
}

if ($Base -eq 'wellmart') {
    Write-Host 'Vas a modificar la base operativa wellmart: dos indices nuevos y el validador de customer_memory.'
    if ((Read-Host 'Escribe wellmart para continuar') -cne 'wellmart') { throw 'Cancelado. No se hizo ningun cambio.' }
}

$credenciales = @()
if ($uri -match '^mongodb\+srv://([^:@/]+)(:([^@/]*))?@') {
    $credenciales = @($Matches[1], $Matches[3]) | Where-Object { $_ } |
        ForEach-Object { $_; [Uri]::UnescapeDataString($_) } | Sort-Object Length -Descending -Unique
}

$inicio = "if (!process.env.CARGA_MONGODB_URI) quit(13); db = connect(process.env.CARGA_MONGODB_URI); load('./$script'); void 0;"
$env:CARGA_MONGODB_URI = $uri
try {
    Write-Host "Aplicando $script en modo atlas_autoembed sobre $Base. Puede tardar unos minutos."
    $anterior = $ErrorActionPreference
    $ErrorActionPreference = 'Continue'
    $salida = & docker run --rm -e CARGA_MONGODB_URI -e "WELLMART_DB=$Base" -e 'WELLMART_VECTOR_MODE=atlas_autoembed' `
        -v "${modelo}:/modelo:ro" -w /modelo --entrypoint mongosh 'mongodb/mongodb-community-server:9.0.8-ubi9' `
        --nodb --norc --quiet --eval $inicio 2>&1 | ForEach-Object { "$_" } | Out-String
    $codigo = $LASTEXITCODE
    $ErrorActionPreference = $anterior
}
finally {
    if (-not $definidaAntes) { Remove-Item Env:CARGA_MONGODB_URI -ErrorAction SilentlyContinue }
    $uri = $null
}
foreach ($valor in $credenciales) { $salida = $salida.Replace($valor, '[omitido]') }
Write-Host $salida.Trim()
if ($codigo -ne 0) { throw "mongosh termino con codigo $codigo. Revisa el mensaje anterior. Los cambios ya aplicados no se deshacen solos." }
Write-Host "Listo: script 04 aplicado sobre $Base."
