[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$AppImageDirectory,
    [Parameter(Mandatory = $true)]
    [ValidatePattern('^\d+\.\d+\.\d+(\.\d+)?$')]
    [string]$VersionName,
    [Parameter(Mandatory = $true)]
    [string]$OutputDirectory,
    [Parameter(Mandatory = $true)]
    [string]$CompilerCacheDirectory,
    [string]$CompilerPath = $env:INNO_SETUP_COMPILER,
    [switch]$TestBuild
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
# Started from PowerShell 7 (as on GitHub runners), Windows PowerShell inherits its module path and can
# no longer load Get-FileHash or Get-AuthenticodeSignature. Only the built-in modules are needed here.
$env:PSModulePath = Join-Path $PSHOME 'Modules'

$appImage = (Resolve-Path -LiteralPath $AppImageDirectory).Path
foreach ($requiredFile in @('Venera.exe', 'app/Venera.cfg', 'runtime/bin/server/jvm.dll')) {
    if (-not (Test-Path -LiteralPath (Join-Path $appImage $requiredFile) -PathType Leaf)) {
        throw "Incomplete Windows app image: missing $requiredFile in $appImage"
    }
}
$launcherBytes = [IO.File]::ReadAllBytes((Join-Path $appImage 'Venera.exe'))
$peOffset = [BitConverter]::ToInt32($launcherBytes, 0x3c)
if ([BitConverter]::ToUInt16($launcherBytes, $peOffset + 4) -ne 0x8664) {
    throw 'This installer requires an x64 Windows app image.'
}

$compilerVersion = '7.1.1'
if ([string]::IsNullOrWhiteSpace($CompilerPath)) {
    $cacheDirectory = [IO.Path]::GetFullPath($CompilerCacheDirectory)
    $compilerDirectory = Join-Path $cacheDirectory $compilerVersion
    $CompilerPath = Join-Path $compilerDirectory 'ISCC.exe'
    if (-not (Test-Path -LiteralPath $CompilerPath -PathType Leaf)) {
        New-Item -ItemType Directory -Path $cacheDirectory -Force | Out-Null
        $download = Join-Path $cacheDirectory "innosetup-$compilerVersion-x64.exe"
        $expectedHash = '8A5A6711C3766A6E5FB74F280BA0E3551E719CE94538D901FDBD1F8F9920B3F0'
        if (-not (Test-Path -LiteralPath $download -PathType Leaf)) {
            $downloadUrl = 'https://github.com/jrsoftware/issrc/releases/download/is-7_1_1/innosetup-7.1.1-x64.exe'
            [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
            Invoke-WebRequest -UseBasicParsing -Uri $downloadUrl -OutFile $download
        }
        if ((Get-FileHash -LiteralPath $download -Algorithm SHA256).Hash -ne $expectedHash) {
            throw "Inno Setup download hash mismatch: $download"
        }
        $signature = Get-AuthenticodeSignature -LiteralPath $download
        if ($signature.Status -ne 'Valid' -or $signature.SignerCertificate.Subject -notlike '*Pyrsys B.V.*') {
            throw 'The Inno Setup compiler installer signature could not be verified.'
        }
        $compilerLog = Join-Path $cacheDirectory 'compiler-install.log'
        $setup = Start-Process -FilePath $download -WindowStyle Hidden -PassThru -Wait -ArgumentList @(
            '/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', '/CURRENTUSER', '/NOICONS', '/TASKS=""',
            "/DIR=`"$compilerDirectory`"", "/LOG=`"$compilerLog`""
        )
        if ($setup.ExitCode -ne 0) {
            throw "Inno Setup compiler installation failed ($($setup.ExitCode)): $compilerLog"
        }
    }
}

$compiler = (Resolve-Path -LiteralPath $CompilerPath).Path
$engineVersion = (& $compiler --version | Out-String).Trim()
if ($LASTEXITCODE -ne 0 -or $engineVersion -notmatch '^7\.') {
    throw "Inno Setup 7 is required; found '$engineVersion' at $compiler"
}
$outputPath = [IO.Path]::GetFullPath($OutputDirectory)
New-Item -ItemType Directory -Path $outputPath -Force | Out-Null
$outputName = "Venera-$VersionName-windows-x64-setup"
$compilerArguments = @(
    '--no-ide-signtools',
    "--define=AppImageDir=$appImage",
    "--define=AppVersion=$VersionName",
    "--output-dir=$outputPath"
)
if ($TestBuild) {
    $compilerArguments += '--define=InstallerTest'
    $outputName += '-test'
}
$compilerArguments += "--output-filename=$outputName"
$compilerArguments += (Join-Path $PSScriptRoot 'venera.iss')
& $compiler @compilerArguments
if ($LASTEXITCODE -ne 0) { throw "Inno Setup compilation failed ($LASTEXITCODE)." }
$artifact = Join-Path $outputPath "$outputName.exe"
if (-not (Test-Path -LiteralPath $artifact -PathType Leaf)) { throw "Installer was not created: $artifact" }
Write-Output "Windows installer: $artifact"
