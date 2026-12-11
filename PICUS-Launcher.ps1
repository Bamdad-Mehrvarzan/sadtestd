# Requires Windows PowerShell 5.1 or later. No machine-wide installation is performed.
[CmdletBinding()]
param(
    [ValidateSet('Start', 'Update', 'Check')][string]$Mode = 'Start',
    [switch]$NoDownload
)

$ErrorActionPreference = 'Stop'

function Get-Java21Home {
    param([string]$JavaBinary)
    if (-not $JavaBinary -or -not (Test-Path -LiteralPath $JavaBinary -PathType Leaf)) { return $null }
    try {
        $info = New-Object System.Diagnostics.ProcessStartInfo
        $info.FileName = $JavaBinary
        $info.Arguments = '-XshowSettings:properties -version'
        $info.UseShellExecute = $false
        $info.CreateNoWindow = $true
        $info.RedirectStandardOutput = $true
        $info.RedirectStandardError = $true
        $process = New-Object System.Diagnostics.Process
        $process.StartInfo = $info
        try {
            [void]$process.Start()
            $stdout = $process.StandardOutput.ReadToEndAsync()
            $stderr = $process.StandardError.ReadToEndAsync()
            if (-not $process.WaitForExit(15000)) { $process.Kill(); return $null }
            $output = $stdout.GetAwaiter().GetResult() + $stderr.GetAwaiter().GetResult()
            if ($process.ExitCode -ne 0 -or $output -notmatch '(?m)^\s*java\.specification\.version\s*=\s*21\s*$') { return $null }
            $match = [regex]::Match($output, '(?m)^\s*java\.home\s*=\s*(.+?)\s*$')
            if (-not $match.Success) { return $null }
            $javaDirectory = $match.Groups[1].Value.Trim()
            if (Test-Path -LiteralPath (Join-Path $javaDirectory 'bin\javac.exe') -PathType Leaf) { return $javaDirectory }
        } finally { $process.Dispose() }
    } catch { return $null }
    return $null
}

function Get-PicusArchitecture {
    if (-not [Environment]::Is64BitOperatingSystem) { throw 'PICUS richiede Windows a 64 bit.' }
    if ($env:PROCESSOR_ARCHITECTURE -eq 'ARM64' -or $env:PROCESSOR_ARCHITEW6432 -eq 'ARM64') { return 'aarch64' }
    return 'x64'
}

function Assert-PicusChildPath {
    param([string]$Path, [string]$Parent)
    $parentPath = [IO.Path]::GetFullPath($Parent).TrimEnd('\', '/') + [IO.Path]::DirectorySeparatorChar
    $targetPath = [IO.Path]::GetFullPath($Path)
    if (-not $targetPath.StartsWith($parentPath, [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Percorso temporaneo non valido: operazione interrotta.'
    }
}

function Install-PicusJava21 {
    param([string]$CacheRoot, [string]$Architecture)
    $javaDirectory = Join-Path $CacheRoot ('temurin-21-' + $Architecture)
    $existing = Get-Java21Home (Join-Path $javaDirectory 'bin\java.exe')
    if ($existing) { return $existing }
    if (Test-Path -LiteralPath $javaDirectory) {
        throw "La copia locale di Java non e' valida. Rinomina la cartella '$javaDirectory' e riprova."
    }
    [void](New-Item -ItemType Directory -Path $CacheRoot -Force)
    $staging = Join-Path $CacheRoot ('.java-download-' + [Guid]::NewGuid().ToString('N'))
    Assert-PicusChildPath $staging $CacheRoot
    [void](New-Item -ItemType Directory -Path $staging)
    try {
        Write-Host 'Java 21 non trovato: scaricamento di Eclipse Temurin. Attendi...'
        [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
        $api = "https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=$Architecture&image_type=jdk&os=windows&vendor=eclipse"
        $assets = @(Invoke-RestMethod -Uri $api -TimeoutSec 60 -ErrorAction Stop)
        if ($assets.Count -eq 0) { throw 'Java 21 non disponibile per questo computer.' }
        $package = $assets[0].binary.package
        $uri = [Uri]$package.link
        if ($uri.Scheme -ne 'https' -or $uri.Host -ne 'github.com' -or -not $uri.AbsolutePath.StartsWith('/adoptium/temurin21-binaries/releases/download/')) {
            throw 'Il download di Java non proviene dal canale ufficiale previsto.'
        }
        if ($package.checksum -notmatch '^[a-fA-F0-9]{64}$' -or -not $uri.AbsolutePath.EndsWith('.zip')) {
            throw 'Metadati di verifica del download non validi.'
        }
        $archive = Join-Path $staging 'java21.zip'
        Invoke-WebRequest -Uri $uri.AbsoluteUri -UseBasicParsing -OutFile $archive -TimeoutSec 900 -ErrorAction Stop
        if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ne $package.checksum) {
            throw 'Verifica del download di Java fallita. Riprova con una connessione stabile.'
        }
        Write-Host 'Download verificato. Preparazione di Java 21...'
        $expanded = Join-Path $staging 'expanded'
        Expand-Archive -LiteralPath $archive -DestinationPath $expanded
        $candidates = @(Get-ChildItem -LiteralPath $expanded -Directory | Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin\java.exe') -PathType Leaf })
        if ($candidates.Count -ne 1) { throw "Struttura dell'archivio Java non valida." }
        $candidate = $candidates[0].FullName
        if (-not (Get-Java21Home (Join-Path $candidate 'bin\java.exe'))) { throw "Il runtime scaricato non e' un JDK 21 utilizzabile." }
        Assert-PicusChildPath $candidate $CacheRoot
        Assert-PicusChildPath $javaDirectory $CacheRoot
        Move-Item -LiteralPath $candidate -Destination $javaDirectory
        $installed = Get-Java21Home (Join-Path $javaDirectory 'bin\java.exe')
        if (-not $installed) { throw 'Impossibile verificare Java 21 dopo la preparazione.' }
        return $installed
    } finally {
        if (Test-Path -LiteralPath $staging) {
            Assert-PicusChildPath $staging $CacheRoot
            Remove-Item -LiteralPath $staging -Recurse -Force
        }
    }
}

function Initialize-PicusJava {
    param([string]$CacheRoot, [switch]$PreventDownload)
    $javaDirectory = $null
    if ($env:JAVA_HOME) { $javaDirectory = Get-Java21Home (Join-Path $env:JAVA_HOME 'bin\java.exe') }
    if (-not $javaDirectory) {
        $command = Get-Command java.exe -CommandType Application -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($command) { $javaDirectory = Get-Java21Home $command.Source }
    }
    $architecture = Get-PicusArchitecture
    if (-not $javaDirectory) { $javaDirectory = Get-Java21Home (Join-Path $CacheRoot "temurin-21-$architecture\bin\java.exe") }
    if (-not $javaDirectory) {
        if ($PreventDownload) { throw 'JDK 21 non trovato. Avvia normalmente PICUS per scaricarlo.' }
        $javaDirectory = Install-PicusJava21 $CacheRoot $architecture
    }
    # These variables belong to this process and its children, not to Windows settings.
    $env:JAVA_HOME = $javaDirectory
    $env:PATH = (Join-Path $javaDirectory 'bin') + [IO.Path]::PathSeparator + $env:PATH
    return $javaDirectory
}

function Find-PicusJar {
    param([string]$ProjectDirectory)
    foreach ($relative in @('target\picus-locale.jar', 'picus-locale.jar')) {
        $path = Join-Path $ProjectDirectory $relative
        if (Test-Path -LiteralPath $path -PathType Leaf) { return $path }
    }
    return $null
}

function Build-PicusJar {
    param([string]$ProjectDirectory)
    $wrapper = Join-Path $ProjectDirectory 'mvnw.cmd'
    if (-not (Test-Path -LiteralPath $wrapper -PathType Leaf) -or -not (Test-Path -LiteralPath (Join-Path $ProjectDirectory '.mvn\wrapper\maven-wrapper.properties'))) {
        throw 'JAR pronto non trovato. Per compilare servono i sorgenti, mvnw.cmd e la cartella .mvn.'
    }
    Write-Host 'Compilazione di PICUS. Maven viene recuperato automaticamente dal wrapper se manca.'
    Push-Location -LiteralPath $ProjectDirectory
    try {
        & $wrapper '-Daether.syncContext.named.factory=noop' '-DskipTests' 'package'
        if ($LASTEXITCODE -ne 0) { throw 'Compilazione non riuscita. La versione precedente resta disponibile.' }
    } finally { Pop-Location }
    $built = Join-Path $ProjectDirectory 'target\demo-0.0.1-SNAPSHOT.jar'
    if (-not (Test-Path -LiteralPath $built -PathType Leaf)) { throw 'La compilazione non ha prodotto il JAR previsto.' }
    $destination = Join-Path $ProjectDirectory 'target\picus-locale.jar'
    $stagedJar = $destination + '.new-' + [Guid]::NewGuid().ToString('N')
    try {
        Copy-Item -LiteralPath $built -Destination $stagedJar
        if (Test-Path -LiteralPath $destination) {
            $backupJar = $destination + '.previous-' + [Guid]::NewGuid().ToString('N')
            [IO.File]::Replace($stagedJar, $destination, $backupJar)
            Remove-Item -LiteralPath $backupJar -Force -ErrorAction SilentlyContinue
        }
        else { Move-Item -LiteralPath $stagedJar -Destination $destination }
    } catch { throw "Impossibile aggiornare PICUS. Arresta il server e riprova. $($_.Exception.Message)" }
    finally { if (Test-Path -LiteralPath $stagedJar) { Remove-Item -LiteralPath $stagedJar -Force } }
    return $destination
}

function Start-PicusBrowserWaiter {
    $browserScript = @'
$url = 'http://localhost:8080/accedi'
for ($attempt = 0; $attempt -lt 120; $attempt++) {
    try {
        $response = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 2 -ErrorAction Stop
        if ($response.StatusCode -eq 200 -and $response.Content -match 'PICUS') { Start-Process $url; exit 0 }
    } catch { }
    Start-Sleep -Seconds 1
}
'@
    $encoded = [Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($browserScript))
    try { Start-Process -FilePath 'powershell.exe' -WindowStyle Hidden -ArgumentList @('-NoLogo', '-NoProfile', '-EncodedCommand', $encoded) | Out-Null }
    catch { Write-Host 'Apri manualmente http://localhost:8080/accedi quando il server e pronto.' }
}

try {
    $projectDirectory = [IO.Path]::GetFullPath($PSScriptRoot)
    $localData = [Environment]::GetFolderPath('LocalApplicationData')
    $cacheRoot = Join-Path $localData 'PICUS\tools'
    if ($Mode -eq 'Start') {
        $listeners = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()
        if (@($listeners | Where-Object { $_.Port -eq 8080 }).Count -gt 0) { throw 'La porta 8080 e gia occupata. Arresta la copia di PICUS gia aperta e riprova.' }
    }
    $javaDirectory = Initialize-PicusJava $cacheRoot -PreventDownload:$NoDownload
    Write-Host 'Java 21 pronto.'
    if ($Mode -eq 'Check') { exit 0 }
    if ($Mode -eq 'Update') {
        $null = Build-PicusJar $projectDirectory
        Write-Host 'PICUS aggiornato. Apri Avvia-PICUS.bat.'
        exit 0
    }
    $jar = Find-PicusJar $projectDirectory
    if (-not $jar) { $jar = Build-PicusJar $projectDirectory }
    Set-Location -LiteralPath $projectDirectory
    Write-Host 'Avvio PICUS: http://localhost:8080/accedi'
    Write-Host 'Il browser si aprira appena il server sara pronto. Per arrestarlo premi CTRL+C.'
    Write-Host 'I dati restano nella cartella data dell applicazione.'
    Start-PicusBrowserWaiter
    & (Join-Path $javaDirectory 'bin\java.exe') '-jar' $jar '--server.address=127.0.0.1' '--server.port=8080'
    if ($LASTEXITCODE -ne 0) { throw 'Avvio non riuscito. Controlla il messaggio di errore qui sopra.' }
    exit 0
} catch {
    Write-Host ''
    Write-Host ('ERRORE: ' + $_.Exception.Message) -ForegroundColor Red
    Write-Host 'Se il download non riesce, verifica la connessione Internet e riprova.'
    exit 1
}
