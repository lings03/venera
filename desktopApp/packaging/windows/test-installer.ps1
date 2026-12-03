[CmdletBinding()]
param(
    [string]$VersionName = '2.0.0'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../../..'))
$qaDirectory = Join-Path $projectRoot 'build/qa/inno-installer'
$testDirectoryName = 'installed-' + [Guid]::NewGuid().ToString('N')
$installDirectory = [IO.Path]::GetFullPath((Join-Path $qaDirectory $testDirectoryName))
$workspacePrefix = $projectRoot.TrimEnd('\', '/') + [IO.Path]::DirectorySeparatorChar
if (-not $installDirectory.StartsWith($workspacePrefix, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'Installer validation must stay inside the project workspace.'
}
$uninstallKey = 'HKCU:/Software/Microsoft/Windows/CurrentVersion/Uninstall/Venera.InstallerTest_is1'
if (Test-Path -LiteralPath $uninstallKey) { throw 'A previous isolated test installation is still registered.' }
if (Test-Path -LiteralPath $installDirectory) { throw "Test directory already exists: $installDirectory" }

$appImage = Join-Path $projectRoot 'desktopApp/build/compose/binaries/main-release/app/Venera'
& (Join-Path $PSScriptRoot 'build-installer.ps1') `
    -AppImageDirectory $appImage -VersionName $VersionName `
    -OutputDirectory (Join-Path $qaDirectory 'output') `
    -CompilerCacheDirectory (Join-Path $projectRoot 'build/toolchains/inno-setup') -TestBuild
$installer = Join-Path $qaDirectory "output/Venera-$VersionName-windows-x64-setup-test.exe"
if ((Get-Item -LiteralPath $installer).VersionInfo.ProductName.Trim() -ne 'Venera Installer Test') {
    throw 'Refusing to run a production installer as a smoke test.'
}

function Invoke-ValidationInstaller([string]$Phase, [bool]$ChooseDirectory) {
    $arguments = @(
        '/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', '/NOICONS', '/TASKS=""',
        '/NOCLOSEAPPLICATIONS', '/NORESTARTAPPLICATIONS', '/LANG=en',
        "/LOG=`"$(Join-Path $qaDirectory "$Phase.log")`""
    )
    if ($ChooseDirectory) { $arguments += "/DIR=`"$installDirectory`"" }
    $process = Start-Process -FilePath $installer -ArgumentList $arguments -WindowStyle Hidden -PassThru -Wait
    if ($process.ExitCode -ne 0) { throw "$Phase failed with code $($process.ExitCode)." }
    $registration = Get-ItemProperty -LiteralPath $uninstallKey
    if ([IO.Path]::GetFullPath($registration.InstallLocation).TrimEnd('\', '/') -ine $installDirectory) {
        throw 'The installer did not use the isolated test directory.'
    }
}

$payload = @(Get-ChildItem -LiteralPath $appImage -File -Recurse)
function Assert-Payload {
    foreach ($file in $payload) {
        $relative = $file.FullName.Substring($appImage.Length).TrimStart('\', '/')
        $installedFile = Join-Path $installDirectory $relative
        if (-not (Test-Path -LiteralPath $installedFile -PathType Leaf)) {
            throw "Missing payload file: $relative"
        }
        if ((Get-FileHash -LiteralPath $file.FullName).Hash -ne (Get-FileHash -LiteralPath $installedFile).Hash) {
            throw "Payload hash mismatch: $relative"
        }
    }
}

$uninstaller = Join-Path $installDirectory 'unins000.exe'
$uninstallCompleted = $false
try {
    Invoke-ValidationInstaller -Phase 'fresh-install' -ChooseDirectory $true
    Assert-Payload
    $testShortcut = Join-Path ([Environment]::GetFolderPath('Programs')) 'Venera Installer Test/Venera Installer Test.lnk'
    if (Test-Path -LiteralPath $testShortcut) { throw '/NOICONS did not suppress the Start menu shortcut.' }
    $userFile = Join-Path $installDirectory 'preserved-user-file.txt'
    [IO.File]::WriteAllText($userFile, 'Unowned files must survive upgrade and uninstall.')
    Add-Content -LiteralPath (Join-Path $installDirectory 'app/Venera.cfg') -Value '# stale configuration'
    Invoke-ValidationInstaller -Phase 'same-version-upgrade' -ChooseDirectory $false
    Assert-Payload
    if (-not (Test-Path -LiteralPath $userFile)) { throw 'Upgrade removed an unowned file.' }

    # The only uninstaller this test executes is the one just created under the verified workspace path.
    $process = Start-Process -FilePath $uninstaller -WindowStyle Hidden -PassThru -Wait -ArgumentList @(
        '/VERYSILENT', '/SUPPRESSMSGBOXES', '/NORESTART', "/LOG=`"$(Join-Path $qaDirectory 'uninstall.log')`""
    )
    if ($process.ExitCode -ne 0) { throw "Test uninstall failed with code $($process.ExitCode)." }
    $uninstallCompleted = $true
    if (Test-Path -LiteralPath $uninstallKey) { throw 'Test uninstall registration was left behind.' }
    if (Test-Path -LiteralPath (Join-Path $installDirectory 'Venera.exe')) { throw 'The launcher was not uninstalled.' }
    if (-not (Test-Path -LiteralPath $userFile)) { throw 'Uninstall removed an unowned file.' }
    [ordered]@{
        version = $VersionName
        installDirectory = $installDirectory
        payloadFilesVerified = $payload.Count
        freshInstall = 'passed'
        sameVersionUpgrade = 'passed'
        previousDirectoryReused = 'passed'
        uninstall = 'passed'
        unownedFilePreserved = 'passed'
    } | ConvertTo-Json | Tee-Object -FilePath (Join-Path $qaDirectory 'validation.json')
} finally {
    if (-not $uninstallCompleted -and (Test-Path -LiteralPath $uninstaller)) {
        Write-Warning "Validation did not finish. Its isolated installation is at $installDirectory"
    }
}
