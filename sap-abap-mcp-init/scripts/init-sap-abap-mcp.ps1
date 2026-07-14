<#
.SYNOPSIS
  Initialize a target directory with sap-abap-mcp runtime assets.
.DESCRIPTION
  Detects Windows OS, resolves Java, copies JCO native libraries, and generates .mcp.json.
  Mirrors the functionality of init-sap-abap-mcp.sh for Windows native environments.
.PARAMETER TargetDir
  Absolute path to the target directory.
.PARAMETER Mode
  "adt" (default) or "rfc"
#>
param(
  [Parameter(Mandatory=$true, Position=0)]
  [string]$TargetDir,
  [Parameter(Position=1)]
  [ValidateSet("adt", "rfc")]
  [string]$Mode = "adt"
)

$ErrorActionPreference = 'Stop'

# --- Paths derived from script location ---
$ScriptDir = $PSScriptRoot
if (-not $ScriptDir) {
  $ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
}
$RootDir = Split-Path -Parent $ScriptDir
$WorkspaceRoot = Split-Path -Parent $RootDir

# --- OS detection ---
function Detect-OS {
  $platform = [System.Environment]::OSVersion.Platform
  switch ($platform) {
    "Win32NT" { return "windows" }
    "Unix" {
      $uname = & uname -s 2>$null
      if ($uname -eq "Darwin") { return "macos" }
      if ($uname -eq "Linux")  { return "linux" }
      return "unknown"
    }
    "MacOSX" { return "macos" }
    default  { return "unknown" }
  }
}

$OS = Detect-OS
if ($OS -eq "unknown") {
  Write-Error "Unsupported OS: $([System.Environment]::OSVersion). Supported: Windows, macOS, Linux."
  exit 1
}

# --- Java command resolution ---
function Resolve-JavaCommand {
  $javaBin = if ($OS -eq "windows") { "java.exe" } else { "java" }

  $javaHome = $env:JAVA_HOME
  if ($javaHome) {
    $javaHome = $javaHome.TrimEnd('\').TrimEnd('/')
  }

  if ($javaHome -and (Test-Path "$javaHome/bin/$javaBin")) {
    return "$javaHome/bin/$javaBin"
  }

  $fromPath = Get-Command $javaBin -ErrorAction SilentlyContinue
  if ($fromPath) { return $fromPath.Source }

  if ($OS -ne "windows") {
    $fromPath = Get-Command "java" -ErrorAction SilentlyContinue
    if ($fromPath) { return $fromPath.Source }
  }

  return $javaBin
}

# --- Java environment check ---
function Check-JavaEnvironment {
  param([string]$TargetDir)

  $reportFile = Join-Path $TargetDir "java-environment-check.result.md"
  $javaVersion = "not found"
  $javacVersion = "not found"
  $javaHomeValue = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { "unset" }
  $javaStatus = "missing"
  $javacStatus = "missing"

  $javaCmd = Get-Command "java.exe" -ErrorAction SilentlyContinue
  if (-not $javaCmd) { $javaCmd = Get-Command "java" -ErrorAction SilentlyContinue }
  if ($javaCmd) {
    $javaStatus = "available"
    try {
      $javaVersion = (& $javaCmd.Source -version 2>&1) | Select-Object -First 1
    } catch { }
  }

  $javacCmd = Get-Command "javac.exe" -ErrorAction SilentlyContinue
  if (-not $javacCmd) { $javacCmd = Get-Command "javac" -ErrorAction SilentlyContinue }
  if ($javacCmd) {
    $javacStatus = "available"
    try {
      $javacVersion = (& $javacCmd.Source -version 2>&1) | Select-Object -First 1
    } catch { }
  }

  $reportContent = @"
# Java 环境检测结果

- OS: $OS
- java: $javaStatus
- java_version: $javaVersion
- javac: $javacStatus
- javac_version: $javacVersion
- JAVA_HOME: $javaHomeValue

## 结论

如果这里显示的 Java 不是 17.x，请先切换到 JDK 17 再继续初始化。
"@
  $null = New-Item -ItemType Directory -Force (Split-Path $reportFile -Parent)
  Set-Content -Path $reportFile -Value $reportContent -Encoding UTF8
}

# --- Legacy cleanup ---
function Purge-LegacyLibDocs {
  param([string]$LibDir)
  $paths = @(
    "README.md", "LICENSE", "SKILL.md",
    "resources", "scripts",
    "runtime/README.md", "runtime/jco/README.md"
  )
  foreach ($p in $paths) {
    $full = Join-Path $LibDir $p
    if (Test-Path $full) {
      Remove-Item -Recurse -Force $full -ErrorAction SilentlyContinue
    }
  }
}

function Purge-LegacyTargetInit {
  param([string]$TargetDir)
  $initDir = Join-Path $TargetDir "sap-abap-mcp-init"
  if (Test-Path $initDir) {
    Remove-Item -Recurse -Force $initDir
  }
}

# --- File copy helpers ---
function Copy-Always {
  param([string]$Source, [string]$Destination)
  Copy-Item -Path $Source -Destination $Destination -Force
}

function Copy-IfExists {
  param([string]$Source, [string]$Destination)
  if (Test-Path $Source) {
    Copy-Item -Path $Source -Destination $Destination -Force
  }
}

# --- Jar discovery ---
function Discover-BuiltJar {
  $localJar = Join-Path $LibDir "runtime/abap-adt-mcp.jar"
  if (Test-Path $localJar) { return $localJar }

  $targetJars = Get-ChildItem (Join-Path $WorkspaceRoot "target/abap-adt-mcp-*.jar") -ErrorAction SilentlyContinue
  if ($targetJars) {
    $latest = $targetJars | Sort-Object LastWriteTime | Select-Object -Last 1
    return $latest.FullName
  }

  $mvnCmd = Get-Command "mvn.cmd" -ErrorAction SilentlyContinue
  if (-not $mvnCmd) { $mvnCmd = Get-Command "mvn" -ErrorAction SilentlyContinue }
  if ($mvnCmd) {
    Push-Location $WorkspaceRoot
    try {
      & $mvnCmd.Source -DskipTests package
    } finally {
      Pop-Location
    }
    $targetJars = Get-ChildItem (Join-Path $WorkspaceRoot "target/abap-adt-mcp-*.jar") -ErrorAction SilentlyContinue
    if ($targetJars) {
      $latest = $targetJars | Sort-Object LastWriteTime | Select-Object -Last 1
      return $latest.FullName
    }
  }

  throw "Unable to find a built abap-adt-mcp jar under $WorkspaceRoot\target. Build the project first."
}

# --- Runtime assets ---
function Populate-RuntimeAssets {
  $builtJar = Discover-BuiltJar
  $targetJar = Join-Path $LibDir "runtime/abap-adt-mcp.jar"
  if ($builtJar -ne $targetJar) {
    Copy-Always -Source $builtJar -Destination $targetJar
  }

  if ($Mode -eq "rfc") {
    Copy-IfExists -Source (Join-Path $WorkspaceRoot "lib/sapjco3.jar") `
                  -Destination (Join-Path $LibDir "runtime/jco/sapjco3.jar")

    $jcoLib = switch ($OS) {
      "windows" { "sapjco3.dll" }
      "macos"   { "libsapjco3.dylib" }
      "linux"   { "libsapjco3.so" }
      default   { $null }
    }
    if ($jcoLib) {
      Copy-IfExists -Source (Join-Path $WorkspaceRoot "lib/$jcoLib") `
                    -Destination (Join-Path $LibDir "runtime/jco/$jcoLib")
    }
  }
}

# --- MCP JSON generation ---
function Build-McpJson {
  $jarPath = Join-Path $LibDir "runtime/abap-adt-mcp.jar"
  $jcoPath = Join-Path $LibDir "runtime/jco"
  $javaCmd = Resolve-JavaCommand
  $pathSep = if ($OS -eq "windows") { ";" } else { ":" }

  if ($Mode -eq "rfc") {
    $json = @"
{
  "mcpServers": {
    "sap-abap-mcp": {
      "type": "stdio",
      "command": "$javaCmd",
      "args": [
        "-Djava.library.path=$jcoPath",
        "-jar",
        "$jarPath",
        "--transport=stdio"
      ],
      "env": {
        "SAP_MCP_MODE": "rfc",
        "SAP_SYSTEM_ID": "HRD",
        "SAP_HOST": "10.249.22.11",
        "SAP_SYSNR": "00",
        "SAP_CLIENT": "200",
        "SAP_USER": "YOUR_USER",
        "SAP_PASSWORD": "YOUR_PASSWORD",
        "SAP_LANG": "ZH",
        "SAP_JCO_LIBRARY_DIR": "$jcoPath"
      }
    }
  }
}
"@
  } else {
    $json = @"
{
  "mcpServers": {
    "sap-abap-mcp": {
      "type": "stdio",
      "command": "$javaCmd",
      "args": [
        "-jar",
        "$jarPath",
        "--transport=stdio"
      ],
      "env": {
        "SAP_MCP_MODE": "adt",
        "SAP_BASE_URL": "https://your-sap-host:44300",
        "SAP_AUTH_MODE": "basic",
        "SAP_CLIENT": "100",
        "SAP_USER": "YOUR_USER",
        "SAP_PASSWORD": "YOUR_PASSWORD",
        "SAP_VERIFY_SSL": "false"
      }
    }
  }
}
"@
  }
  Set-Content -Path (Join-Path $TargetDir ".mcp.json") -Value $json -Encoding UTF8
}

# --- Mode manifest ---
function Write-ModeManifest {
  $manifest = @"
{
  "mode": "$Mode",
  "generated_at": "$(Get-Date -Format 'yyyy-MM-dd')",
  "mcp_json": "$(Join-Path $TargetDir '.mcp.json')",
  "runtime_jar": "$(Join-Path $LibDir 'runtime/abap-adt-mcp.jar')",
  "jco_library_dir": "$(Join-Path $LibDir 'runtime/jco')"
}
"@
  Set-Content -Path (Join-Path $LibDir "mcp/current-mode.json") -Value $manifest -Encoding UTF8
}

# ========== Main ==========

if (-not $TargetDir) {
  Write-Host "Usage: .\init-sap-abap-mcp.ps1 <target-dir> [-Mode adt|rfc]"
  exit 1
}

$TargetDir = [System.IO.Path]::GetFullPath($TargetDir)
$LibDir = Join-Path $TargetDir "sap-abap-mcp-lib"

$null = New-Item -ItemType Directory -Force $TargetDir
$null = New-Item -ItemType Directory -Force $LibDir
$null = New-Item -ItemType Directory -Force (Join-Path $LibDir "mcp")
$null = New-Item -ItemType Directory -Force (Join-Path $LibDir "runtime/jco")

Purge-LegacyLibDocs -LibDir $LibDir
Purge-LegacyTargetInit -TargetDir $TargetDir

Populate-RuntimeAssets
Check-JavaEnvironment -TargetDir $TargetDir
Write-ModeManifest
Build-McpJson

Write-Host "sap-abap-mcp initialized at: $TargetDir"
Write-Host "mode: $Mode"
Write-Host "library: $LibDir"