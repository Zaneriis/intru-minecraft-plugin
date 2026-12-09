<# : ---- partie cmd : Windows lit ces lignes, PowerShell les prend pour un commentaire ----
@echo off
set "INTRUS_BAT=%~f0"
set "INTRUS_ARGS=%*"
powershell -NoLogo -NoProfile -ExecutionPolicy Bypass -Command "iex ([IO.File]::ReadAllText($env:INTRUS_BAT, [Text.Encoding]::UTF8))" & (if errorlevel 1 if not defined INTRUS_NESTED pause) & exit /b
#>

# Serveur de test local pour Windows : met à jour le code (git pull), compile le plugin, télécharge Paper
# (même version que paper-api dans pom.xml) et lance un serveur sur localhost avec le plugin.
#
# Double-clic sur run.bat, ou dans un terminal : run.bat [options]
#   --no-pull       ne fait pas de git pull
#   --tests         lance aussi les tests JUnit pendant la compilation (plus lent)
#   --reset-config  supprime plugins\Intrus (config.yml régénéré avec les valeurs par défaut)
#
# Copié seul dans un dossier vide, run.bat clone le dépôt dans .\intru-minecraft-plugin puis lance
# la version du dépôt (toujours la plus récente).
#
# Tout ce que le script télécharge reste dans run-local\ (ignoré par git) : Java 25 si besoin, Paper, le monde.

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'   # Invoke-WebRequest est très lent avec la barre de progression
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$RepoUrl = 'https://github.com/Zaneriis/intru-minecraft-plugin.git'
$Memoire = '4G'
$UA = 'intru-plugin-local/1.0 (run.bat)'

$here = Split-Path -Parent $env:INTRUS_BAT
$opts = @()
if ($env:INTRUS_ARGS) { $opts = @($env:INTRUS_ARGS -split '\s+' | Where-Object { $_ }) }
$NoPull = $opts -contains '--no-pull'
$Tests = $opts -contains '--tests'
$ResetConfig = $opts -contains '--reset-config'
foreach ($o in $opts) {
    if ($o -notin '--no-pull', '--tests', '--reset-config') {
        Write-Host "ERREUR : option inconnue '$o'. Options : --no-pull, --tests, --reset-config." -ForegroundColor Red
        exit 1
    }
}

function Step($msg) { Write-Host ''; Write-Host "==> $msg" -ForegroundColor Cyan }
function Info($msg) { Write-Host "    $msg" }
function Warn($msg) { Write-Host "    $msg" -ForegroundColor Yellow }
function Fail($msg) { Write-Host ''; Write-Host "ERREUR : $msg" -ForegroundColor Red; exit 1 }

function Assert-Git {
    if (-not (Get-Command git -ErrorAction SilentlyContinue)) {
        Fail "Git est introuvable. Installe Git for Windows (https://git-scm.com/download/win, ou 'winget install Git.Git') puis relance run.bat."
    }
}

function Update-Repo($dir) {
    Step 'Mise à jour du code (git pull)'
    $branch = "$(& git -C $dir rev-parse --abbrev-ref HEAD)".Trim()
    & git -C $dir pull --ff-only
    if ($LASTEXITCODE -ne 0) {
        Warn "git pull a échoué (modifications locales ou pas de réseau ?). On continue avec le code local de la branche $branch."
    } else {
        Info "Branche $branch : $(& git -C $dir log -1 --format='%h %s')"
    }
}

# Renvoie le java.home d'un java en version 25 ou plus, sinon $null.
function Get-Java25Home($javaExe) {
    $ErrorActionPreference = 'Continue'   # java -version écrit sur stderr
    $lines = & $javaExe -XshowSettings:properties -version 2>&1 | ForEach-Object { "$_" }
    $major = 0; $jh = $null
    foreach ($l in $lines) {
        if ($l -match '^\s*java\.specification\.version = (\d+)') { $major = [int]$Matches[1] }
        if ($l -match '^\s*java\.home = (.+)$') { $jh = $Matches[1].Trim() }
    }
    if ($major -ge 25 -and $jh) { return $jh }
    return $null
}

# ---- Copie seule hors du dépôt : cloner / mettre à jour, puis lancer le run.bat du dépôt --------------------
if (-not (Test-Path (Join-Path $here 'pom.xml'))) {
    Assert-Git
    $repo = Join-Path $here 'intru-minecraft-plugin'
    if (-not (Test-Path (Join-Path $repo '.git'))) {
        Step "Clonage du dépôt dans $repo"
        & git clone $RepoUrl $repo
        if ($LASTEXITCODE -ne 0) { Fail "Le clonage a échoué. Le dépôt est privé : connecte-toi à GitHub quand Git le demande." }
    } elseif (-not $NoPull) {
        Update-Repo $repo
    }
    $env:INTRUS_NESTED = '1'
    $rest = @($opts | Where-Object { $_ -ne '--no-pull' }) + '--no-pull'
    & (Join-Path $repo 'run.bat') @rest
    exit $LASTEXITCODE
}

# ---- Dans le dépôt ------------------------------------------------------------------------------------------
$repo = $here
$data = Join-Path $repo 'run-local'
$tools = Join-Path $data 'outils'
$server = Join-Path $data 'serveur'
New-Item -ItemType Directory -Force -Path $tools, (Join-Path $server 'plugins') | Out-Null

if (-not $NoPull) {
    if ((Test-Path (Join-Path $repo '.git')) -and (Get-Command git -ErrorAction SilentlyContinue)) {
        Update-Repo $repo
    } else {
        Warn 'Pas de git ou pas un clone git : pas de mise à jour du code.'
    }
}

# ---- Java 25 ------------------------------------------------------------------------------------------------
Step 'Recherche de Java 25'
$javaHome = $null
$localJdk = Get-ChildItem $tools -Directory -Filter 'jdk-25*' -ErrorAction SilentlyContinue |
    Where-Object { Test-Path (Join-Path $_.FullName 'bin\java.exe') } | Sort-Object Name -Descending | Select-Object -First 1
if ($localJdk) { $javaHome = $localJdk.FullName }
if (-not $javaHome -and $env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\java.exe'))) {
    $javaHome = Get-Java25Home (Join-Path $env:JAVA_HOME 'bin\java.exe')
}
if (-not $javaHome) {
    $cmd = Get-Command java -ErrorAction SilentlyContinue
    if ($cmd) { $javaHome = Get-Java25Home $cmd.Source }
}
if (-not $javaHome) {
    $arch = if ($env:PROCESSOR_ARCHITECTURE -eq 'ARM64') { 'aarch64' } else { 'x64' }
    Info "Java 25 absent : téléchargement de Temurin 25 ($arch) dans run-local\outils (une seule fois, ~200 Mo)"
    $zip = Join-Path $tools 'jdk.zip'
    Invoke-WebRequest -UseBasicParsing -UserAgent $UA -OutFile $zip `
        -Uri "https://api.adoptium.net/v3/binary/latest/25/ga/windows/$arch/jdk/hotspot/normal/eclipse?project=jdk"
    # Extraction dans un dossier temporaire puis renommage : une extraction interrompue ne laisse pas de JDK à moitié copié.
    $tmp = Join-Path $tools 'extraction'
    if (Test-Path $tmp) { Remove-Item -Recurse -Force $tmp }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    [IO.Compression.ZipFile]::ExtractToDirectory($zip, $tmp)
    Remove-Item $zip
    $extracted = Get-ChildItem $tmp -Directory -Filter 'jdk-25*' | Select-Object -First 1
    if (-not $extracted -or -not (Test-Path (Join-Path $extracted.FullName 'bin\java.exe'))) { Fail "Le JDK téléchargé est invalide (supprime run-local\outils et relance)." }
    Move-Item $extracted.FullName (Join-Path $tools $extracted.Name)
    Remove-Item -Recurse -Force $tmp
    $javaHome = Join-Path $tools $extracted.Name
}
$env:JAVA_HOME = $javaHome
$env:Path = "$javaHome\bin;$env:Path"
$javaExe = Join-Path $javaHome 'bin\java.exe'
Info "Java : $javaHome"

# ---- Compilation (Maven Wrapper : pas besoin d'installer Maven) --------------------------------------------
Step 'Compilation du plugin'
$goals = if ($Tests) { @('-B', 'clean', 'verify') } else { @('-B', 'clean', 'package', '-Dmaven.test.skip=true') }
Push-Location $repo
try { & (Join-Path $repo 'mvnw.cmd') @goals; $code = $LASTEXITCODE } finally { Pop-Location }
if ($code -ne 0) { Fail 'La compilation a échoué (voir ci-dessus).' }
$jar = Join-Path $repo 'target\Intrus.jar'
if (-not (Test-Path $jar)) { Fail "$jar introuvable après la compilation." }

# ---- Paper : même version et même build que paper-api dans pom.xml -----------------------------------------
$pom = [IO.File]::ReadAllText((Join-Path $repo 'pom.xml'))
if ($pom -notmatch '<paper\.version>([^<]+)\.build\.(\d+)') { Fail 'paper.version introuvable dans pom.xml.' }
$mc = $Matches[1]; $build = $Matches[2]
$paperJar = Join-Path $server "paper-$mc-$build.jar"
if (-not (Test-Path $paperJar)) {
    Step "Téléchargement de Paper $mc build $build"
    $info = Invoke-RestMethod -UserAgent $UA -Uri "https://fill.papermc.io/v3/projects/paper/versions/$mc/builds/$build"
    $url = $info.downloads.'server:default'.url
    if (-not $url) { Fail "Paper $mc build $build introuvable sur fill.papermc.io." }
    Invoke-WebRequest -UseBasicParsing -UserAgent $UA -Uri $url -OutFile "$paperJar.part"
    $expected = $info.downloads.'server:default'.checksums.sha256
    if ($expected) {
        $actual = (Get-FileHash "$paperJar.part" -Algorithm SHA256).Hash
        if ($actual -ne $expected) { Remove-Item "$paperJar.part"; Fail "Somme SHA-256 de Paper incorrecte (attendu $expected, obtenu $actual)." }
    } else {
        Warn 'Pas de somme SHA-256 fournie par fill.papermc.io : jar non vérifié.'
    }
    Move-Item "$paperJar.part" $paperJar -Force
    Get-ChildItem $server -Filter 'paper-*.jar' | Where-Object { $_.FullName -ne $paperJar } | Remove-Item
}

# ---- Préparation du serveur --------------------------------------------------------------------------------
Copy-Item $jar (Join-Path $server 'plugins\Intrus.jar') -Force
if ($ResetConfig -and (Test-Path (Join-Path $server 'plugins\Intrus'))) {
    Remove-Item -Recurse -Force (Join-Path $server 'plugins\Intrus')
    Info 'plugins\Intrus supprimé : la config sera régénérée.'
}
$eula = Join-Path $server 'eula.txt'
if (-not (Test-Path $eula)) {
    Info "En lançant ce serveur tu acceptes l'EULA Minecraft : https://aka.ms/MinecraftEULA"
    Set-Content -Path $eula -Value 'eula=true' -Encoding ASCII
}
$props = Join-Path $server 'server.properties'
if (-not (Test-Path $props)) {
    # Écrit une seule fois : tu peux ensuite modifier run-local\serveur\server.properties à la main.
    Set-Content -Path $props -Encoding ASCII -Value @(
        'motd=L''intrus - serveur de test local'
        'online-mode=false'
        'enforce-secure-profile=false'
        'level-type=minecraft\:flat'
        'generate-structures=false'
        'spawn-protection=0'
        'max-players=20'
        'server-port=25565'
        '# Local uniquement (mode hors ligne : n''importe qui pourrait se connecter sous n''importe quel pseudo).'
        '# Pour jouer à plusieurs sur ton réseau, supprime la ligne server-ip.'
        'server-ip=127.0.0.1'
    )
}

# ---- Lancement ---------------------------------------------------------------------------------------------
Step "Démarrage de Paper $mc avec Intrus"
Info 'Dans Minecraft : Multijoueur > Connexion directe > localhost'
Info "Dans cette console : 'op <pseudo>' pour te donner les droits, 'stop' pour arrêter proprement."
Write-Host ''
Push-Location $server
try { & $javaExe '-Xms1G' "-Xmx$Memoire" -jar $paperJar --nogui; $code = $LASTEXITCODE } finally { Pop-Location }
exit $code
