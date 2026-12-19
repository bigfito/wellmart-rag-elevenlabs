[CmdletBinding()]
param([string]$HostAtlas)

# Spring carga el .env de la raiz. El parametro opcional solo confirma el destino.
$ErrorActionPreference = 'Stop'
$raiz = Split-Path -Parent $PSScriptRoot
if ([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners().Port -contains 8081) {
    throw 'Puerto 8081 ocupado. Comprueba si Wellmart ROC ya esta en ejecucion.'
}

$config = @{}
foreach ($linea in Get-Content -LiteralPath (Join-Path $raiz '.env') -Encoding UTF8) {
    if ($linea -match '^\s*(WELLMART_ATLAS_HOST|MONGODB_ATLAS_USERNAME|MONGODB_ATLAS_PASSWORD|MONGODB_ATLAS_URI|POSTGRES_COPILOT_USER|POSTGRES_COPILOT_PASSWORD|ANTHROPIC_API_KEY)\s*=(.*)$') {
        $config[$Matches[1]] = $Matches[2].Trim()
    }
}
foreach ($nombre in 'WELLMART_ATLAS_HOST','MONGODB_ATLAS_URI','POSTGRES_COPILOT_PASSWORD','ANTHROPIC_API_KEY') {
    if ([string]::IsNullOrWhiteSpace($config[$nombre])) { throw "Falta $nombre en el .env de la raiz." }
}
$destino = $config['WELLMART_ATLAS_HOST']
if ($destino.Length -gt 253 -or $destino -notmatch '^([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\.)+mongodb\.net\z') {
    throw 'Revisa WELLMART_ATLAS_HOST. Indica solo el DNS SRV del cluster en .env.'
}
if ($HostAtlas -and $HostAtlas -ne $destino) { throw 'HostAtlas no coincide con el .env.' }
if ($config['MONGODB_ATLAS_USERNAME'] -cne 'wellmart_app') { throw 'Se requiere wellmart_app en .env.' }
if ($config.ContainsKey('POSTGRES_COPILOT_USER') -and $config['POSTGRES_COPILOT_USER'] -cne 'wellmart_copilot') {
    throw 'Se requiere el rol de lectura wellmart_copilot.'
}
$pedirClave = [string]::IsNullOrWhiteSpace($config['MONGODB_ATLAS_PASSWORD']) -and
    $config['MONGODB_ATLAS_URI'].Contains('${MONGODB_ATLAS_PASSWORD}')
$config.Clear()
$linea = $null
$Matches = $null

Push-Location -LiteralPath $raiz
try {
    & .\mvnw.cmd -q -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo compilar Wellmart ROC.' }
    $jars = @(Get-ChildItem -Path '.\target\rag-mongodb-atlas-11labs-*.jar' -File)
    if ($jars.Count -ne 1) { throw 'Se necesita un unico JAR de Wellmart en target.' }
    & docker compose up -d --no-recreate --wait postgres fechas
    if ($LASTEXITCODE -ne 0) { throw 'Revisa PostgreSQL y fechas en Docker Desktop.' }
} finally {
    Pop-Location
}

$inicio = New-Object System.Diagnostics.ProcessStartInfo
$inicio.UseShellExecute = $false
$inicio.WorkingDirectory = $raiz
$inicio.FileName = (Get-Command java.exe -CommandType Application | Select-Object -First 1).Source
$inicio.Arguments = '-jar "' + $jars[0].FullName + '"'
$variables = $inicio.EnvironmentVariables
foreach ($nombre in @($variables.Keys)) {
    if ($nombre -match '^(SPRING_|MONGO|WELLMART_|ANTHROPIC_|POSTGRES_|SERVER_|EMBEDDINGS_|JAVA_TOOL_OPTIONS|_JAVA_OPTIONS|JDK_JAVA_OPTIONS)') {
        $variables.Remove($nombre)
    }
}
$variables['SPRING_PROFILES_ACTIVE'] = 'atlas'
$variables['SPRING_CONFIG_LOCATION'] = 'classpath:/'
$variables['SERVER_ADDRESS'] = '127.0.0.1'
$variables['SERVER_PORT'] = '8081'
$variables['LOGGING_LEVEL_ORG_MONGODB_DRIVER'] = 'ERROR'
$variables['LOGGING_LEVEL_CLOUD_BIGFITO_RAG_CONFIG_STARTUPLOGGER'] = 'WARN'

Write-Host "Atlas | $destino | wellmart | wellmart_app"
$clave = $null
try {
    if ($pedirClave) {
        $clave = Read-Host 'Contrasena de wellmart_app en Atlas' -AsSecureString
        if ($clave.Length -eq 0) { throw 'La contrasena no puede estar vacia.' }
        $credencial = New-Object System.Management.Automation.PSCredential('wellmart_app', $clave)
        $variables['MONGODB_ATLAS_PASSWORD'] = [Uri]::EscapeDataString($credencial.GetNetworkCredential().Password)
    }
    $proceso = [System.Diagnostics.Process]::Start($inicio)
} finally {
    $variables.Clear()
    $credencial = $null
    if ($null -ne $clave) { $clave.Dispose() }
}
Write-Host 'Wellmart ROC | http://127.0.0.1:8081/home | Ctrl+C para detener la aplicacion'
try {
    $proceso.WaitForExit()
    if ($proceso.ExitCode -ne 0) { throw 'El proceso de Wellmart ROC termino con error.' }
} finally {
    $proceso.Dispose()
}
