#ifndef AppImageDir
  #error AppImageDir must point to the release app image
#endif
#ifndef AppVersion
  #error AppVersion is required
#endif

#ifdef InstallerTest
  #define ProductName "Venera Installer Test"
  #define ProductId "Venera.InstallerTest"
#else
  #define ProductName "Venera"
  #define ProductId "{{73c903bf-063a-4d69-8316-c448099c3487}"
#endif

[Setup]
AppId={#ProductId}
AppName={#ProductName}
AppVersion={#AppVersion}
AppPublisher=Venera
DefaultDirName={localappdata}\Programs\{#ProductName}
DefaultGroupName={#ProductName}
DisableProgramGroupPage=yes
AllowNoIcons=yes
DisableDirPage=no
UsePreviousAppDir=yes
UsePreviousTasks=yes
PrivilegesRequired=lowest
SetupArchitecture=x64
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
MinVersion=10.0
SetupIconFile=..\..\resources\windows\app_icon.ico
UninstallDisplayIcon={app}\Venera.exe
WizardStyle=modern dynamic
LanguageDetectionMethod=none
Compression=lzma2/normal
SolidCompression=yes
CloseApplications=yes
CloseApplicationsFilter=*.exe,*.dll,*.jar
RestartApplications=no

[Languages]
Name: "zhCN"; MessagesFile: "compiler:Languages\ChineseSimplified.isl"
Name: "zhTW"; MessagesFile: "compiler:Languages\ChineseTraditional.isl"
Name: "en"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"

[Files]
Source: "{#AppImageDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{group}\{#ProductName}"; Filename: "{app}\Venera.exe"; WorkingDir: "{app}"
Name: "{autodesktop}\{#ProductName}"; Filename: "{app}\Venera.exe"; WorkingDir: "{app}"; Tasks: desktopicon

[Run]
Filename: "{app}\Venera.exe"; Description: "{cm:LaunchProgram,{#ProductName}}"; Flags: nowait postinstall skipifsilent

[CustomMessages]
zhCN.LegacyDirectory=该目录属于旧版安装程序，请选择新的安装目录。书架、漫画源和阅读记录会继续保留。
zhTW.LegacyDirectory=此目錄屬於舊版安裝程式，請選擇新的安裝目錄。書架、漫畫來源和閱讀紀錄會繼續保留。
en.LegacyDirectory=This directory belongs to the previous installer. Choose a new installation directory. Your library, sources and reading progress will be preserved.
zhCN.DataDirectory=这是 Venera 的用户数据目录，请另选程序安装目录。
zhTW.DataDirectory=這是 Venera 的使用者資料目錄，請另選程式安裝目錄。
en.DataDirectory=This is Venera's user data directory. Choose a different program installation directory.

[Code]
var
  LegacyDirectories: TArrayOfString;

procedure AddLegacyDirectory(const Directory: String);
var
  Index: Integer;
begin
  if Directory = '' then Exit;
  for Index := 0 to GetArrayLength(LegacyDirectories) - 1 do
    if PathSame(Directory, LegacyDirectories[Index]) then Exit;
  Index := GetArrayLength(LegacyDirectories);
  SetArrayLength(LegacyDirectories, Index + 1);
  LegacyDirectories[Index] := Directory;
end;

procedure FindLegacyInstallations(const Root: Integer);
var
  Keys: TArrayOfString;
  Index: Integer;
  Key, Name, Directory: String;
  WindowsInstaller: Cardinal;
begin
  if not RegGetSubkeyNames(Root, 'Software\Microsoft\Windows\CurrentVersion\Uninstall', Keys) then Exit;
  for Index := 0 to GetArrayLength(Keys) - 1 do begin
    Key := 'Software\Microsoft\Windows\CurrentVersion\Uninstall\' + Keys[Index];
    if RegQueryStringValue(Root, Key, 'DisplayName', Name) and SameText(Name, 'Venera') and
      RegQueryDWordValue(Root, Key, 'WindowsInstaller', WindowsInstaller) and (WindowsInstaller = 1) and
      RegQueryStringValue(Root, Key, 'InstallLocation', Directory) then
      AddLegacyDirectory(Directory);
  end;
end;

function InitializeSetup(): Boolean;
begin
  FindLegacyInstallations(HKCU64);
  FindLegacyInstallations(HKCU32);
  FindLegacyInstallations(HKLM64);
  FindLegacyInstallations(HKLM32);
  { jpackage's old per-user directory also holds the application's cache. }
  if FileExists(ExpandConstant('{localappdata}\Venera\Venera.exe')) then
    AddLegacyDirectory(ExpandConstant('{localappdata}\Venera'));
  Result := True;
end;

procedure RegisterExtraCloseApplicationsResources;
var
  Index: Integer;
  Filename: String;
begin
  for Index := 0 to GetArrayLength(LegacyDirectories) - 1 do begin
    Filename := AddBackslash(LegacyDirectories[Index]) + 'Venera.exe';
    if FileExists(Filename) then RegisterExtraCloseApplicationsResource(Filename);
  end;
end;

function IsWithinDirectory(const Path, Directory: String): Boolean;
var
  NormalizedPath, NormalizedDirectory: String;
begin
  NormalizedPath := RemoveBackslashUnlessRoot(Path);
  NormalizedDirectory := RemoveBackslashUnlessRoot(Directory);
  Result := PathSame(NormalizedPath, NormalizedDirectory) or
    PathStartsWith(NormalizedPath, AddBackslash(NormalizedDirectory), True);
end;

function PrepareToInstall(var NeedsRestart: Boolean): String;
var
  Index: Integer;
  Directory: String;
begin
  Result := '';
  Directory := ExpandFileName(WizardDirValue);
  if IsWithinDirectory(Directory, ExpandConstant('{userappdata}\Venera')) or
    IsWithinDirectory(Directory, ExpandConstant('{localappdata}\Venera')) then begin
    Result := CustomMessage('DataDirectory');
    Exit;
  end;
  for Index := 0 to GetArrayLength(LegacyDirectories) - 1 do
    if IsWithinDirectory(Directory, LegacyDirectories[Index]) then begin
      Result := CustomMessage('LegacyDirectory');
      Exit;
    end;
end;
